# Security policy

## Reporting a vulnerability

Please **do not open a public issue** for security problems. Use GitHub's private reporting instead: on this repository, open **Security → Report a vulnerability** (GitHub's "private vulnerability reporting"). Include what you found, how to reproduce it, and which build or commit you used.

You should get a first reply within a week. Fixes are made on the default branch; there are no maintained release branches.

## Scope

In scope: this fork's own code, in particular the Agent API (`core/agent/`), the build configuration, and anything that could leak a user's playlists, logins or tokens.

Out of scope here (please report upstream): issues that also exist in [NuvioTV](https://github.com/NuvioMedia/NuvioTV/security) or [Nuvio + IPTV](https://github.com/homelessbrian/NuvioPlusIPTV), and problems in third-party addons, playlists or services.

## Good to know

- The Agent API is off until the owner turns it on in Settings. It listens on your LAN and requires that TV's own random key on every request except `/v1/health` and `/pair` (a fixed page that contains no key).
- Signing keys, `local.properties` and tokens must never be committed. If you find one in this repository or its history, report it privately as above.
