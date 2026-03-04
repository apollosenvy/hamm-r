#!/usr/bin/env python3
"""
Claude Code WebSocket Bridge Server for Termux

Bridges an Android app to Claude Code CLI running in Termux.
Handles streaming responses and tool approval requests.

Security & robustness features:
- Token-based authentication (optional, via AUTH_TOKEN env or --auth-token)
- WSS support via --ssl-cert and --ssl-key
- Rate limiting (30 prompts/minute per session)
- Inbound JSON validation with max message size (50MB)
- Health check HTTP endpoint on PORT+1
- Graceful signal handling (SIGTERM, SIGINT)
- Subprocess inactivity timeout (10 minutes)
"""

import argparse
import asyncio
import base64
import json
import logging
import os
import signal
import shutil
import ssl
import sys
import tempfile
import time
import uuid
from collections import deque
from http import HTTPStatus
from pathlib import Path
from typing import Optional, List, Dict
from dataclasses import dataclass, field

import websockets

logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(levelname)s - %(message)s'
)
logger = logging.getLogger(__name__)

# Defaults
DEFAULT_HOST = "0.0.0.0"
DEFAULT_PORT = 8765
APPROVAL_TIMEOUT = 55  # Slightly under Claude's 60s limit
MAX_MESSAGE_SIZE = 50 * 1024 * 1024  # 50MB
RATE_LIMIT_MAX = 30  # prompts per window
RATE_LIMIT_WINDOW = 60  # seconds
SUBPROCESS_INACTIVITY_TIMEOUT = 1800  # 30 minutes
CLAUDE_EXECUTABLE = "claude"

# Valid inbound message types and their required fields
VALID_MESSAGE_TYPES = {
    "auth": ["token"],
    "prompt": [],  # text or attachments required, validated separately
    "approval_response": ["request_id"],
    "cancel": [],
    "reconnect": [],  # session_id and last_event_id extracted from data
    "input_response": ["session_id"],
}


def parse_args():
    """Parse command-line arguments."""
    parser = argparse.ArgumentParser(
        description="Claude Code WebSocket Bridge Server"
    )
    parser.add_argument(
        "--host", default=DEFAULT_HOST,
        help=f"Host to bind to (default: {DEFAULT_HOST})"
    )
    parser.add_argument(
        "--port", type=int, default=DEFAULT_PORT,
        help=f"WebSocket port (default: {DEFAULT_PORT})"
    )
    parser.add_argument(
        "--ssl-cert", default=None,
        help="Path to SSL certificate file for WSS"
    )
    parser.add_argument(
        "--ssl-key", default=None,
        help="Path to SSL private key file for WSS"
    )
    parser.add_argument(
        "--auth-token", default=None,
        help="Authentication token (overrides AUTH_TOKEN env var)"
    )
    parser.add_argument(
        "--max-sessions", type=int, default=5,
        help="Maximum concurrent sessions per connection (default: 5)"
    )
    parser.add_argument(
        "--health-port", type=int, default=None,
        help="Health check HTTP port (default: WS port + 1)"
    )
    return parser.parse_args()


@dataclass
class Session:
    """Tracks a Claude Code session."""
    session_id: Optional[str] = None
    process: Optional[asyncio.subprocess.Process] = None
    pending_approvals: dict = field(default_factory=dict)
    cancelled: bool = False
    temp_dir: Optional[Path] = None
    stdin_open: bool = True
    result_received: bool = False


@dataclass
class Attachment:
    """Represents a file attachment from the client."""
    filename: str
    data: bytes
    mime_type: str = "application/octet-stream"


class RateLimiter:
    """Simple sliding-window rate limiter."""

    def __init__(self, max_requests: int = RATE_LIMIT_MAX, window: float = RATE_LIMIT_WINDOW):
        self.max_requests = max_requests
        self.window = window
        self.timestamps: deque = deque()

    def check(self) -> bool:
        """Return True if request is allowed, False if rate limited."""
        now = time.monotonic()
        # Purge old timestamps outside the window
        while self.timestamps and self.timestamps[0] <= now - self.window:
            self.timestamps.popleft()
        if len(self.timestamps) >= self.max_requests:
            return False
        self.timestamps.append(now)
        return True

    def time_until_available(self) -> float:
        """Return seconds until next request slot opens."""
        if not self.timestamps:
            return 0.0
        now = time.monotonic()
        oldest = self.timestamps[0]
        return max(0.0, self.window - (now - oldest))


