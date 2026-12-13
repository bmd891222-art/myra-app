#!/data/data/com.termux/files/usr/bin/bash
# Uploads this project to your GitHub, which builds the APK for free.
set -e
cd "$(dirname "$0")"
pkg install -y git gh
git config --global user.email "myra@example.com"
git config --global user.name "Myra"
if ! gh auth status >/dev/null 2>&1; then
  echo "==> GitHub লগইন: ব্রাউজারে কোড বসাতে বলবে"
  gh auth login -h github.com -p https -s workflow -w
fi
gh auth setup-git
USER=$(gh api user -q .login)
[ -d .git ] || git init -b main
git add -A
git commit -m "Myra app" || true
if ! gh repo view "$USER/myra-app" >/dev/null 2>&1; then
  gh repo create myra-app --public --source=. --remote=origin
fi
git remote get-url origin >/dev/null 2>&1 || git remote add origin "https://github.com/$USER/myra-app.git"
git push -u origin main --force
echo
echo "✔ আপলোড শেষ। ৪-৬ মিনিট পর এই লিংক থেকে APK নামান:"
echo "https://github.com/$USER/myra-app/releases/latest/download/Myra.apk"
echo
echo "বিল্ডের অবস্থা দেখতে: https://github.com/$USER/myra-app/actions"
