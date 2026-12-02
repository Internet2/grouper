# Hooks, broad grants, side effects and transactions

Read this when enforcement lives in a hook, when the change does more than one write per request, writes files / sends email / calls out, touches a read or GET path, grants privileges to all subjects, or queues a job, export or report for later.

## Hook coverage across related rows

Grouper often stores one logical thing as several rows: a legacy group type is a marker `AttributeAssign` on the group, nested `AttributeAssign`s on that marker, and `AttributeAssignValue`s on those; a permission is an assign plus limits. A check in a hook or lifecycle callback must cover every object that can carry the protected state.

- List every object type and lifecycle method (`GrouperHookType.*`, `on{Pre,Post}{Save,Update,Delete}`, `vetoIfNecessary` helpers) that can create, change or remove the protected state, and confirm the check runs on each one, for insert, update and delete.
- Include bare or empty operations: an assign with no value, an assign on an assign, a delete of an empty row. A hook that fires only when a value is present, only on insert, or only on the parent row is a gap.
- Restriction settings such as `security.types.<type>.wheelOnly` / `allowOnlyGroup` must be honored on every one of those paths.
- Rate a gap by what the uncovered row can do: `CRITICAL` if it changes behavior or access, `MEDIUM` or lower if it is inert metadata. Bookkeeping a daemon acts on is not inert (SKILL.md item 10).

Example: `AttributeSecurityFromTypeHook` runs from the `AttributeAssignValue` lifecycle only, so a non-wheel group admin could create empty `grouperLoaderType` / `grouperLoaderQuery` assigns on a wheel-only `grouperLoader` marker via WS `assignAttributes`.

## Broad grants to all subjects

A broad default grant is only safe while the check it relies on is complete. Migrations, upgrade tasks and `GrouperCheckConfig` sometimes grant `EveryEntity` / `SubjectFinder.findAllSubject()` a privilege such as `ATTR_UPDATE` and leave the real restriction to a hook (e.g. `MigrateLegacyAttributes` on legacy type and attribute defs).

- Flag any new or touched `grantPriv(SubjectFinder.findAllSubject(), ...)`, `EveryEntity` grant or `*.create.grant.all.*` default, and identify which hook or check actually restricts the object.
- A finding in the backing hook should note the grant that makes it reachable by every user and whether the grant can be narrowed (precedent: `UpgradeTaskV9` revokes one).

## No side effects in read / GET paths

Viewing, searching, browsing, loading a screen, autocomplete, "view" links, tooltips and any HTTP GET must never mutate state: no row inserts/updates/deletes, no membership or privilege changes, no lazy "create if missing" or auto-repair writes. Read paths are the least guarded (VIEW/READ only; links get prefetched, crawled, retried and cached), so a write there corrupts data and lets a low-privilege viewer trigger it.

Watch for `save`/`store`/`add`/`delete`/`assign` calls reached from a `view*`/`search*`/`index`/getter path. Mutations belong only in explicit POST/action operations with their own privilege check. Example: GRP-7392.

A dispatcher that picks the operation from the request body or parameters, not the HTTP method, turns GET into a write path: `GrouperRestServlet` runs whatever `wsLiteObjectType` names, so a GET with query parameters adds a member. Refuse writes on GET (with a config override only for backward compatibility, and an ERROR log either way). WS basic auth answers 401 with `WWW-Authenticate: Basic`, so a browser that ever logged in resends the credentials to any page's request; a response wrapper parameter (JSONP, `grouperJsonResponseWrapper`, allowed by `ws.allowJsonWrapper`, default true) lets another site read those responses.

An allowlist of operations that may run straight from a link or page load (deep links, bookmarks, a URL-operation guard) must be judged by behavior, not by name. A "screen" method that acts when a request parameter is set, or when the data takes another branch, is an action: `UiV2ProvisionerConfiguration.diagnostics` runs (and adds a member) with `provisionerInitted=true`, `UiV2Admin.daemonJobs` runs, pauses or approves a daemon from `action=`, and older `UiV2Provisioning.provisioningToOnGroup` saves at once for a target with no metadata. Check each listed method in each release the list ships to (a method that is a pure screen in one release can act in an older one), and split screen and action into separate operations.

## Authorize and validate before any side effect