class ClaudeBridge:
    """Manages Claude Code CLI subprocess and message streaming."""

    def __init__(self, websocket, session_id: str = "__default__"):
        self.ws = websocket
        self.session = Session()
        self.tab_session_id = session_id  # Tab routing ID from client
        self.last_output_time: float = 0.0
        self.event_counter: int = 0
        self.replay_buffer: deque = deque(maxlen=200)
        self.pending_input_request: Optional[dict] = None

    def _ensure_temp_dir(self) -> Path:
        """Create or return the session's temp directory for attachments."""
        if self.session.temp_dir is None or not self.session.temp_dir.exists():
            self.session.temp_dir = Path(tempfile.mkdtemp(prefix="claude_attachments_"))
            logger.info(f"Created temp directory: {self.session.temp_dir}")
        return self.session.temp_dir

    def _cleanup_temp_dir(self):
        """Remove the session's temp directory and all attachments."""
        if self.session.temp_dir and self.session.temp_dir.exists():
            try:
                shutil.rmtree(self.session.temp_dir)
                logger.info(f"Cleaned up temp directory: {self.session.temp_dir}")
            except Exception as e:
                logger.warning(f"Failed to cleanup temp dir: {e}")
            self.session.temp_dir = None

    def _save_attachment(self, attachment: Attachment) -> Path:
        """Save an attachment to the temp directory and return its path."""
        temp_dir = self._ensure_temp_dir()
        safe_name = Path(attachment.filename).name
        if not safe_name:
            safe_name = f"attachment_{uuid.uuid4().hex[:8]}"

        file_path = temp_dir / safe_name
        counter = 1
        while file_path.exists():
            stem = Path(safe_name).stem
            suffix = Path(safe_name).suffix
            file_path = temp_dir / f"{stem}_{counter}{suffix}"
            counter += 1

        file_path.write_bytes(attachment.data)
        logger.info(f"Saved attachment: {file_path} ({len(attachment.data)} bytes)")
        return file_path

    def _parse_attachments(self, attachments_data: list) -> List[Attachment]:
        """Parse attachment data from client message."""
        attachments = []
        for item in attachments_data:
            try:
                filename = item.get("filename", "unnamed")
                data_b64 = item.get("data", "")
                mime_type = item.get("mime_type", "application/octet-stream")
                data = base64.b64decode(data_b64)
                attachments.append(Attachment(
                    filename=filename,
                    data=data,
                    mime_type=mime_type
                ))
            except Exception as e:
                logger.warning(f"Failed to parse attachment: {e}")
        return attachments

    async def send(self, msg: dict):
        """Send JSON message to client, tagged with this bridge's session_id and event_id for replay support."""
        self.event_counter += 1
        msg["event_id"] = self.event_counter
        msg["session_id"] = self.tab_session_id
        self.replay_buffer.append(dict(msg))  # copy so mutations don't affect buffer
        try:
            await self.ws.send(json.dumps(msg))
        except websockets.exceptions.ConnectionClosed:
            logger.warning("Connection closed while sending")

    async def _send_to_claude(self, msg: dict):
        """Send JSON message to Claude CLI via stdin."""
        if not self.session.stdin_open:
            logger.warning("Cannot send to Claude - stdin is closed")
            return False

        if self.session.process and self.session.process.stdin:
            try:
                line = json.dumps(msg) + "\n"
                logger.debug(f"Sending to Claude stdin: {msg.get('type', 'unknown')}")
                self.session.process.stdin.write(line.encode())
                await self.session.process.stdin.drain()
                return True
            except Exception as e:
                logger.error(f"Failed to send to Claude: {e}")
                return False
        return False

    async def handle_prompt(self, text: str, claude_session_id: Optional[str] = None,
                            attachments_data: Optional[list] = None,
                            skip_permissions: bool = False,
                            model: Optional[str] = None):
        """Execute Claude Code with the given prompt and optional attachments."""
        self.session.cancelled = False
        self.session.pending_approvals.clear()
        self.session.stdin_open = True
        self.session.result_received = False
        self.last_output_time = time.monotonic()

        # Process attachments if provided
        attachment_paths: List[Path] = []
        if attachments_data:
            attachments = self._parse_attachments(attachments_data)
            for attachment in attachments:
                path = self._save_attachment(attachment)
                attachment_paths.append(path)

            await self.send({
                "type": "system",
                "message": f"Received {len(attachment_paths)} attachment(s)"
            })

        # Build command with appropriate permission mode
        cmd = [
            CLAUDE_EXECUTABLE,
            "--print",
            "--output-format", "stream-json",
            "--input-format", "stream-json",
            "--include-partial-messages",
            "--verbose",
        ]

        if skip_permissions:
            cmd.append("--dangerously-skip-permissions")
        else:
            cmd.extend(["--permission-mode", "default"])

        cmd.extend([
            "--system-prompt", "The user is operating remotely via SSH from a phone using a mobile app. Keep responses concise and mobile-friendly.",
        ])

        # Select model if specified
        if model:
            cmd.extend(["--model", model])

        # Resume session if provided (CLI session ID, not tab session ID)
        if claude_session_id:
            cmd.extend(["--resume", claude_session_id])

        # Build prompt with attachment references
        full_prompt = text
        if attachment_paths:
            files_list = "\n".join(f"  - {p}" for p in attachment_paths)
            if text:
                full_prompt = f"{text}\n\n[User attached the following files - please read/view them to see their contents]:\n{files_list}"
            else:
                full_prompt = f"[User sent the following files - please read/view them and describe or respond to what you see]:\n{files_list}"

        logger.info(f"Executing: {' '.join(cmd)}")

        try:
            # Clear CLAUDECODE env var so CLI doesn't refuse to run
            # as a "nested session" when server itself runs under Claude
            env = os.environ.copy()
            env.pop("CLAUDECODE", None)

            self.session.process = await asyncio.create_subprocess_exec(
                *cmd,
                stdout=asyncio.subprocess.PIPE,
                stderr=asyncio.subprocess.STDOUT,
                stdin=asyncio.subprocess.PIPE,
                cwd=os.path.expanduser("~"),
                env=env,
            )

            # Send the prompt via stdin as JSON
            prompt_msg = {
                "type": "user",
                "message": {
                    "role": "user",
                    "content": full_prompt
                }
            }
            await self._send_to_claude(prompt_msg)

            # Keep stdin open for approval responses (don't close it!)
            logger.info("Stdin kept open for potential approval responses")

            # Process stdout line by line
            await self._process_output()

        except FileNotFoundError:
            await self.send({
                "type": "error",
                "message": "Claude Code CLI not found. Install with: curl -fsSL https://claude.ai/install.sh | bash"
            })
        except Exception as e:
            logger.exception("Error running Claude")
            await self.send({"type": "error", "message": str(e)})

    async def _process_output(self):
        """Process streaming JSON output from Claude CLI."""
        if not self.session.process or not self.session.process.stdout:
            logger.error("No process or stdout")
            return

        logger.info("Starting to read process output...")

        buffer = b""
        MAX_LINE_SIZE = 10 * 1024 * 1024

        while True:
            if self.session.cancelled:
                break

            try:
                # Read with a timeout so we can check for cancellation and inactivity
                chunk = await asyncio.wait_for(
                    self.session.process.stdout.read(65536),
                    timeout=1.0
                )
                if not chunk:
                    if buffer:
                        await self._process_line(buffer.decode('utf-8', errors='replace'))
                    break

                # Got output, update the inactivity timer
                self.last_output_time = time.monotonic()

                buffer += chunk

                while b'\n' in buffer:
                    line, buffer = buffer.split(b'\n', 1)
                    if line:
                        await self._process_line(line.decode('utf-8', errors='replace'))

                if len(buffer) > MAX_LINE_SIZE:
                    logger.warning(f"Line exceeded {MAX_LINE_SIZE} bytes, processing anyway")
                    await self._process_line(buffer.decode('utf-8', errors='replace'))
                    buffer = b""

            except asyncio.TimeoutError:
                # Check if we've received the result and should exit
                if self.session.result_received:
                    logger.info("Result already received, exiting output loop")
                    break

                # Check subprocess inactivity timeout
                elapsed = time.monotonic() - self.last_output_time
                if elapsed >= SUBPROCESS_INACTIVITY_TIMEOUT:
                    logger.error(
                        f"Subprocess produced no output for {SUBPROCESS_INACTIVITY_TIMEOUT}s, killing it"
                    )
                    await self._kill_subprocess()
                    await self.send({
                        "type": "error",
                        "message": f"Claude CLI timed out after {SUBPROCESS_INACTIVITY_TIMEOUT // 60} minutes of inactivity"
                    })
                    break

                continue
            except Exception as e:
                logger.error(f"Error reading output: {e}")
                break

        # Clean up
        self.session.stdin_open = False
        if self.session.process and self.session.process.stdin:
            try:
                self.session.process.stdin.close()
            except:
                pass

        # Wait for process to complete
        if self.session.process:
            try:
                await asyncio.wait_for(self.session.process.wait(), timeout=5.0)
            except asyncio.TimeoutError:
                logger.warning("Process did not exit within 5s, killing")
                await self._kill_subprocess()
            logger.info("Process completed")

            await self.send({
                "type": "complete",
                "claude_session_id": self.session.session_id
            })

    async def _kill_subprocess(self):
        """Kill the subprocess forcefully."""
        if self.session.process and self.session.process.returncode is None:
            try:
                self.session.process.kill()
                await asyncio.wait_for(self.session.process.wait(), timeout=5.0)
            except (ProcessLookupError, asyncio.TimeoutError):
                pass

    async def _process_line(self, line: str):
        """Process a single line of output."""
        line = line.strip()
        if not line:
            return

        logger.debug(f"Got line: {line[:100]}...")

        try:
            data = json.loads(line)
            await self._handle_stream_event(data)
        except json.JSONDecodeError:
            logger.debug(f"Non-JSON output: {line}")

    async def _handle_stream_event(self, data: dict):
        """Handle a single streaming JSON event from Claude."""
        event_type = data.get("type", "")
        logger.debug(f"Stream event: {event_type}")

        if event_type == "system":
            if "session_id" in data:
                self.session.session_id = data["session_id"]
                logger.info(f"Session ID: {self.session.session_id}")

        elif event_type == "assistant":
            message = data.get("message", {})
            content = message.get("content", [])
            logger.debug(f"Assistant content blocks: {len(content)}")

            for block in content:
                if block.get("type") == "text":
                    text = block.get("text", "")
                    logger.info(f"Sending assistant text: {text[:50]}...")
                    await self.send({
                        "type": "message",
                        "role": "assistant",
                        "content": text
                    })
                elif block.get("type") == "tool_use":
                    await self._handle_tool_use(block)

        elif event_type == "content_block_delta":
            delta = data.get("delta", {})
            if delta.get("type") == "text_delta":
                await self.send({
                    "type": "delta",
                    "content": delta.get("text", "")
                })

        elif event_type == "tool_result":
            tool_use_id = data.get("tool_use_id", "")
            await self.send({
                "type": "tool_status",
                "status": "complete",
                "tool_id": tool_use_id
            })

        elif event_type == "result":
            if "session_id" in data:
                self.session.session_id = data["session_id"]
            logger.info(f"Result received, session: {self.session.session_id}")
            self.session.result_received = True

        elif event_type == "user":
            # Check for "requires approval" in tool_result
            message = data.get("message", {})
            content = message.get("content", [])
            for block in content:
                if block.get("type") == "tool_result":
                    raw_content = block.get("content", "")
                    tool_use_id = block.get("tool_use_id", "")
                    # content can be a string or a list of content blocks
                    if isinstance(raw_content, list):
                        result_content = " ".join(
                            b.get("text", "") for b in raw_content if isinstance(b, dict)
                        )
                    else:
                        result_content = str(raw_content)
                    if "requires approval" in result_content.lower():
                        logger.info(f"Approval required for tool {tool_use_id}")
                        if tool_use_id in self.session.pending_approvals:
                            tool_info = self.session.pending_approvals[tool_use_id]
                            await self.send({
                                "type": "approval_request",
                                "request_id": tool_use_id,
                                "tool": tool_info.get("tool", "Bash"),
                                "description": tool_info.get("description", result_content),
                                "input": tool_info.get("input", {}),
                                "message": result_content
                            })

        elif event_type == "permission_request":
            await self._handle_permission_request(data)

    async def _handle_tool_use(self, tool_block: dict):
        """Handle a tool use request."""
        tool_name = tool_block.get("name", "unknown")
        tool_input = tool_block.get("input", {})
        tool_id = tool_block.get("id", "")

        # Intercept AskUserQuestion and forward to mobile app as input_request
        if tool_name == "AskUserQuestion":
            questions = tool_input.get("questions", [])
            logger.info(f"AskUserQuestion intercepted: {len(questions)} question(s)")
            await self.send({
                "type": "input_request",
                "tool_use_id": tool_id,
                "questions": questions
            })
            self.pending_input_request = {
                "tool_use_id": tool_id,
                "questions": questions
            }
            return

        description = self._get_tool_description(tool_name, tool_input)
        logger.info(f"Tool use: {tool_name} - {description}")

        # Store tool info for potential approval request later
        self.session.pending_approvals[tool_id] = {
            "tool": tool_name,
            "input": tool_input,
            "description": description,
        }

        # Send tool status for the activity indicator
        await self.send({
            "type": "tool_status",
            "status": "running",
            "tool_id": tool_id,
            "tool": tool_name,
            "description": description
        })

        # Only add to chat for significant tool calls
        HIDDEN_TOOLS = {"Read", "Glob", "Grep", "Task", "TodoWrite", "WebFetch", "WebSearch"}

        if tool_name not in HIDDEN_TOOLS:
            await self.send({
                "type": "message",
                "role": "tool_use",
                "tool": tool_name,
                "input": tool_input
            })

    def _get_tool_description(self, tool: str, input_data: dict) -> str:
        """Generate human-readable description for tool use."""
        if tool == "Bash":
            return f"Run command: {input_data.get('command', 'unknown')}"
        elif tool == "Write":
            return f"Write file: {input_data.get('file_path', 'unknown')}"
        elif tool == "Edit":
            return f"Edit file: {input_data.get('file_path', 'unknown')}"
        elif tool == "Read":
            return f"Read file: {input_data.get('file_path', 'unknown')}"
        else:
            return f"Use tool: {tool}"

    async def _handle_permission_request(self, data: dict):
        """Handle a permission request from Claude CLI."""
        tool_data = data.get("tool", {})
        tool_name = tool_data.get("name", "unknown")
        tool_input = tool_data.get("input", {})
        request_id = data.get("id", str(uuid.uuid4())[:8])

        description = self._get_tool_description(tool_name, tool_input)
        logger.info(f"Permission request {request_id}: {tool_name} - {description}")

        await self.send({
            "type": "approval_request",
            "request_id": request_id,
            "tool": tool_name,
            "description": description,
            "input": tool_input
        })

        self.session.pending_approvals[request_id] = {
            "tool": tool_name,
            "input": tool_input,
            "description": description,
        }

    async def handle_approval_response(self, request_id: str, approved: bool, always_approve: bool = False):
        """Handle approval/denial from client and send to Claude."""
        logger.info(f"Approval response {request_id}: {'approved' if approved else 'denied'} (always={always_approve})")

        tool_info = self.session.pending_approvals.get(request_id, {})
        tool_name = tool_info.get("tool", "command")

        if approved:
            if always_approve:
                follow_up = f"Yes, run that {tool_name} command. Always approve similar commands in this session."
            else:
                follow_up = f"Yes, approved. Please run that {tool_name} command."

            msg = {
                "type": "user",
                "message": {
                    "role": "user",
                    "content": follow_up
                }
            }
            success = await self._send_to_claude(msg)
            if success:
                logger.info(f"Sent approval follow-up to Claude")
            else:
                logger.error("Failed to send approval follow-up!")
        else:
            msg = {
                "type": "user",
                "message": {
                    "role": "user",
                    "content": f"No, do not run that command. Skip it and continue."
                }
            }
            await self._send_to_claude(msg)
            logger.info("Sent denial to Claude")

        if request_id in self.session.pending_approvals:
            del self.session.pending_approvals[request_id]

    async def handle_cancel(self):
        """Cancel the current operation."""
        self.session.cancelled = True
        self.session.stdin_open = False
        if self.session.process:
            try:
                self.session.process.terminate()
                await asyncio.sleep(0.5)
                if self.session.process.returncode is None:
                    self.session.process.kill()
            except ProcessLookupError:
                pass
            logger.info("Operation cancelled")


