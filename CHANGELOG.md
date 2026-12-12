# Changelog

All notable changes to Officium Local are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

- Agent session usage now reaches the local API. The smoke test checks authentication and retries.
- Included the missing attachment migration and the storage state needed by the web app.
- Next.js 16.5.0.
- `docker compose up -d` pulls the released multi-arch images from `ghcr.io/cmolg` and builds nothing; `--build` still builds from source.
- A tag `v<version>` builds, smokes and promotes the images, then publishes a GitHub Release.
- Officium Local ships as a public, self-hosted repository under the Elastic License 2.0.
- `docker compose run --rm demo-seed` fills a demo project and needs only Docker: no `bash`, `curl` or `jq`.
- Added a visual tour, a source build quick start and a Codex connection example.
- First-install fixes: setup on the right port and Local sign-in text.
- CI runs the smoke test on every push.
- `CONTRIBUTING.md` and `SECURITY.md` say what the license allows.
- Added `CONTRIBUTING.md`, `SECURITY.md`, this changelog and issue templates.

## [0.1.0] - 2026-11-08

- First public export of Officium Local.
