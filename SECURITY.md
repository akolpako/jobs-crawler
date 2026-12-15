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

## Supported versions

Only the newest version (the newest tag) is supported.
