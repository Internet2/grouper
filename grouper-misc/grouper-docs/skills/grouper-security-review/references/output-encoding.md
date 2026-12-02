# Output encoding (XSS / HTML injection)

Every value rendered into the UI is text unless it is a trusted, sanitized markup type. Encode it where it is output, for that context.

## Untrusted sources

Treat as attacker-controlled anything a non-wheel user, or an outside system, could have influenced: group/folder/attribute names, display names and descriptions, subject attributes from sources (LDAP, SQL, JDBC), entity-data values from data providers, loader and provisioner target data, attribute values, metadata, audit and report data, request parameters, and exception messages and stack traces from outside calls (remote error bodies end up in them). Authorization to see a value (privacy realms, viewer groups) does not make it safe to render, and an admin-written provider query does not make the data it returns trusted.

Subject values are user-writable in every deployment, not only where a directory is: groups (g:gsa) and local entities resolve as subjects, so anyone with folder CREATE sets a subject name and description. Cached `Member` copies (`name`, `description`, `subjectIdentifier0`, `subjectSourceId`) are a separate sink: they keep a payload after the source is cleaned up and render on unresolvable-subject branches.

## Where and how to encode

- Encode at the output boundary (JSP or the Java bean that builds HTML), never when storing, and never inside shared converters (e.g. `GrouperDataFieldType.convertToUiFriendlyString()`) that WS, GSH, JEXL and logs also use; that double-encodes or corrupts the other consumers. Validating the format of a structured field on save (email list, number, boolean) is good defense in depth, but it does not replace encoding, and loads and displays must still tolerate values already stored.
- In JSPs a raw `${...}` is NOT escaped. Use the function for the context:
  - HTML body or double-quoted attribute: `${grouper:escapeHtml(x)}` (or `<c:out>`). It does not encode `'`, so never put its output in a single-quoted attribute.
  - Inside a JavaScript string (inline `onclick`, `<script>`): `${grouper:escapeJavascript(x)}`, and also HTML-escape when the JS sits inside an HTML attribute.
  - URL parameter: `${grouper:escapeUrl(x)}`.
  - Conditionals: in `${x != null ? x : textContainer.text['...']}` the stored-value branch is raw output too; escape it.
- Labels, column headers, config ids and aliases rendered on the same page are escaped too; they are cheap to cover and admin-written config is not always trusted.
- Java beans returning HTML (`getXxxLink`, `getXxxWithIcon`, any `String` assembled with tags) must escape every embedded value; the JSP then outputs them raw by design, so review the bean.
- Message text passed to `GuiScreenAction.newMessage` / `newMessageAppend` is HTML (`guiMessageHelper` concatenates it into markup), so every value in it is escaped, including values substituted into a text-container template (`##receivedValue##`) that itself has no tags. Example: the external-system Test screen rendered a database test query's result, and connector stack traces inside `<pre>`, raw to wheel.

## Find every sink of the value

- When a change adds or touches a stored field, grep its getter across all JSPs and beans, not just the changed files: shared include helpers and list, table, overall and report views. One page escaping a value proves nothing about the others. Example: attestation custom email addresses were escaped on the group/folder view and edit pages but raw in the shared `groupAttestationListOfSettingsHelper.jsp`.
- When an interface returns strings the caller displays (`GrouperExternalSystem.test()`, provisioner validation and diagnostics), the contract must say plain text, the caller escapes, and every implementation is checked for embedded markup; a mix of HTML-returning and raw-value implementations is the bug. Test, diagnostics and preview actions display data fetched live from the target, not only stored fields, and their viewer is always wheel.
- Aggregate screens that list every object to wheel ("all settings", overall views, reports) are the highest-value sinks: the viewer never chose to open the attacker's object, so a write by any delegated user reaches wheel untargeted.

## Why the browser executes it

- V2 UI screens arrive as JSON and are inserted with jQuery `.html()` (`grouperUi.js`, `guiScreenAction.innerHtmlJqueryHandle`), so injected markup and inline event handlers run.
- The default CSP (`ContentSecurityPolicyFilter.DEFAULT_CSP_HEADER`) allows `'unsafe-inline'` and `'unsafe-eval'` because the UI relies on inline handlers. It gives no XSS protection; never rate a finding lower because of it. CSRF protection does not help either: page script can read the token and call any UI action as the viewer.

## Rating

Stored XSS executes in the viewer's session with the viewer's privileges, and the viewer of admin screens is usually wheel. Rate it HIGH when a non-wheel user or general population can influence the value (self-service profile, writable directory attribute, group description); MEDIUM when only outside systems the site controls supply it; LOW when only wheel-written config is unescaped. Reflected XSS from a request parameter is HIGH.

## Tests and stored payloads

The test stores a payload such as `<img src=x onerror=alert(1)>` in each affected field and asserts the response contains `&lt;img` and no `<img` element; also check a normal value and any link built from it still render. For the "query that finds stored bad data", search the affected columns for markup (e.g. `grouper_members` `name`/`description` like `'%<%'`).
- **Scripts built in Java.** `GuiScreenAction.newScript(...)` strings are run with `eval` in the browser, so every value concatenated into them (`guiV2link('...subjectId=' + subject.getId() + ...')`) needs URL encoding for the query part and JavaScript string escaping for the quotes. Escaping the JSPs does not reach these. Grep `newScript(` and `guiV2link(` in serviceLogic classes and check each concatenated id. Example: assign-permission, assign-attribute and provisioning sync submits put a raw subject id into the follow-up link.
- **Reports built as HTML strings.** Diagnostics and summary reports (loader diagnostics, provisioner diagnostics) are often assembled with `StringBuilder` and printed raw by the JSP; every value from a query row, target system, config or job message needs escaping at append time. Also check EL functions that return labels (`subjectStringLabelShort2fromMemberId`): their output is printed raw in headers.
