#!/usr/bin/env python3
"""
Claude Code WebSocket Bridge Server for Termux - DEBUG VERSION

This version is for debugging the permission/approval flow.
It does NOT use --dangerously-skip-permissions.
"""

import asyncio
import base64
import json
import logging
import os
import shutil
import sys
import tempfile
import uuid
from pathlib import Path
from typing import Optional, List
from dataclasses import dataclass, field

import websockets

logging.basicConfig(
    level=logging.DEBUG,  # DEBUG level for more verbose output
    format='%(asctime)s - %(levelname)s - %(message)s'
)
logger = logging.getLogger(__name__)

# Listen on all interfaces for Tailscale/network access
HOST = "0.0.0.0"
PORT = 8766  # Different port so we can run both
APPROVAL_TIMEOUT = 55  # Slightly under Claude's 60s limit


@dataclass
class Session:
    """Tracks a Claude Code session."""
    session_id: Optional[str] = None
    process: Optional[asyncio.subprocess.Process] = None
    pending_approvals: dict = field(default_factory=dict)
    cancelled: bool = False
    temp_dir: Optional[Path] = None
    stdin_open: bool = True  # Track if stdin is still open for sending responses
    result_received: bool = False  # Track when Claude sends the final result


@dataclass
class Attachment:
    """Represents a file attachment from the client."""
    filename: str
    data: bytes
    mime_type: str = "application/octet-stream"