class SessionManager:
    """Manages multiple ClaudeBridge instances keyed by tab session_id."""

    def __init__(self, websocket, max_sessions: int = 5):
        self.ws = websocket
        self.max_sessions = max_sessions
        self.bridges: Dict[str, ClaudeBridge] = {}
        self.tasks: Dict[str, asyncio.Task] = {}
        self.rate_limiters: Dict[str, RateLimiter] = {}

    def get_or_create(self, session_id: str) -> ClaudeBridge:
        """Get existing bridge or create a new one for the given session_id."""
        if session_id not in self.bridges:
            if len(self.bridges) >= self.max_sessions:
                logger.warning(f"Max sessions ({self.max_sessions}) reached, reusing oldest")
                # Evict oldest session (first key)
                oldest_id = next(iter(self.bridges))
                asyncio.ensure_future(self.cancel_session(oldest_id))
                del self.bridges[oldest_id]
            self.bridges[session_id] = ClaudeBridge(self.ws, session_id)
            logger.info(f"Created bridge for session {session_id}")
        return self.bridges[session_id]

    def get_rate_limiter(self, session_id: str) -> RateLimiter:
        """Get or create a rate limiter for the given session."""
        if session_id not in self.rate_limiters:
            self.rate_limiters[session_id] = RateLimiter()
        return self.rate_limiters[session_id]

    async def cancel_session(self, session_id: str):
        """Cancel a specific session's running task and bridge."""
        if session_id in self.bridges:
            await self.bridges[session_id].handle_cancel()
        if session_id in self.tasks:
            task = self.tasks[session_id]
            if not task.done():
                task.cancel()
                try:
                    await task
                except asyncio.CancelledError:
                    pass
            del self.tasks[session_id]

    async def cleanup_all(self):
        """Cancel all sessions and clean up."""
        for session_id in list(self.bridges.keys()):
            await self.cancel_session(session_id)
            self.bridges[session_id]._cleanup_temp_dir()
        self.bridges.clear()
        self.tasks.clear()
        self.rate_limiters.clear()


