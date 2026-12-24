---
name: branch
description: Create a new story/bugfix/chore/hotfix branch from main. Use at the start of any new task.
argument-hint: "<description> (e.g. 'add driver photos' or 'bugfix/login-error')"
allowed-tools: Bash(git *)
---

Create a new git branch for a story, bugfix, chore, or hotfix and switch to it.

## Arguments
- `$ARGUMENTS` — short description of the work (required)

## Branch naming

Branch names are **always entirely lowercase** and take the form `<prefix>/<kebab-case-description>`.

| Prefix | Use for |
|---|---|
| `story/` | New functionality |
| `bugfix/` | Fixing broken behaviour |
| `chore/` | Maintenance, dependencies, refactors, renames, tooling |
| `hotfix/` | Urgent fixes that must reach production immediately |

## Steps

1. Ensure the working tree is clean. If there are uncommitted changes, warn the user and stop.
2. Fetch latest from origin: `git fetch origin`
3. Determine the branch name from the arguments:
   - If the argument already includes one of the prefixes above, use it as-is — but lowercase the
     whole name
   - Otherwise, infer the prefix from the description:
     - `hotfix/` if it mentions "hotfix", "urgent", "production down", "incident"
     - `bugfix/` if it contains "fix", "bug", "error", "broken"
     - `chore/` if it contains "cleanup", "refactor", "update deps", "rename", "bump"
     - Otherwise default to `story/`
   - Convert the description to kebab-case and lowercase it: spaces and underscores become
     hyphens, and any uppercase letters are folded down
   - Example: "Add Driver Photos" → `story/add-driver-photos`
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
