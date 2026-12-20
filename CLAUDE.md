## Code comments

Never generate comments or docstrings in source, build, or test code. Do not explain what the code does or narrate a change; names, types, and tests carry the meaning. Remove AI-slop comments and docstrings from any code you edit. Only shebangs, type directives, generated-file banners, legal notices, and strictly necessary lint suppression comments are allowed.

Run `python3 .github/scripts/check-code-comments.py --staged` before committing (or `<base> <head>` in CI). The pull request check rejects newly added comments and docstrings.

## Agent skills

### Test coverage and TDD

Project skills live in `.claude/skills/`:

- `.claude/skills/pr-test-coverage/SKILL.md`: diagnose and complete test coverage for an open PR and every later fix, with deterministic tests, regression tests and immutability rules. Use when opening or updating a PR, fixing a bug or review/OCR finding, adding tests or checking coverage before closing a PR.
- `.claude/skills/tdd/SKILL.md`: red→green→refactor loop, seams, vertical slices and test anti-patterns. Use when building features or fixing bugs test-first, or creating or adjusting tests.

Always use both together: when either skill is triggered, load the other one too. `pr-test-coverage` defines PR scope, coverage gaps, required CI execution, regression tests per fix and test immutability; `tdd` governs how each new or corrected test and its minimal fix are written. Once a test has passed in CI, `pr-test-coverage` immutability rules win over any test refactor from `tdd`.
