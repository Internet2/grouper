---
name: grouper-gte-upgrade
description: |
  Upgrade the Grouper Training Environment (GTE) for a new training: new branch and Grouper
  version in the grouper-training repo, local build, Playwright tests, Docker Hub build in
  GitHub Actions, pointing AWS at the new branch, smoke test, and checking the lesson pages.
  Use this skill whenever the user wants to upgrade, build, test, deploy, or roll back the GTE
  or its images, or troubleshoot one of those. Trigger on "upgrade the gte", "new training
  branch", "build the training images", "tier/gte", "deploy-branch.txt", "mkstudent.sh",
  "userdata.sh", "GTE build failed", "run the GTE playwright tests". Not for the browser cert
  problem (use grouper-gte-cert) or for only editing a lesson page (use grouper-wiki-edit).
---

# Upgrade the GTE

The wiki page is the source of truth for the steps and the AWS details. Read it first with
the grouper-wiki-edit skill (page id 48794130, space GrIntDev, needs the API token):
"Grouper Training Environment dev notes - generate images". If this skill and the page
disagree, tell the user, and fix whichever is wrong.

- Repo: https://github.com/Internet2-Grouper/grouper-training. Each training has a branch
  (e.g. 202611b), and the branch name is the Docker image tag (tier/gte:101.1.1-<branch>).
- AWS runs internal/userdata.sh from the launch template. It reads internal/deploy-branch.txt
  on **master**, then runs internal/mkstudent.sh from that branch. An upgrade needs no AWS change.

## Rules

- Ask before each of these, one at a time: push, start the Docker Hub build, change
  deploy-branch.txt, publish a wiki page. Leave commits and pushes to the user unless they
  ask you to do them.
- deploy-branch.txt is live for new student GTEs within about 5 minutes. Never change it
  during a class, or before the images are on Docker Hub.
- AWS is read only unless the user approves a specific change. The launcher uses template
  version $Latest, so **creating** a template version makes it live, whatever the default is.
- Test against the version you think you are testing. Confirm it before believing a result
  (see "Which GTE is on 8443").

## Steps

1. **Branch.** From the last training branch. Set "FROM i2incommon/grouper" in base/Dockerfile.
   Find the old branch name and replace it, do not trust a list:
   `git grep -n <old-branch>` (gte, base/Dockerfile, ui-test and ai docker-compose.yml,
   internal/createNew.txt, workflow comments).
2. **Local build.** `mkdir -p temp && ./manualBuild.sh 2>&1 | tee temp/build.log`, then
   `grep -n -E 'ERROR|WARN' temp/build.log`. Success alone is not enough, explain each message.
3. **Playwright tests** on the local image, see below. Compare with the known failures.
4. **Push**, then run "Build training images" in GitHub Actions on the new branch. About an
   hour. A push does not build. "overwrite" is only for replacing tags already on Docker Hub.
   Check the log of this build for ERROR and WARN too.
5. **Docker Hub**: base-<branch> and 101.1.1-<branch> exist for amd64 and arm64.
6. **Lessons**, see below. Do this before the pointer changes.
7. **Pointer**: change internal/deploy-branch.txt on master, push, and confirm the raw
   githubusercontent URL returns the new branch.
8. **Smoke test**: request a GTE the way a student does. The EC2 system log ends with
   "Success (instance-id=...)" after about 3 minutes, ssh works as student, and
   "Miscellaneous" -> "Configure" shows the new Grouper version.

Roll back by setting deploy-branch.txt to the previous branch (202611b or later, older
branches have an mkstudent.sh which does not work with on demand GTEs).

## Playwright tests

The suite is in ui-test. It changes data, so it needs a **new** container for each full run.
Lessons build on each other: run it in order with one worker.

- Linux: docker compose, see ui-test/README.md. The compose file uses host networking, which
  does not work with Docker Desktop on a Mac or on Windows.
- Mac, or testing a GTE on EC2: run Playwright on the workstation against
  https://localhost:8443 (local container, or an ssh tunnel with -L 8443:localhost:8443).
  The config accepts the self signed cert, no port 8080 is needed. See the commands below.
