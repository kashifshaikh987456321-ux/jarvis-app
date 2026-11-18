#!/data/data/com.termux/files/usr/bin/bash
# Usage: bash push.sh   (project folder ke andar)
set -e
git init -q -b main 2>/dev/null || true
git config user.name "kashif"; git config user.email "kashif@users.noreply.github.com"
git add -A
git commit -qm "Jarvis app" || true
gh repo view jarvis-app >/dev/null 2>&1 || gh repo create jarvis-app --private --source=. --remote=origin
git remote get-url origin >/dev/null 2>&1 || git remote add origin "https://github.com/$(gh api user -q .login)/jarvis-app.git"
gh auth setup-git
git push -u origin main
echo "Push ho gaya. Build ke liye: gh run watch"
