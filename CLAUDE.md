## Code comments

Never generate comments or docstrings in source, build, or test code. Do not explain what the code does or narrate a change; names, types, and tests carry the meaning. Remove AI-slop comments and docstrings from any code you edit. Only shebangs, type directives, generated-file banners, legal notices, and strictly necessary lint suppression comments are allowed.

Run `python3 .github/scripts/check-code-comments.py --staged` before committing (or `<base> <head>` in CI). The pull request check rejects newly added comments and docstrings.

## Agent skills
