---
name: grouper-wiki-edit
description: >-
  Edit (or create) pages on the Internet2 Grouper wiki -- docs.grouper.internet2.edu /
  grouper.atlassian.net Confluence -- via the Confluence Cloud REST API with an API
  token. Read via MCP; NEVER write via MCP (it strips include macros and corrupts the
  storage format). Use whenever the user asks to edit, update, fix, patch, or create a
  Grouper wiki page, e.g. "fix the broken image on the v5 upgrade page", "update the
  Grouper wiki page", "add a section to the Duo provisioning page", "remove the
  unrestored-unknown-attachment". Do NOT use for an institution's own Confluence (e.g.
  isc-penn.atlassian.net) or the frozen on-prem Internet2 Confluence.
---

# Edit the Grouper wiki (docs.grouper.internet2.edu / grouper.atlassian.net)

## Golden rules
- READ via the Atlassian MCP (search / get page / fetch) -- safe.
- WRITE only via the Confluence Cloud REST API with an API token. NEVER use an
  MCP write/update/comment tool -- it rewrites the body lossily, drops include
  macros (e.g. the Navigation include), and corrupts the storage format. This is
  not a preference: an MCP write silently damages the page.
- Every page must start with the standard Navigation include as its first node.
  On edits, never drop it; if the incoming body lacks it, add it back before the PUT.
- The Navigation include must appear EXACTLY ONCE. Before adding it, check the body
  does not already have one (any form: with or without <p>, ri:space-key,
  ac:macro-id, ri:version-at-save). If you find it twice, remove the extra copy and
  keep the first. Count it again before every PUT/POST.
- Edit ONE page at a time. No bulk edits without explicit, recent team approval.
- Do the smallest edit that does the job; leave every other tag/macro byte-for-byte.
  Preserve the page title unless asked to change it. Confirm with a human before a
  large or ambiguous edit.
- Be complete but concise. Cover the information fully, but do not pad -- AI
  tends to over-write. Prefer tight prose, tables, and lists over long paragraphs.
- Every config key the page mentions names its config file, e.g. "encrypt.key in
  morphString.properties", "otherJob.x.quartzCron in grouper-loader.properties or
  database config". Check the *.base.properties file the key is in, not a guess.
- Do not explain the same thing on two pages. Explain it once, and link to that
  section (anchor macro + ac:link ac:anchor) from the other pages.
- Diagrams: Confluence Cloud does not render SVG inline (it serves it as a
  download). You may author the diagram as SVG locally, but convert it to PNG or
  JPG and attach and embed only the raster. Do not attach the .svg or mention an
  SVG source on the page. Or use the draw.io / diagrams.net app -- and if you do,
  also attach its .drawio/.xml source so a future AI can re-edit it.
- Follow the Grouper style guide, and read it fresh each time (it changes):
  https://docs.grouper.internet2.edu/wiki/spaces/GrIntDev/pages/48792966/Grouper+style+guide
- Never echo the API token or the loaded env.

## Credentials
Basic auth = Atlassian email + API token. Keep them in a file outside git,
chmod 600, never echoed:

  # ~/.secrets/grouper_confluence.env
  ATLASSIAN_EMAIL=you@example.edu
  ATLASSIAN_API_TOKEN=xxxxxxxxxxxxxxxx

The same token also works for the GRP Jira (see grouper-jira).

To create a token: https://id.atlassian.com/manage-profile/security/api-tokens ->
Create API token, label it (e.g. grouper-wiki-ai), copy it (shown once). Revoke it
from the same screen if it leaks.

Load before a curl, then auth with -u "$ATLASSIAN_EMAIL:$ATLASSIAN_API_TOKEN":
  set -a; . ~/.secrets/grouper_confluence.env; set +a

## Two hosts -- not interchangeable
- REST calls -> https://grouper.atlassian.net/wiki/api/v2 (storage format). The v1
  page endpoints (/wiki/rest/api/content/<id>) return HTTP 410 since Dec 2026. CQL
  search is still v1: /wiki/rest/api/content/search?cql=...
  The custom domain docs.grouper.internet2.edu silently drops the Authorization
  header on REST calls, so requests run as Anonymous: reads of the public Grouper
  space look fine, but non-public spaces (e.g. GrIntDev) 404 and every write fails.
