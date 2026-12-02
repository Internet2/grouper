# Config, evaluated expressions and secrets

Read this when the change touches anything a user can define that is saved and later acted on: rules, hooks, loader/SQL/LDAP jobs, GSH templates and scripts, workflows, provisioning, scheduled jobs, email/notification templates, permission limits, per-object config, external systems, or any `*.base.properties` key.

## Config that runs with elevated privileges

When a user can define something that later runs as GrouperSystem/root or with more power than the user has, the ability to create or edit it is the ability to act with that power. "Who may author this" = "who may act as root."

- Create/edit is gated at the strictest level (wheel/root or an explicit, non-read manage role) and fails closed when a required allow-group is missing or blank.
- It can't be reached merely by having read/view or by landing on the editor page. Reaching the editor is not authorization to save.
- The check is on the passed real subject, not the root session the save runs inside.
- Code is not the only input that makes config root-equivalent. A query whose rows a root job writes into Grouper (e.g. sync-to-Grouper-from-SQL turning rows into memberships and privileges) and a field that picks any class on the classpath (`valueType: "class"`, e.g. the generic other-job and change log consumer daemons) need the same gate.
- Delegated config that makes a daemon send email (attestation custom addresses, notification recipients) lets that user point Grouper's outbound mail anywhere. Validate addresses on save, and consider restricting non-wheel authors to allowed domains or Grouper subjects.
- Running it is gated as well as authoring it. Example: WS `gshTemplateExec` let any authenticated caller run a wheel-written provisioner template as GrouperSystem, with no owner and no security check; only the provisioning framework was meant to call it.

## Evaluated expressions: only wheel/root may author them

JEXL/EL, Groovy/GSH, scripts and any other evaluated expression run in the Grouper JVM, where code can call `GrouperSession.startRootSession()`, so authoring one is root-equivalent no matter which subject it "acts as".

- For every call to `GrouperUtil.substituteExpressionLanguage*`, a JEXL/Groovy engine, `gshRunScript` or similar, trace where the expression string comes from. If any non-wheel subject can write it (rule attributes, email templates, permission limits, loader queries/LDAP expressions, group/folder attributes, per-object config, WS/MCP inputs), that is `CRITICAL` unless the field is substitution-only.
- **Substitution-only** means a simple token replace of `${name}` from a flat map of string values: no method calls, no property/getter access (`${group.name}`), no operators or conditionals, never parsed by JEXL.
- Decide this per FIELD at evaluation time (e.g. email rule recipient/subject/body are always substitution-only), not by checking the author: authorship is not reliably tracked across UI/WS/GSH/attribute writes, and values may predate the check. Also reject evaluated syntax from non-wheel subjects at save time in the API/attribute hooks.
- Delegated groups (loader editors, email-rule authors, rules UI groups, `ATTR_UPDATE` on limit defs) do NOT count as admin. If such a group can write evaluated expressions, it is effectively a wheel group. Users who need real logic open a ticket for a wheel admin.
- Do not accept sandboxes, safe-helper classes, method blacklists or permission tweaks as the security boundary for non-wheel authors. Require substitution-only or wheel-only authoring.
- Flag changes that widen what evaluation can reach: adding objects like full `GrouperUtil` to a default variable map, `allowStaticClasses=true`, `JexlPermissions.UNRESTRICTED`, removing a restricted helper, or a shared/default layer that injects variables a caller deliberately withheld (e.g. the evaluator re-adding `grouperUtil` that `RuleDefinition` omitted per `rules.accessToApiInEl.group`). These are only acceptable if every caller's expression is wheel-authored.

Example: a send-email rule subject running `grouperUtil.gshRunScript(...)` as GrouperSystem.

Request parameter NAMES are input too. Code that turns submitted names into variables in generated script or EL source (for example `cu_*` parameters becoming Groovy variable declarations in `CustomUiContainer.gshRunScript`) lets the name carry code even when the values are passed safely. Accept only names matching a strict identifier pattern, or only declared names, and check again where the source is built.

**Exception: scripted-group (ABAC) JEXL.** Group ADMINs author these by design (`PrivilegeHelper.canEditAbacLoader`). That is safe only because the sync parses the script's AST and translates it to SQL (`GrouperLoaderJexlScriptFullSync.analyzeJexlScript`), never evaluating it in the JVM, and because `GrouperAbacScriptedGroup.checkScriptForSave` runs on every save. `GrouperAbac.validScript` is currently a no-op, so `checkScriptForSave`'s analysis is the only gate on what gets stored. A save path that skips `checkScriptForSave`, or new code that evaluates a stored scripted-group script with a JEXL engine, is `CRITICAL`. The save analysis must also require privacy-realm `update` on every data field and every data row the script names (`hasAttribute`, `hasRow`, `globalAttributeValue`); otherwise the author learns protected values from who lands in the group.

## Every save path runs the same checks

