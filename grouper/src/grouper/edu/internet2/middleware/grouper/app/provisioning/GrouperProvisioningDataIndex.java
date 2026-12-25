package edu.internet2.middleware.grouper.app.provisioning;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouperClient.collections.MultiKey;

/**
 * index objects by uuid, sync id, or matching id.  Generally this is what should be used to process
 * data since it is a complete list of data and easy to look up.  Or the complete list of wrappers is in 
 * GrouperProvisioningData
 * @author mchyzer
 *
 */
public class GrouperProvisioningDataIndex {

  public GrouperProvisioningDataIndex() {
  }
  
  private GrouperProvisioner grouperProvisioner = null;

  private Map<String, ProvisioningGroupWrapper> groupUuidToProvisioningGroupWrapper = new HashMap<String, ProvisioningGroupWrapper>();

  private Map<String, ProvisioningEntityWrapper> memberUuidToProvisioningEntityWrapper = new HashMap<String, ProvisioningEntityWrapper>();

  private Map<MultiKey, ProvisioningMembershipWrapper> groupUuidMemberUuidToProvisioningMembershipWrapper = new HashMap<MultiKey, ProvisioningMembershipWrapper>();

  private Map<String, ProvisioningGroupWrapper> grouperSyncGroupIdToProvisioningGroupWrapper = new HashMap<String, ProvisioningGroupWrapper>();

  private Map<String, ProvisioningEntityWrapper> grouperSyncMemberIdToProvisioningEntityWrapper = new HashMap<String, ProvisioningEntityWrapper>();

  private Map<String, ProvisioningGroupWrapper> targetGroupIdToProvisioningGroupWrapper = new HashMap<String, ProvisioningGroupWrapper>();

  private Map<String, ProvisioningEntityWrapper> targetEntityIdToProvisioningEntityWrapper = new HashMap<String, ProvisioningEntityWrapper>();

  public Map<String, ProvisioningGroupWrapper> getTargetGroupIdToProvisioningGroupWrapper() {
    return targetGroupIdToProvisioningGroupWrapper;
  }


  public Map<String, ProvisioningEntityWrapper> getTargetEntityIdToProvisioningEntityWrapper() {
    return targetEntityIdToProvisioningEntityWrapper;
  }


  /**
   * @deprecated this index is no longer maintained; builds a new map on each call from the membership wrappers
   * @return the new map of target group id and target entity id to membership wrapper
   */
  @Deprecated
  public Map<MultiKey, ProvisioningMembershipWrapper> getTargetGroupIdTargetEntityIdToProvisioningMembershipWrapper() {
    Set<ProvisioningMembershipWrapper> provisioningMembershipWrappers = this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningMembershipWrappers();
    int expectedSize = Math.max(provisioningMembershipWrappers.size(), this.groupUuidMemberUuidToProvisioningMembershipWrapper.size());
    Map<MultiKey, ProvisioningMembershipWrapper> result = new HashMap<MultiKey, ProvisioningMembershipWrapper>(hashMapInitialCapacity(expectedSize));
    for (ProvisioningMembershipWrapper provisioningMembershipWrapper : provisioningMembershipWrappers) {
      ProvisioningMembership targetProvisioningMembership = provisioningMembershipWrapper.getTargetProvisioningMembership();
      if (targetProvisioningMembership != null
          && StringUtils.isNotBlank(targetProvisioningMembership.getProvisioningGroupId())
          && StringUtils.isNotBlank(targetProvisioningMembership.getProvisioningEntityId())) {
        result.put(new MultiKey(targetProvisioningMembership.getProvisioningGroupId(), targetProvisioningMembership.getProvisioningEntityId()), provisioningMembershipWrapper);
      }
    }
    for (ProvisioningMembershipWrapper provisioningMembershipWrapper : this.groupUuidMemberUuidToProvisioningMembershipWrapper.values()) {
      ProvisioningMembership targetProvisioningMembership = provisioningMembershipWrapper.getTargetProvisioningMembership();
      if (targetProvisioningMembership != null
          && StringUtils.isNotBlank(targetProvisioningMembership.getProvisioningGroupId())
          && StringUtils.isNotBlank(targetProvisioningMembership.getProvisioningEntityId())) {
        result.put(new MultiKey(targetProvisioningMembership.getProvisioningGroupId(), targetProvisioningMembership.getProvisioningEntityId()), provisioningMembershipWrapper);
      }
    }
    return result;
  }

