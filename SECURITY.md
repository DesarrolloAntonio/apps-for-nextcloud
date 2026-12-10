# Security policy

Fixes go into the latest release and `main`. Older releases are not patched.

## Reporting a vulnerability

Please don't use public issues, discussions or pull requests for this. Instead:

1. [Open a private advisory](https://github.com/DesarrolloAntonio/apps-for-nextcloud/security/advisories/new)
   on GitHub (preferred), or
2. email **nextcloudapps@desarrollodroide.es** with the subject `SECURITY`.

Tell me what the problem is and what it allows, how to reproduce it, and the platform and app
version. I'll answer within a few days, agree on a fix and a date with you, and credit you in the
release notes if you want.

## Scope

This repository is the client app. It talks only to your own Nextcloud server and keeps its data on
the device; there is no backend of mine in between. Problems in the Nextcloud server or its apps go
to the [Nextcloud security team](https://nextcloud.com/security/).
