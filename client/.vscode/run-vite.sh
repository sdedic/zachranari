#!/usr/bin/env bash
set -e

# VS Code may inherit the system Node even when nvm is installed.
# Load nvm explicitly without relying on interactive shell startup files.
nvm_script="${NVM_DIR:-$HOME/.nvm}/nvm.sh"
if [ -s "$nvm_script" ]; then
  . "$nvm_script" --no-use
  if ! nvm use --silent 22; then
    printf '%s\n' 'Install the project Node version with: nvm install 22' >&2
    exit 1
  fi
fi

node -e '
const [major, minor] = process.versions.node.split(".").map(Number);
if (major < 22 || (major === 22 && minor < 12)) {
  console.error("Client requires Node >=22.12.0. Found " + process.version + " at " + process.execPath + ". Install Node 22 using nvm, or make a supported Node available on PATH.");
  process.exit(1);
}
console.log("Client Node: " + process.version + " (" + process.execPath + ")");
'

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
exec npm run dev -- --host localhost --port 5173 --strictPort
