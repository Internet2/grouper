# Outside systems, delegated checks and data Grouper acts on

Read this when a request path reaches a system outside Grouper's database (messaging brokers, LDAP/SQL external systems, provisioning targets, HTTP APIs), hands authorization to one of several implementations of an interface, or writes data that a daemon or listener later consumes.

## Grouper's credentials are not the caller's authorization

Grouper connects to outside systems with its own account, and the outside system can't tell Grouper's callers apart. A request path that sends, reads, deletes or creates anything there on a caller's behalf turns Grouper into a proxy for that account, even though no Grouper object privilege is involved.

- Authorize the caller in Grouper before the call, deny by default: an allow-group per system, and per resource (queue, topic, base DN, table, endpoint) when the account reaches more than the feature needs. A system with no allow-group configured is wheel/root only.
- Check every resource the request names, including secondary ones (a "send to another queue" target, a copy destination).
- Creating or reconfiguring resources on the outside system (autocreate flags, exchange types, queue arguments) is an admin action: wheel/root or its own group.
- Reads can be destructive: receive-and-acknowledge removes a message another consumer needed. Gate them like writes.
- If the caller names the system or config (`messageSystemName`, an external system id), authorize that choice; a blank name that falls back to a default system gets the same check.

Example: WS `sendMessage` / `receiveMessage` / `acknowledge` in `GrouperServiceLogic` pass the caller's `messageSystemName` and queue straight to `GrouperMessagingEngine`. RabbitMQ, SQS and ActiveMQ use Grouper's broker account, so any WS user could read, drain or inject messages.

## Grouper's credentials in HTTP logs

Connector credentials sent or received through `GrouperHttpClient` (passwords, API keys, bearer and session tokens) must be redacted on every call that carries them, login and authenticated calls alike. The log goes to the debug log, provisioner diagnostics output and saved provisioner command logs (`grouper_loader_log.job_message`, shown in the daemon-jobs UI and MCP `admin_daemon_job_message`), which people read without being allowed to use the outside system. `logCommandsOnError` keeps the whole operation's calls, so a successful login is saved when a later call fails. By default it records:

- the full URL, query string included, unless the do-not-log header names include the literal `URL` (URL parameters get no name-based redaction);
- request headers, except `Authorization` and `assignDoNotLogHeaders(...)` names (the same list also hides response headers);
- the request body, unless `assignDoNotLogRequestBody(true)`; only `addBodyParameter(...)` names containing `pass`/`secret` or listed in `assignDoNotLogParameters(...)` are masked, so `assertion`, `client_assertion`, `access_token` and `refresh_token` must be listed, and a body built by hand for `assignBody(...)` (form-encoded or JSON) gets no masking at all;
- response headers (except cookies) and the response body, unless `assignDoNotLogResponseBody(true)`.

Exception messages reach the same logs: connector code like `"token call failed: " + responseBody` leaks the token or credential echoed in the body, whatever the do-not-log flags say.

A fix for a leak that shipped needs an upgrade note: search saved job messages and logs for the exposed values and rotate those credentials.

Example: Dropbox built its token-refresh form body by hand, logging `refresh_token` and `client_secret`; TeamDynamix `retrieveBearerToken` hid the response token but logged `WebServicesKey` in the JSON request body; CCure logged the login response token, the `session-id` header and a `token=` URL parameter on every call, and also put the token in its own `debugMap` (`CCureApiCommands.executeMethod`). Redacting the HTTP log does not cover credentials a connector writes to a debug map or log line itself.

## Caches keyed by everything that scopes the value

A cache of tokens, users or lookups from an external system must be keyed by the external system config id (and tenant), plus whatever else scopes the value. A static cache keyed `Boolean.TRUE`, or by `(sourceId, subjectId)` alone, hands config A's bearer token to config B's URL, or tenant A's user record to tenant B. Look for static maps and `ExpirableCache`s in connector `*ApiCommands` and Custom UI classes, and compare the key to the method's config id argument. Examples: Remedy and Digital Marketplace JWT caches keyed `Boolean.TRUE`; Custom UI Azure and Duo user caches keyed without the config id (while the Azure token cache next to them was keyed correctly).

## Checks left to an implementation

When the calling layer relies on the implementation to check the caller (messaging systems, subject sources, provisioners, external-system adapters), open EVERY implementation, including ones added after the caller was written. If any ignores the `GrouperSession` / subject, the check belongs in the caller. Built-in messaging checks per-queue permissions; the external messaging systems don't.

## Data that Grouper later acts on

A caller who can put data where a daemon, listener or consumer reads it (messaging listeners, the messaging-to-WS bridge, incremental loader messages, change log consumers fed from a queue) can make Grouper act as that consumer, often root. Trace each consumer of the destination; the write path needs the same gate as the action the consumer takes.

## WS admission is not a gate

`ws.client.user.group.name` is unset by default, so every authenticated user is a WS caller. Judge a missing check as if any authenticated user can reach it; a site's admission group lowers its exposure, not the severity of the bug.
- **TLS fallbacks.** A client that turns on TLS when a version is configured but silently trusts every certificate when no trust store is set (RabbitMQ connection factory) gives an on-path attacker the broker password; refuse or use the JVM default trust store instead.
