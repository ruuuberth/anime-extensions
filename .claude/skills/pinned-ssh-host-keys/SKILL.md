---
name: pinned-ssh-host-keys
description: Re-pin or verify the SSH host keys hardcoded in GitHub Actions workflows (Codeberg in codeberg_mirror.yml, GitHub in build_push.yml) when a workflow fails with "Host key verification failed" or "REMOTE HOST IDENTIFICATION HAS CHANGED", when a host rotates its SSH key, or when adding a new pinned host. Verifies the live key against the host's published SHA256 fingerprint before editing the workflow.
---

# Pinned SSH host keys

Workflows pin host keys with `StrictHostKeyChecking=yes`, so an unknown, rotated, or mistyped key fails the job before any secret is sent. Update the pin only after proving the new key is the host's real key.

## Where the pins live

- `.github/workflows/codeberg_mirror.yml`: `codeberg.org`, used by the mirror push.
- `.github/workflows/build_push.yml`: `github.com`, used by the repo publish push.

Each pin is a literal `<host> <algorithm> <base64-key>` line written to `~/.ssh/known_hosts`, with the SHA256 fingerprint in the comment above it.

## Update a pin

1. Read the failing workflow's error. Continue only on `Host key verification failed`, `Host key for <host> has changed`, or a host rotation you were told about. Stop and report anything else.
2. Fetch the live key with `ssh-keyscan -t ed25519 <host>`, then check its fingerprint with `ssh-keygen -lf`.
3. Fetch the host's published fingerprint and confirm it equals the one from step 2. Codeberg: https://docs.codeberg.org/security/ssh-fingerprint/. GitHub: `ssh_keys` in https://api.github.com/meta. If they differ, stop and tell the user the host may be compromised.
4. Edit the pinned line and the fingerprint comment in the workflow to match the verified key. Touch only the affected host.
5. Verify before committing: `ssh-keygen -lf` on the new pinned line prints the comment's fingerprint, and `python3 -c "import yaml; yaml.safe_load(open('<workflow>'))"` parses the file.
6. Open a PR whose body includes the published fingerprint, the `ssh-keygen -lf` output, and whether the workflow was run end to end (it needs repo secrets; say so when it was not).

## Add a new pinned host

Pin the literal key. Run `ssh-keyscan` from your machine, never from the workflow: a scan inside the job travels the same untrusted network path it is meant to protect.
