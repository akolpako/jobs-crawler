# Security

## Reporting a vulnerability

Report a vulnerability privately through GitHub: the Security tab of the
repository, "Report a vulnerability". Do not open a public issue for it.

## How the server is meant to run

The server is made for one user on `localhost`. It has no authentication:
anyone who reaches its port can read and change all its data, the CV you
uploaded among it (your name, contacts and work history), and can spend
money on the key of your AI provider. Do not open that port to a network
without protection of your own in front of it, such as a reverse proxy with
authentication or a VPN.

Pages of other sites open in your browser are kept away: the server answers
only under `localhost` and the addresses you list in
[`JOBS_WEB_ALLOWED_ORIGINS`](docs/configuration.md#another-host-name),
refuses calls from pages of other origins and forbids showing it in a frame.
This is no login: a program that reaches the port can send any header.

## The key of your AI provider

The key is stored in the database encrypted. The master key is in a file on
the same machine, outside the database: whoever reads only the database, or a
copy of it, does not get the key; whoever reads both gets it. Where the file
is: [docs/configuration.md](docs/configuration.md#master-key).

## Supported versions

Only the newest version (the newest tag) is supported.
