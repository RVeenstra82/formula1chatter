---
name: branch
description: Create a new story/bugfix/chore/hotfix branch from main. Use at the start of any new task.
argument-hint: "<description> (e.g. 'add driver photos' or 'bugfix/login-error')"
allowed-tools: Bash(git *)
---

Create a new git branch for a story, bugfix, chore or hotfix and switch to it.

## Arguments
- `$ARGUMENTS` — short description of the work (required)

## Steps

1. Ensure the working tree is clean. If there are uncommitted changes, warn the user and stop.
2. Fetch latest from origin: `git fetch origin`
3. Determine the branch name from the arguments:
   - If the argument already includes a prefix like `story/`, `bugfix/`, `chore/` or `hotfix/`, use
     it as-is
   - Otherwise, infer the prefix based on the description:
     - Use `hotfix/` if the description says the problem is live, urgent, or in production
     - Use `bugfix/` if the description contains words like "fix", "bug", "error", "broken"
     - Use `chore/` if it contains "cleanup", "refactor", "update deps", "rename"
     - Otherwise default to `story/`
   - Convert the description to kebab-case (lowercase, spaces/underscores to hyphens)
   - **Lowercase the entire branch name**, including any prefix the user typed
   - Example: "add driver photos" → `story/add-driver-photos`
4. Create and switch to the branch from `origin/main`: `git checkout -b <branch-name> origin/main`
5. Confirm success and show the branch name.

## Working in an Orca worktree

Orca names its worktree branches `<GitHubUser>/<Worktree-Name>` (e.g.
`RVeenstra82/Register-and-login`), which does not follow this convention. When a task starts on a
branch like that, say so and offer `git branch -m <new-name>` before the first push — renaming
after a PR is open is a good deal more work.

## Output
- Show the new branch name
- Remind the user: "When done, commit your changes and I can create a PR to main."
