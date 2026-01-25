# Debug Permission/Approval Flow

## Current State
- Working app at `/home/aegis/Projects/claude-termux-app/`
- Production server uses `--dangerously-skip-permissions` (bandaid)
- Debug server created at `termux/server_debug.py` (port 8766)

## The Problem
When NOT using `--dangerously-skip-permissions`:
1. Claude sends `permission_request` events via stdout
2. We need to respond with `permission_response` via stdin
3. **BUG**: Production server closes stdin after sending prompt (lines 203-206)
4. Can't send approval responses because stdin is closed

## Debug Steps

### 1. Start the debug server
```bash
cd ~/Projects/claude-termux-app/termux
python server_debug.py
```
It runs on port **8766** (not 8765) so both can run simultaneously.

### 2. Update Android app to connect to port 8766
Either:
- Change Settings in the app to use port 8766
- Or edit `Settings.kt` to change default port

### 3. Test with a prompt that triggers approval
Send: "create a file called test.txt"

### 4. Check the debug server logs
Look for:
- `!!! PERMISSION REQUEST RECEIVED` - shows exact JSON format
- `!!! APPROVAL RESPONSE` - confirms app sent response
- `>>> Sending to Claude stdin` - confirms response was sent to Claude

### 5. Verify the permission_response format
Claude CLI expects (need to verify exact format):
```json
{"type": "permission_response", "id": "<request_id>", "approved": true}
```

## Key Files
- `termux/server.py` - Production (with skip-permissions)
- `termux/server_debug.py` - Debug version (no skip, verbose logging)
- `android/app/.../model/Message.kt` - Message types including ApprovalRequest
- `android/app/.../viewmodel/MultiSessionViewModel.kt` - Handles approval responses

## Fix Strategy
Once we confirm the exact message format works:
1. Update production `server.py` to NOT close stdin after prompt
2. Use read timeout instead of blocking reads
3. Keep stdin open until process completes or is cancelled
4. The approval popup UI already exists in the Android app

## Git Setup (Not Done Yet)
```bash
cd ~/Projects/claude-termux-app
git init
git add -A
git commit -m "Working version before permission debugging"
git checkout -b debug-permissions
```
