# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Architecture Overview

Grouper is Internet2's enterprise access management system with a multi-module Maven project structure.
Most modules are Java source code.

- **grouper-parent/**: Parent POM defining dependencies and build configuration (Java 17, Maven build)
- **grouper/**: Core API module containing the main Grouper logic and domain objects
- **grouper-ui/**: Web UI module (JSP/Servlet-based with modern features)
- **grouper-ws/**: Web Services module providing REST/SCIM APIs
- **grouper-misc/**: Various utility modules:
  - **grouperClient/**: Client library for accessing Grouper APIs
  - **grouper-installer/**: Installation and upgrade utilities
  - **grouperActivemq/**: ActiveMQ integration


See `ARCHITECTURE.md` for the per-area breakdown — core APIs, UI classes, UI templates, web services, authentication and security, provisioning system.

## Configuration

Grouper ships with base property files named `*.base.properties`. User-managed files with the same name minus `.base` override them. Database-backed configuration takes precedence over both and is edited via the UI (history is kept in a separate table — do not edit the database directly).

When editing configuration that shows up in the UI as a wizard, add externalized text for the label and description.

When a change adds or changes configuration that matters for security or for whether a feature works (an off-by-default safety setting, a key that turns on less safe behavior, a required setting whose absence breaks a feature, or a removed or renamed key), also add or update a check in `grouper/src/grouper/edu/internet2/middleware/grouper/app/config/check/`. Extend `GrouperConfigurationCheck` and register it in `GrouperConfigurationCheckEngine`. Use ERROR for broken or unsafe config and WARNING for valid but not recommended config. Write the message and recommendation as English strings in the check, like the existing checks, and add a unit test. The checks show on the UI Configure screen (Configuration review).

See `CONFIGURATION.md` for the full list of base and user-managed property files with descriptions, plus details on the database-backed config.

## Git Repository Information

- Current branch: GROUPER_7_BRANCH
- Main development branch: GROUPER_7_BRANCH (for PRs)
- Other actively maintained branches: GROUPER_4_BRANCH, GROUPER_6_BRANCH

Released versions are tagged in the format GROUPER_RELEASE_a.b.c, where a.b.c is the version number.

## Issue Tracking
- JIRA issues: https://todos.internet2.edu/browse/<JIRA-ID>
- GitHub repository: https://github.com/Internet2/grouper
- Each distinct piece of work should go in its own Jira.  If there is a followup to a previous recent item, it can have (commit 2) after the Jira ticket number in the commit message

### Which versions a change ships in
Use this for the "v7.x.y+" notes in Jira descriptions and wiki pages.  Find the latest releases from the `GROUPER_RELEASE_a.b.c` tags.  The GRP fixVersion is set at release time, not when the issue is resolved.
- Security fixes: the next minor in v7, v6, and v4 (if the issue applies to that branch).
- Other changes: the next minor in v7, then the minor after next in v6 and v4.  The change runs in v7 for a release before going to v6 and v4.
- An important, small fix to a recent minor can go out as a patch build (e.g. 7.10.1) instead.
- Write versions as v7.11.0+, v6.8.0+ (lower case v, plus means that version and above).  Don't use bare numbers, and don't put versions in page titles.

## Development Guidelines

### Java language constructs
- Avoid Java streams (`.stream().map().filter().collect(...)`) and lambda expressions used as functional arguments. Use explicit `for` loops and `if` statements instead.
- Avoid `Optional`, `Collectors`, method references (`Foo::bar`), and other Java 8+ functional-style constructs in new code.
- Anonymous inner classes are fine — long-established IDE and debugger support, straightforward to read and step through.
- Rationale: streams and lambdas produce weak stack traces, awkward breakpoint behavior, and are harder to read for long-time Grouper developers maintaining the codebase. Explicit loops and conditionals are the house style.
- When editing an existing block of stream-based code as part of an unrelated change, you may convert it to explicit form opportunistically. Don't make sweeping stream removal a goal in itself.

### Commit Messages
- Must exactly match the JIRA issue title
- Format: `GRP-XXXX: [exact JIRA title]`
- Example: `GRP-5599: Script daemon output remove info about script type and source code`

### SQL Batching
- When writing code that performs SQL inserts/updates/deletes across multiple rows, use batched execution.
- In Grouper, use `GcDbAccess.batchBindVars(List<List<Object>>).executeBatchSql()` instead of calling `executeSql()` in a loop.
- If batching is genuinely not possible (e.g., each row needs a different SQL string, or results from one row drive the next), stop and discuss with the user before falling back to row-by-row.

### DDL Comments
- Any DDL change — new table, new column, or new view — must ship with `COMMENT ON TABLE`/`COMMENT ON VIEW`/`COMMENT ON COLUMN` statements.
- Add the comments to both `GrouperDdl_Grouper_install_postgres.sql` and `GrouperDdl_Grouper_install_oracle.sql`. MySQL does not support `COMMENT ON`, so skip the mysql install file.
- For views: postgres uses `COMMENT ON VIEW <name>`, oracle uses `COMMENT ON TABLE <name>` (oracle treats views as tables for comments).
- Mirror the same comments in the Java upgrade task, wrapped in `if (GrouperDdlUtils.isPostgres() || GrouperDdlUtils.isOracle()) { ... }`, using `GrouperDdlUtils.isPostgres() ? "VIEW" : "TABLE"` when commenting a view.

## Primary Build Commands

**Maven (Recommended)**:
```bash
# Build entire project from grouper-parent/
cd grouper-parent
mvn clean install dependency:copy-dependencies -Dcheckstyle.skip

# Build specific module
mvn -f grouper-misc/grouperClient clean install dependency:copy-dependencies
mvn -f grouper clean install dependency:copy-dependencies
mvn -f grouper-ui clean install dependency:copy-dependencies
```

## "Quickstart" Demo application

See the folder `grouper/misc/quickstart-docker-compose` for a docker-compose setup that can run a reference Grouper system. Details for running the
application can be found in the README.md file in that folder

## Unit testing

See `TESTING.md` for build prerequisites, the test PostgreSQL Docker container setup, the full-suite command, and the list of named suites that can be run individually.

### Test suites: every test belongs to one

Every test package has an `All<Package>Tests` suite class (JUnit 3, `public static Test suite()`), and every test class in the package is in it, so the full run (`AllTests`) reaches every test. When you add or move a test class or package:

- Add the test class to its package suite with `suite.addTestSuite(XxxTest.class);`, between the `//$JUnit-BEGIN$` and `//$JUnit-END$` markers, in alphabetical order. If the package has no suite yet, create one, following an existing suite such as `grouper/src/test/edu/internet2/middleware/grouper/misc/AllMiscTests.java`.
- Add the package suite to the parent package suite with `suite.addTest(AllXxxTests.suite());`, in alphabetical order with the other child suites. Keep it inside a config-gated block (e.g. `junit.test.loader`) only if its siblings in the same area are gated.
- If a test class or suite should not run in the full suite (it needs an external system, is very slow, is a manual or demo test, or is known broken), still add the line but comment it out, with a comment on the line above saying why, e.g. `// needs a live Duo tenant, run by hand` above `//suite.addTest(AllDuoProvisionerTests.suite());`. Never leave a test out silently: a missing line and a commented-out line without a reason look the same as a forgotten test.
- When you find an existing commented-out suite or test without a reason, add the reason if you know it, or ask.

## AI/GSH development resources

The `grouper/misc/aiGsh/` directory contains reference material for AI-assisted Grouper work: GSH writing rules (`aiGshInstructions.txt`), GSH and SQL examples (`aiGsh.txt`, `aiGshSql.txt`), the full PostgreSQL DDL (`aiGshDdl.txt`), Grouper wiki text (`grouperWikiAi.txt`), and the Grouper WS Swagger spec (`grouperWs_swagger.json`). Read `aiGshInstructions.txt` before writing GSH scripts.

For Grouper 7.3.0+ compiled GSH templates (`templateMode=compiled`), use the separate compiled-Java instruction set and examples instead: `aiGshInstructionsCompiled.txt` and `aiGshCompiled.txt`. The legacy `aiGshInstructions.txt` / `aiGsh.txt` remain for interpreted Groovy templates and all earlier Grouper versions. Confirm the user's Grouper version before choosing.

## Deployment architecture

Grouper runs in Docker containers. Generally the UI, WS, and daemon run in different containers and each layer has one to many nodes, so do not assume that you can set things in static variables and all traffic will see that data. State must be stored in the database or elsewhere.
