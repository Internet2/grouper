---
title: "Grouper Emma provisioner developer notes"
space: GrIntDev
pageId: 442892350
version: 1
lastUpdated: 2026-12-13T21:28:38.593Z
url: https://grouper.atlassian.net/wiki/spaces/GrIntDev/pages/442892350/Grouper+Emma+provisioner+developer+notes
---

The Emma (e2ma) provisioner (edu.internet2.middleware.grouper.app.emma.EmmaProvisioner) provisions Grouper groups to Emma audience groups, subjects to Emma members, and memberships. It was contributed by North Dakota State University (GRP-7674) and rebuilt to follow the Freshservice requester provisioner, so read [Grouper Freshservice provisioner developer notes](https://grouper.atlassian.net/wiki/spaces/GrIntDev/pages/48792517/Grouper+Freshservice+provisioner+developer+notes) for the general pattern. User documentation: [Grouper Emma provisioner](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/442499154/Grouper+Emma+provisioner).

 > Unverified: the request and response samples on this page come from the Emma API documentation and the Grouper mock service, not from calls to a real Emma account. Replace them with real captures when tested against Emma.

 

## Links

- (Log in) https://app.e2ma.net/
- (API docs) [https://api.myemma.com/](https://api.myemma.com/)

 

## External system

[Emma external system documentation](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/443056180/Grouper+Emma+external+system). $SERVICE_URL$ below is the endpoint including the account id, e.g. https://api.e2ma.net/123456. Basic auth: public key as user, private key as password.

 

## Classes

| Class | Purpose |
| --- | --- |
| EmmaProvisioner | provisioner, wires the DAO, configuration, and sync-back classes |
| EmmaConfiguration, EmmaProvisionerConfiguration | emmaExternalSystemConfigId, emmaDeleteEntityStrategy; UI config |
| EmmaDeleteEntityStrategy | enum archive, optOut, purge |
| EmmaApiCommands | all web service calls through executeMethod (debugMap logging, paging, progress labels, 403/429 throttling retry) |
| EmmaTargetDao | provisioning DAO, batched insertMemberships / deleteMemberships |
| EmmaGroup, EmmaUser, EmmaMembership | beans, json conversion, mock tables (hbm.xml) |
| EmmaMockServiceHandler | mock service at /grouper/mockServices/emma/{accountId} |
| EmmaProvisioningTargetNativeSync | v7 sync-back to grouper_prov_* tables |

 Tests: AllEmmaProvisionerTests (EmmaProvisionerTest, EmmaProvisioningTargetNativeSyncTest). The mock runs in the junit Tomcat, which must not run the daemon (grouper.is.daemon = false) or the change log conversion races the test.

 

## Group

Crud: select, insert, update (name), delete. Primary key: id

 

| mock_emma_group |
| --- |
| Column | Type | Description |
| id | bigint | member_group_id, assigned by Emma |
| name | varchar(256) | group_name, unique |

 Mappable provisioning attributes: id, name

 

## User

Crud: select, insert, update, delete (per emmaDeleteEntityStrategy). Primary key: id

 

| mock_emma_user |
| --- |
| Column | Type | Description |
| id | bigint | member_id, assigned by Emma |
| email | varchar(256) | unique, case insensitive |
| first_name | varchar(256) | fields.first_name |
| last_name | varchar(256) | fields.last_name |
| member_status_id | varchar(1) | a, e, o, f |
| custom_fields | varchar(4000) | json of the other fields |
| deleted | varchar(1) | T if archived |

 Mappable provisioning attributes: id, email, firstName, lastName, memberStatusId (read only), and customField_<shortcutName>. Custom field values that are decimals become strings; arrays and objects (multi-select) are skipped when read so one odd member does not break a full retrieve

 

## Membership

Crud: select, insert, delete. Batched one call per group, batch size 500

 

| mock_emma_membership |
| --- |
| Column | Type | Description |
| id | bigint | random |
| group_id | bigint | id from group |
| user_id | bigint | id from user |

 

## Paging and rate limit

Lists take start and end (end exclusive), page size is the external system pageSize, default and max 500. Read until a page comes back smaller than the page size. Emma allows 180 calls a minute and returns 403 "Rate Limit Exceeded". A throttling callback treats 403 and 429 as throttled and the GrouperHttpClient retries (5 times, 60s sleep plus 60s back-off), counted in debugMap throttleCount. Tests set EmmaApiCommands.throttleSleepMillisForTesting and grouperTest.exampleEmma.mock.throttleToken

 

## Get groups

GET /groups?start=0&end=500. Default group_types is g (regular groups only)

 
```
GET $SERVICE_URL$/groups?start=0&end=500

[
  {
    "member_group_id": 150,
    "account_id": 123456,
    "group_name": "testGroup",
    "group_type": "g",
    "active_count": 7,
    "error_count": 0,
    "optout_count": 1,
    "deleted_at": null,
    "purged_at": null
  }
]
```

 

## Get group

GET /groups/{id}. 404 if not found

 
```
GET $SERVICE_URL$/groups/150

{ "member_group_id": 150, "group_name": "testGroup", "group_type": "g", ... }
```

 

## Create group

Groups are created in an array, the response is an array

 
```
POST $SERVICE_URL$/groups
Content-Type: application/json

{ "groups": [ { "group_name": "testGroup" } ] }

[ { "member_group_id": 150, "group_name": "testGroup" } ]
```

 

## Update group

GET the group first, PUT only if the name changed. Returns true

 
```
PUT $SERVICE_URL$/groups/150
Content-Type: application/json

{ "group_name": "testGroupRenamed" }
```

 

## Delete group

Returns true. 404 is ok (already deleted). Members are not deleted

 
```
DELETE $SERVICE_URL$/groups/150
```

 

## Get members

GET /members?start=0&end=500. Archived members are not returned (deleted=true would include them)

 
```
GET $SERVICE_URL$/members?start=0&end=500

[
  {
    "member_id": 200,
    "account_id": 123456,
    "email": "jsmith@example.com",
    "member_status_id": "a",
    "status": "active",
    "member_since": "@D:2026-01-01T00:00:00",
    "deleted_at": null,
    "fields": { "first_name": "Jane", "last_name": "Smith", "institution_id": "12345678" }
  }
]
```

 

## Get member by id, email, or attribute

GET /members/{id} or GET /members/email/{url encoded email}, 404 if not found or archived. A customField_ lookup retrieves all members and matches the field (error if more than one)

 
```
GET $SERVICE_URL$/members/200
GET $SERVICE_URL$/members/email/jsmith%40test.edu
```

 

## Create member

Add or update by email. status in the response is the member status (a, e, o), not whether it was added; added is true if new. The mock restores an archived member with the same email (real Emma behavior unverified)

 
```
POST $SERVICE_URL$/members/add
Content-Type: application/json

{ "email": "jsmith@example.com", "fields": { "first_name": "Jane", "last_name": "Smith", "institution_id": "12345678" } }

{ "status": "a", "added": true, "member_id": 200 }
```

 

## Update member

GET the member, PUT only the changed fields (email only if it changed, case insensitive). A removed field is sent as null. Returns true. Works on archived members

 
```
PUT $SERVICE_URL$/members/200
Content-Type: application/json

{ "email": "jsmith2@example.com", "fields": { "first_name": "Janet", "institution_id": null } }
```

 

## Delete member: archive

emmaDeleteEntityStrategy archive (default). Moves the member to Archived Items. Returns true

 
```
DELETE $SERVICE_URL$/members/200
```

 

## Delete member: opt out

emmaDeleteEntityStrategy optOut. Skipped if member_status_id is already o

 
```
PUT $SERVICE_URL$/members/200
Content-Type: application/json

{ "status_to": "o" }
```

 

## Delete member: purge

emmaDeleteEntityStrategy purge. Permanent (GDPR). Returns true

 
```
POST $SERVICE_URL$/members/purge
Content-Type: application/json

{ "member_ids": [200] }
```

 

## Add group memberships

One call per group. Members already in the group are ignored. Returns the ids added

 
```
PUT $SERVICE_URL$/groups/150/members
Content-Type: application/json

{ "member_ids": [200, 201, 202] }

[200, 201, 202]
```

 

## Remove group memberships

One call per group. Returns the ids removed

 
```
PUT $SERVICE_URL$/groups/150/members/remove
Content-Type: application/json

{ "member_ids": [200, 201] }

[200, 201]
```

 

## List group memberships

Paged like members. Same member json. 404 (group gone) is an empty list

 
```
GET $SERVICE_URL$/groups/150/members?start=0&end=500
```

 

## Sync-back

v7 only (commit 2 of GRP-7674). EmmaProvisioningTargetNativeSync captures raw group json (target id /member_group_id, default attribute name from /group_name) and member json (target id /member_id, defaults email, memberStatusId /member_status_id, firstName /fields/first_name, lastName /fields/last_name) at the EmmaApiCommands read methods. Memberships are captured per group in retrieveMembershipsByGroup and write-tracked from successful batch inserts and deletes. Updates call recordTargetNativeGroupWrite / recordTargetNativeUserWrite. Tests: EmmaProvisioningTargetNativeSyncTest and testFullSyncPopulatesGenericTables / testFullSyncSelectByIdsPopulatesGenericTables.

 

## Changes from the contributed code

- Config read each call (the contribution cached GrouperLoaderConfig statically)
- 403 rate limit retry, paging, progress labels, debugMap logging through one executeMethod
- Generic, nothing institution specific; customField_ prefix like the Freshservice provisioners
- Configurable delete strategy (the contribution always archived)
- Batched membership DAO methods instead of one call per membership
- Custom field parsing no longer throws on decimals or arrays
- Wiring: base properties, UI text, ProvisioningConfiguration, Hib3DAO, MockServiceServlet; unique mock index names
