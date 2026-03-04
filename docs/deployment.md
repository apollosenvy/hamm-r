# HAMM-R -- Deployment Guide

## Prerequisites

- **Claude Code CLI** installed and authenticated on the server machine
- **Anthropic API key** set in the server environment (`ANTHROPIC_API_KEY`)
- **Python 3.10+** with `websockets>=12.0`

---

## Deployment Options

### 1. Termux (Android Local)

Run the bridge server directly on your Android device in Termux, connecting over localhost.

```bash
# Install Termux from F-Droid (not Play Store -- the Play Store version is outdated)

# Open Termux and run the setup script
cd ~/hamm-r/termux
chmod +x install.sh
./install.sh

# Set your API key
export ANTHROPIC_API_KEY=your-key-here

# Start the server
python server.py
```

In the Android app settings, set:
- **Host:** `localhost`
- **Port:** `8765`
- **WSS:** Off

This is the simplest setup but limits you to using Claude Code on the same device.

### 2. Linux Bare Metal

Run the bridge server on a Linux machine (desktop, server, Raspberry Pi, etc.) and connect from your phone over the network.

```bash
# Clone the repo
git clone https://github.com/your-repo/hamm-r.git
cd hamm-r/termux

# Install dependencies
pip install -r requirements.txt

# Ensure Claude Code CLI is installed
claude --version || curl -fsSL https://claude.ai/install.sh | bash

# Set your API key
export ANTHROPIC_API_KEY=your-key-here

# Start the server
python server.py --host 0.0.0.0 --port 8765
```

In the app settings, set the host to your server's IP address or hostname.

### 3. Docker

```dockerfile
FROM python:3.12-slim

RUN apt-get update && apt-get install -y curl && \
    curl -fsSL https://claude.ai/install.sh | bash && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY termux/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY termux/server.py .

EXPOSE 8765 8766

ENTRYPOINT ["python", "server.py", "--host", "0.0.0.0"]
```

```bash
# Build
docker build -t claude-bridge .

# Run
docker run -d \
  --name claude-bridge \
  -p 8765:8765 \
  -p 8766:8766 \
  -e ANTHROPIC_API_KEY=your-key-here \
  -e AUTH_TOKEN=your-auth-token \
  claude-bridge
```

**Note:** The Claude Code CLI needs access to your home directory for its configuration and session data. You may need to mount volumes:

```bash
docker run -d \
  --name claude-bridge \
  -p 8765:8765 \
  -p 8766:8766 \
  -e ANTHROPIC_API_KEY=your-key-here \
  -v $HOME/.claude:/root/.claude \
  -v /path/to/your/projects:/root/projects \
  claude-bridge
```

### 4. Tailscale (Recommended for Remote Access)

Tailscale provides encrypted point-to-point connectivity without exposing ports to the public internet. This is the recommended deployment for accessing your server from anywhere.

```bash
# Install Tailscale on the server
curl -fsSL https://tailscale.com/install.sh | sh
sudo tailscale up

# Note your Tailscale hostname (e.g., myserver.tail12345.ts.net)
tailscale status

# Start the bridge server (bind to Tailscale interface or 0.0.0.0)
python server.py --host 0.0.0.0 --port 8765

# Install Tailscale on your phone (available on Play Store / App Store)
# Connect to the same tailnet

# In the app settings, use your Tailscale hostname:
# Host: myserver.tail12345.ts.net
# Port: 8765
```

With Tailscale, traffic is encrypted end-to-end via WireGuard, so WSS is optional (but still recommended for defense in depth).

**MagicDNS:** If you enable MagicDNS in your Tailscale admin console, you can use short hostnames like `myserver` instead of the full `.ts.net` domain.

---

## WSS / TLS Configuration

For encrypted WebSocket connections without Tailscale, configure TLS on the bridge server.

### Self-Signed Certificate (Testing)

```bash
# Generate a self-signed cert
openssl req -x509 -newkey rsa:4096 -keyout key.pem -out cert.pem -days 365 -nodes \
  -subj "/CN=claude-bridge"

# Start server with SSL
python server.py --ssl-cert cert.pem --ssl-key key.pem --port 8765
```

### Let's Encrypt (Production)

```bash
# Install certbot
sudo apt install certbot

# Get a certificate (requires port 80 access and a domain name)
sudo certbot certonly --standalone -d claude.yourdomain.com

# Start server with the Let's Encrypt cert
python server.py \
  --ssl-cert /etc/letsencrypt/live/claude.yourdomain.com/fullchain.pem \
  --ssl-key /etc/letsencrypt/live/claude.yourdomain.com/privkey.pem \
  --port 8765
```

In the app settings, enable **WSS** and set the host to your domain.

### Reverse Proxy (nginx)

If you prefer TLS termination at a reverse proxy:

```nginx
server {
    listen 443 ssl;
    server_name claude.yourdomain.com;

    ssl_certificate /etc/letsencrypt/live/claude.yourdomain.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/claude.yourdomain.com/privkey.pem;

    location / {
        proxy_pass http://127.0.0.1:8765;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_read_timeout 3600s;
        proxy_send_timeout 3600s;
    }
}
```

In this case, run the server without `--ssl-cert`/`--ssl-key` (plain WS on localhost) and let nginx handle TLS.

---

## Auth Token Configuration

Set a shared secret to prevent unauthorized access to your bridge server.

### Server Side

```bash
# Option 1: Environment variable
export AUTH_TOKEN=your-secret-token-here
python server.py

# Option 2: Command-line argument
python server.py --auth-token your-secret-token-here
```

