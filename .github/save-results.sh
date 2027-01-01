# Puts the contents of out/ on a branch of its own: save-results.sh <branch> <status> <token>
mkdir -p out && cd out
echo "$2 $GITHUB_SHA" > status.txt
git init -q -b "$1" && git add -A
git -c user.name=ci -c user.email=ci@localhost commit -qm "Results for $GITHUB_SHA"
git push -qf "https://x-access-token:$3@github.com/$GITHUB_REPOSITORY" "$1"
