---
title: "Grouper SQL provisioner"
space: Grouper
pageId: 28554228
version: 22
lastUpdated: 2026-12-29T12:52:33.807Z
url: https://grouper.atlassian.net/wiki/spaces/Grouper/pages/28554228/Grouper+SQL+provisioner
---

> See also [Grouper Provisioning Framework](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/28544760/Grouper+provisioning+framework)
> 
> See also [Grouper SQL d](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/28545506/Grouper+SQL+database+sync)[atabase provisioning](https://grouper.atlassian.net/wiki/spaces/Grouper/pages/28545506/Grouper+SQL+database+sync)

> The info on this page applies to Grouper v4 and above.

Groups, users, and memberships can be provisioned to SQL tables. This is in v2.6.5+

Configure a provisioner for SQL where each column of the group / entity / membership tables are attributes of the group / entity / membership.

Groups and entities can have another table for multi-valued attributes.

## Membership tables with more than two key columns (v7.11.0+)

By default memberships are updated and deleted by the group and entity columns only. If the primary key has another column, for example a role:

- Set `provisioner.<configId>.targetMembershipAttribute.<i>.matchingKey = true` on that attribute (“Include in WHERE clause for update/delete”)
- Add the attribute to the membership matching ID expression
- The column cannot be null
- Update has to be off for that attribute

## Leave a membership column alone after insert

For example a created date. Turn off Update for that attribute: `provisioner.<configId>.targetMembershipAttribute.<i>.update = false`. This is on the provisioner screen in v7.11.0+.