  private static int hashMapInitialCapacity(int expectedSize) {
    return (int) Math.min(Integer.MAX_VALUE, Math.max(16L, (long) Math.ceil(expectedSize / 0.75d)));
  }

  public boolean isHasIncrementalDataToProcess() {
    
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningGroupWrappers().size() > 0) {
      return true;
    }
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningEntityWrappers().size() > 0) {
      return true;
    }
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningMembershipWrappers().size() > 0) {
      return true;
    }
    
    return false;

  }

  
  public Map<String, ProvisioningGroupWrapper> getGrouperSyncGroupIdToProvisioningGroupWrapper() {
    return grouperSyncGroupIdToProvisioningGroupWrapper;
  }






  
  public Map<String, ProvisioningEntityWrapper> getGrouperSyncMemberIdToProvisioningEntityWrapper() {
    return grouperSyncMemberIdToProvisioningEntityWrapper;
  }






  
  /**
   * build a new map of sync group id and sync member id to membership wrapper from the membership wrappers
   * and the group uuid member uuid index.  this is not kept up to date, call this when you need it.
   * @return the new map
   */
  public Map<MultiKey, ProvisioningMembershipWrapper> getGrouperSyncGroupIdGrouperSyncMemberIdToProvisioningMembershipWrapper() {
    Set<ProvisioningMembershipWrapper> provisioningMembershipWrappers = this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningMembershipWrappers();
    int expectedSize = Math.max(provisioningMembershipWrappers.size(), this.groupUuidMemberUuidToProvisioningMembershipWrapper.size());
    Map<MultiKey, ProvisioningMembershipWrapper> result = new HashMap<MultiKey, ProvisioningMembershipWrapper>(hashMapInitialCapacity(expectedSize));
    for (ProvisioningMembershipWrapper provisioningMembershipWrapper : provisioningMembershipWrappers) {
      if (provisioningMembershipWrapper.getGcGrouperSyncMembership() != null && provisioningMembershipWrapper.getSyncGroupIdSyncMemberId() != null) {
        result.put(provisioningMembershipWrapper.getSyncGroupIdSyncMemberId(), provisioningMembershipWrapper);
      }
    }
    for (ProvisioningMembershipWrapper provisioningMembershipWrapper : this.groupUuidMemberUuidToProvisioningMembershipWrapper.values()) {
      if (provisioningMembershipWrapper.getGcGrouperSyncMembership() != null && provisioningMembershipWrapper.getSyncGroupIdSyncMemberId() != null) {
        result.put(provisioningMembershipWrapper.getSyncGroupIdSyncMemberId(), provisioningMembershipWrapper);
      }
    }
    return result;
  }






  public Map<String, ProvisioningGroupWrapper> getGroupUuidToProvisioningGroupWrapper() {
    return groupUuidToProvisioningGroupWrapper;
  }





  
  public Map<String, ProvisioningEntityWrapper> getMemberUuidToProvisioningEntityWrapper() {
    return memberUuidToProvisioningEntityWrapper;
  }





  
  public Map<MultiKey, ProvisioningMembershipWrapper> getGroupUuidMemberUuidToProvisioningMembershipWrapper() {
    return groupUuidMemberUuidToProvisioningMembershipWrapper;
  }






  
  public GrouperProvisioner getGrouperProvisioner() {
    return grouperProvisioner;
  }
  
  public void setGrouperProvisioner(GrouperProvisioner grouperProvisioner) {
    this.grouperProvisioner = grouperProvisioner;
  }

  

}