- Links for people -> https://docs.grouper.internet2.edu/wiki + _links.webui, e.g.
  https://docs.grouper.internet2.edu/wiki/spaces/Grouper/pages/<ID>/<Title>
  _links.webui starts at /spaces/... and does NOT include /wiki -- a
  docs.grouper.internet2.edu/spaces/... URL is a dead link. For a section link,
  append the heading anchor, words joined by hyphens: #Sync-back-auth-methods
- The Jira custom domain is a different host (todos.grouper.internet2.edu); Jira
  REST also authenticates on grouper.atlassian.net.

## Navigation include (must be the first node of every page)
<p><ac:structured-macro ac:name="include" ac:schema-version="1"><ac:parameter ac:name=""><ac:link><ri:page ri:space-key="Grouper" ri:content-title="Navigation" /></ac:link></ac:parameter></ac:structured-macro></p>

Keep ri:space-key="Grouper": the Navigation page lives in the Grouper space, and
without it a page in another space (e.g. GrIntDev) resolves the include against its
own space and breaks. Dev-notes pages also add a TOC right after it:
<p><ac:structured-macro ac:name="toc" ac:schema-version="1" /></p>
Omit ac:macro-id and ri:version-at-save on new macros -- Confluence assigns them.

## Use the grpWiki.py tool first
grpWiki.py (next to this file) does the GET, PUT and create below. It loads credentials
with grpJira.load_credentials() from the sibling grouper-jira skill, so the token
never appears in a shell command. Standard library only; run with python3 -I and
keep work files in a scratch dir:

  python3 -I ~/.claude/skills/grouper-wiki-edit/grpWiki.py get <PAGEID> <scratch>/page
  python3 -I ~/.claude/skills/grouper-wiki-edit/grpWiki.py put <PAGEID> <scratch>/page.new.xhtml "<TITLE>" <SPACEKEY> <current+1>
  python3 -I ~/.claude/skills/grouper-wiki-edit/grpWiki.py create <scratch>/new.xhtml "<TITLE>" <PARENTID>

put and create refuse unless the Navigation include appears exactly once. Edit the .xhtml
with an exact, unique string replace, then get the page again to verify. The curl
steps below cover what the tool does not (attachments).

## Edit an existing page
Updates are optimistic-locked: PUT the whole body back with version = current + 1.
Renaming a page rewrites links to it on other pages WITHOUT changing their version,
so the lock does not catch it: after a rename, GET those pages again before editing them.
Put temp files (body, payload) in a scratch dir, not a repo.

1. GET the current storage body and version:
   curl -s -u "$ATLASSIAN_EMAIL:$ATLASSIAN_API_TOKEN" \
     "https://grouper.atlassian.net/wiki/api/v2/pages/<PAGEID>?body-format=storage"
   Pull version.number, title, spaceId, body.storage.value.
2. Edit body.storage.value as text (XHTML with <ac:structured-macro>, <ri:page>,
   ... tags). Change only what you need; keep the Navigation include first. Write
   the new body to a file.
3. PUT with version = current + 1. Build the JSON with jq so the XHTML is escaped
   (never hand-concatenate it):
   jq -n --arg id "<PAGEID>" --arg t "<TITLE>" --rawfile b new_body.xhtml --argjson v <NEWVER> \
     '{id:$id,status:"current",title:$t,version:{number:$v},
       body:{representation:"storage",value:$b}}' > payload.json
   curl -s -u "$ATLASSIAN_EMAIL:$ATLASSIAN_API_TOKEN" -X PUT \
     -H "Content-Type: application/json" --data @payload.json \
     "https://grouper.atlassian.net/wiki/api/v2/pages/<PAGEID>"
4. Verify: the response (or a re-GET) shows the version incremented, the change
   landed, and the Navigation include is still first and appears only once
   (count ri:content-title="Navigation" include macros == 1). Give the person the
   docs.grouper.internet2.edu/wiki/... link (see "Two hosts").

## Create a new page
Use grpWiki.py create, or POST to https://grouper.atlassian.net/wiki/api/v2/pages with
spaceId, parentId, title, status "current" and body, and the Navigation include as the first
node of the body. Confirm the parent with a human first. Re-GET afterwards and
confirm the body begins with the include.