class ClaudeBridge:
    """Manages Claude Code CLI subprocess and message streaming."""

    def __init__(self, websocket):
        self.ws = websocket
        self.session = Session()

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
        """Send JSON message to client."""
        try:
            logger.debug(f"Sending to client: {msg}")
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
                logger.info(f">>> Sending to Claude stdin: {line.strip()}")
                self.session.process.stdin.write(line.encode())
                await self.session.process.stdin.drain()
                return True
            except Exception as e:
                logger.error(f"Failed to send to Claude: {e}")
                return False
        return False

    async def handle_prompt(self, text: str, session_id: Optional[str] = None,
                            attachments_data: Optional[list] = None):
        """Execute Claude Code with the given prompt and optional attachments."""
        self.session.cancelled = False
        self.session.pending_approvals.clear()
        self.session.stdin_open = True
        self.session.result_received = False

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

        # DEBUG: Use delegate mode to get permission_request events
        cmd = [
            "claude",
            "--output-format", "stream-json",
            "--input-format", "stream-json",
            "--verbose",
            "--permission-mode", "delegate",  # Delegate permission decisions to client
            "--system-prompt", "The user is operating remotely via SSH from a phone using a mobile app. Keep responses concise and mobile-friendly.",
        ]

        # Resume session if provided
        if session_id:
            cmd.extend(["--resume", session_id])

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
            self.session.process = await asyncio.create_subprocess_exec(
                *cmd,
                stdout=asyncio.subprocess.PIPE,
                stderr=asyncio.subprocess.STDOUT,
                stdin=asyncio.subprocess.PIPE,
                cwd=os.path.expanduser("~"),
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

            # DEBUG: Do NOT close stdin - we need it open for approval responses!
            # The key insight: we need to keep stdin open to send permission_response
            # messages back to Claude when approvals come in.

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
                # Read with a timeout so we can check for cancellation
                chunk = await asyncio.wait_for(
                    self.session.process.stdout.read(65536),
                    timeout=1.0
                )
                if not chunk:
                    if buffer:
                        await self._process_line(buffer.decode('utf-8', errors='replace'))
                    break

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
                # Otherwise continue the loop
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
            await self.session.process.wait()
            logger.info("Process completed")

            await self.send({
                "type": "complete",
                "session_id": self.session.session_id
            })

    async def _process_line(self, line: str):
        """Process a single line of output."""
        line = line.strip()
        if not line:
            return

        logger.debug(f"<<< Claude output: {line[:200]}...")

        try:
            data = json.loads(line)
            await self._handle_stream_event(data)
        except json.JSONDecodeError:
            logger.debug(f"Non-JSON output: {line}")

    async def _handle_stream_event(self, data: dict):
        """Handle a single streaming JSON event from Claude."""
        event_type = data.get("type", "")
        logger.info(f"Stream event type: {event_type}")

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
            # Mark that we received the final result - output loop should exit soon
            self.session.result_received = True

        elif event_type == "user":
            # Check for "requires approval" in tool_result - this is how delegate mode signals permission needed
            message = data.get("message", {})
            content = message.get("content", [])
            for block in content:
                if block.get("type") == "tool_result":
                    result_content = block.get("content", "")
                    tool_use_id = block.get("tool_use_id", "")
                    if "requires approval" in result_content.lower():
                        logger.info(f"!!! APPROVAL REQUIRED for tool {tool_use_id}: {result_content}")
                        # Find the pending tool info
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
            # THIS IS THE KEY EVENT - Claude is asking for permission!
            logger.info(f"!!! PERMISSION REQUEST RECEIVED: {json.dumps(data, indent=2)}")
            await self._handle_permission_request(data)

        else:
            logger.debug(f"Unhandled event type: {event_type}")

    async def _handle_tool_use(self, tool_block: dict):
        """Handle a tool use request."""
        tool_name = tool_block.get("name", "unknown")
        tool_input = tool_block.get("input", {})
        tool_id = tool_block.get("id", "")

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
        # Parse the permission request structure
        tool_data = data.get("tool", {})
        tool_name = tool_data.get("name", "unknown")
        tool_input = tool_data.get("input", {})
        request_id = data.get("id", str(uuid.uuid4())[:8])

        description = self._get_tool_description(tool_name, tool_input)
        logger.info(f"Permission request {request_id}: {tool_name} - {description}")

        # Forward to app as approval_request
        await self.send({
            "type": "approval_request",
            "request_id": request_id,
            "tool": tool_name,
            "description": description,
            "input": tool_input
        })

        # Store pending approval
        self.session.pending_approvals[request_id] = {
            "tool": tool_name,
            "input": tool_input,
        }

        logger.info(f"Waiting for approval response for {request_id}...")

    async def handle_approval_response(self, request_id: str, approved: bool, always_approve: bool = False):
        """Handle approval/denial from client and send to Claude."""
        logger.info(f"!!! APPROVAL RESPONSE: {request_id} = {'APPROVED' if approved else 'DENIED'} (always={always_approve})")

        tool_info = self.session.pending_approvals.get(request_id, {})
        tool_name = tool_info.get("tool", "command")
        description = tool_info.get("description", "the command")

        if approved:
            # Send a user message to Claude telling it to proceed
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
                logger.info(f"Sent approval follow-up to Claude: {follow_up}")
            else:
                logger.error("Failed to send approval follow-up!")
        else:
            # User denied - tell Claude to skip
            msg = {
                "type": "user",
                "message": {
                    "role": "user",
                    "content": f"No, do not run that command. Skip it and continue."
                }
            }
            await self._send_to_claude(msg)
            logger.info("Sent denial to Claude")

        # Clean up pending approval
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


async def handle_client(websocket):
    """Handle a WebSocket client connection."""
    logger.info(f"Client connected: {websocket.remote_address}")
    bridge = ClaudeBridge(websocket)
    prompt_task: Optional[asyncio.Task] = None

    try:
        async for message in websocket:
            try:
                data = json.loads(message)
                msg_type = data.get("type", "")

                logger.info(f"Received from client: {msg_type} - {data}")

                if msg_type == "prompt":
                    text = data.get("text", "")
                    session_id = data.get("session_id")
                    attachments = data.get("attachments")
                    if text or attachments:
                        # Cancel any existing prompt task
                        if prompt_task and not prompt_task.done():
                            logger.info("Cancelling previous prompt task for new prompt")
                            await bridge.handle_cancel()
                            prompt_task.cancel()
                            try:
                                await prompt_task
                            except asyncio.CancelledError:
                                pass
                        # Run prompt handling as a background task so we can still process messages
                        prompt_task = asyncio.create_task(bridge.handle_prompt(text, session_id, attachments))

                elif msg_type == "approval_response":
                    request_id = data.get("request_id", "")
                    approved = data.get("approved", False)
                    always_approve = data.get("always_approve", False)
                    await bridge.handle_approval_response(request_id, approved, always_approve)

                elif msg_type == "cancel":
                    await bridge.handle_cancel()
                    if prompt_task and not prompt_task.done():
                        prompt_task.cancel()
                        try:
                            await prompt_task
                        except asyncio.CancelledError:
                            pass

                else:
                    logger.warning(f"Unknown message type: {msg_type}")

            except json.JSONDecodeError:
                logger.error(f"Invalid JSON: {message}")
                await bridge.send({"type": "error", "message": "Invalid JSON"})

    except websockets.exceptions.ConnectionClosed:
        logger.info("Client disconnected")
    finally:
        await bridge.handle_cancel()
        if prompt_task and not prompt_task.done():
            prompt_task.cancel()
            try:
                await prompt_task
            except asyncio.CancelledError:
                pass
        bridge._cleanup_temp_dir()


async def main():
    """Start the WebSocket server."""
    logger.info(f"Starting Claude Bridge DEBUG server on ws://{HOST}:{PORT}")
    logger.info("This version does NOT skip permissions - for testing approval flow")

    # Check for Claude CLI
    try:
        proc = await asyncio.create_subprocess_exec(
            "claude", "--version",
            stdout=asyncio.subprocess.PIPE,
            stderr=asyncio.subprocess.PIPE
        )
        stdout, _ = await proc.communicate()
        logger.info(f"Claude CLI found: {stdout.decode().strip()}")
    except FileNotFoundError:
        logger.error("Claude Code CLI not found in PATH or ~/.local/bin/claude")
        logger.error("Install with: curl -fsSL https://claude.ai/install.sh | bash")
        sys.exit(1)

    async with websockets.serve(handle_client, HOST, PORT):
        logger.info("Server started. Waiting for connections...")
        await asyncio.Future()


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        logger.info("Server stopped")