In an action path, list the side effects (DB writes, file writes, temp files, emails, external calls, async jobs, and running configured code: loading, compiling or instantiating a template/plugin/script class runs its static init, constructor or top-level script, often as root, and so does calling its decorate/preview/validate hooks) and confirm every security check (privilege, enabled, allowed owner, runner/allow-group) and input validation runs BEFORE the first one.

- Files on disk, sent email/messages and external calls are not rolled back by a `GrouperTransaction` or a later veto, so a check that runs after them only blocks the rest of the work. A check that exists but runs after the effect is a finding, not a pass.
- Database writes are no safer by default. Object-level `save()` / `delete()` (`AttributeAssign.delete()`, value and membership rows) commit their own transaction, and a UI action usually has no enclosing one. A later check that denies by adding an error message and `return`ing does not throw, so even an enclosing transaction would commit. Do not assume a DB write "rolls back" unless a check before it throws out of an enclosing `GrouperTransaction`; move the check first.
- Watch "parse/populate the inputs" helpers that materialize uploads, create temp files or call out while gathering inputs, before the service that does the real check, and helpers shared by "render the form" and "submit", which can make a merely viewable screen trigger the effect.

Example: `UiV2Template.populateCustomTemplateInputs` wrote the GSH template upload to disk before `GshTemplateValidationService` checked whether the caller could run the template.

Example: `UiV2GroupPermission.limitDelete` and `UiV2SubjectPermission.limitDelete` called `limitAssign.delete()` and only then checked `ATTR_UPDATE` on the limit and permission defs and group attr update on the role. A read-only user got an error message, but the limit was already gone.

## No partial state after a veto

When one request does several writes (assign then set values, create then grant, add then notify), a veto or privilege failure in a later step must roll back the earlier ones.

- The pattern to look for: a per-item `catch (Exception e)` that records the error and continues with no enclosing `GrouperTransaction`, so each API call auto-commits and the request reports failure while the unauthorized half stays (e.g. `WsAssignAttributeLogic.assignAttributesHelper`). Fix with an enclosing transaction or by explicitly undoing what was created.
- **Cleanup must only undo what this call created.** A failure path that calls `delete()` on whatever it loaded destroys data on an edit (and, if the id was not verified, may delete someone else's object). Delete only objects created earlier in the same call; on an edit, refuse without deleting and roll back changed values.

## Work a user queues

A request that saves a report config, registers a Quartz job or hands work to a daemon is a user path even though the read happens later. Daemons legitimately run as root, so a reviewer who stops at "root is only used to save the config" misses the leak.

- **Authority.** Carry the requester in the queued work, start a session as that subject for every read that produces their output, and recheck the privilege the request needed when the work runs (it may have been revoked). If the requester can't be resolved, fail closed. Only bookkeeping (storing the file, sending the email) may stay root.
- **Delivery.** The fetch step (download link, result screen) checks it is the requester, not only that the caller can reach the owning object.
- **Bounds.** Dedupe or cap pending work per requester and object, plus a global cap, so repeated clicks can't tie up scheduler threads that loaders and provisioners share.
- **Cleanup.** Every row the request creates (config, attribute assign, durable Quartz job, stored output) is removed after the work runs or on a bounded expiry, never only when the user completes a later step they may skip. One-shot jobs are non-durable or deleted after running.

Example: GRP-7318's emailed member export (`UiV2GroupImport.groupExportEmailSubmit`) let any READ user queue a root `GrouperReportJob`, so the file skipped subject filtering, and each request left a config and durable job that only a download deleted.
- **Audit completeness and audit content.** Privilege-relevant links (role inheritance, permission implication, action implication) need an audit row, not just change-log rows. And audit text built from inputs must mask secret inputs (a GSH template `password` input was written as `name = value` into the audit description).
- **Validation that only labels.** When a validator marks a stored object INVALID instead of refusing it, check every consumer skips invalid objects. Example: from 5.8.0 the rules engine loaded and fired rules marked invalid, so the act-as check that marked a delegated author's GrouperSystem rule invalid did not stop it running (and a missing act-as subject fell back to root).
- **Veto and error messages built in a root session.** A hook that looks up related objects as root and then puts their names into a HookVeto message (or an exception the UI/WS shows) discloses them to the caller. Example: the one-membership-in-folder hook named a private sibling group the subject is in.
