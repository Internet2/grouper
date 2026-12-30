---
title: "Grouper Emma provisioner"
space: Grouper
pageId: 442499154
version: 5
lastUpdated: 2026-12-28T20:07:25.031Z
url: https://grouper.atlassian.net/wiki/spaces/Grouper/pages/442499154/Grouper+Emma+provisioner
---

> The Emma provisioner is available in Grouper v7.11.0+, v6.8.0+, and v4.29.0+. Sync-back to the generic provisioning tables is v7.11.0+ only.

 

## Overview

 The Emma (e2ma) provisioner manages **audience groups**, **members** (contacts), and **group memberships** in an [Emma](https://myemma.com/) email marketing account via the [Emma REST API](https://api.myemma.com/). It was contributed by North Dakota State University and rebuilt to match the other Grouper provisioners.

 

- Provisioner class: edu.internet2.middleware.grouper.app.emma.EmmaProvisioner
- Provisioning type: membershipObjects (groups, entities, and memberships are separate objects)
- Emma assigns numeric ids to groups and members, so use group and entity link (attribute value caches) to track them

 

## External system

 [Grouper Emma external system](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/443056180/Grouper+Emma+external+system). The URL includes the Emma account id. See its [rate limit](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/443056180/Grouper+Emma+external+system) section.

 

## Provisioner settings

 

| Property | Default | Description |
| --- | --- | --- |
| provisioner.<configId>.emmaExternalSystemConfigId | (required) | config id of the Emma web service external system |
| provisioner.<configId>.emmaDeleteEntityStrategy | archive | what to do in Emma when Grouper deletes an entity, see delete strategy |

 

## Provisioning attributes

 

### Group attributes

 

| Attribute | Emma field | Description |
| --- | --- | --- |
| id | member_group_id | Assigned by Emma, read only. Do not translate it; cache it in an attribute value cache (group link) |
| name | group_name | Required. Typically from the group extension or display extension. A name change renames the Emma group. Use one provisionable folder to avoid name collisions |

 

### Entity (member) attributes

 

| Attribute | Emma field | Description |
| --- | --- | --- |
| id | member_id | Assigned by Emma, read only. Cache it in an attribute value cache (entity link) |
| email | email | Required. Emma identifies members by email when adding them. For an address that is not a person in the subject source, see addresses that are not people |
| firstName | fields.first_name | standard Emma field |
| lastName | fields.last_name | standard Emma field |
| memberStatusId | member_status_id | Read only: a (active), e (error), o (opted out), f (forwarded) |
| customField_<shortcutName> | fields.<shortcutName> | Any other Emma field, by its shortcut name, e.g. customField_institution_id. The field must already exist in Emma |

 The entity attribute name is free text in the UI so customField_ names can be entered. Custom field values are sent as strings, numbers, or booleans. Multi-select (array) values are not provisioned and are ignored when read.

 

### Matching

 

- Groups: match on id and name
- Entities: match on id and email. To match existing Emma members on an institutional id instead, add a customField_ attribute, match on it, and cache it in an entity attribute value cache

 

### Addresses that are not people

Emma is keyed on email. To put an address on a list that is not a person in your subject source (a shared mailbox, a list owner, an outside contact), create a [local entity](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/28549387/Grouper+local+entities) for it, for example in a folder under the provisioner's app folder, with the email address as its description. Add the entity to groups like a person. Include grouperEntities in the provisioner's subject sources, and translate email from the description for local entities:

`${grouperProvisioningEntity.subjectSourceId == 'grouperEntities' ? grouperProvisioningEntity.description : grouperProvisioningEntity.email}`

Use local entities only for addresses like these; people belong in the subject source.

## Behavior

 

### Member create is add or update

 Emma adds members by email (POST /members/add). If the email already exists, Emma updates that member and returns its id, so Grouper links to it instead of creating a duplicate. An archived member with that email is restored.

 

### Member update

 Grouper reads the member, then sends only the changed fields. A removed custom field is sent as null so Emma clears it.

 

### Delete strategy

 

| emmaDeleteEntityStrategy | Result in Emma |
| --- | --- |
| archive (default) | DELETE /members/{id}. The member goes to Archived Items and is no longer returned by the API. Adding the email again restores it |
| optOut | The member stays in Emma with status opted out (o) and gets no mailings. Already opted-out members are skipped. Grouper never opts a member back in, since the person may have unsubscribed themselves. If the person comes back in Grouper, they are added to their Emma groups and a warning is logged, but someone needs to opt them back in in Emma before they get mailings. |
| purge | Permanently deletes the member and its history (GDPR purge). This cannot be undone |

 Group memberships are removed by the membership sync regardless of the strategy. Deleting a group in Emma does not delete its members.

 

### Memberships are batched

 Membership adds and removes are sent in one call per group (up to 500 members). If a call fails, only that group's memberships are marked as errors.

 

### Paging and rate limit

 Groups, members, and group members are read in pages of up to 500. Emma rate limiting (HTTP 403) is retried, see the [external system](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/443056180/Grouper+Emma+external+system).

 

### Groups

 Only regular audience groups are read (Emma group type g). Test and hidden groups are not touched.

 

## Example configuration

 The attached emmaProvisionerExample.properties is a complete grouper-loader.properties example: group id and name (from the extension) with a group link, entity id, email, and customField_institution_id (from the subject id) with an entity link, matching groups on id and name and entities on id and email. The Emma specific lines are:

 
```
provisioner.emmaProv.class = edu.internet2.middleware.grouper.app.emma.EmmaProvisioner
provisioner.emmaProv.emmaExternalSystemConfigId = emmaProd
provisioner.emmaProv.emmaDeleteEntityStrategy = archive
provisioner.emmaProv.targetEntityAttribute.2.name = customField_institution_id
```

 

 

## Sync-back

 In v7.11.0+ the provisioner can load Emma groups, members, and memberships into the generic provisioning tables (loadGroupsToGenericGrouperTable, loadEntitiesToGenericGrouperTable, loadMembershipsToGenericGrouperTable). Default captured attributes: group name; member email, memberStatusId, firstName, lastName. Other Emma JSON fields can be captured with a JSON pointer path, e.g. /fields/institution_id or /member_since.
