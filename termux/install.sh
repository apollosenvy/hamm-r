#!/bin/bash
# Termux setup script for Claude Code Bridge

set -e

echo "=== Claude Code Bridge - Termux Setup ==="
echo

# Update packages
echo "[1/4] Updating packages..."
pkg update -y

# Install Python
echo "[2/4] Installing Python..."
pkg install -y python

# Install pip dependencies
echo "[3/4] Installing Python dependencies..."
pip install -r requirements.txt

# Check for Claude CLI
echo "[4/4] Checking Claude Code CLI..."
if ! command -v claude &> /dev/null; then
    echo "Claude Code CLI not found. Installing..."
    curl -fsSL https://claude.ai/install.sh | bash
else
    echo "Claude Code CLI already installed: $(claude --version)"
fi

echo
echo "=== Setup Complete ==="
echo
echo "To start the server:"
echo "  python server.py"
echo
echo "Make sure to set your API key:"
echo "  export ANTHROPIC_API_KEY=your-key-here"
echo
