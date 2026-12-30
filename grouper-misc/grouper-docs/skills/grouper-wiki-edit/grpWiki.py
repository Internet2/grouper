#!/usr/bin/env python3
"""
Grouper Confluence (grouper.atlassian.net) page get/put/create via the REST API v2, storage format.
(The v1 content endpoints, /wiki/rest/api/content/<id>, return HTTP 410 since Dec 2026.)

Credentials come from grpJira.load_credentials() in the sibling grouper-jira skill (same
~/.secrets/grouper_confluence.env file, or ATLASSIAN_EMAIL / ATLASSIAN_API_TOKEN env vars).
The token is never printed.

  grpWiki.py get <pageId> <outPrefix>
      writes the storage body to <outPrefix>.xhtml, prints title | version | space | size
  grpWiki.py put <pageId> <bodyFile> <title> <spaceKey> <newVersion>
      PUTs the body as version <newVersion> (current + 1); refuses unless the
      Navigation include appears exactly once and the page is in space <spaceKey>
  grpWiki.py create <bodyFile> <title> <parentId>
      creates a page under <parentId>, in the same space; same Navigation check
"""
import base64
import json
import os
import re
import sys
import urllib.error
import urllib.request

# load_credentials lives in the grouper-jira skill next to this one
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "grouper-jira"))
from grpJira import load_credentials  # noqa: E402

# REST must use grouper.atlassian.net: docs.grouper.internet2.edu drops the Authorization header
BASE = "https://grouper.atlassian.net/wiki/api/v2/"


def call(method, path, payload=None):
    """Send one authenticated request and return the parsed JSON response."""
    email, token = load_credentials()
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Authorization", "Basic " + base64.b64encode(f"{email}:{token}".encode()).decode())
    req.add_header("Accept", "application/json")
    if data is not None:
        req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            return json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        sys.exit(f"HTTP {e.code}: {e.read().decode()[:2000]}")


def space_key_of(page):
    """v2 pages only carry a numeric spaceId, so look up the key."""
    return call("GET", "spaces/" + page["spaceId"])["key"]


def read_body(body_file):
    """Read a storage format body, refusing one without exactly one Navigation include."""
    with open(body_file) as f:
        body = f.read()
    # every page must keep exactly one Navigation include.  One inside CDATA is only text (a code example)
    nav = re.sub(r"<!\[CDATA\[.*?\]\]>", "", body, flags=re.S).count('ri:content-title="Navigation"')
    if nav != 1:
        sys.exit(f"refusing to save: Navigation include count is {nav}, expected 1")
    return body


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    cmd = sys.argv[1]
    if cmd == "get" and len(sys.argv) == 4:
        page_id, out_prefix = sys.argv[2], sys.argv[3]
        page = call("GET", "pages/" + page_id + "?body-format=storage")
        body = page["body"]["storage"]["value"]
        # write to a temp file and rename, so a failure never leaves a half-written body
        tmp = out_prefix + ".xhtml.tmp"
        with open(tmp, "w") as f:
            f.write(body)
        os.replace(tmp, out_prefix + ".xhtml")
        print(page["title"], "|", page["version"]["number"], "|", space_key_of(page), "|", len(body), "chars")
    elif cmd == "put" and len(sys.argv) == 7:
        page_id, body_file, title, space_key, new_version = sys.argv[2:7]
        body = read_body(body_file)
        # the space cannot be changed here, so a different one means the wrong page id
        actual_key = space_key_of(call("GET", "pages/" + page_id))
        if actual_key != space_key:
            sys.exit(f"refusing to PUT: page {page_id} is in space {actual_key}, not {space_key}")
        payload = {"id": page_id, "status": "current", "title": title,
                   "version": {"number": int(new_version)},
                   "body": {"representation": "storage", "value": body}}
        page = call("PUT", "pages/" + page_id, payload)
        print("updated", page["title"], "version", page["version"]["number"])
    elif cmd == "create" and len(sys.argv) == 5:
        body_file, title, parent_id = sys.argv[2:5]
        body = read_body(body_file)
        parent = call("GET", "pages/" + parent_id)
        payload = {"spaceId": parent["spaceId"], "status": "current", "title": title, "parentId": parent_id,
                   "body": {"representation": "storage", "value": body}}
        page = call("POST", "pages", payload)
        print("created", page["title"], "id", page["id"])
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
