FROM python:3.12-slim

# Install Node.js for Claude CLI
RUN apt-get update && apt-get install -y curl && \
    curl -fsSL https://deb.nodesource.com/setup_20.x | bash - && \
    apt-get install -y nodejs && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

# Install Claude CLI globally
RUN npm install -g @anthropic-ai/claude-code

# Create app directory
WORKDIR /app

# Copy server files
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY server.py .

# Expose WebSocket port and health check port
EXPOSE 8765 8766

# Environment variables
ENV HOST=0.0.0.0
ENV PORT=8765
ENV MAX_SESSIONS=5

# Run server
CMD ["python", "server.py", "--host", "0.0.0.0", "--port", "8765"]
