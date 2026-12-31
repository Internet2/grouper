package edu.internet2.middleware.grouper.app.freshServiceAgent;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningObjectAttributes;
import edu.internet2.middleware.grouper.app.tableSync.GrouperProvisioningSyncIntegration;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncGroup;

/**
 * If a group is deleted or is no longer provisionable, its metadata is removed from the sync group.  Keep it, since the
 * workspace id is needed to remove the role from the agents
 */
public class FreshAgentProvisioningSyncIntegration extends GrouperProvisioningSyncIntegration {

  @Override
  public void fullSyncGroups(Map<String, GrouperProvisioningObjectAttributes> groupUuidToProvisioningObjectAttributes,
      Set<GcGrouperSyncGroup> initialGcGrouperSyncGroups) {

    Map<GcGrouperSyncGroup, String> syncGroupToMetadataJson = new HashMap<GcGrouperSyncGroup, String>();
    for (GcGrouperSyncGroup gcGrouperSyncGroup : initialGcGrouperSyncGroups) {
      if (!groupUuidToProvisioningObjectAttributes.containsKey(gcGrouperSyncGroup.getGroupId())
          && StringUtils.isNotBlank(gcGrouperSyncGroup.getMetadataJson())) {
        syncGroupToMetadataJson.put(gcGrouperSyncGroup, gcGrouperSyncGroup.getMetadataJson());
      }
    }

    super.fullSyncGroups(groupUuidToProvisioningObjectAttributes, initialGcGrouperSyncGroups);

    for (GcGrouperSyncGroup gcGrouperSyncGroup : syncGroupToMetadataJson.keySet()) {
      // another group could have taken over the sync group
      if (!groupUuidToProvisioningObjectAttributes.containsKey(gcGrouperSyncGroup.getGroupId())) {
        gcGrouperSyncGroup.setMetadataJson(syncGroupToMetadataJson.get(gcGrouperSyncGroup));
      }
    }
  }

}
