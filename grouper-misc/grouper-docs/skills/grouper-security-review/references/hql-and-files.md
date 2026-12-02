# User input in HQL/SQL, LDAP filters and filesystem paths

Read this when a request value, or config a non-wheel user can write, reaches a query string, an LDAP filter or search base, a sort/order/column name, or a file path, upload, temp file or archive extraction.

## User input in HQL/SQL

Any request value that reaches HQL, SQL, a sort string / order by, or a column/property name must be bound as a parameter or checked against a fixed allowlist, never concatenated. Even when results are privilege-filtered, an injectable `sortString` or filter is a blind oracle: row ordering or errors reveal data, including ids of objects the caller can't view, which then feeds id-based bugs (see `ids-and-records.md`).

- **Find every sink, not just `order by`.** The same caller value is often reused, e.g. `ByHql.attachQueryInfo` puts the first sort column into the cursor-paging `where` clause (`pageIsCursor` / `pageLastCursorField` are WS inputs) as well as the `order by`.
- **Splitting or renaming is not validation.** `QuerySort` splitting on commas and `massageSortFields` mapping `name` -> `nameDb` leave anything else untouched; an attacker just writes a payload with no commas (e.g. `case when (select ...) > 0 then nameDb else uuid end`).
- **An injected subquery ignores the session.** HQL can select from any mapped entity (`MembershipEntry`, `Member`, `GrouperConfigHibernate` / `grouper_config`, PIT tables), so privilege filtering on the outer query does not limit what the fragment reads. Plaintext config values, including secrets with misnamed keys, are readable this way.
- **Validate at the shared builder.** Prefer the check where all callers converge (`ByHql`, not each WS operation), with a strict identifier pattern such as `alias.field`, so every entry point (find/get groups, stems, members, memberships, attribute defs/names, audits, and their Lite forms) is covered. Hibernate Criteria `Order.asc(prop)` / `Restrictions` resolve property names and are not the same risk.

## User input in LDAP filters

An LDAP filter is not just a string sent to the directory. `LdaptiveSessionImpl.processSearchRequest` evaluates a filter whose trimmed value starts with `${` as an expression with full `GrouperUtil` and `allowStaticClasses=true`, so a caller-supplied filter that reaches `LdapSession.list` / `processSearchRequest` is root code execution, whatever role the caller has. Refuse expression syntax in caller filters (or call a no-expression search), before any connection is opened. Values put into a configured filter need RFC 4515 escaping (`*`, `(`, `)`, `\`, NUL), or a caller widens the search. Example: the MCP LDAP search tool passed the caller's `filter` straight to `LdapSession.list`.

## XML from outside systems

XML parsed from a target, connector or upload must not resolve DTDs or external entities: a default `DocumentBuilderFactory.newInstance()` (or SAX/StAX factory) lets the sender read local files or reach internal hosts (XXE), and a value echoed into the next request becomes the exfiltration channel. Use one hardened factory helper (disallow DOCTYPE, no external general/parameter entities, secure processing) at every parse site. Example: `BplogixProvisionerDao` parsed SOAP responses with default factories in eleven places.

## User input in filesystem paths

Never build a filesystem path from untrusted input: a browser-supplied multipart filename (`FileItem.getName()`, which commons-fileupload does not reduce to a basename), a request parameter or header, a config value or attribute a non-wheel user can write, or an entry name inside an uploaded zip/jar. `../` (and `..\` on Windows) escapes the intended directory. In the Internet2 container the tomcat user owns `/opt/tomcat` and `/opt/grouper`, so an arbitrary write there (e.g. a `.jsp` dropped into the webapp) becomes remote code execution.

- Trace every `new File(...)`, `Paths.get(...)`, `Path.resolve(...)`, `FileItem.write(...)`, `FileOutputStream` and zip/jar extraction back to its inputs.
- Use a server-generated name, or reduce to a basename (`FilenameUtils.getName`), reject empty / `.` / `..` / separators / control characters, then `normalize()` and confirm the result `startsWith` the intended directory.
- Confirm uploads and temp directories are deleted on success, failure and rejection (including when work continues in a background thread), so data doesn't linger and the disk doesn't fill.
- A central sanitizer (e.g. rejecting bad filenames where `GrouperRequestWrapper` parses multipart) is good defense in depth, but each path-building site should still be safe on its own.

Example: GSH template FILE inputs, `UiV2Template.populateCustomTemplateInputs`.
