#!/usr/bin/env bash
# Installs the pre-commit hook that runs the privacy check on the files being committed.
set -eu
cd "$(git rev-parse --show-toplevel)"
cat > .git/hooks/pre-commit <<'HOOK'
#!/usr/bin/env bash
mapfile -t staged < <(git diff --cached --name-only --diff-filter=ACM)
[ ${#staged[@]} -eq 0 ] && exit 0
exec ci/privacy-check.sh "${staged[@]}"
HOOK
chmod +x .git/hooks/pre-commit
echo "pre-commit privacy check installed"
