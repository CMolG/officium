# Contributing to Officium Local

Issues are welcome: a bug, a question, or a rough edge in the first install. Use the issue
templates and say what you ran, what you expected and what happened.

## What the license allows

Officium Local is source-available under the [Elastic License 2.0](LICENSE). You may
use, copy, modify, self-host and redistribute it. You may not provide it to others as a hosted or
managed service, circumvent license-key functionality, or remove licensing and copyright notices.
[LICENSE](LICENSE) is the binding text.

## Pull requests

This repository is published from the private monorepo where Officium is developed, so a pull request
cannot be merged here. It is read as a proposal: the change is re-implemented in the monorepo and
ships with the next export, and no contributor code is copied. For that reason there is no CLA to
sign. Open an issue first when the change is large.

## Running the smoke

`scripts/smoke.sh` is an end-to-end check against the real containers. The smoke needs `bash`, `curl` and `jq`, and runs against a running stack (`docker compose up -d --build`).
CI runs the same smoke on every push. It runs in bash on Linux, macOS, WSL and Git Bash.

```sh
scripts/smoke.sh
```

The smoke talks to the API on `127.0.0.1:8190` and adds a smoke test card; it does not delete your database.
