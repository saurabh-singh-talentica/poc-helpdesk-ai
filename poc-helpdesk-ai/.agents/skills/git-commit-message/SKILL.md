---
name: git-commit-message
description: >-
  Generates a Conventional Commits style git commit message from the current
  staged (or working tree) changes. Use this skill when the user asks to write,
  generate, suggest, or improve a commit message, or asks to commit changes
  with a good message.
---

# Git Commit Message Generator

Produce a concise, accurate [Conventional Commits](https://www.conventionalcommits.org/) message
based on the real diff. Never guess from file names alone.

## Steps

1. Gather context (read-only commands):
   - `git status --short`
   - `git diff --staged --stat` then `git diff --staged`
   - If nothing is staged, use `git diff` and tell the user the message covers
     **unstaged** changes. For a brand-new repo with no commits, use
     `git status --short` and read the key new files.
   - `git log -n 5 --oneline` to match the repo's existing style, if any history exists.
2. Identify the **single primary intent** of the change. If the diff mixes
   unrelated concerns, suggest splitting into several commits and give a
   message for each.
3. Write the message using the format below.
4. Present the message in a fenced block. Only run `git commit` if the user
   explicitly asks; use `git commit -F <file>` or multiple `-m` flags so the
   body keeps its line breaks.

## Format

```
<type>(<optional scope>): <subject>

<optional body>

<optional footer>
```

- **type**: `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`,
  `build`, `ci`, `chore`, `revert`.
- **scope**: module/package touched (e.g. `ticket`, `chat`, `config`). Omit if broad.
- **subject**: imperative mood ("add", not "added"), lowercase start, no
  trailing period, **<= 50 chars** (hard limit 72).
- **body** (only when the *why* is not obvious): wrap at 72 cols, explain
  motivation and effect, not a line-by-line recap.
- **footer**: `BREAKING CHANGE: <description>` for breaking changes, and issue
  references such as `Refs: HELP-123` / `Closes: HELP-123` (a Jira key, if the
  user or branch name provides one).

## Quality checklist

- [ ] Type matches the change (docs-only -> `docs`, no behaviour change -> `refactor`).
- [ ] Subject describes *what* in imperative mood and fits the length limit.
- [ ] No secrets, tokens or credentials mentioned or included in the diff. If
      the diff contains any, **warn the user** before they commit.
- [ ] No generated/ignored files (`target/`, `.idea/`) in the staged set; flag them if present.

## Example

```
feat(ticket): add AI-based ticket categorization

Classify incoming helpdesk tickets with the LLM so they can be routed to
the right queue automatically. Falls back to "general" on low confidence.

Refs: HELP-42
```
