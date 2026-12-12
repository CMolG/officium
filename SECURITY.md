# Security policy

## Reporting a vulnerability

Please report it through GitHub's private vulnerability reporting: open the **Security** tab of this
repository and choose **Report a vulnerability**. Do not open a public issue for a vulnerability.

Include what you found, the version or commit, the steps to reproduce it and what an attacker gains.

We read every report and answer it; we do not promise a response time.

## Supported versions

Only the latest 0.1.x release of Officium Local receives security fixes.

## What the license allows

Officium Local is source-available under the [Elastic License 2.0](LICENSE): you may use, copy,
modify, self-host and redistribute it, but not provide it to others as a hosted or managed service,
circumvent license-key functionality, or remove licensing and copyright notices. [LICENSE](LICENSE) is
the binding text.

## Scope

Officium Local listens on `127.0.0.1` only and has no authentication unless you set its token variable.
Exposing it to a network without a token is a misconfiguration, not a vulnerability. If you self-host it, you are responsible for your deployment.
