<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/banner-dark.png">
  <img src=".github/assets/banner-light.png" alt="Officium. One board for you, your team and your AI agents." width="100%">
</picture>

<p align="center">
  <a href="#quick-start"><strong>Quick start</strong></a> ·
  <a href="#how-a-card-moves">How a card moves</a> ·
  <a href="#product-tour">Product tour</a> ·
  <a href="#local-or-cloud">Local or Cloud</a> ·
  <a href="https://javadaba.com/officium/app">Open Officium ↗</a>
</p>

**Give an agent a product goal and a way to prove it worked.** Officium keeps priorities, acceptance criteria, project decisions and review evidence together. Open the board to see what shipped, what came back from review and what still needs you.

![An agent takes SHOP-3 to review and a reviewer sends the card back with a reason](.github/assets/board-live.gif)

*Follow SHOP-3 on the live board. An agent updates the card through the API. The reviewer sends it back, and the reason stays on the card for the next attempt.*

## Quick start

**Officium Local** runs the board, API and PostgreSQL on your machine. Use Git and Docker Compose v2 to build the current source.

```sh
git clone https://github.com/CMolG/officium.git
cd officium
docker compose up -d --build
docker compose run --rm demo-seed
```

Open [the board](http://127.0.0.1:3190) and choose **Storefront**. Skip the last command if you prefer to start with an empty board.

Connect an HTTP MCP client to `http://127.0.0.1:8190/officium/mcp`. For Codex, run

```sh
codex mcp add officium-local --url http://127.0.0.1:8190/officium/mcp
```

In a new session, try this first request.

> Find the next unblocked card in Storefront. Show me the acceptance criteria and how you would verify them. Leave the card unchanged.

The stack binds to loopback. Set `OFFICIUM_LOCAL_TOKEN` before starting Compose to require a bearer token. If a port is busy, change `OFFICIUM_DB_PORT` (5432), `OFFICIUM_API_PORT` (8190) or `OFFICIUM_WEB_PORT` (3190) in `.env` and use the new URLs. Run `docker compose down` to stop the stack and keep the data.

<details>
<summary>Install both products from a published release</summary>

Use these commands **only when the [latest release](https://github.com/CMolG/officium/releases) lists the installers** and both products have matching container images. To try the current source, use Quick start above.

The installer needs Docker Compose v2 and Python 3. Review the [shell script](local/install.sh) or [PowerShell script](local/install.ps1) first. Setup shows the changes to your repository and MCP configuration before asking for permission.

```sh
curl -fsSL https://github.com/CMolG/officium/releases/latest/download/install.sh | sh
```

```powershell
irm https://github.com/CMolG/officium/releases/latest/download/install.ps1 | iex
```

Run `python3 javadaba-local.pyz doctor` from `~/.javadaba-local` to check the installation. Hooks wait for separate approval. See the [installation transcript](local/INSTALL-TRANSCRIPT.md).

</details>

## How a card moves

1. **Describe the outcome.** For guest checkout, a shopper should be able to pay without creating an account and still receive a receipt.
2. **Choose the next task.** An agent calls `cards.next` over MCP to find eligible work. The board keeps dependencies and priorities visible.
3. **Attach the evidence.** Record the change and the checks that passed. If the receipt is missing, a reviewer can send the card back with a reason.
4. **Keep the decision.** Link the relevant project documentation so the next agent can reuse it. Reserve **Needs you** for actions such as granting access or providing a key.

## Product tour

Explore a sample storefront project. Select a screenshot to see it at full size.

| System design | Architecture scores |
| --- | --- |
| [![Payments and its connections in the system map](.github/assets/systema-map.png)](.github/assets/systema-map.png) | [![Architecture score with its component measurements and an actionable finding](.github/assets/scores.png)](.github/assets/scores.png) |
| Follow a payment from an order to a receipt. Systema builds the map from project documentation. | Open a branch snapshot to see the measurements behind a score. Systema is experimental. |
| **Epic progress** | **Work profiles** |
| [![Gift wrapping epic with three ordered checkpoints](.github/assets/epic.png)](.github/assets/epic.png) | [![Roles, model and effort by work phase](.github/assets/roles.png)](.github/assets/roles.png) |
| See which parts of gift wrapping are ready and what still blocks checkout. | Choose who builds and who reviews each kind of work. |
| **Project knowledge** | **The shared board** |
| [![Refund policy with handling instructions for retries and partial returns](.github/assets/docs.png)](.github/assets/docs.png) | [![Storefront board with human assignments, active agents and work awaiting approval](.github/assets/board.png)](.github/assets/board.png) |
| Keep refund rules and known failure cases next to the work. | Follow agent activity and see what needs a decision. Team accounts are available in Cloud. |

## Local or Cloud

| | Local | [Cloud](https://javadaba.com/officium) |
| --- | --- | --- |
| Cards, epics, sprints, documentation and MCP | Included | Included |
| Review reasons, work profiles and agent session reporting | Included | Included |
| People | One local user and their agents | Organizations, members and invitations |
| Collaboration | On this machine | Shared boards, presence and collaborative editing |
| Infrastructure | You run Compose and manage backups | Hosted by Javadaba |

### Track agent usage

A connected worker can report session usage with its device token. Officium recognizes a repeated report so a retry does not count the same usage twice. The [smoke test](scripts/smoke.sh) checks a signed report, a duplicate and a request without credentials. Run it on a disposable installation because it creates test data.

### Work with Fluxor

Officium manages project outcomes. [Fluxor](https://github.com/CMolG/fluxor) lets you compare prompt profiles and choose the roles, skills and hooks your agents use. Its optional [Officium preset](https://github.com/CMolG/fluxor#connect-officium) connects a repository to this board. The autoloop skill can then run workers in separate Git worktrees and integrate reviewed work on a control branch.

## Background

Officium is the working implementation of FIERCE, a framework for software development where agents
carry the implementation and a few experts guide the work.

> Molina Galindo, C. (2026). *FIERCE: Fast Implementation Ensuring Results by Capable Experts.*
> [doi:10.5281/zenodo.23972303](https://doi.org/10.5281/zenodo.23972303)

## Repository layout

- `server/`: the API (Java, Quarkus): REST under `/officium/v1` and MCP under `/officium/mcp`.
- `web/`: the board (Next.js), built in its Local edition.
- `docker-compose.yml`: PostgreSQL, the API and the web, all bound to `127.0.0.1`.
- `scripts/demo-seed.mjs`: a demo project. `scripts/smoke.sh`: an end-to-end check.

See [CONTRIBUTING](CONTRIBUTING.md) to report an issue and [SECURITY](SECURITY.md) for private security reports.

## License

Officium Local is source-available under the [Elastic License 2.0](LICENSE). See [NOTICE](NOTICE).

GitHub's license detector has no entry for the Elastic License 2.0, so the repository header shows
"Other". The [LICENSE](LICENSE) file is the unmodified Elastic License 2.0 text.