Import/export, restore, copy/clone, templates, bulk tools and WS/GSH paths often write the same config as the normal save screen, but by copying attributes directly.

- Find the normal save for that kind of config, and confirm each alternate path calls the same authorization and validation (ideally one core method that every path goes through), as the real subject, before anything is written.
- Build the stored config from the known fields only. A loop that writes whatever attribute names/values (or config keys) the request contains, as root, lets the caller set any attribute assignable there without privilege on its def. Reject unknown names instead of skipping them.

Example: loader config import (`GrouperLoaderImportExport.importLoaderConfig`) wrote the scripted-group marker and every submitted attribute as root without `checkScriptForSave`. A group ADMIN could import `entity.memberOf('<private group>')`, and the sync copied a group they couldn't READ into theirs. Recent-memberships import skipped the save screen's READ check on the source group in the same way.

## Every object a config names must be authorized

When saved config or JSON refers to some OTHER object by id or name (target group, approver/allowed group, folder, attribute def name, subject), the save path must check the real author's privilege on THAT object at the level the action will use (UPDATE on a group that will get members added; VIEW/READ on a group used only for lookup).

- Having ADMIN on the group/folder that holds the config is not authorization over everything the config points at.
- Flag validators that only check existence (`GroupFinder.findBy...(..., false) != null`), especially inside a root session.
- Wheel/root authors may be exempt.
- A DB connection or external system the config names (`connectionName`, an external system id) is such an object: authorize the author on that system (see `outside-systems.md`). A free-form query against it reads everything Grouper's account can reach and sends the results wherever the config says (email, SFTP, another table). The `grouper` connection is root-equivalent.

Example: config saved on group A says "add approved users to group B", B is the wheel group, and the author only has ADMIN on A.

## Secret config key names

A config key that holds a secret must SAY so in its name. Passwords, API keys/tokens, client secrets, connector keys, private keys and passphrases must have `pass`, `secret` or `private` (case-insensitive) in the property key, e.g. `apiTokenSecret`, `clientSecret`, `password`, `privateKey`.

- `GrouperConfigHibernate.containsPasswordRelatedWords()` keys off exactly those substrings to encrypt the value at rest and mask it in the UI, config export and diagnostics.
- `sensitive: true` / `valueType: "password"` metadata is NOT a substitute: it only applies when the real key resolves to its metadata entry (regex match), which fails for misspelled, hand-entered or GSH-written keys. Use both. A password flag a configuration module sets at runtime (e.g. from a sibling `valueIsSecret`) is weaker still: it only protects saves through that module's screen, not config-screen import, the generic editor, GSH, WS/MCP or properties files. A key that can ever hold a secret is a secret key.
- Test with a plaintext value (imported or in a properties file) under a config id without those words. A value saved through the module's screen is ciphertext, which `Morph.isEncrypted` masks on its own and hides the bug.
- Check every new or renamed key in any `*.base.properties`, external system, provisioner or `GrouperConfigurationModuleBase` attribute. A secret whose key lacks those substrings is `HIGH`: it can be saved unencrypted and shown unmasked, and a plaintext value is also readable by any query leak (see `hql-and-files.md`). It is also kept unmasked in config audit/PIT history and returned and indexed by MCP `admin_config_search`, which `grouper.mcp.users.adminReadonlyLimited` members (not sysadmins) can use.
- Renaming a deployed key needs a read fallback to the old name and an operator migration note. The note also covers copies the rename doesn't fix: re-save the value under the new name to encrypt it, scrub plaintext from config history, rebuild the MCP config-search index, and rotate the credential if non-sysadmins could read it.

Examples: AssetSonar `apiToken` -> `apiTokenSecret`; TeamDynamix `webServicesKey` (plain `valueType: "string"`); WS bearer `additionalHeader.N.value`, secret only when sibling `valueIsSecret=true`.

## General

No privilege checks weakened in config editing paths; no secrets, tokens or passwords logged or exposed.
- **Forms rebuilt from request parameters must not evaluate expressions.** A config add/edit screen that re-renders from posted or URL parameters (`populateConfigurationValuesFromUi` with `config_el_<field>=on`) evaluates the value as EL/JEXL with static classes for a sysadmin session while only drawing the form. If that screen can be opened from a link, one sysadmin click runs attacker code. Treat any "is expression" flag in a request as data until save, and only evaluate stored, authorized config.
- **Second-order expressions.** When the output of one expression is passed to a layer that evaluates `${...}` again (Custom UI LDAP filter -> LdapSession), data the first expression pulled in (a subject attribute, a group description) becomes code. Pass literal strings to the second layer, or refuse results that start with `${`.
- **Exemptions must check every field that can carry code.** A rule act-as exemption (inherited-privilege rules may act as GrouperSystem) that checks the check type and then-action but not `ifConditionEl` lets the author run any expression as the system.
