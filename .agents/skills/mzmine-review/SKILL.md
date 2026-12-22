---
name: mzmine-review
description: Review mzmine pull requests or local diffs, emphasizing scientific correctness, core-class regressions, existing framework reuse, and unnecessary complexity. Include a concise logic summary when core behavior or chemical or processing algorithms change. Also apply alongside agent code review skills or commands run on mzmine code (e.g. Claude Code /code-review, Codex /review) and merge their findings into one report. Use for requested code reviews, not ordinary implementation work.
---

# mzmine review

This skill is for maintainers. The instructions live in the mzio_mzmine repository. Read this
file completely and follow it, including the files it links:

`../mzio_mzmine/.agents/skills/mzmine-review/SKILL.md`

The path is relative to the root of the main checkout of this repository, not of a git worktree. The
links in that file are relative to its own location.

If the file is missing, tell the user and review with the rules in `AGENTS.md` only. Do not switch
branches to get it.