def validate_message(data: dict) -> Optional[str]:
    """
    Validate an inbound JSON message.
    Returns an error string if invalid, None if valid.
    """
    msg_type = data.get("type")
    if msg_type is None:
        return "Missing 'type' field"

    if msg_type not in VALID_MESSAGE_TYPES:
        return f"Unknown message type: {msg_type}"

    required_fields = VALID_MESSAGE_TYPES[msg_type]
    for field_name in required_fields:
        if field_name not in data:
            return f"Missing required field '{field_name}' for message type '{msg_type}'"

    # Special validation for prompt type
    if msg_type == "prompt":
        if not data.get("text") and not data.get("attachments"):
            return "Prompt message must include 'text' or 'attachments'"

    return None


# Global state for health endpoint and signal handling
_server_start_time: float = 0.0
_active_connections: set = set()
_shutdown_event: Optional[asyncio.Event] = None


async def handle_client(websocket, auth_token: Optional[str] = None, max_sessions: int = 5):
    """Handle a WebSocket client connection."""
    logger.info(f"Client connected: {websocket.remote_address}")

    # --- Token-based authentication ---
    if auth_token:
        try:
            raw = await asyncio.wait_for(websocket.recv(), timeout=10.0)
        except asyncio.TimeoutError:
            logger.warning("Auth timeout - client did not send auth message within 10s")
            await websocket.close(4001, "Authentication timeout")
            return
        except websockets.exceptions.ConnectionClosed:
            logger.info("Client disconnected during auth")
            return

        # Enforce max message size on auth message too
        if len(raw) > MAX_MESSAGE_SIZE:
            await websocket.close(4003, "Message too large")
            return

        try:
            auth_data = json.loads(raw)
        except json.JSONDecodeError:
            await websocket.close(4002, "Invalid JSON in auth message")
            return

        if auth_data.get("type") != "auth" or auth_data.get("token") != auth_token:
            logger.warning(f"Authentication failed from {websocket.remote_address}")
            try:
                await websocket.send(json.dumps({
                    "type": "error",
                    "message": "Authentication failed"
                }))
            except websockets.exceptions.ConnectionClosed:
                pass
            await websocket.close(4003, "Authentication failed")
            return

        logger.info(f"Client authenticated: {websocket.remote_address}")
        try:
            await websocket.send(json.dumps({"type": "auth_ok"}))
        except websockets.exceptions.ConnectionClosed:
            return

    # Track connection for health endpoint
    _active_connections.add(websocket)
    manager = SessionManager(websocket, max_sessions=max_sessions)

    try:
        async for message in websocket:
            # Enforce max message size
            if len(message) > MAX_MESSAGE_SIZE:
                logger.warning(f"Message too large: {len(message)} bytes (max {MAX_MESSAGE_SIZE})")
                try:
                    await websocket.send(json.dumps({
                        "type": "error",
                        "message": f"Message too large ({len(message)} bytes). Maximum is {MAX_MESSAGE_SIZE} bytes."
                    }))
                except websockets.exceptions.ConnectionClosed:
                    pass
                continue

            try:
                data = json.loads(message)
            except json.JSONDecodeError:
                logger.error(f"Invalid JSON received")
                try:
                    await websocket.send(json.dumps({"type": "error", "message": "Invalid JSON"}))
                except websockets.exceptions.ConnectionClosed:
                    pass
                continue

            # Validate message structure
            validation_error = validate_message(data)
            if validation_error:
                logger.warning(f"Message validation failed: {validation_error}")
                try:
                    await websocket.send(json.dumps({
                        "type": "error",
                        "message": validation_error
                    }))
                except websockets.exceptions.ConnectionClosed:
                    pass
                continue

            msg_type = data.get("type", "")
            # Extract tab session_id from all inbound messages (backward compat: default)
            tab_session_id = data.get("session_id", "__default__")

            logger.info(f"Received message: {msg_type} for session {tab_session_id}")

            if msg_type == "auth":
                # Auth message after initial handshake is a no-op (already authenticated)
                # or auth is disabled. Just acknowledge.
                try:
                    await websocket.send(json.dumps({"type": "auth_ok"}))
                except websockets.exceptions.ConnectionClosed:
                    pass

            elif msg_type == "prompt":
                # Rate limiting per session
                limiter = manager.get_rate_limiter(tab_session_id)
                if not limiter.check():
                    wait_time = limiter.time_until_available()
                    logger.warning(
                        f"Rate limit exceeded for session {tab_session_id}, "
                        f"retry in {wait_time:.1f}s"
                    )
                    try:
                        await websocket.send(json.dumps({
                            "type": "error",
                            "session_id": tab_session_id,
                            "message": f"Rate limit exceeded ({RATE_LIMIT_MAX} prompts/minute). "
                                       f"Try again in {wait_time:.0f} seconds."
                        }))
                    except websockets.exceptions.ConnectionClosed:
                        pass
                    continue

                text = data.get("text", "")
                claude_session_id = data.get("claude_session_id")
                attachments = data.get("attachments")
                skip_permissions = data.get("skip_permissions", False)
                model = data.get("model")

                if text or attachments:
                    bridge = manager.get_or_create(tab_session_id)
                    # Cancel any existing prompt task for THIS session
                    if tab_session_id in manager.tasks:
                        existing = manager.tasks[tab_session_id]
                        if not existing.done():
                            logger.info(f"Cancelling previous task for session {tab_session_id}")
                            await bridge.handle_cancel()
                            existing.cancel()
                            try:
                                await existing
                            except asyncio.CancelledError:
                                pass
                    # Run prompt as independent task for this session
                    manager.tasks[tab_session_id] = asyncio.create_task(
                        bridge.handle_prompt(text, claude_session_id, attachments, skip_permissions, model)
                    )

            elif msg_type == "approval_response":
                request_id = data.get("request_id", "")
                approved = data.get("approved", False)
                always_approve = data.get("always_approve", False)
                bridge = manager.get_or_create(tab_session_id)
                await bridge.handle_approval_response(request_id, approved, always_approve)

            elif msg_type == "cancel":
                await manager.cancel_session(tab_session_id)

            elif msg_type == "input_response":
                answers = data.get("answers", {})
                bridge = manager.bridges.get(tab_session_id)
                if bridge and bridge.pending_input_request:
                    # Format the answers as a readable string
                    answer_parts = []
                    for question, answer in answers.items():
                        answer_parts.append(f"{answer}")
                    answer_text = "The user answered: " + "; ".join(answer_parts)

                    # Send as a follow-up user message to the CLI
                    await bridge._send_to_claude({
                        "type": "user",
                        "message": {
                            "role": "user",
                            "content": answer_text
                        }
                    })
                    logger.info(f"Forwarded input_response to CLI: {answer_text}")
                    bridge.pending_input_request = None
                else:
                    logger.warning(f"input_response for session {tab_session_id} but no pending request")

            elif msg_type == "reconnect":
                last_event_id = data.get("last_event_id", 0)
                bridge = manager.bridges.get(tab_session_id)
                if bridge:
                    # Determine if replay is only partial (client missed events beyond buffer)
                    buffer_start = bridge.event_counter - len(bridge.replay_buffer)
                    partial = last_event_id < buffer_start
                    try:
                        await websocket.send(json.dumps({
                            "type": "replay_start",
                            "session_id": tab_session_id,
                            "partial": partial
                        }))
                        for event in bridge.replay_buffer:
                            if event.get("event_id", 0) > last_event_id:
                                await websocket.send(json.dumps(event))
                        await websocket.send(json.dumps({
                            "type": "replay_end",
                            "session_id": tab_session_id
                        }))
                    except websockets.exceptions.ConnectionClosed:
                        logger.warning("Connection closed during replay")
                else:
                    try:
                        await websocket.send(json.dumps({
                            "type": "session_expired",
                            "session_id": tab_session_id
                        }))
                    except websockets.exceptions.ConnectionClosed:
                        pass

    except websockets.exceptions.ConnectionClosed:
        logger.info("Client disconnected")
    finally:
        _active_connections.discard(websocket)
        await manager.cleanup_all()