- To get a new container on a GTE: `gte --ldap 101.1.1`. This deletes the data, ask first.
- Wait for the **UI** to respond, not only grouper-ws/status. Web services are up first, and
  tests started too early fail on timeouts.
- For each failure look at the screenshot, then `git diff` the Grouper release tags for the
  screen. Sort failures into: Grouper bug, changed Grouper behavior (does a lesson need to
  change?), outdated test, timing. Do not rerun until green without a reason.

- The full suite takes about 10 minutes, plus the time for Grouper to start. Run it in the
  background. Nobody should use that GTE while it runs.

Known failure: 401.3 "check reminder email" (the test has a KNOWN ISSUE comment).

### Commands to run it on a workstation

Ask before downloading. Use a scratch directory, so node_modules and results stay out of git:

    unset NODE_TLS_REJECT_UNAUTHORIZED
    cp -R <grouper-training>/ui-test/playwright <scratch>/playwright
    cd <scratch>/playwright && cp files/package.json . && npm install
    npx playwright install chromium
    cd runtime && npx playwright test --output ../results

- If NODE_TLS_REJECT_UNAUTHORIZED is 0 in the shell, node downloads without checking
  certificates. Unset it first, the tests do not need it.
- Playwright keeps its browsers in a shared cache, not in the scratch directory.
- Fix tests in the repo, then copy runtime/ again. Do not edit only the copy.

### Rerun one lesson

    npx playwright test 0900 -g 'create provisioner|set group' --output ../results2

The first argument matches the file name, -g matches the test name. This is for checking a fix.
The container has data from the first run, so some failures are not real:

- "Create new folder" or "Create new group" fails if the first run already made it
- Counts can be off by one after 401.4, which deprovisions a user (1014 instead of 1015)
- "Provisioning" also matches "Deprovisioning" once 401.4 turns it on
- "Enable job" is not in the menu if the job is already enabled

If the result is not clear, use a new container and run the full suite.

### Which GTE is on 8443

A local container and an ssh tunnel can both listen on 8443. If the tunnel drops, the same URL
silently shows the local container. Compare the certificate dates or fingerprint, or the
version in "Miscellaneous" -> "Configure", before each run:

    echo | openssl s_client -connect 127.0.0.1:8443 2>/dev/null | openssl x509 -noout -fingerprint -dates

## Lessons

Prefer a lesson step over more configuration in the image: students should see how Grouper is
customized. It also avoids a rebuild.

- **Dates**: scan the training pages for end dates which will pass before the classes. The
  graduated students end date is in four places which must match: Use cases Lesson 01, MCP AI
  Lessons 01 and 04, "Reference groups and owners". Also in ui-test 0100-201.1. The sentence on
  how long graduates keep access must fit the date.
- **Class years** (e.g. ac:2027 to ac:2030, cm:2026) are data in the image. Moving them needs a
  build, and the same pages and tests change.
- **Behavior changes** in the new Grouper version: read the release notes and security fixes
  since the last training version. E.g. v7.10 hid the status page details, and hid the JEXL
  script tester link until the user is in etc:jexlScriptTestingGroup.
- After lesson edits, the wikiMirror in the Grouper repo and the gteDocsHarvest copy in a GTE
  are out of date until they are refreshed. The MCP AI lessons read them.

## Build problems seen before

| Symptom | Cause and fix |
|---|---|
| No match for argument: openldap-servers | Not in current Rocky 9 repos. base/Dockerfile installs it from the Rocky vault and locks the version. A new base image may need a new version |
| sudo: PAM account management error | sudo fails in GitHub Actions buildx. Use runuser |
| postgres or slapd "Address already in use" | amd64 and arm64 built at the same time share a network. Build one at a time |
| postgres does not start, no reason shown | Print the postgres log on failure before guessing |
| Launched GTE gets an empty branch | github.internet2.edu raw URLs redirect, and curl without -L returns nothing. Use raw.githubusercontent.com |
| "MCP is enabled but grouper.ui.url is not configured" | Base image build only, 101.1.1 sets it. Harmless |
| One "Error in cache database thread" with subject source ldap | Config was being imported at that moment. Harmless |

An emulated amd64 build on an Apple silicon Mac can fail when the real one works. Trust the
native build and GitHub Actions.
