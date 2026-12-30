---
title: "Grouper GRP-7654 - Stronger encryption of stored passwords and secrets"
space: Grouper
pageId: 469532739
version: 1
lastUpdated: 2026-12-30T02:03:32.119Z
url: https://grouper.atlassian.net/wiki/spaces/Grouper/pages/469532739/Grouper+GRP-7654+-+Stronger+encryption+of+stored+passwords+and+secrets
---

> **Short version:** Grouper v7.11.0 adds a stronger format for the passwords and secrets Grouper encrypts, and a way to change the key. **Upgrading alone does not turn it on:** add key 2, then encrypt again the few values only a config file can hold.

| Type | Hardening. We know of no misuse. |
| --- | --- |
| Affects | All versions before v7.11.0, and v7.11.0+ until key 2 is added |
| Available in | v7.11.0. Not in v6 or v4 yet. |
| Jira | [GRP-7654](https://grouper.atlassian.net/browse/GRP-7654) |

## Who is exposed

Someone needs a copy of your encrypted values first, for example a database backup or a config file. The risk is higher if `encrypt.key` in `morphString.properties` is short, typed by hand, an example value, or known to people who have left.

## What changed

- New values use AES-256-GCM. The key must be randomly generated; a typed one is refused.
- Keys are numbered, so they can be replaced. The old key retires 60 days after the new one starts.
- A daily daemon encrypts the values stored in the database again.
- The configuration review shows an error until key 2 is added.

## What to do

1. Upgrade every UI, WS, daemon and GSH server to v7.11.0+.
2. Follow [Move to key 2](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/28549242/Grouper+password+and+secret+encryption+morphString). Finish within 60 days of key 2 starting.
3. If someone may have a copy of your encrypted values, and your old key was weak or shared, also change the passwords themselves (database, LDAP, API tokens). Encrypting again does not protect a copy made earlier.
4. On v6 or v4: use a long random `encrypt.key` in `morphString.properties` for new installs, and limit who can read config files and backups.