async def health_handler(request):
    """Handle HTTP health check requests."""
    if request.path == "/" and request.method == "GET":
        uptime = time.monotonic() - _server_start_time
        body = json.dumps({
            "status": "ok",
            "sessions": len(_active_connections),
            "uptime": round(uptime, 2)
        })
        return websockets.http11.Response(
            HTTPStatus.OK,
            "OK",
            websockets.datastructures.Headers({
                "Content-Type": "application/json",
                "Content-Length": str(len(body)),
            }),
            body.encode(),
        )
    return websockets.http11.Response(
        HTTPStatus.NOT_FOUND,
        "Not Found",
        websockets.datastructures.Headers({"Content-Length": "0"}),
        b"",
    )


async def run_health_server(host: str, port: int):
    """Run a simple HTTP health check server."""
    async def handle(reader, writer):
        try:
            request_line = await asyncio.wait_for(reader.readline(), timeout=5.0)
            if not request_line:
                writer.close()
                return

            line = request_line.decode('utf-8', errors='replace').strip()
            parts = line.split()
            method = parts[0] if len(parts) >= 1 else "GET"
            path = parts[1] if len(parts) >= 2 else "/"

            # Read remaining headers (discard them)
            while True:
                header_line = await asyncio.wait_for(reader.readline(), timeout=5.0)
                if header_line in (b'\r\n', b'\n', b''):
                    break

            if path == "/" and method == "GET":
                uptime = time.monotonic() - _server_start_time
                body = json.dumps({
                    "status": "ok",
                    "sessions": len(_active_connections),
                    "uptime": round(uptime, 2)
                })
                response = (
                    f"HTTP/1.1 200 OK\r\n"
                    f"Content-Type: application/json\r\n"
                    f"Content-Length: {len(body)}\r\n"
                    f"Connection: close\r\n"
                    f"\r\n"
                    f"{body}"
                )
            else:
                response = (
                    "HTTP/1.1 404 Not Found\r\n"
                    "Content-Length: 0\r\n"
                    "Connection: close\r\n"
                    "\r\n"
                )

            writer.write(response.encode())
            await writer.drain()
        except Exception as e:
            logger.debug(f"Health check connection error: {e}")
        finally:
            try:
                writer.close()
                await writer.wait_closed()
            except Exception:
                pass

    server = await asyncio.start_server(handle, host, port)
    logger.info(f"Health check server running on http://{host}:{port}/")
    async with server:
        await server.serve_forever()