### Client Side

In the app settings screen, enter the same token in the **Auth Token** field. The app stores it in EncryptedSharedPreferences (Android) or Keychain (iOS).

### Generating a Token

```bash
# Generate a random 32-character token
python3 -c "import secrets; print(secrets.token_urlsafe(32))"
```

---

## systemd Service

For persistent operation on a Linux server, install the bridge as a systemd service.

### Create the Service File

```bash
sudo tee /etc/systemd/system/claude-bridge.service << 'EOF'
[Unit]
Description=HAMM-R WebSocket Bridge Server
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
User=your-username
Group=your-username
WorkingDirectory=/home/your-username
Environment=ANTHROPIC_API_KEY=your-key-here
Environment=AUTH_TOKEN=your-auth-token
Environment=PATH=/home/your-username/.local/bin:/usr/local/bin:/usr/bin:/bin

ExecStart=/usr/bin/python3 /path/to/hamm-r/termux/server.py --host 0.0.0.0 --port 8765
Restart=on-failure
RestartSec=5

# Security hardening
NoNewPrivileges=true
ProtectSystem=strict
ProtectHome=read-only
ReadWritePaths=/home/your-username /tmp
PrivateTmp=true

[Install]
WantedBy=multi-user.target
EOF
```

### Enable and Start

```bash
sudo systemctl daemon-reload
sudo systemctl enable claude-bridge
sudo systemctl start claude-bridge

# Check status
sudo systemctl status claude-bridge

# View logs
journalctl -u claude-bridge -f
```

### With WSS

Add the SSL arguments to `ExecStart`:

```
ExecStart=/usr/bin/python3 /path/to/server.py --host 0.0.0.0 --port 8765 \
  --ssl-cert /path/to/cert.pem --ssl-key /path/to/key.pem
```

---

## Server Command-Line Reference

```
usage: server.py [-h] [--host HOST] [--port PORT] [--ssl-cert SSL_CERT]
                 [--ssl-key SSL_KEY] [--auth-token AUTH_TOKEN]
                 [--max-sessions MAX_SESSIONS] [--health-port HEALTH_PORT]

HAMM-R WebSocket Bridge Server

options:
  --host HOST              Host to bind to (default: 0.0.0.0)
  --port PORT              WebSocket port (default: 8765)
  --ssl-cert SSL_CERT      Path to SSL certificate file for WSS
  --ssl-key SSL_KEY        Path to SSL private key file for WSS
  --auth-token AUTH_TOKEN  Authentication token (overrides AUTH_TOKEN env var)
  --max-sessions N         Maximum concurrent sessions per connection (default: 5)
  --health-port PORT       Health check HTTP port (default: WS port + 1)
```

**Note:** The `--model` flag is not a server argument. Model selection is done per-prompt from the mobile client. The client sends a `model` field in each `prompt` message (e.g. `"claude-sonnet-4-20250514"`), and the bridge server passes it through to the Claude CLI via its `--model` flag. If no model is specified, the CLI uses its default.

### Health Check Endpoint

The server runs an HTTP health check on port+1 (default 8766):

```bash
curl http://localhost:8766/
# {"status": "ok", "sessions": 1, "uptime": 3600.0}
```

---

## Troubleshooting

### Connection Failed

1. Verify the server is running:
   ```bash
   curl http://your-host:8766/
   ```
2. Check firewall rules allow the WebSocket port (8765) and health port (8766).
3. If using Tailscale, confirm both devices are on the same tailnet: `tailscale status`.
4. If using WSS, ensure the certificate is valid and the client has WSS enabled.

### Authentication Failed

1. Verify the token matches between server (`AUTH_TOKEN` env or `--auth-token`) and client (Settings > Auth Token).
2. Check server logs for `Authentication failed from <address>`.
3. Ensure the auth message is sent within 10 seconds of connecting.

### Claude CLI Not Found

1. Check that `claude` is in PATH:
   ```bash
   which claude
   claude --version
   ```
2. If installed to `~/.local/bin`, ensure that directory is in PATH.
3. For systemd services, set the full PATH in the `Environment` directive.

### Rate Limited

The server enforces 30 prompts per minute per session. If you hit this limit, wait for the cooldown period indicated in the error message.

### Subprocess Timeout

If Claude CLI produces no output for 30 minutes, the server kills the subprocess. This can happen with very long-running tool operations. Check server logs for the timeout message.

### WebSocket Disconnects

1. Check for network changes (Wi-Fi to cellular). The client auto-reconnects with exponential backoff (up to 5 attempts).
2. **Store-and-forward:** Messages sent while disconnected are queued locally (Room DB on Android, in-memory on iOS) and automatically delivered when the connection is restored. The server maintains a replay buffer of the last 200 events per session, so responses that arrived during the disconnect are replayed to the client on reconnect. No manual intervention is needed.
3. For long-running operations, ensure your reverse proxy (if any) has a sufficient `proxy_read_timeout` (at least 3600s).
4. The OkHttp client sends pings every 30 seconds to keep the connection alive.

### Permission Errors

1. If tool approval dialogs don't appear, ensure `skip_permissions` is **off** in the app settings.
2. The server uses `--permission-mode delegate` by default, which sends permission requests back through the bridge.
3. Check server logs for `Permission request` entries.

### Attachment Failures

1. Maximum total message size is 50MB (base64-encoded attachments count toward this).
2. Attachments are saved to a temp directory on the server and cleaned up when the session ends.
3. Check server logs for `Failed to parse attachment` warnings.
