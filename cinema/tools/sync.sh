#!/usr/bin/env bash
# Stage a specific upstream revision. Use only in a clean checkout, never deploy from this step.
set -euo pipefail
base=$(git rev-parse HEAD)
test -z "$(git status --porcelain --untracked-files=no)" || { echo 'Commit local changes before syncing.'; exit 1; }
url=https://github.com/yashoncode/meetube.git
git fetch --no-tags --no-recurse-submodules "$url" main
tip=$(git rev-parse FETCH_HEAD)
if [[ -n "${1:-}" && "$1" != "$tip" ]]; then echo 'Upstream advanced. Retry the check.'; exit 1; fi
if git merge-base --is-ancestor "$tip" HEAD; then
    echo 'Already up to date.'
    exit 0
fi
branch="sync/meetube-${tip:0:12}-${base:0:8}"
if git ls-remote --exit-code --heads origin "refs/heads/$branch" >/dev/null; then
    echo "Already staged on $branch"
    exit 0
fi
git switch -c "$branch"
git -c user.name='Cinema sync' -c user.email='41898282+github-actions[bot]@users.noreply.github.com' \
    merge --no-commit --no-ff "$tip" || test -f "$(git rev-parse --git-path MERGE_HEAD)"
# The fork owns the landing page. Upstream documentation remains linked from it.
git restore --source="$base" --staged --worktree -- README.md
if [[ -n "$(git diff --name-only --diff-filter=U)" ]]; then
    echo 'Resolve these conflicts on the sync branch before testing:'
    git diff --name-only --diff-filter=U
    exit 1
fi
# Execute the trusted checker from the fork before trying any merged build scripts.
git show "$base:cinema/tools/check.py" | python3 - "$base"
git -c user.name='Cinema sync' -c user.email='41898282+github-actions[bot]@users.noreply.github.com' \
    commit -m "Merge MeeTube ${tip:0:12} into Cinema"
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
    echo "tip=$tip" >> "$GITHUB_OUTPUT"
    echo "branch=$branch" >> "$GITHUB_OUTPUT"
    echo "tree=$(git rev-parse HEAD^{tree})" >> "$GITHUB_OUTPUT"
fi