async def main():
    """Start the WebSocket server."""
    global _server_start_time, _shutdown_event

    args = parse_args()

    host = args.host
    port = args.port
    health_port = args.health_port if args.health_port is not None else port + 1
    max_sessions = args.max_sessions

    # Resolve auth token: CLI arg overrides env var
    auth_token = args.auth_token or os.environ.get("AUTH_TOKEN")
    if auth_token:
        logger.info("Authentication enabled (token required on connect)")
    else:
        logger.info("Authentication disabled (no AUTH_TOKEN set)")

    # Build SSL context if certs provided
    ssl_context = None
    if args.ssl_cert and args.ssl_key:
        ssl_context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ssl_context.load_cert_chain(args.ssl_cert, args.ssl_key)
        logger.info(f"SSL enabled with cert={args.ssl_cert}, key={args.ssl_key}")
        scheme = "wss"
    else:
        scheme = "ws"

    logger.info(f"Starting Claude Bridge server on {scheme}://{host}:{port}")

    # Check for Claude CLI
    global CLAUDE_EXECUTABLE
    if shutil.which("claude") is None:
        local_bin = os.path.expanduser("~/.local/bin/claude")
        if os.path.exists(local_bin):
            CLAUDE_EXECUTABLE = local_bin
            # Ensure local bin is in PATH for child processes if needed
            local_bin_dir = os.path.dirname(local_bin)
            if local_bin_dir not in os.environ["PATH"]:
                 os.environ["PATH"] = local_bin_dir + os.pathsep + os.environ["PATH"]
            logger.info(f"Found Claude at {CLAUDE_EXECUTABLE}")
        else:
            logger.warning("Claude CLI not found in PATH or ~/.local/bin/claude")

    try:
        proc = await asyncio.create_subprocess_exec(
            CLAUDE_EXECUTABLE, "--version",
            stdout=asyncio.subprocess.PIPE,
            stderr=asyncio.subprocess.PIPE
        )
        stdout, _ = await proc.communicate()
        logger.info(f"Claude CLI found: {stdout.decode().strip()}")
    except FileNotFoundError:
        logger.error("Claude Code CLI not found in PATH or ~/.local/bin/claude")
        logger.error("Install with: curl -fsSL https://claude.ai/install.sh | bash")
        sys.exit(1)

    _server_start_time = time.monotonic()
    _shutdown_event = asyncio.Event()

    # Set up signal handlers for graceful shutdown
    loop = asyncio.get_running_loop()

    def signal_handler(sig):
        logger.info(f"Received signal {sig.name}, initiating graceful shutdown...")
        _shutdown_event.set()

    for sig in (signal.SIGTERM, signal.SIGINT):
        loop.add_signal_handler(sig, signal_handler, sig)

    # Client handler wrapper to pass config
    async def client_handler(websocket):
        await handle_client(websocket, auth_token=auth_token, max_sessions=max_sessions)

    # Start health check server
    health_task = asyncio.create_task(run_health_server(host, health_port))

    # Start WebSocket server
    ws_server = await websockets.serve(
        client_handler,
        host,
        port,
        ssl=ssl_context,
        max_size=MAX_MESSAGE_SIZE,
    )

    logger.info("Server started. Waiting for connections...")

    # Wait for shutdown signal
    await _shutdown_event.wait()

    logger.info("Shutting down gracefully...")

    # Cancel all active sessions
    for ws in list(_active_connections):
        try:
            await ws.close(1001, "Server shutting down")
        except Exception:
            pass

    # Close WebSocket server
    ws_server.close()
    await ws_server.wait_closed()

    # Cancel health server
    health_task.cancel()
    try:
        await health_task
    except asyncio.CancelledError:
        pass

    logger.info("Server stopped")


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        logger.info("Server stopped")
