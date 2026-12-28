# Grouper quickstart demo

This directory contains a minimal docker-compose setup, that can run a Grouper v5 container running the UI, WS, and daemon in a single container.
It includes a PostreSQL database, an openLDAP server with about 35 demo users. The demo uses this LDAP as a subject source, so these users can be
resolved. The running container represents the default Grouper system, with the database initialized, and default objects in the etc: folder created.

## Running the demo

```
docker compose up -d
```

## Stopping the demo

```
docker compose down -v
```

`-v` also deletes the demo's data volumes.  Without it they are left behind, and the next `docker compose up` does not
use them.

## Accessing the UI and WS

In this quickstart configuration, the only user with access is GrouperSystem, with password `pass`.

UI: http://localhost:8080/grouper/

WS: http://localhost:8080/grouper/servicesRest/v5_20_6/{endpoint}

## Encryption keys

Grouper encrypts stored passwords with the morphString keys.  In v7.11.0+ the `quickstart` command generates a
key 2 the first time the container starts (kept in `/opt/grouper/morphStringQuickstartKey2.txt` in the container),
so new values are encrypted in the m2 format (AES-256-GCM).  `GROUPER_MORPHSTRING_ENCRYPT_KEY=abcd1234` is key 1,
which only reads values in the original format; it is an example value, so never use it outside this demo.

To set key 2 yourself, add these to the grouper service environment, with a key made by `openssl rand -base64 32`
and a start time in UTC which has passed (or is at most a day ahead):

```
      - GROUPER_MORPHSTRING_ENCRYPT_KEY_2=<output of openssl rand -base64 32>
      - GROUPER_MORPHSTRING_ENCRYPT_KEY_2_ENCRYPT_START_TIMESTAMP=2026-12-14T00:00:00Z
```
