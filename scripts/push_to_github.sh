#!/usr/bin/env bash
# ==============================================================================
# Hangul Ink — Git Initialization & GitHub Portfolio Push Script
# ==============================================================================
# Usage:
#   ./scripts/push_to_github.sh [repo-name] [--public|--private]
#
# Examples:
#   ./scripts/push_to_github.sh hangul-ink --public
#   ./scripts/push_to_github.sh git@github.com:your-username/hangul-ink.git
#
# This script safely initializes Git (if needed), verifies that local secrets
# (.env, *.jks, debug.keystore) are ignored, commits the Android project source
# code, and pushes it to your GitHub account.
# ==============================================================================

set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

TARGET_ARG="${1:-hangul-ink}"
VISIBILITY="${2:---public}"

echo "=== Hangul Ink · GitHub Portfolio Publisher ==="
echo "Project directory: $PROJECT_ROOT"

if ! command -v git >/dev/null 2>&1; then
  echo "Error: git is not installed. Install Git and re-run this script."
  exit 1
fi

# 1. Ensure sensitive local files are listed in .gitignore
for pattern in ".env" "local.properties" "*.jks" "debug.keystore" "debug.keystore.base64"; do
  if [ -f .gitignore ] && ! grep -qxF "$pattern" .gitignore; then
    echo "$pattern" >> .gitignore
  fi
done

# 2. Initialize Git repository if not already initialized
if [ ! -d .git ]; then
  echo "Initializing new Git repository on branch 'main'..."
  git init -b main
else
  echo "Existing Git repository detected."
  git branch -M main
fi

# 3. Stage & commit all tracked project source files
git add -A
if git diff --cached --quiet; then
  echo "No new changes to commit."
else
  COMMIT_MSG="feat: Hangul Ink Android SRS app with hourly intervals, animated strokes & GitHub sync"
  git commit -m "$COMMIT_MSG"
  echo "Created commit: $COMMIT_MSG"
fi

# 4. Push via remote URL or GitHub CLI (`gh`)
if [[ "$TARGET_ARG" == http* || "$TARGET_ARG" == git@* ]]; then
  REMOTE_URL="$TARGET_ARG"
  if git remote get-url origin >/dev/null 2>&1; then
    git remote set-url origin "$REMOTE_URL"
  else
    git remote add origin "$REMOTE_URL"
  fi
  echo "Pushing 'main' to $REMOTE_URL..."
  git push -u origin main
  echo "Done! Your project is live at: $REMOTE_URL"
elif command -v gh >/dev/null 2>&1; then
  echo "Creating/pushing GitHub repository '$TARGET_ARG' ($VISIBILITY) via GitHub CLI..."
  if git remote get-url origin >/dev/null 2>&1; then
    git push -u origin main
  else
    gh repo create "$TARGET_ARG" "$VISIBILITY" --source=. --remote=origin --push
  fi
  echo "Done! Repository published to GitHub."
else
  echo ""
  echo "Git repository is initialized and committed locally on branch 'main'!"
  echo "To push to GitHub, either:"
  echo "  Option A (GitHub CLI): install 'gh', run 'gh auth login', then re-run:"
  echo "    ./scripts/push_to_github.sh $TARGET_ARG $VISIBILITY"
  echo "  Option B (Remote URL): create an empty repo on https://github.com/new and run:"
  echo "    ./scripts/push_to_github.sh https://github.com/<your-username>/$TARGET_ARG.git"
fi
