package edu.internet2.middleware.grouper.app.provisioning;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncErrorCode;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncGroup;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMember;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;

public class GrouperProvisioningCompare {

  /**
   * convert an attribute value to lower case if case insensitive
   * @param attributeName
   * @param attributeValue
   * @return
   */
  public String attributeValueForCompareEntity(String attributeName, Object attributeValue) {
    if (attributeValue == null) {
      return null;
    }
    String attributeValueString = GrouperUtil.stringValue(attributeValue);
    GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner()
        .retrieveGrouperProvisioningConfiguration().getTargetEntityAttributeNameToConfig().get(attributeName);
    if (grouperProvisioningConfigurationAttribute != null && !grouperProvisioningConfigurationAttribute.isCaseSensitiveCompare()) {
      return attributeValueString.toLowerCase();
    }
    return attributeValueString;
  }
  
  /**
   * convert an attribute value to lower case if case insensitive
   * @param attributeName
   * @param attributeValue
   * @return
   */
  public String attributeValueForCompareGroup(String attributeName, Object attributeValue) {
    if (attributeValue == null) {
      return null;
    }
    String attributeValueString = GrouperUtil.stringValue(attributeValue);
    GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner()
        .retrieveGrouperProvisioningConfiguration().getTargetGroupAttributeNameToConfig().get(attributeName);
    if (grouperProvisioningConfigurationAttribute != null && !grouperProvisioningConfigurationAttribute.isCaseSensitiveCompare()) {
      return attributeValueString.toLowerCase();
    }
    return attributeValueString;
  }
  
  public boolean isCaseSensitiveCompare(String attributeName, ProvisioningUpdatable provisioningUpdatable) {
    GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute = null;
    
    if (provisioningUpdatable instanceof ProvisioningEntity) {
      grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetEntityAttributeNameToConfig().get(attributeName);
    } else if (provisioningUpdatable instanceof ProvisioningGroup) {
      grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetGroupAttributeNameToConfig().get(attributeName);
    } else if (provisioningUpdatable instanceof ProvisioningMembership) {
      grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetMembershipAttributeNameToConfig().get(attributeName);
    }
    
    if (grouperProvisioningConfigurationAttribute != null) {
      return grouperProvisioningConfigurationAttribute.isCaseSensitiveCompare();
    }
    
    // default true
    return true;
  }
  
  private GrouperProvisioner grouperProvisioner = null;

  private int membershipAddCount = 0;
  
  private Map<String, Integer> groupUuidToMembershipDeleteCount = new HashMap<String, Integer>();
  
  public Map<String, Integer> getGroupUuidToMembershipDeleteCount() {
    return groupUuidToMembershipDeleteCount;
  }

  private Map<String, Integer> groupUuidToMembershipAddCount = new HashMap<String, Integer>();
  
  public Map<String, Integer> getGroupUuidToMembershipAddCount() {
    return groupUuidToMembershipAddCount;
  }


  public int getMembershipAddCount() {
    return membershipAddCount;
  }

  /**
   * group uuids to delete
   */
  private Set<String> groupUuidsToDelete = new HashSet<String>();


  /**
   * group uuids to delete
   * @return
   */
  public Set<String> getGroupUuidsToDelete() {
    return groupUuidsToDelete;
  }

  private int membershipDeleteCount = 0;


  public int getMembershipDeleteCount() {
    return membershipDeleteCount;
  }

  
  public GrouperProvisioner getGrouperProvisioner() {
    return grouperProvisioner;
  }

  
  public void setGrouperProvisioner(GrouperProvisioner grouperProvisioner) {
    this.grouperProvisioner = grouperProvisioner;
  }


  public void addProvisioningUpdatableToUpdateIfNotThere(List provisioningUpdatablesToUpdate, 
      ProvisioningUpdatable grouperProvisioningUpdatable) {
    // if there is nothing in the update list or this object is not last in there, then add it
    if (GrouperUtil.length(provisioningUpdatablesToUpdate) == 0 || 
        provisioningUpdatablesToUpdate.get(provisioningUpdatablesToUpdate.size()-1) != grouperProvisioningUpdatable) {
      provisioningUpdatablesToUpdate.add(grouperProvisioningUpdatable);
    }
    
  }


  public ProvisioningObjectChangeAction attributeChangeType(Object old, Object theNew) {
    if (old == null) return ProvisioningObjectChangeAction.insert;
    if (theNew == null) return ProvisioningObjectChangeAction.delete;
    return ProvisioningObjectChangeAction.update;
  }


  public boolean attributeValueEquals(String attributeName, Object first, Object second, ProvisioningUpdatable grouperTargetUpdatable) {
    
    // update
    Collection<Object> firstCollection = null;
    if (first != null) {
      if (first instanceof Collection) {
        firstCollection = (Collection)first;
      }
    }
    Collection<Object> secondCollection = null;
    if (second != null) {
      if (second instanceof Collection) {
        secondCollection = (Collection)second;
      }
    }
  
    if (firstCollection != null || secondCollection != null) {
      if (firstCollection == null) {
        firstCollection = new HashSet<Object>();
        if (first != null) {
          firstCollection.add(first);
        }
      }
      if (secondCollection == null) {
        secondCollection = new HashSet<Object>();
        if (second != null) {
          secondCollection.add(second);
        }
      }
      
    }
  
    // scalar
    if (firstCollection == null && secondCollection == null) {
      if (first instanceof String && second instanceof String && !isCaseSensitiveCompare(attributeName, grouperTargetUpdatable)) {
        return GrouperUtil.equalsIgnoreCase((String)first, (String)second);
      }
      return GrouperUtil.equals(first, second);
    }
  
      
    if (GrouperUtil.length(firstCollection) == 0 && GrouperUtil.length(secondCollection) == 0) {
      return true;
    }
      
    Collection intersection = CollectionUtils.intersection(firstCollection, secondCollection);
    
    if (GrouperUtil.length(firstCollection) == intersection.size() && GrouperUtil.length(secondCollection) == intersection.size()) {
      return true;
    }
      
    return false;
      
  }



  public void compareAttributesForDelete(ProvisioningUpdatable provisioningUpdatableToDelete) {
    
    boolean membershipAttribute = false;
    
    GrouperProvisioningBehaviorMembershipType grouperProvisioningBehaviorMembershipType = 
        this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType();
    String attributeNameForMemberships = null;
    
    if (grouperProvisioningBehaviorMembershipType != GrouperProvisioningBehaviorMembershipType.membershipObjects) {
      
      if (grouperProvisioningBehaviorMembershipType == GrouperProvisioningBehaviorMembershipType.groupAttributes
          && provisioningUpdatableToDelete instanceof ProvisioningGroup) {
        membershipAttribute = true;
      }
      if (grouperProvisioningBehaviorMembershipType == GrouperProvisioningBehaviorMembershipType.entityAttributes
          && provisioningUpdatableToDelete instanceof ProvisioningEntity) {
        membershipAttribute = true;
      }
      if (membershipAttribute) {
        attributeNameForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
      }
    }

    for (String attributeName : GrouperUtil.nonNull(GrouperUtil.nonNull(provisioningUpdatableToDelete.internal_retrieveAttributeNameToIndex()).keySet())) {

      ProvisioningAttribute provisioningAttribute = provisioningUpdatableToDelete.retrieveProvisioningAttribute(attributeName);
      Object grouperValue = provisioningAttribute == null ? null : provisioningAttribute.getValue();
  
      if (GrouperUtil.isArrayOrCollection(grouperValue)) {
        if (grouperValue instanceof Collection) {
          for (Object value : (Collection)grouperValue) {
            if (membershipAttribute && StringUtils.equals(attributeNameForMemberships, attributeName)) {
              this.membershipDeleteCount++;
              countDeleteMembershipObjectCount(provisioningAttribute, value);

            }
            provisioningUpdatableToDelete.addInternal_objectChange(
                new ProvisioningObjectChange(attributeName, 
                    ProvisioningObjectChangeAction.delete, value, null)
                );
          }
        } else {
          throw new RuntimeException("Arrays not supported");
        }
      } else {
        // just a scalar
        ProvisioningObjectChange provisioningObjectChange = new ProvisioningObjectChange(attributeName, 
            ProvisioningObjectChangeAction.delete, grouperValue, null);
        provisioningUpdatableToDelete.addInternal_objectChange(provisioningObjectChange);
        
      }
    }
  }


  private void countDeleteMembershipObjectCount(ProvisioningAttribute provisioningAttribute, Object value) {
    
    if (provisioningAttribute == null) {
      return;
    }
      
    Map<Object, ProvisioningMembershipWrapper> valueToProvisioningMembershipWrapper = 
        provisioningAttribute.getValueToProvisioningMembershipWrapper();

    if (valueToProvisioningMembershipWrapper != null) {
      ProvisioningMembershipWrapper provisioningMembershipWrapper = valueToProvisioningMembershipWrapper.get(value);
      if (provisioningMembershipWrapper == null) {
        return;
      }
      countDeleteMembershipObjectCount(provisioningMembershipWrapper.getGrouperProvisioningMembership());
    }
  }


  public void compareAttributesForInsert(ProvisioningUpdatable provisioningUpdatableToInsert) {
    
    boolean membershipAttribute = false;
    
    GrouperProvisioningBehaviorMembershipType grouperProvisioningBehaviorMembershipType = 
        this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType();
    String attributeNameForMemberships = null;
    
    if (grouperProvisioningBehaviorMembershipType != GrouperProvisioningBehaviorMembershipType.membershipObjects) {
      
      if (grouperProvisioningBehaviorMembershipType == GrouperProvisioningBehaviorMembershipType.groupAttributes
          && provisioningUpdatableToInsert instanceof ProvisioningGroup) {
        membershipAttribute = true;
      }
      if (grouperProvisioningBehaviorMembershipType == GrouperProvisioningBehaviorMembershipType.entityAttributes
          && provisioningUpdatableToInsert instanceof ProvisioningEntity) {
        membershipAttribute = true;
      }
      if (membershipAttribute) {
        attributeNameForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
      }
    }

    for (String attributeName : GrouperUtil.nonNull(GrouperUtil.nonNull(provisioningUpdatableToInsert.internal_retrieveAttributeNameToIndex()).keySet())) {
      if (!provisioningUpdatableToInsert.canInsertAttribute(attributeName)) {
        continue;
      }
      ProvisioningAttribute provisioningAttribute = provisioningUpdatableToInsert.retrieveProvisioningAttribute(attributeName);

      Object grouperValue = provisioningAttribute == null ? null : provisioningAttribute.getValue();
  
      if (GrouperUtil.isArrayOrCollection(grouperValue)) {
        if (grouperValue instanceof Collection) {
          for (Object value : (Collection)grouperValue) {
            
            if (shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(provisioningUpdatableToInsert, provisioningAttribute, value)) {
              GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "unresolvableIgnoreMembership", 1);
              continue;
            }
            
            provisioningUpdatableToInsert.addInternal_objectChange(
                new ProvisioningObjectChange(attributeName, 
                    ProvisioningObjectChangeAction.insert, null, value)
                );
            if (membershipAttribute && StringUtils.equals(attributeNameForMemberships, attributeName)) {
              this.membershipAddCount++;
              countAddMembershipObjectCount(provisioningAttribute, value);
            }
          }
        } else {
          throw new RuntimeException("Arrays not supported");
        }
      } else {
        // just a scalar
        if (shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(provisioningUpdatableToInsert, provisioningAttribute, grouperValue)) {
          GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "unresolvableIgnoreMembership", 1);
          continue;
        }
        
        ProvisioningObjectChange provisioningObjectChange = new ProvisioningObjectChange(attributeName, 
            ProvisioningObjectChangeAction.insert, null, grouperValue);
        provisioningUpdatableToInsert.addInternal_objectChange(provisioningObjectChange);
        
      }
    }
  }


  public void compareAttributesForUpdate(
      List provisioningUpdatablesToUpdate,
      Map<String, ProvisioningAttribute> grouperTargetAttributes,
      Map<String, ProvisioningAttribute> targetProvisioningAttributes,
      ProvisioningUpdatable grouperProvisioningUpdatable,
      ProvisioningUpdatable targetProvisioningUpdatable) {
    
    ProvisioningUpdatableWrapper provisioningUpdatableWrapper = grouperProvisioningUpdatable == null ? null : grouperProvisioningUpdatable.getProvisioningWrapper();
    if (provisioningUpdatableWrapper == null) {
      provisioningUpdatableWrapper = targetProvisioningUpdatable == null ? null : targetProvisioningUpdatable.getProvisioningWrapper();
    }
    if (provisioningUpdatableWrapper == null) {
      return;
    }
    
    boolean recalcObject = provisioningUpdatableWrapper.getProvisioningState().isRecalcObject();
    boolean recalcObjectMemberships = provisioningUpdatableWrapper.getProvisioningState().isRecalcObjectMemberships();
    
    grouperTargetAttributes = GrouperUtil.nonNull(grouperTargetAttributes);
    targetProvisioningAttributes = GrouperUtil.nonNull(targetProvisioningAttributes);
    
    Map<String, ProvisioningAttribute> attributes = grouperProvisioningUpdatable != null ? grouperTargetAttributes : targetProvisioningAttributes;
    
    for (String attributeName: attributes.keySet()) {
      ProvisioningAttribute targetAttribute = null;
      ProvisioningAttribute grouperAttribute = null;
      ProvisioningGroupWrapper provisioningGroupWrapper = null;
      ProvisioningEntityWrapper provisioningEntityWrapper = null;
      try {
        targetAttribute = targetProvisioningAttributes.get(attributeName);
        grouperAttribute = grouperTargetAttributes.get(attributeName);
        
        if (grouperProvisioningUpdatable instanceof ProvisioningGroup) {
          provisioningGroupWrapper = ((ProvisioningGroup)grouperProvisioningUpdatable).getProvisioningGroupWrapper();
        }
        if (provisioningGroupWrapper == null && targetProvisioningUpdatable instanceof ProvisioningGroup) {
          provisioningGroupWrapper = ((ProvisioningGroup)targetProvisioningUpdatable).getProvisioningGroupWrapper();
        }
        if (grouperProvisioningUpdatable instanceof ProvisioningEntity) {
          provisioningEntityWrapper = ((ProvisioningEntity)grouperProvisioningUpdatable).getProvisioningEntityWrapper();
        }
        if (provisioningEntityWrapper == null && targetProvisioningUpdatable instanceof ProvisioningEntity) {
          provisioningEntityWrapper = ((ProvisioningEntity)targetProvisioningUpdatable).getProvisioningEntityWrapper();
        }
        if (grouperProvisioningUpdatable != null) {
          compareAttributeForUpdateValue(grouperProvisioningUpdatable, grouperAttribute, targetProvisioningUpdatable, targetAttribute, attributeName, recalcObject);
        }
        compareAttributeForUpdateValueMembershipOnly(grouperProvisioningUpdatable, grouperAttribute, targetProvisioningUpdatable, targetAttribute, attributeName, recalcObjectMemberships);
      } catch (RuntimeException e) {
        if (provisioningGroupWrapper != null) {
          this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignGroupError(provisioningGroupWrapper, GcGrouperSyncErrorCode.ERR, 
              "attributeName: " + attributeName + ", targetValue: " + targetAttribute + ", grouperValue: " + grouperAttribute + ", group: " + provisioningGroupWrapper.toStringForErrorVerbose() + ", " + GrouperUtil.exceptionTruncate(GrouperUtil.getFullStackTrace(e)));
        } else if (provisioningEntityWrapper != null) {
          this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignEntityError(provisioningEntityWrapper, GcGrouperSyncErrorCode.ERR, 
              "attributeName: " + attributeName + ", targetValue: " + targetAttribute + ", grouperValue: " + grouperAttribute + ", entity: " + provisioningEntityWrapper.toStringForErrorVerbose() + ", " + GrouperUtil.exceptionTruncate(GrouperUtil.getFullStackTrace(e)));
        } else {
          throw e;
        }
      }
    }
    if (grouperProvisioningUpdatable != null && GrouperUtil.length(grouperProvisioningUpdatable.getInternal_objectChanges()) > 0) {
      addProvisioningUpdatableToUpdateIfNotThere(provisioningUpdatablesToUpdate, 
          grouperProvisioningUpdatable);
    } else if (targetProvisioningUpdatable != null && GrouperUtil.length(targetProvisioningUpdatable.getInternal_objectChanges()) > 0) {
      addProvisioningUpdatableToUpdateIfNotThere(provisioningUpdatablesToUpdate, 
          targetProvisioningUpdatable);
    }
  }
  
  private boolean shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(ProvisioningUpdatable grouperProvisioningUpdatable, ProvisioningAttribute grouperAttribute, Object value) {
    if (this.grouperProvisioner.retrieveGrouperProvisioningConfiguration().isUnresolvableSubjectsInsert()) {
      return false;
    }
    
    // membership
    if (grouperProvisioningUpdatable instanceof ProvisioningMembership) {
      ProvisioningMembership provisioningMembership = (ProvisioningMembership)grouperProvisioningUpdatable;

      ProvisioningMembershipWrapper provisioningMembershipWrapper = provisioningMembership.getProvisioningMembershipWrapper();;

      if (provisioningMembershipWrapper == null) {
        return false;
      }
      
      ProvisioningMembership grouperProvisioningMembership = provisioningMembershipWrapper.getGrouperProvisioningMembership();
      
      if (grouperProvisioningMembership == null) {
        return false;
      }
      
      ProvisioningEntity provisioningEntity = grouperProvisioningMembership.getProvisioningEntity();
      
      if (provisioningEntity == null || provisioningEntity.getSubjectResolutionResolvable() == null) {
        return false;
      }
      
      return !provisioningEntity.getSubjectResolutionResolvable();
    }
    
    if (grouperAttribute == null) {
      // would this ever be null?
      return false;
    }
    
    String attributeForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();

    if (!StringUtils.equals(attributeForMemberships, grouperAttribute.getName())) {
      return false;
    }

    // entity
    if (grouperProvisioningUpdatable instanceof ProvisioningEntity) {
      ProvisioningEntity provisioningEntity = (ProvisioningEntity)grouperProvisioningUpdatable;

      ProvisioningEntityWrapper provisioningEntityWrapper = provisioningEntity.getProvisioningEntityWrapper();
      
      if (provisioningEntityWrapper == null) {
        return false;
      }
      
      ProvisioningEntity grouperProvisioningEntity = provisioningEntityWrapper.getGrouperProvisioningEntity();
      
      if (grouperProvisioningEntity != null && grouperProvisioningEntity.getSubjectResolutionResolvable() != null) {
        return !grouperProvisioningEntity.getSubjectResolutionResolvable();
      }
    }

    // group
    ProvisioningMembershipWrapper provisioningMembershipWrapper = null;
    
    Map<Object, ProvisioningMembershipWrapper> valueToProvisioningMembershipWrapper = grouperAttribute.getValueToProvisioningMembershipWrapper();
    if (valueToProvisioningMembershipWrapper != null) {
      provisioningMembershipWrapper = valueToProvisioningMembershipWrapper.get(value);
    }

    if (provisioningMembershipWrapper == null) {
      return false;
    }
    
    ProvisioningMembership provisioningMembership = provisioningMembershipWrapper.getGrouperProvisioningMembership();
    
    if (provisioningMembership == null) {
      return false;
    }
    
    ProvisioningEntity provisioningEntity = provisioningMembership.getProvisioningEntity();
    
    if (provisioningEntity == null || provisioningEntity.getSubjectResolutionResolvable() == null) {
      return false;
    }
    
    return !provisioningEntity.getSubjectResolutionResolvable();
  }
  
  /**
   * GRP-7664: membership attribute values for memberships which are in grouper, but which were not translated since the other side 
   * (entity for group attributes, group for entity attributes) has a match error.  The key is the wrapper of the object which has 
   * the membership attribute, the value is the set of membership values (lower case if not case sensitive).  Null if not computed yet
   */
  private Map<Object, Set<Object>> matchErrorMembershipValues = null;

  /**
   * GRP-7664: see if a membership attribute value in the target is for a membership which is still in grouper, but which was not 
   * translated since the entity (group attributes) or group (entity attributes) has a match error.  That value should not be deleted
   * @param provisioningUpdatable is the group or entity which has the membership attribute
   * @param grouperProvisioningConfigurationAttribute is the membership attribute
   * @param targetValue is one value in the target
   * @return true if the value should be left alone
   */
  private boolean isMembershipValueWithMatchError(ProvisioningUpdatable provisioningUpdatable, 
      GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute, Object targetValue) {
    
    if (this.matchErrorMembershipValues == null) {
      this.matchErrorMembershipValues = collectMatchErrorMembershipValues(grouperProvisioningConfigurationAttribute);
    }
    if (this.matchErrorMembershipValues.size() == 0) {
      return false;
    }
    Object wrapper = null;
    if (provisioningUpdatable instanceof ProvisioningGroup) {
      wrapper = ((ProvisioningGroup)provisioningUpdatable).getProvisioningGroupWrapper();
    } else if (provisioningUpdatable instanceof ProvisioningEntity) {
      wrapper = ((ProvisioningEntity)provisioningUpdatable).getProvisioningEntityWrapper();
    }
    Set<Object> values = this.matchErrorMembershipValues.get(wrapper);
    return values != null && values.contains(membershipValueLowerIfNeeded(grouperProvisioningConfigurationAttribute, targetValue));
  }

  /**
   * @param grouperProvisioningConfigurationAttribute is the membership attribute
   * @param value
   * @return the value in lower case if it is a string and the attribute is not case sensitive
   */
  private static Object membershipValueLowerIfNeeded(GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute, Object value) {
    if (value instanceof String && !grouperProvisioningConfigurationAttribute.isCaseSensitiveCompare()) {
      return ((String)value).toLowerCase();
    }
    return value;
  }

  /**
   * @param grouperProvisioningConfigurationAttribute is the membership attribute
   * @return the map, see matchErrorMembershipValues
   */
  private Map<Object, Set<Object>> collectMatchErrorMembershipValues(GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute) {
    
    Map<Object, Set<Object>> result = new HashMap<Object, Set<Object>>();
    
    GrouperProvisioningBehaviorMembershipType membershipType = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType();
    boolean groupAttributes = membershipType == GrouperProvisioningBehaviorMembershipType.groupAttributes;
    if (!groupAttributes && membershipType != GrouperProvisioningBehaviorMembershipType.entityAttributes) {
      return result;
    }
    String valueField = groupAttributes ? this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupMembershipAttributeValue()
        : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntityMembershipAttributeValue();
    if (StringUtils.isBlank(valueField)) {
      return result;
    }
    
    for (ProvisioningMembershipWrapper provisioningMembershipWrapper : GrouperUtil.nonNull(
        this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningMembershipWrappers())) {
      
      // if the membership is not in grouper anymore then it is ok to delete it
      if (provisioningMembershipWrapper.getGrouperProvisioningMembership() == null 
          || provisioningMembershipWrapper.getProvisioningStateMembership().isDelete()) {
        continue;
      }
      ProvisioningGroupWrapper provisioningGroupWrapper = provisioningMembershipWrapper.getProvisioningGroupWrapper();
      ProvisioningEntityWrapper provisioningEntityWrapper = provisioningMembershipWrapper.getProvisioningEntityWrapper();
      if (provisioningGroupWrapper == null || provisioningEntityWrapper == null) {
        continue;
      }
      
      // the sync object has the error if it is from a previous run and the object is not looked up in this one (e.g. incremental)
      Object value = null;
      if (groupAttributes) {
        GcGrouperSyncMember gcGrouperSyncMember = provisioningEntityWrapper.getGcGrouperSyncMember();
        if (provisioningEntityWrapper.getErrorCode() != GcGrouperSyncErrorCode.MAT 
            && (gcGrouperSyncMember == null || gcGrouperSyncMember.getErrorCode() != GcGrouperSyncErrorCode.MAT)) {
          continue;
        }
        value = this.getGrouperProvisioner().retrieveGrouperProvisioningTranslator().translateFromGrouperProvisioningEntityField(provisioningEntityWrapper, valueField);
      } else {
        GcGrouperSyncGroup gcGrouperSyncGroup = provisioningGroupWrapper.getGcGrouperSyncGroup();
        if (provisioningGroupWrapper.getErrorCode() != GcGrouperSyncErrorCode.MAT 
            && (gcGrouperSyncGroup == null || gcGrouperSyncGroup.getErrorCode() != GcGrouperSyncErrorCode.MAT)) {
          continue;
        }
        value = this.getGrouperProvisioner().retrieveGrouperProvisioningTranslator().translateFromGrouperProvisioningGroupField(provisioningGroupWrapper, valueField);
      }
      if (GrouperUtil.isBlank(value)) {
        continue;
      }
      GrouperProvisioningConfigurationAttributeValueType valueType = grouperProvisioningConfigurationAttribute.getValueType();
      if (valueType != null && !valueType.correctTypeNonSet(value)) {
        value = valueType.convert(value);
      }
      
      Object wrapper = groupAttributes ? provisioningGroupWrapper : provisioningEntityWrapper;
      Set<Object> values = result.get(wrapper);
      if (values == null) {
        values = new HashSet<Object>();
        result.put(wrapper, values);
      }
      values.add(membershipValueLowerIfNeeded(grouperProvisioningConfigurationAttribute, value));
    }
    return result;
  }

  public void compareAttributeForUpdateValueMembershipOnly(ProvisioningUpdatable grouperProvisioningUpdatable, ProvisioningAttribute grouperAttribute, 
      ProvisioningUpdatable targetProvisioningUpdatable, ProvisioningAttribute targetAttribute, String attributeName, 
      boolean recalcProvisioningUpdateable) {
    
    String attributeForMemberships = null;

    ProvisioningUpdatable provisioningUpdatableForDeleteOnly = grouperProvisioningUpdatable != null ? grouperProvisioningUpdatable : targetProvisioningUpdatable;
    
    int unresolvableIgnore = 0;
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != null) {
      switch (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType()) {
        case membershipObjects:
          // if there are only keys to compare, we don't update, just insert and delete
          if (
            StringUtils.equals(attributeName, this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getMembershipEntityMatchingIdAttribute())
            || StringUtils.equals(attributeName, this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getMembershipGroupMatchingIdAttribute())
          ) {
            return;
          }

          // don't need to compare non-key attributes only if we can't update
          if (!this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isUpdateMemberships()) {
            return;
          }
        case entityAttributes:
          
          attributeForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
          if ((grouperProvisioningUpdatable instanceof ProvisioningEntity || targetProvisioningUpdatable instanceof ProvisioningEntity) && StringUtils.equals(attributeForMemberships,  attributeName)) {
            break;
          }
          // otherwise ignore
          return;
          
        case groupAttributes:
    
          attributeForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
          if ((grouperProvisioningUpdatable instanceof ProvisioningGroup || targetProvisioningUpdatable instanceof ProvisioningGroup) && StringUtils.equals(attributeForMemberships,  attributeName)) {
            break;
          }
          // otherwise ignore
          return;
          
        default:
          throw new RuntimeException("Not expecting membership type");
      }
    }
    // not syncing memberships?
    if (StringUtils.isBlank(attributeForMemberships)) {
      return;
    }
    if (!recalcProvisioningUpdateable) {
      
      if (grouperProvisioningUpdatable == null || grouperAttribute == null) {
        return;
      }
      for (Object value : GrouperUtil.nonNull(grouperAttribute.getValueToProvisioningMembershipWrapper()).keySet()) {
        ProvisioningMembershipWrapper provisioningMembershipWrapper = grouperAttribute.getValueToProvisioningMembershipWrapper().get(value);
        if (!provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject()) {
          
          boolean isDelete = provisioningMembershipWrapper.getGrouperProvisioningMembership() == null || provisioningMembershipWrapper.getProvisioningStateMembership().isDelete();
          boolean isInsert = !isDelete && provisioningMembershipWrapper.getGrouperProvisioningMembership() != null && !provisioningMembershipWrapper.getProvisioningStateMembership().isDelete()
              && provisioningMembershipWrapper.getProvisioningStateMembership().isExistInGrouper();
          
          if (isDelete) {
            if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteMembership(provisioningMembershipWrapper)) {
              this.membershipDeleteCount++;
              countDeleteMembershipObjectCount(provisioningMembershipWrapper.getGrouperProvisioningMembership());

              grouperProvisioningUpdatable.addInternal_objectChange(
                new ProvisioningObjectChange(attributeForMemberships, 
                    ProvisioningObjectChangeAction.delete, value, null)
              );
            }
          }
          if (isInsert) {
            boolean shouldSkipMembershipAttributeInsertDueToUnresolvableSubject = shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(grouperProvisioningUpdatable, grouperAttribute, value);
            if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isInsertMemberships() && 
                !shouldSkipMembershipAttributeInsertDueToUnresolvableSubject) {
              if (compareAttributeForUpdateValueMembershipOnlyDeleteBeforeAdd(grouperProvisioningUpdatable, grouperAttribute, value)) {
                this.membershipAddCount++;
                countAddMembershipObjectCount(provisioningMembershipWrapper.getGrouperProvisioningMembership());
                grouperProvisioningUpdatable.addInternal_objectChange(
                  new ProvisioningObjectChange(attributeForMemberships, 
                      ProvisioningObjectChangeAction.insert, null, value)
                );
              }
            } else if (shouldSkipMembershipAttributeInsertDueToUnresolvableSubject) {
              GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "unresolvableIgnoreMembership", 1);
            }
          }          
        }
      }
    }
    // if we're doing an update for an incremental and it's not a recalc, then skip this because we are only doing memberships above
    if (grouperProvisioningUpdatable instanceof ProvisioningGroup && ((ProvisioningGroup)grouperProvisioningUpdatable).getProvisioningGroupWrapper().getTargetProvisioningGroup() == null ) {
      return;
    }
    
    if (grouperProvisioningUpdatable instanceof ProvisioningEntity && ((ProvisioningEntity)grouperProvisioningUpdatable).getProvisioningEntityWrapper().getTargetProvisioningEntity() == null ) {
      return;
    }
          
    Object grouperValue = grouperAttribute == null ? null : grouperAttribute.getValue();
    Object targetValue = targetAttribute == null ? null : targetAttribute.getValue();

    if (targetAttribute == null) {
      if (grouperProvisioningUpdatable == null) {
        return;
      }
      if (grouperProvisioningUpdatable.canInsertAttribute(attributeName)) {
        if (GrouperUtil.isArrayOrCollection(grouperValue)) {
          if (grouperValue instanceof Collection) {
            for (Object value : (Collection)grouperValue) {
              if (grouperAttribute.getValueToProvisioningMembershipWrapper() == null) {
                continue;
              }
              ProvisioningMembershipWrapper provisioningMembershipWrapper = grouperAttribute.getValueToProvisioningMembershipWrapper().get(value);
              if (recalcProvisioningUpdateable || provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject()) {
                value = filterDeletedMemberships(grouperAttribute, value);
                value = filterMembershipsNotInGrouper(grouperAttribute, value);
                if (value == null) {
                  continue;
                }
                
                if (filterNonRecalcMemberships(grouperAttribute, value, recalcProvisioningUpdateable)) {
                  continue;
                }
                
                if (shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(grouperProvisioningUpdatable, grouperAttribute, value)) {
                  GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "unresolvableIgnoreMembership", 1);
                  continue;
                }
                
                if (compareAttributeForUpdateValueMembershipOnlyDeleteBeforeAdd(grouperProvisioningUpdatable, grouperAttribute, value)) {

                  grouperProvisioningUpdatable.addInternal_objectChange(
                      new ProvisioningObjectChange(attributeName, 
                          ProvisioningObjectChangeAction.insert, null, value)
                      );
                }
              }
            }
          } else {
            throw new RuntimeException("Arrays not supported");
          }
        } else {
          ProvisioningMembershipWrapper provisioningMembershipWrapper = null;
          if (grouperAttribute != null) {
            provisioningMembershipWrapper = GrouperUtil.nonNull(grouperAttribute.getValueToProvisioningMembershipWrapper()).get(grouperValue);
          }
          if (recalcProvisioningUpdateable || (provisioningMembershipWrapper != null && provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject())) {
            // just a scalar
            grouperValue = filterDeletedMemberships(grouperAttribute, grouperValue);
            grouperValue = filterMembershipsNotInGrouper(grouperAttribute, grouperValue);

            if (grouperValue != null && !shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(grouperProvisioningUpdatable, grouperAttribute, grouperValue)) {

              if (compareAttributeForUpdateValueMembershipOnlyDeleteBeforeAdd(grouperProvisioningUpdatable, grouperAttribute, grouperValue)) {

                grouperProvisioningUpdatable.addInternal_objectChange(
                    new ProvisioningObjectChange(attributeName, 
                        ProvisioningObjectChangeAction.insert, null, grouperValue)
                    );
              }
            } else {
              GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "unresolvableIgnoreMembership", 1);
            }
          }
          
        }
      }
    } else {

      GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute = null;
      if (grouperProvisioningUpdatable instanceof ProvisioningGroup || targetProvisioningUpdatable instanceof ProvisioningGroup) {
        grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetGroupAttributeNameToConfig().get(attributeForMemberships);
      } else if (grouperProvisioningUpdatable instanceof ProvisioningEntity || targetProvisioningUpdatable instanceof ProvisioningEntity) {
        grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetEntityAttributeNameToConfig().get(attributeForMemberships);
      }

      boolean multiValued = grouperProvisioningConfigurationAttribute.isMultiValued();
      
      // update
      Collection<Object> targetCollection = null;
      Collection<Object> grouperCollection = null;
      
      // scalar
      if (!multiValued) {
        if (targetValue != null && grouperValue == null 
            && isMembershipValueWithMatchError(provisioningUpdatableForDeleteOnly, grouperProvisioningConfigurationAttribute, targetValue)) {
          GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "membershipDeleteSkipsDueToMatchError", 1);
          return;
        }
        if (grouperValue != null) {
          grouperValue = filterDeletedMemberships(grouperAttribute, grouperValue);
          grouperValue = filterMembershipsNotInGrouper(grouperAttribute, grouperValue);

          if (filterNonRecalcMemberships(grouperAttribute, grouperValue, recalcProvisioningUpdateable)) {
            grouperValue = null;
          }

        }
        
        //see if grouper needs a default
        if (grouperValue == null && !StringUtils.isBlank(grouperProvisioningConfigurationAttribute.getDefaultValue())) {
            
          String defaultMassagedValue = grouperProvisioningConfigurationAttribute.getDefaultValue();
          if (StringUtils.equals(grouperProvisioningConfigurationAttribute.getDefaultValue(), "<emptyString>")) {
            defaultMassagedValue = "";
          }
          
          grouperValue = grouperProvisioningConfigurationAttribute.getValueType().convert(defaultMassagedValue);
        }
        if (!attributeValueEquals(attributeName, grouperValue, targetValue, grouperProvisioningUpdatable != null ? grouperProvisioningUpdatable : targetProvisioningUpdatable)) {
          if (provisioningUpdatableForDeleteOnly.canUpdateAttribute(attributeName)) {

            ProvisioningMembershipWrapper provisioningMembershipWrapper = null;
            if (grouperAttribute != null) {
              provisioningMembershipWrapper = GrouperUtil.nonNull(grouperAttribute.getValueToProvisioningMembershipWrapper()).get(grouperValue);
            }
            if (recalcProvisioningUpdateable || (provisioningMembershipWrapper != null && provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject())) {
              
              if (shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(provisioningUpdatableForDeleteOnly, grouperAttribute, grouperValue)) {
                if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteMembership(provisioningMembershipWrapper)) {
                  GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "unresolvableDeleteMembership", 1);
                  provisioningUpdatableForDeleteOnly.addInternal_objectChange(
                      new ProvisioningObjectChange(attributeName, 
                          ProvisioningObjectChangeAction.delete, targetValue, null)
                      );
                }
              } else {
                provisioningUpdatableForDeleteOnly.addInternal_objectChange(
                    new ProvisioningObjectChange(attributeName, 
                        ProvisioningObjectChangeAction.update, targetValue, grouperValue)
                    );
              }
            }
          }
        }
        return;
      }
      // multi-valued
      
      if (targetValue instanceof Collection) {
        targetCollection = (Collection)targetValue;
      } else if (targetCollection == null) {
        targetCollection = new HashSet<>();
        if (targetValue != null) {
          targetCollection.add(targetValue);
        }
      }
      if (grouperValue instanceof Collection) {
        grouperCollection = new HashSet<Object>((Collection)grouperValue);
      } else if (grouperCollection == null) {
        grouperCollection = new HashSet<>();
        if (grouperValue != null) {
          grouperCollection.add(grouperValue);
        }
      }

      if (GrouperUtil.length(grouperCollection) > 0) {
        Iterator<Object> iterator = grouperCollection.iterator();
        while (iterator.hasNext()) {
          Object value = iterator.next();
          value = filterDeletedMemberships(grouperAttribute, value);
          value = filterMembershipsNotInGrouper(grouperAttribute, value);
          
          if (filterNonRecalcMemberships(grouperAttribute, value, recalcProvisioningUpdateable)) {
            continue;
          }
          
          if (value == null) {
            iterator.remove();
          }
        }
      }
      if (GrouperUtil.length(grouperCollection) == 0 && !StringUtils.isBlank(grouperProvisioningConfigurationAttribute.getDefaultValue())) {
        
        String defaultMassagedValue = grouperProvisioningConfigurationAttribute.getDefaultValue();
        if (StringUtils.equals(grouperProvisioningConfigurationAttribute.getDefaultValue(), "<emptyString>")) {
          defaultMassagedValue = "";
        }
        
        grouperCollection.add(grouperProvisioningConfigurationAttribute.getValueType().convert(defaultMassagedValue));
        
      }
      

      Collection inserts = new HashSet<Object>(grouperCollection);
      removeAllWithCaseSensitivityCheck(attributeName, inserts, targetCollection, provisioningUpdatableForDeleteOnly);
      if (grouperProvisioningUpdatable != null && grouperProvisioningUpdatable.canInsertAttribute(attributeName)) {
        for (Object insertValue : inserts) {

          ProvisioningMembershipWrapper provisioningMembershipWrapper = null;
          if (grouperAttribute != null) {
            provisioningMembershipWrapper = GrouperUtil.nonNull(grouperAttribute.getValueToProvisioningMembershipWrapper()).get(insertValue);
          }
          if (recalcProvisioningUpdateable || (provisioningMembershipWrapper != null && provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject())) {
            if (!shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(grouperProvisioningUpdatable, grouperAttribute, insertValue)) {
              
              if (compareAttributeForUpdateValueMembershipOnlyDeleteBeforeAdd(grouperProvisioningUpdatable, grouperAttribute, insertValue)) {

                grouperProvisioningUpdatable.addInternal_objectChange(
                    new ProvisioningObjectChange(attributeName, 
                        ProvisioningObjectChangeAction.insert, null, insertValue)
                    );
              }
            } else {
              GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "unresolvableIgnoreMembership", 1);
            }
          }
        }
      }
      
      
      // this is redundant: grouperProvisioningUpdatable.canDeleteAttribute(attributeName)
      if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteMemberships()) {

        Collection deletes = new HashSet<Object>(targetCollection);

        Set<Object> grouperValuesLowerIfNeeded = new HashSet<Object>(grouperCollection);

        boolean caseSensitiveCompare = grouperProvisioningConfigurationAttribute == null || grouperProvisioningConfigurationAttribute.isCaseSensitiveCompare();
        if (!caseSensitiveCompare) {
          grouperValuesLowerIfNeeded.clear();
          for (Object theGrouperValue : grouperCollection) {
            if (theGrouperValue instanceof String) {
              grouperValuesLowerIfNeeded.add(((String)theGrouperValue).toLowerCase());
            }
          }
        }


        for (Object deleteValue : deletes) {

          Object deleteValueLowerIfNeeded = deleteValue;
          if (!caseSensitiveCompare && deleteValue instanceof String) {
            deleteValueLowerIfNeeded = ((String)deleteValue).toLowerCase();
          }

          boolean isUnresolvableSubject = false;
          
          ProvisioningMembershipWrapper provisioningMembershipWrapper = null;
          if (grouperAttribute != null) {
            provisioningMembershipWrapper = GrouperUtil.nonNull(grouperAttribute.getValueToProvisioningMembershipWrapper()).get(deleteValue);
          }
          
          GcGrouperSyncMembership gcGrouperSyncMembership = provisioningMembershipWrapper == null ? null : provisioningMembershipWrapper.getGcGrouperSyncMembership();
          
          
          //if we are entity attributes and there is a grouper target representation
          ProvisioningEntityWrapper provisioningEntityWrapper = null;
          ProvisioningGroupWrapper provisioningGroupWrapper = null;
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.entityAttributes) {
            ProvisioningEntity provisioningEntity = (ProvisioningEntity)provisioningUpdatableForDeleteOnly;
            provisioningEntityWrapper = provisioningEntity.getProvisioningEntityWrapper();

            provisioningGroupWrapper = provisioningMembershipWrapper == null ? null : provisioningMembershipWrapper.getProvisioningGroupWrapper();

          } else if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.groupAttributes) {
            provisioningEntityWrapper = provisioningMembershipWrapper == null ? null : provisioningMembershipWrapper.getProvisioningEntityWrapper();

            ProvisioningGroup provisioningGroup = (ProvisioningGroup)provisioningUpdatableForDeleteOnly;
            provisioningGroupWrapper = provisioningGroup.getProvisioningGroupWrapper();

          }
          
          if (provisioningEntityWrapper != null) {
            isUnresolvableSubject = provisioningEntityWrapper.getGrouperProvisioningEntity() != null && provisioningEntityWrapper.getGrouperProvisioningEntity().getSubjectResolutionResolvable() == Boolean.FALSE;
          }
          GcGrouperSyncGroup grouperSyncGroup = provisioningGroupWrapper == null ? null : provisioningGroupWrapper.getGcGrouperSyncGroup();

          // TODO come back to unresolvable
          
          
          
          // Delete memberships if created by Grouper
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isDeleteMembershipsIfGrouperCreated() && gcGrouperSyncMembership != null && !gcGrouperSyncMembership.isInTargetInsertOrExists()) {
            continue;
          }
          
          // Delete memberships if deleted by Grouper
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isDeleteMembershipsIfGrouperDeleted() && gcGrouperSyncMembership == null) {
            continue;
          }

          // Delete memberships only in tracked groups
          // Delete value only if managed by grouper
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isDeleteMembershipsOnlyInTrackedGroups()
             || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isDeleteValueIfManagedByGrouper()) {

            boolean valueIsTracked = false;
            
            if (provisioningMembershipWrapper != null && provisioningMembershipWrapper.getProvisioningStateMembership().isValueExistsInGrouper()) {
              
              valueIsTracked = true;
              
            }
            if (this.getGrouperProvisioner().retrieveGrouperProvisioningData().getMembershipValuesThatExistInGrouperLowercaseIfNeeded().contains(deleteValueLowerIfNeeded)) {
            
              valueIsTracked = true;

            }

            //  If this is true, then only delete memberships if:
            //  the group is being deleted
            //  (or) if the group is or was provisionable (has a grouper sync group record and provisionable is true or provisionable_end is not null)
            if (grouperSyncGroup != null) {
              if (grouperSyncGroup.isProvisionable() || grouperSyncGroup.getProvisionableEnd() != null) {
                valueIsTracked = true;
              }
            } 
            if (!valueIsTracked) {
              continue;
            }
          }
          
          
          // Delete if not exist in grouper
          if (!this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isDeleteMembershipsIfNotExistInGrouper()
              && !this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isDeleteMembershipsOnlyInTrackedGroups()
              && !this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isDeleteValueIfManagedByGrouper()
              && provisioningMembershipWrapper == null) {
            continue;
          }
          
//          if (!provisioningUpdatableForDeleteOnly.canDeleteAttributeValue(attributeName, deleteValue)) {
//            continue;
//          }
        
          if (!recalcProvisioningUpdateable && (provisioningMembershipWrapper == null || !provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject())) {
            continue;
          }
          
          if (provisioningMembershipWrapper != null && !this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteMembership(provisioningMembershipWrapper)) {
            continue;
          }
          
          if (caseSensitiveCompare && grouperCollection.contains(deleteValue)) {
            continue;
          }
          
          if (!caseSensitiveCompare && grouperValuesLowerIfNeeded.contains(deleteValueLowerIfNeeded)) {
            continue;
          }

          // GRP-7664: the membership is still in grouper, but the entity or group has a match error so it was not translated
          if (isMembershipValueWithMatchError(provisioningUpdatableForDeleteOnly, grouperProvisioningConfigurationAttribute, deleteValue)) {
            GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "membershipDeleteSkipsDueToMatchError", 1);
            continue;
          }

          // GRP-7014: this recalc branch was sending the delete to the target via
          // addInternal_objectChange below but never updating the membership-delete
          // counters that the failsafe uses, so groupAttributes / entityAttributes
          // provisioners on full sync (and recalc'd incrementals) silently bypassed
          // failsafeMaxPercentRemove.  The non-recalc branch above already does this
          // accounting; mirror it here.
          if (provisioningMembershipWrapper != null) {
            this.membershipDeleteCount++;
            countDeleteMembershipObjectCount(provisioningMembershipWrapper.getGrouperProvisioningMembership());
          }

          provisioningUpdatableForDeleteOnly.addInternal_objectChange(
              new ProvisioningObjectChange(attributeName,
                  ProvisioningObjectChangeAction.delete, deleteValue, null)
              );
        }
      }
    }
  }
  

  /**
   * if should still add
   * @param grouperProvisioningUpdatable
   * @param grouperAttribute
   * @param value
   * @return false if should not add the membership
   */
  public boolean compareAttributeForUpdateValueMembershipOnlyDeleteBeforeAdd(
      ProvisioningUpdatable grouperProvisioningUpdatable,
      ProvisioningAttribute grouperAttribute, Object value) {
   
    // remove old values of the membership attribute
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.entityAttributes
        && grouperAttribute != null) {
      
      String attributeForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
      if ((!(grouperProvisioningUpdatable instanceof ProvisioningEntity) || !StringUtils.equals(attributeForMemberships, grouperAttribute.getName()))) {
        return true;
      }

      ProvisioningEntity provisioningEntity = (ProvisioningEntity) grouperProvisioningUpdatable;
      ProvisioningEntityWrapper provisioningEntityWrapper = provisioningEntity.getProvisioningEntityWrapper();
      ProvisioningMembershipWrapper provisioningMembershipWrapper = GrouperUtil.nonNull(grouperAttribute.getValueToProvisioningMembershipWrapper()).get(value);
      if (provisioningMembershipWrapper != null && provisioningEntityWrapper != null) {
        ProvisioningGroupWrapper provisioningGroupWrapper = provisioningMembershipWrapper.getProvisioningGroupWrapper();
        if (provisioningGroupWrapper != null) {
          Object oldValue = provisioningGroupWrapper.getProvisioningStateGroup().getPreviousMembershipValue();
          if (oldValue == null) {
            return true;
          }
            
          // if this is entity attributes and the membership value changed
          GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute = this.grouperProvisioner.retrieveGrouperProvisioningConfiguration().getTargetEntityAttributeNameToConfig().get(grouperAttribute.getName());
          GrouperProvisioningConfigurationAttributeValueType valueType = grouperProvisioningConfigurationAttribute == null ? null : grouperProvisioningConfigurationAttribute.getValueType();
          if (valueType != null) {
            oldValue = valueType.convert(oldValue);
          }
          
          // dont delete and dont take out the insert if it wasnt in the target already
          if (!provisioningMembershipWrapper.getGcGrouperSyncMembership().isInTarget()) {
            return true;
          }
          // this is in the target, and the value didnt change, so dont insert or delete
          if (GrouperUtil.equals(value, oldValue)) {
            return false;
          }
          
          // if we are deleting things, remove it from the target, and insert the new value
          if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteMembership(provisioningMembershipWrapper)) {
            this.membershipDeleteCount++;
            countDeleteMembershipObjectCount(provisioningMembershipWrapper.getGrouperProvisioningMembership());
            grouperProvisioningUpdatable.addInternal_objectChange(
              new ProvisioningObjectChange(grouperAttribute.getName(),
                  ProvisioningObjectChangeAction.delete, oldValue, null)
            );
          }
        }
      }
    }
    return true;
  }

  /**
   * dont compare the membership attribute of group or entity.  dont compare memberships at all
   * @param grouperProvisioningUpdatable
   * @param attributeName
   * @param grouperAttribute
   * @param targetProvisioningUpdatable
   * @param targetAttribute
   * @param recalc
   */
  public void compareAttributeForUpdateValue(
      ProvisioningUpdatable grouperProvisioningUpdatable, ProvisioningAttribute grouperAttribute, 
      ProvisioningUpdatable targetProvisioningUpdatable, ProvisioningAttribute targetAttribute, String attributeName, 
      boolean recalc) {

    // don't compare memberships unless we can update any changes
    if (grouperProvisioningUpdatable instanceof ProvisioningMembership
            && !((ProvisioningMembership)grouperProvisioningUpdatable).getProvisioningMembershipWrapper().getProvisioningStateMembership().isUpdate()
            && !((ProvisioningMembership)grouperProvisioningUpdatable).getProvisioningMembershipWrapper().getProvisioningStateMembership().isRecalcObject()) {
      return;
    }

    // this is probably a membership update
    if (grouperProvisioningUpdatable instanceof ProvisioningGroup 
        && !((ProvisioningGroup)grouperProvisioningUpdatable).getProvisioningGroupWrapper().getProvisioningStateGroup().isUpdate()
        && !((ProvisioningGroup)grouperProvisioningUpdatable).getProvisioningGroupWrapper().getProvisioningStateGroup().isRecalcObject()) {
      return;
    }
    if (grouperProvisioningUpdatable instanceof ProvisioningEntity
        && !((ProvisioningEntity)grouperProvisioningUpdatable).getProvisioningEntityWrapper().getProvisioningStateEntity().isUpdate()
        && !((ProvisioningEntity)grouperProvisioningUpdatable).getProvisioningEntityWrapper().getProvisioningStateEntity().isRecalcObject()) {
      return;
    }
    
    String attributeForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != null) {
      switch (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType()) {
        case membershipObjects:
          // this is ok
          break;
        case entityAttributes:
        
          // dont deal with entity membership attribute
          if (grouperProvisioningUpdatable instanceof ProvisioningEntity && StringUtils.equals(attributeForMemberships,  attributeName)) {
            return;
          }
          break;
        case groupAttributes:
    
          // dont deal with group membership attribute
          if (grouperProvisioningUpdatable instanceof ProvisioningGroup && StringUtils.equals(attributeForMemberships,  attributeName)) {
            return;
          }
          // otherwise ignore
          break;
          
        default:
          throw new RuntimeException("Not expecting membership type");
      }
    }
    
    // We're here because we're updating the membership attribute but we're not updating other attributes
    if (grouperProvisioningUpdatable instanceof ProvisioningEntity && !this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isUpdateEntities()) {
      return;
    }
    
    // We're here because we're updating the membership attribute but we're not updating other attributes
    if (grouperProvisioningUpdatable instanceof ProvisioningGroup && !this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isUpdateGroups()) {
      return;
    }

    // We're here because we're updating the membership attribute but we're not updating other attributes
    if (grouperProvisioningUpdatable instanceof ProvisioningMembership && !this.grouperProvisioner.retrieveGrouperProvisioningConfiguration().isUpdateMemberships()) {
      return;
    }

    Object grouperValue = grouperAttribute == null ? null : grouperAttribute.getValue();
    Object targetValue = targetAttribute == null ? null : targetAttribute.getValue();

    // update
    Collection<Object> targetCollection = null;
    if (targetValue != null) {
      if (targetValue instanceof Collection) {
        targetCollection = (Collection)targetValue;
      }
    }
    Collection<Object> grouperCollection = null;
    if (grouperValue != null) {
      if (grouperValue instanceof Collection) {
        grouperCollection = new HashSet<Object>((Collection)grouperValue);
      }
    }
    
    // remove null values from collection
    if (grouperCollection != null) {
      Iterator<Object> iterator = grouperCollection.iterator();
      while (iterator.hasNext()) {
        Object value = iterator.next();
        
        if (value == null) {
          iterator.remove();
        }
      }
    }

    // if its not a recalc and collection
    if (!recalc && grouperCollection != null) {
      // update all updatable fields?  weird that target value will be null, but thats ok
      if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
        for (Object value : grouperCollection) {
          
          grouperProvisioningUpdatable.addInternal_objectChange(
              new ProvisioningObjectChange(attributeName, 
                  ProvisioningObjectChangeAction.insert, null, value)
              );
        }
      }
      return;
    }

    // if its not a recalc and scalar
    if (!recalc) {
      // update all updatable fields?  weird that target value will be null, but thats ok
      if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
        grouperProvisioningUpdatable.addInternal_objectChange(
            new ProvisioningObjectChange(attributeName, 
                ProvisioningObjectChangeAction.update, null, grouperValue)
            );
      }
      return;
    }

    // its a recalc, and collection insert
    if (targetValue == null && grouperCollection != null) {
      
      if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
        for (Object value : grouperCollection) {
          
          grouperProvisioningUpdatable.addInternal_objectChange(
              new ProvisioningObjectChange(attributeName, 
                  ProvisioningObjectChangeAction.insert, null, value)
              );
        }
      }
      return;
    }
    
    // its a recalc, and scalar insert
    if (targetValue == null && grouperValue != null) {
      
      if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
        
        // just a scalar
        grouperProvisioningUpdatable.addInternal_objectChange(
            new ProvisioningObjectChange(attributeName, 
                targetAttribute == null ? ProvisioningObjectChangeAction.insert : ProvisioningObjectChangeAction.update, null, grouperValue)
            );
      }
      return;
    }

    // do collection deletes
    if (grouperValue == null && targetCollection != null) {
      for (Object value : targetCollection) {
        if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
          grouperProvisioningUpdatable.addInternal_objectChange(
              new ProvisioningObjectChange(attributeName, 
                  ProvisioningObjectChangeAction.delete, value, null)
              );
        }
      }
      return;
    }  

    // do scalar deletes
    if (grouperValue == null && targetValue != null) {
      
      if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
        grouperProvisioningUpdatable.addInternal_objectChange(
            new ProvisioningObjectChange(attributeName, 
                grouperAttribute == null ? ProvisioningObjectChangeAction.delete : ProvisioningObjectChangeAction.update, targetValue, null)
            );
      }
      return;
    }
      
    // scalar update
    if (grouperCollection == null && targetCollection == null) {
      if (!attributeValueEquals(attributeName, grouperValue, targetValue, grouperProvisioningUpdatable)) {
        if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
          grouperProvisioningUpdatable.addInternal_objectChange(
              new ProvisioningObjectChange(attributeName, 
                  ProvisioningObjectChangeAction.update, targetValue, grouperValue)
              );
        }
      }
      return;
    }

    // convert both to collections
    if (grouperCollection == null) {
      grouperCollection = new HashSet<Object>();
      if (grouperValue != null) {
        grouperCollection.add(grouperValue);
      }
    }
    if (targetCollection == null) {
      targetCollection = new HashSet<Object>();
      if (targetValue != null) {
        targetCollection.add(targetValue);
      }
    }
          
    Collection inserts = new HashSet<Object>(grouperCollection);
    removeAllWithCaseSensitivityCheck(attributeName, inserts, targetCollection, grouperProvisioningUpdatable);
    if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
      for (Object insertValue : inserts) {

        grouperProvisioningUpdatable.addInternal_objectChange(
            new ProvisioningObjectChange(attributeName, 
                ProvisioningObjectChangeAction.insert, null, insertValue)
            );

      }
    }        
    Collection deletes = new HashSet<Object>(targetCollection);
    removeAllWithCaseSensitivityCheck(attributeName, deletes, grouperCollection, grouperProvisioningUpdatable);
    if (grouperProvisioningUpdatable.canDeleteAttribute(attributeName)) {
      for (Object deleteValue : deletes) {
        
        if (grouperProvisioningUpdatable.canUpdateAttribute(attributeName)) {
        
          grouperProvisioningUpdatable.addInternal_objectChange(
              new ProvisioningObjectChange(attributeName, 
                  ProvisioningObjectChangeAction.delete, deleteValue, null)
              );
        }  
      }
    }
  }
  
  /**
   * if this is a membership and the membership is deleted, return null
   * @param grouperAttribute
   * @param grouperValue
   * @return
   */
  public Object filterDeletedMemberships(ProvisioningAttribute grouperAttribute, Object grouperValue) {
    
    if (grouperValue == null) {
      return null;
    }

    if (grouperAttribute == null || grouperAttribute.getValueToProvisioningMembershipWrapper() == null) {
      return grouperValue;
    }
    
    ProvisioningMembershipWrapper provisioningMembershipWrapper = grouperAttribute.getValueToProvisioningMembershipWrapper().get(grouperValue);
    
    if (provisioningMembershipWrapper != null && provisioningMembershipWrapper.getProvisioningStateMembership().isDelete()) {
      grouperValue = null;
    }
    
    if (provisioningMembershipWrapper != null) {
      ProvisioningEntityWrapper provisioningEntityWrapper = provisioningMembershipWrapper.getProvisioningEntityWrapper();
      if (provisioningEntityWrapper != null) {
        if (provisioningEntityWrapper.getProvisioningStateEntity().isDeleteMembershipAttributeValues()) {
          grouperValue = null;
        }
        
      }
      ProvisioningGroupWrapper provisioningGroupWrapper = provisioningMembershipWrapper.getProvisioningGroupWrapper();
      if (provisioningGroupWrapper != null) {
        if (provisioningGroupWrapper.getProvisioningStateGroup().isDeleteMembershipAttributeValues()) {
          grouperValue = null;
        }
        
      }
    }

    return grouperValue;
    
  }
  
  /**
   * if this is a membership and the membership is not in grouper, return null
   * @param grouperAttribute
   * @param grouperValue
   * @return
   */
  public Object filterMembershipsNotInGrouper(ProvisioningAttribute grouperAttribute, Object grouperValue) {
    
    if (grouperValue == null) {
      return null;
    }

    if (grouperAttribute == null || grouperAttribute.getValueToProvisioningMembershipWrapper() == null) {
      return grouperValue;
    }
    
    ProvisioningMembershipWrapper provisioningMembershipWrapper = grouperAttribute.getValueToProvisioningMembershipWrapper().get(grouperValue);
    
    if (provisioningMembershipWrapper != null && !provisioningMembershipWrapper.getProvisioningStateMembership().isInGrouper()) {
      grouperValue = null;
    }

    return grouperValue;
    
  }
  
  /**
   * if this is a membership and the membership is deleted, return null
   * @param grouperAttribute
   * @param grouperValue
   * @return
   */
  public boolean filterNonRecalcMemberships(ProvisioningAttribute grouperAttribute, Object grouperValue, boolean groupOrEntityRecalc) {
    
    if (groupOrEntityRecalc) {
      return false;
    }
    
    if (grouperAttribute == null || grouperAttribute.getValueToProvisioningMembershipWrapper() == null) {
      return false;
    }
    
    ProvisioningMembershipWrapper provisioningMembershipWrapper = grouperAttribute.getValueToProvisioningMembershipWrapper().get(grouperValue);
    
    if (provisioningMembershipWrapper != null && !provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject()) {
      return true;
    }

    return false;
    
  }

  /**
   * GRP-7727: see if a target object has one of the matching ids
   * @param targetProvisioningUpdatable
   * @param matchingIds
   * @return true if so
   */
  private static boolean hasMatchingId(ProvisioningUpdatable targetProvisioningUpdatable, Set<ProvisioningUpdatableAttributeAndValue> matchingIds) {
    if (matchingIds.size() == 0) {
      return false;
    }
    for (ProvisioningUpdatableAttributeAndValue matchingId : GrouperUtil.nonNull(targetProvisioningUpdatable.getMatchingIdAttributeNameToValues())) {
      if (matchingIds.contains(matchingId)) {
        return true;
      }
    }
    return false;
  }

  /**
   * GRP-7727: matching ids of active entities in grouper which have a match error and are not linked to a target entity, e.g. two
   * target entities have the same matching id.  The target entities with these matching ids are not linked to anything, 
   * but they are not unknown to grouper, so they should not be deleted
   * @return the matching ids
   */
  private Set<ProvisioningUpdatableAttributeAndValue> collectMatchErrorMatchingIdsEntities() {
    
    Set<ProvisioningUpdatableAttributeAndValue> result = new HashSet<ProvisioningUpdatableAttributeAndValue>();
    
    for (ProvisioningEntityWrapper provisioningEntityWrapper : GrouperUtil.nonNull(
        this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningEntityWrappers())) {
      
      if (provisioningEntityWrapper.getErrorCode() != GcGrouperSyncErrorCode.MAT || provisioningEntityWrapper.getGrouperTargetEntity() == null 
          || provisioningEntityWrapper.getTargetProvisioningEntity() != null) {
        continue;
      }
      
      // if it is not in grouper anymore then it is ok to delete what it matches
      GcGrouperSyncMember gcGrouperSyncMember = provisioningEntityWrapper.getGcGrouperSyncMember();
      if (provisioningEntityWrapper.getProvisioningStateEntity().isDelete() 
          || (gcGrouperSyncMember != null && !gcGrouperSyncMember.isProvisionable())) {
        continue;
      }
      
      result.addAll(GrouperUtil.nonNull(provisioningEntityWrapper.getGrouperTargetEntity().getMatchingIdAttributeNameToValues()));
    }
    return result;
  }

  public void compareTargetEntities(Collection<ProvisioningEntityWrapper> provisioningEntityWrappers) { 

    if (GrouperUtil.length(provisioningEntityWrappers) == 0) {
      return;
    }

    for (ProvisioningEntityWrapper provisioningEntityWrapper: GrouperUtil.nonNull(provisioningEntityWrappers)) {
      ProvisioningEntity grouperTargetEntity = provisioningEntityWrapper.getGrouperTargetEntity();
      if (grouperTargetEntity != null) {
        GrouperUtil.setClear(grouperTargetEntity.getInternal_objectChanges());
      }
    }

    {
      provisioningEntityWrappers = new ArrayList<ProvisioningEntityWrapper>(provisioningEntityWrappers);
      Iterator<ProvisioningEntityWrapper> iterator = provisioningEntityWrappers.iterator();
      while (iterator.hasNext()) {
        ProvisioningEntityWrapper provisioningEntityWrapper = iterator.next();
        if (provisioningEntityWrapper.getErrorCode() != null && !provisioningEntityWrapper.getProvisioningStateEntity().isDelete()) {
          iterator.remove();
        }
      }
    }
    
    
    Set<ProvisioningEntityWrapper> provisioningEntityWrappersForInsert = new HashSet<ProvisioningEntityWrapper>();
    Set<ProvisioningEntityWrapper> provisioningEntityWrappersForUpdate = new HashSet<ProvisioningEntityWrapper>();
    Set<ProvisioningEntityWrapper> provisioningEntityWrappersForDelete = new HashSet<ProvisioningEntityWrapper>();
    
    List<ProvisioningEntity> provisioningEntitiesToUpdate = new ArrayList<ProvisioningEntity>();
    
    Set<ProvisioningUpdatableAttributeAndValue> matchErrorMatchingIds = collectMatchErrorMatchingIdsEntities();
    
    for (ProvisioningEntityWrapper provisioningEntityWrapper: GrouperUtil.nonNull(provisioningEntityWrappers)) {
      
      try {
        if (provisioningEntityWrapper.getTargetProvisioningEntity() != null && provisioningEntityWrapper.getTargetProvisioningEntity().getProvisioningEntityWrapper() == null ) {
          continue;
        }
  
        if (!provisioningEntityWrapper.getProvisioningStateEntity().isDelete()) {
          
          if (provisioningEntityWrapper.getGcGrouperSyncMember() != null && provisioningEntityWrapper.getGcGrouperSyncMember().isProvisionable() && 
              (provisioningEntityWrapper.getGcGrouperSyncMember().getInTarget() == null || !provisioningEntityWrapper.getGcGrouperSyncMember().getInTarget())) {
          
            if (provisioningEntityWrapper.getProvisioningStateEntity().isInGrouper() 
                && provisioningEntityWrapper.getProvisioningStateEntity().isSelectResultProcessed()) {
            
              if (provisioningEntityWrapper.getGrouperTargetEntity() != null && provisioningEntityWrapper.getTargetProvisioningEntity() == null) {
                
                boolean isUnresolvableSubject = provisioningEntityWrapper.getGrouperProvisioningEntity() != null && provisioningEntityWrapper.getGrouperProvisioningEntity().getSubjectResolutionResolvable() == Boolean.FALSE;
  
                // check if we're inserting unresolvable subjects
                if (!isUnresolvableSubject || this.grouperProvisioner.retrieveGrouperProvisioningConfiguration().isUnresolvableSubjectsInsert()) {
                  provisioningEntityWrappersForInsert.add(provisioningEntityWrapper);
                }
                continue;
              }
            }
          }
          if (provisioningEntityWrapper.getGcGrouperSyncMember() != null && provisioningEntityWrapper.getGcGrouperSyncMember().isProvisionable() 
              && provisioningEntityWrapper.getGcGrouperSyncMember().getInTarget() != null &&  provisioningEntityWrapper.getGcGrouperSyncMember().getInTarget()
              // if its entity attributes there could be memberships
              && this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != GrouperProvisioningBehaviorMembershipType.entityAttributes
              && provisioningEntityWrapper.getProvisioningStateEntity().isCreate()) {
            //inserts happen at previous points in the workflow (createMissingEntities)
            continue;
          }
        }

        // deletes the attribute on users who we arent deleting
        // note the sync object can be null if it is from target and grouper doesnt know about it
        if (provisioningEntityWrapper.getGcGrouperSyncMember() == null || !provisioningEntityWrapper.getGcGrouperSyncMember().isProvisionable()) {
          
          // if we are recalc'ing (selected from target)
          if (provisioningEntityWrapper.getProvisioningStateEntity().isSelectResultProcessed()) {
            
            // we dont have a grouper representation or we know its a delete, and the entity exists in target
            if ( (provisioningEntityWrapper.getGrouperTargetEntity() == null || provisioningEntityWrapper.getProvisioningStateEntity().isDelete()
                || !provisioningEntityWrapper.getProvisioningStateEntity().isInGrouper()) && provisioningEntityWrapper.getTargetProvisioningEntity() != null) { 
              
              // GRP-7727: only in the target, but matches something in grouper which has a match error.  Leave it alone
              if (provisioningEntityWrapper.getGrouperTargetEntity() == null 
                  && hasMatchingId(provisioningEntityWrapper.getTargetProvisioningEntity(), matchErrorMatchingIds)) {
                GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "targetEntitiesKeptDueToMatchError", 1);
                continue;
              }
              
              // if we are deleting entities, delete it
              if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteEntities()) {
                provisioningEntityWrappersForDelete.add(provisioningEntityWrapper);
                continue;
              }

              // if we arent deleting entities, and we are entityAttributes, we need to remove the attributes
              if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.entityAttributes) {
                provisioningEntityWrapper.getProvisioningStateEntity().setDeleteMembershipAttributeValues(true);
              }
              
            }
            
          } else {
            // we did not select from target this is an incremental
            // isDelete is applicable only for non-recalc 
            if (provisioningEntityWrapper.getProvisioningStateEntity().isDelete()) {
              
              if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteEntity(provisioningEntityWrapper.getGcGrouperSyncMember())) {
                provisioningEntityWrappersForDelete.add(provisioningEntityWrapper);
                continue;
              }
              
              provisioningEntityWrapper.getProvisioningStateEntity().setDeleteMembershipAttributeValues(true);
            }
            
          }
        }
           
        
        // updates
        if (provisioningEntityWrapper.getProvisioningStateEntity().isSelectResultProcessed()) {
          
          if (provisioningEntityWrapper.getTargetProvisioningEntity() != null) {
            
            provisioningEntityWrappersForUpdate.add(provisioningEntityWrapper);
            continue;
            
          }
          
        } else {
          
          boolean doUpdate = provisioningEntityWrapper.getProvisioningStateEntity().isUpdate();
          doUpdate = doUpdate 
              || this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.entityAttributes;
  
          if (!doUpdate) {
            // if there's no changelog that says it was updated then it might just be a membership change so skip the update
            continue;
          }
          
          provisioningEntityWrappersForUpdate.add(provisioningEntityWrapper);
          
        }
      } catch (Exception e) {
        this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignEntityError(provisioningEntityWrapper, GcGrouperSyncErrorCode.ERR, provisioningEntityWrapper + ", " + GrouperUtil.getFullStackTrace(e));
      }
    }
    
    List<ProvisioningEntity> provisioningEntitiesToInsert = new ArrayList<ProvisioningEntity>();
    
    if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isInsertEntities()) {
      for (ProvisioningEntityWrapper provisioningEntityWrapper : provisioningEntityWrappersForInsert) {
        provisioningEntitiesToInsert.add(provisioningEntityWrapper.getGrouperTargetEntity());
      }
      addInternalObjectChangeForEntitiesToInsert(provisioningEntitiesToInsert);
    }
    this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().setProvisioningEntities(provisioningEntitiesToInsert);
    
    List<ProvisioningEntity> provisioningEntitiesToDelete = new ArrayList<ProvisioningEntity>();
    
    if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteEntities()) {
      for (ProvisioningEntityWrapper provisioningEntityWrapper : provisioningEntityWrappersForDelete) {
        
        ProvisioningEntity entityToDelete = null;
        
        if (provisioningEntityWrapper.getTargetProvisioningEntity() != null) {
          entityToDelete = provisioningEntityWrapper.getTargetProvisioningEntity();
        } else {
          entityToDelete = provisioningEntityWrapper.getGrouperTargetEntity();
        }
        
        if (entityToDelete == null) {
          continue;
        }
        
        boolean shouldDelete = false;
        
        if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteEntitiesIfNotExistInGrouper()) {
          shouldDelete = true;
        }
        
        if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteEntitiesIfGrouperDeleted()) {
          
          if (provisioningEntityWrapper.getGcGrouperSyncMember() != null 
              && provisioningEntityWrapper.getGcGrouperSyncMember().getInTarget() != null && provisioningEntityWrapper.getGcGrouperSyncMember().getInTarget()) {
            shouldDelete = true;
          }
          
        }
        
        if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteEntitiesIfGrouperCreated()) {
          
          if (provisioningEntityWrapper.getGcGrouperSyncMember() != null && provisioningEntityWrapper.getGcGrouperSyncMember().isInTargetInsertOrExists() 
              && provisioningEntityWrapper.getGcGrouperSyncMember().getInTarget() != null && provisioningEntityWrapper.getGcGrouperSyncMember().getInTarget()) {
            shouldDelete = true;
          }
          
        }
        
        if (!shouldDelete) {
          continue;
        }
        
        provisioningEntitiesToDelete.add(entityToDelete);
        
        compareAttributesForDelete(entityToDelete);
        
      }
    }
    this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().setProvisioningEntities(provisioningEntitiesToDelete);
   
    boolean behaviorIsUpdateEntities = (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isUpdateEntities() || 
        (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.entityAttributes &&
        (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isInsertMemberships() ||this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isDeleteMemberships())));
    
    if (behaviorIsUpdateEntities) {
      
      for (ProvisioningEntityWrapper provisioningEntityWrapper : provisioningEntityWrappersForUpdate) {
        //TODO check if delete...  but not deleting...
        ProvisioningEntity grouperTargetEntity = provisioningEntityWrapper.getGrouperTargetEntity();
        ProvisioningEntity targetProvisioningEntity = provisioningEntityWrapper.getTargetProvisioningEntity();

        compareAttributesForUpdate(provisioningEntitiesToUpdate, grouperTargetEntity == null ? null : grouperTargetEntity.retrieveAttributes(),
            targetProvisioningEntity == null ? null : targetProvisioningEntity.retrieveAttributes(), grouperTargetEntity, targetProvisioningEntity);
        
      }
    }
    this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().setProvisioningEntities(provisioningEntitiesToUpdate);

  }
  
  /**
   * GRP-7727: matching ids of active groups in grouper which have a match error and are not linked to a target group, e.g. two
   * target groups have the same matching id.  The target groups with these matching ids are not linked to anything, 
   * but they are not unknown to grouper, so they should not be deleted
   * @return the matching ids
   */
  private Set<ProvisioningUpdatableAttributeAndValue> collectMatchErrorMatchingIdsGroups() {
    
    Set<ProvisioningUpdatableAttributeAndValue> result = new HashSet<ProvisioningUpdatableAttributeAndValue>();
    
    for (ProvisioningGroupWrapper provisioningGroupWrapper : GrouperUtil.nonNull(
        this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningGroupWrappers())) {
      
      if (provisioningGroupWrapper.getErrorCode() != GcGrouperSyncErrorCode.MAT || provisioningGroupWrapper.getGrouperTargetGroup() == null 
          || provisioningGroupWrapper.getTargetProvisioningGroup() != null) {
        continue;
      }
      
      // if it is not in grouper anymore then it is ok to delete what it matches
      GcGrouperSyncGroup gcGrouperSyncGroup = provisioningGroupWrapper.getGcGrouperSyncGroup();
      if (provisioningGroupWrapper.getProvisioningStateGroup().isDelete() 
          || (gcGrouperSyncGroup != null && !gcGrouperSyncGroup.isProvisionable())) {
        continue;
      }
      
      result.addAll(GrouperUtil.nonNull(provisioningGroupWrapper.getGrouperTargetGroup().getMatchingIdAttributeNameToValues()));
    }
    return result;
  }

  public void compareTargetGroups(Collection<ProvisioningGroupWrapper> provisioningGroupWrappers) { 

    if (GrouperUtil.length(provisioningGroupWrappers) == 0) {
      return;
    }

    for (ProvisioningGroupWrapper provisioningGroupWrapper: GrouperUtil.nonNull(provisioningGroupWrappers)) {
      ProvisioningGroup grouperTargetGroup = provisioningGroupWrapper.getGrouperTargetGroup();
      if (grouperTargetGroup != null) {
        GrouperUtil.setClear(grouperTargetGroup.getInternal_objectChanges());
      }
    }

    {
      provisioningGroupWrappers = new ArrayList<ProvisioningGroupWrapper>(provisioningGroupWrappers);
      Iterator<ProvisioningGroupWrapper> iterator = provisioningGroupWrappers.iterator();
      while (iterator.hasNext()) {
        ProvisioningGroupWrapper provisioningGroupWrapper = iterator.next();
        if (provisioningGroupWrapper.getErrorCode() != null && !provisioningGroupWrapper.getProvisioningStateGroup().isDelete()) {
          iterator.remove();
        }
      }
    }
    
    Set<ProvisioningGroupWrapper> provisioningGroupWrappersForInsert = new HashSet<ProvisioningGroupWrapper>();
    Set<ProvisioningGroupWrapper> provisioningGroupWrappersForUpdate = new HashSet<ProvisioningGroupWrapper>();
    Set<ProvisioningGroupWrapper> provisioningGroupWrappersForDelete = new HashSet<ProvisioningGroupWrapper>();
    
    List<ProvisioningGroup> provisioningGroupsToUpdate = new ArrayList<>();
    
    Set<ProvisioningUpdatableAttributeAndValue> matchErrorMatchingIds = collectMatchErrorMatchingIdsGroups();
    
    for (ProvisioningGroupWrapper provisioningGroupWrapper: GrouperUtil.nonNull(provisioningGroupWrappers)) {
      
      try {
        if (provisioningGroupWrapper.getTargetProvisioningGroup() != null && provisioningGroupWrapper.getTargetProvisioningGroup().getProvisioningGroupWrapper() == null ) {
          continue;
        }
  
        if (!provisioningGroupWrapper.getProvisioningStateGroup().isDelete()) {
          
          if (provisioningGroupWrapper.getGcGrouperSyncGroup() != null && provisioningGroupWrapper.getGcGrouperSyncGroup().isProvisionable() 
              && (provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget() == null || !provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget())) {
          
            if (provisioningGroupWrapper.getProvisioningStateGroup().isInGrouper() 
                && provisioningGroupWrapper.getProvisioningStateGroup().isSelectResultProcessed()) {
            
              if (provisioningGroupWrapper.getGrouperTargetGroup() != null && provisioningGroupWrapper.getTargetProvisioningGroup() == null 
                  && !provisioningGroupWrapper.getProvisioningStateGroup().isGroupRemovedDueToAttribute()) {
                provisioningGroupWrappersForInsert.add(provisioningGroupWrapper);
                continue;
              }
            }
          }
          
          if (provisioningGroupWrapper.getGcGrouperSyncGroup() != null && provisioningGroupWrapper.getGcGrouperSyncGroup().isProvisionable() 
              && provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget() != null && provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget()
              && provisioningGroupWrapper.getProvisioningStateGroup().isCreate()
              // if its group attributes there could be memberships
              && this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != GrouperProvisioningBehaviorMembershipType.groupAttributes ) {
            //inserts happen at previous points in the workflow (createMissingGroups)
            continue;
          }
  
        }
        
        // deletes
        // note the sync object can be null if it is from target and grouper doesnt know about it
        if (provisioningGroupWrapper.getGcGrouperSyncGroup() == null || !provisioningGroupWrapper.getGcGrouperSyncGroup().isProvisionable()) {
          
          if (provisioningGroupWrapper.getProvisioningStateGroup().isSelectResultProcessed()) {
            
            if ( (provisioningGroupWrapper.getGrouperTargetGroup() == null || provisioningGroupWrapper.getProvisioningStateGroup().isDelete()) && provisioningGroupWrapper.getTargetProvisioningGroup() != null) { 
              
              // GRP-7727: only in the target, but matches something in grouper which has a match error.  Leave it alone
              if (provisioningGroupWrapper.getGrouperTargetGroup() == null 
                  && hasMatchingId(provisioningGroupWrapper.getTargetProvisioningGroup(), matchErrorMatchingIds)) {
                GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "targetGroupsKeptDueToMatchError", 1);
                continue;
              }
              
              if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteGroups()) {
                provisioningGroupWrappersForDelete.add(provisioningGroupWrapper);
                continue;
              }
              
              if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != GrouperProvisioningBehaviorMembershipType.groupAttributes) {
                continue;
              }
              
              provisioningGroupWrapper.getProvisioningStateGroup().setDeleteMembershipAttributeValues(true);
  
            }
            
          } else {
            // isDelete is applicable only for non-recalc 
            if (provisioningGroupWrapper.getProvisioningStateGroup().isDelete()) {
              provisioningGroupWrappersForDelete.add(provisioningGroupWrapper);
              continue;
            }
            
            provisioningGroupWrapper.getProvisioningStateGroup().setDeleteMembershipAttributeValues(true);
          }
  
        } else if (provisioningGroupWrapper.getGcGrouperSyncGroup() != null 
            && provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget() != null && provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget()
            && provisioningGroupWrapper.getProvisioningStateGroup().isDelete() && provisioningGroupWrapper.getErrorCode() == GcGrouperSyncErrorCode.MEM) {
          provisioningGroupWrappersForDelete.add(provisioningGroupWrapper);
          continue;
        }
        
        // updates
        if (provisioningGroupWrapper.getProvisioningStateGroup().isSelectResultProcessed()) {
          
          if (provisioningGroupWrapper.getTargetProvisioningGroup() != null) {
            
            provisioningGroupWrappersForUpdate.add(provisioningGroupWrapper);
            continue;
            
          }
          
          
        } else {
          
          boolean doUpdate = provisioningGroupWrapper.getProvisioningStateGroup().isUpdate();
          doUpdate = doUpdate 
              || this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.groupAttributes;
  
          if (!doUpdate) {
            // if there's no changelog that says it was updated then it might just be a membership change so skip the update
            continue;
          }
  
          provisioningGroupWrappersForUpdate.add(provisioningGroupWrapper);
        }
      } catch (Exception e) {
        this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignGroupError(provisioningGroupWrapper, GcGrouperSyncErrorCode.ERR, provisioningGroupWrapper + ", " + GrouperUtil.getFullStackTrace(e));
      }
    }

    List<ProvisioningGroup> provisioningGroupsToInsert = new ArrayList<ProvisioningGroup>();
    
    if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isInsertGroups()) {
      for (ProvisioningGroupWrapper provisioningGroupWrapper : provisioningGroupWrappersForInsert) {
        provisioningGroupsToInsert.add(provisioningGroupWrapper.getGrouperTargetGroup());
      }
      addInternalObjectChangeForGroupsToInsert(provisioningGroupsToInsert);
    }
    this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().setProvisioningGroups(provisioningGroupsToInsert);
    
    List<ProvisioningGroup> provisioningGroupsToDelete = new ArrayList<>();
    
    int groupDeleteSkipsDueToUnmarkedProvisionable = 0;
    
    if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteGroups()) {
            
      if (!this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteGroupsIfUnmarkedProvisionable()) {
        // determine if non-provisionable groups are deleted in grouper or not
        Set<String> groupIdsTotal = new HashSet<String>();
        Map<String, ProvisioningGroupWrapper> groupIdsToProvisioningGroupWrapper = new HashMap<String, ProvisioningGroupWrapper>();
        
        for (ProvisioningGroupWrapper provisioningGroupWrapper : provisioningGroupWrappersForDelete) {
          ProvisioningGroup groupToDelete = null;
          
          if (provisioningGroupWrapper.getProvisioningStateGroup().isGroupExistsInGrouper() != null) {
            continue;
          }
          
          if (provisioningGroupWrapper.getTargetProvisioningGroup() != null) {
            groupToDelete = provisioningGroupWrapper.getTargetProvisioningGroup();
          } else {
            groupToDelete = provisioningGroupWrapper.getGrouperTargetGroup();
          }
          
          if (groupToDelete == null) {
            continue;
          }
          
          if (provisioningGroupWrapper.getGcGrouperSyncGroup() != null && !provisioningGroupWrapper.getGcGrouperSyncGroup().isProvisionable()) {
            String groupId = provisioningGroupWrapper.getGcGrouperSyncGroup().getGroupId();
            groupIdsTotal.add(groupId);
            groupIdsToProvisioningGroupWrapper.put(groupId, provisioningGroupWrapper);
          }
        }
        
        Set<String> groupIdsExistInGrouper = GrouperDAOFactory.getFactory().getGroup().findByUuids(groupIdsTotal, false)
            .stream()
            .filter(Objects::nonNull)
            .map(Group::getId)
            .collect(Collectors.toSet());
        
        for (String groupId : groupIdsTotal) {
          boolean groupExistsInGrouper = groupIdsExistInGrouper.contains(groupId);
          groupIdsToProvisioningGroupWrapper.get(groupId).getProvisioningStateGroup().setGroupExistsInGrouper(groupExistsInGrouper);
        }
      }
            
      for (ProvisioningGroupWrapper provisioningGroupWrapper : provisioningGroupWrappersForDelete) {
        
        ProvisioningGroup groupToDelete = null;
        
        if (provisioningGroupWrapper.getTargetProvisioningGroup() != null) {
          groupToDelete = provisioningGroupWrapper.getTargetProvisioningGroup();
        } else {
          groupToDelete = provisioningGroupWrapper.getGrouperTargetGroup();
        }
        
        if (groupToDelete == null) {
          continue;
        }
        
        boolean shouldDelete = false;
        
        if (!this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteGroupsIfUnmarkedProvisionable() && 
            provisioningGroupWrapper.getGcGrouperSyncGroup() != null && !provisioningGroupWrapper.getGcGrouperSyncGroup().isProvisionable()) {
          
          boolean groupExistsInGrouper = provisioningGroupWrapper.getProvisioningStateGroup().isGroupExistsInGrouper();
          
          if (groupExistsInGrouper) {
            groupDeleteSkipsDueToUnmarkedProvisionable++;
            continue;
          }
        }
        
        if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteGroupsIfNotExistInGrouper()) {
          shouldDelete = true;
        }
        
        if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteGroupsIfGrouperDeleted()) {
          
          if (provisioningGroupWrapper.getGcGrouperSyncGroup() != null 
              && provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget() != null && provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget()) {
            shouldDelete = true;
          }
          
        }
        
        if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteGroupsIfGrouperCreated()) {
          
          if (provisioningGroupWrapper.getGcGrouperSyncGroup() != null && provisioningGroupWrapper.getGcGrouperSyncGroup().isInTargetInsertOrExists() 
              && provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget() != null && provisioningGroupWrapper.getGcGrouperSyncGroup().getInTarget()) {
            shouldDelete = true;
          }
          
        }
        
        
        if (!shouldDelete) {
          continue;
        }
        
        // this could delete stuff in target that grouper doesnt track... 
        // at some point we can add that to failsafes but right now its not there...
        if (provisioningGroupWrapper.getGrouperProvisioningGroup() != null 
            && !StringUtils.isBlank(provisioningGroupWrapper.getGrouperProvisioningGroup().getId())) {
          this.groupUuidsToDelete.add(provisioningGroupWrapper.getGrouperProvisioningGroup().getId());
        }
        
        provisioningGroupsToDelete.add(groupToDelete);
        
        compareAttributesForDelete(groupToDelete);
        
      }
    }
    this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().setProvisioningGroups(provisioningGroupsToDelete);
    
    if (groupDeleteSkipsDueToUnmarkedProvisionable > 0) {
      this.getGrouperProvisioner().getDebugMap().put("groupDeleteSkipsDueToUnmarkedProvisionable", groupDeleteSkipsDueToUnmarkedProvisionable);
    }
    
    boolean behaviorIsUpdateGroups = (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isUpdateGroups() || 
        (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.groupAttributes &&
        (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isInsertMemberships() ||this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isDeleteMemberships())));
    
    if (behaviorIsUpdateGroups) {
      
      for (ProvisioningGroupWrapper provisioningGroupWrapper : provisioningGroupWrappersForUpdate) {
        
        ProvisioningGroup grouperTargetGroup = provisioningGroupWrapper.getGrouperTargetGroup();
        ProvisioningGroup targetProvisioningGroup = provisioningGroupWrapper.getTargetProvisioningGroup();
        
        compareAttributesForUpdate(provisioningGroupsToUpdate, grouperTargetGroup == null ? null : grouperTargetGroup.retrieveAttributes(),
            targetProvisioningGroup == null ? null : targetProvisioningGroup.retrieveAttributes(), grouperTargetGroup, targetProvisioningGroup);
        
      }
    }
    this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().setProvisioningGroups(provisioningGroupsToUpdate);

  }


  public void addInternalObjectChangeForEntitiesToInsert(
      List<ProvisioningEntity> provisioningEntitiesToInsert) {
    
    if (provisioningEntitiesToInsert == null) {
      return;
    }

    for (ProvisioningEntity provisioningEntity: GrouperUtil.nonNull(provisioningEntitiesToInsert)) {
      GrouperUtil.setClear(provisioningEntity.getInternal_objectChanges());
    }

    for (ProvisioningEntity entityToInsert : provisioningEntitiesToInsert) {

      compareAttributesForInsert(entityToInsert);
 
    }
  }



  public void addInternalObjectChangeForGroupsToInsert(
      List<ProvisioningGroup> provisioningGroupsToInsert) {
    
    if (provisioningGroupsToInsert == null) {
      return;
    }
    for (ProvisioningGroup provisioningGroup: GrouperUtil.nonNull(provisioningGroupsToInsert)) {
      GrouperUtil.setClear(provisioningGroup.getInternal_objectChanges());
    }

    for (ProvisioningGroup groupToInsert: provisioningGroupsToInsert) {
      
      compareAttributesForInsert(groupToInsert);
    }
  }


  public void compareTargetMemberships(Collection<ProvisioningMembershipWrapper> provisioningMembershipWrappers) { 
   
    if (GrouperUtil.length(provisioningMembershipWrappers) == 0) {
      return;
    }

    for (ProvisioningMembershipWrapper provisioningMembershipWrapper: GrouperUtil.nonNull(provisioningMembershipWrappers)) {
      ProvisioningMembership grouperTargetMembership = provisioningMembershipWrapper.getGrouperTargetMembership();
      if (grouperTargetMembership != null) {
        GrouperUtil.setClear(grouperTargetMembership.getInternal_objectChanges());
      }
    }

    {
      provisioningMembershipWrappers = new ArrayList<ProvisioningMembershipWrapper>(provisioningMembershipWrappers);
      Iterator<ProvisioningMembershipWrapper> iterator = provisioningMembershipWrappers.iterator();
      while (iterator.hasNext()) {
        ProvisioningMembershipWrapper provisioningMembershipWrapper = iterator.next();
        if (provisioningMembershipWrapper.getErrorCode() != null && !provisioningMembershipWrapper.getProvisioningStateMembership().isDelete()) {
          iterator.remove();
        }
      }
    }

    boolean handleRecalcs = true;

    // groups whose full membership list is being replaced below; memberships for these groups are
    // applied by the group replace, so they must be excluded from the individual insert/delete
    // computation to avoid double-applying (e.g. inserting a member the replace already adds).
    Set<ProvisioningGroup> groupsBeingReplaced = new HashSet<ProvisioningGroup>();

    // if replaceMemberships is enabled, replace the full group membership list here and skip the recalc below.
    // this is intentionally not gated on isSelectMembershipsInGeneral(): a target can both retrieve memberships
    // (to know current state and count inserts/deletes) and apply changes via a full group membership replace.
    if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isReplaceMemberships()) {
      
      handleRecalcs = false;
      
      Map<ProvisioningGroup, List<ProvisioningMembership>> provisioningMembershipsToReplace = new HashMap<ProvisioningGroup, List<ProvisioningMembership>>();
      
      for (ProvisioningMembershipWrapper provisioningMembershipWrapper: GrouperUtil.nonNull(provisioningMembershipWrappers)) { 
        
        boolean shouldReplace = provisioningMembershipWrapper.getProvisioningStateMembership().isSelectResultProcessed() || this.grouperProvisioner.retrieveGrouperProvisioningBehavior().getGrouperProvisioningType().isFullSync();
        if (!shouldReplace) {
          
          shouldReplace = !(GrouperUtil.booleanValue(this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter()
                .getGrouperProvisionerDaoCapabilities().getCanRetrieveMembership(), false)
              || GrouperUtil.booleanValue(this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter().getGrouperProvisionerDaoCapabilities().getCanRetrieveMemberships(), false));
          
          shouldReplace = shouldReplace && !(GrouperUtil.booleanValue(this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter()
              .getGrouperProvisionerDaoCapabilities().getCanInsertMembership(), false)
            || GrouperUtil.booleanValue(this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter().getGrouperProvisionerDaoCapabilities().getCanInsertMemberships(), false));
        }
        if (shouldReplace) {

          // for target-only memberships (in target, not in grouper) the grouperTargetMembership
          // is null; fall back to the wrapper's group wrapper so we can still key by the
          // grouperTargetGroup (same key non-null cases would use) and skip the membership add
          ProvisioningMembership grouperTargetMembership = provisioningMembershipWrapper.getGrouperTargetMembership();
          ProvisioningGroup provisioningGroup;
          if (grouperTargetMembership != null) {
            provisioningGroup = grouperTargetMembership.getProvisioningGroup();
          } else {
            ProvisioningGroupWrapper groupWrapper = provisioningMembershipWrapper.getProvisioningGroupWrapper();
            provisioningGroup = groupWrapper == null ? null : groupWrapper.getGrouperTargetGroup();
          }
          if (provisioningGroup == null) {
            continue;
          }
          if (provisioningGroup.getProvisioningGroupWrapper().getProvisioningStateGroup().isDelete()) {
            continue;
          }
          // this group's membership list is being replaced, so any of its memberships (adds or
          // removes) are handled here and must be skipped in the individual insert pass below
          groupsBeingReplaced.add(provisioningGroup);
          // ensure the group has a replace entry even when all of its memberships are being removed,
          // so the replace pushes the full (possibly empty) desired list and drops stale members;
          // otherwise a group that lost its last member would never be reconciled
          List<ProvisioningMembership> provisioningMemberships = provisioningMembershipsToReplace.get(provisioningGroup);
          if (provisioningMemberships == null) {
            provisioningMemberships = new ArrayList<ProvisioningMembership>();
            provisioningMembershipsToReplace.put(provisioningGroup, provisioningMemberships);
          }
          if (grouperTargetMembership != null
              && !provisioningMembershipWrapper.getProvisioningStateMembership().isDelete()) {
            provisioningMemberships.add(grouperTargetMembership);
          }

        }
      }
      
      this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectReplaces()
      .setProvisioningMemberships(provisioningMembershipsToReplace);
        
    }
    
    Map<Object, ProvisioningMembership> grouperMatchingIdToTargetMembership = new HashMap<Object, ProvisioningMembership>();
    Map<Object, ProvisioningMembership> targetMatchingIdToTargetMembership = new HashMap<Object, ProvisioningMembership>();
    
    List<ProvisioningMembership> grouperTargetMembershipsWithNullIds = new ArrayList<ProvisioningMembership>();
    
    for (ProvisioningMembershipWrapper provisioningMembershipWrapper: GrouperUtil.nonNull(provisioningMembershipWrappers)) {
      
      // if the target cannot recalc a membership then handle with the replace above and skip it here
      if (!handleRecalcs && provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject()) {
        continue;
      }
      
      ProvisioningMembership grouperTargetMembership = provisioningMembershipWrapper.getGrouperTargetMembership();
      
      if (grouperTargetMembership != null && grouperTargetMembership.getProvisioningMembershipWrapper() == null ) {
        continue;
      }
      
      ProvisioningMembership targetProvisioningMembership = provisioningMembershipWrapper.getTargetProvisioningMembership();
      
      Object grouperMatchingId = null;
      if (grouperTargetMembership != null && GrouperUtil.length(grouperTargetMembership.getMatchingIdAttributeNameToValues()) > 0) {
        grouperMatchingId = grouperTargetMembership.getMatchingIdAttributeNameToValues().iterator().next().getAttributeValue(); 
      }
      Object targetMatchingId = null;
      if (targetProvisioningMembership != null && GrouperUtil.length(targetProvisioningMembership.getMatchingIdAttributeNameToValues()) > 0) {
        targetMatchingId = targetProvisioningMembership.getMatchingIdAttributeNameToValues().iterator().next().getAttributeValue(); 
      }
      
      if (!GrouperUtil.isBlank(grouperMatchingId)) {
        grouperMatchingIdToTargetMembership.put(grouperMatchingId, grouperTargetMembership);
      } else if (grouperTargetMembership != null) {
        grouperTargetMembershipsWithNullIds.add(grouperTargetMembership);
      }

      if (!GrouperUtil.isBlank(targetMatchingId)) {
        targetMatchingIdToTargetMembership.put(targetMatchingId, targetProvisioningMembership);
      }
    }
    
    GrouperProvisioningBehavior grouperProvisioningBehavior = this.grouperProvisioner.retrieveGrouperProvisioningBehavior();
    {
      // memberships to insert
      Set<Object> matchingIdsToInsert = new HashSet<Object>();
      for (Object key : grouperMatchingIdToTargetMembership.keySet()) {
        ProvisioningMembership grouperTargetMembership = grouperMatchingIdToTargetMembership.get(key);
        
        if (grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().isDelete()) {
          continue;
        }

        // in replace mode, this group's full membership list is applied by the group replace above,
        // so do not also insert its memberships individually (that would duplicate what the replace
        // already adds). removals are still handled by the delete pass below or by the replace itself.
        if (!handleRecalcs && groupsBeingReplaced.contains(grouperTargetMembership.getProvisioningGroup())) {
          continue;
        }
        
        if (grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().isSelectResultProcessed() || this.grouperProvisioner.getProvisioningStateGlobal().isSelectResultProcessedMemberships()) {
          matchingIdsToInsert.add(key);
        } else if (grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().getGrouperIncrementalDataAction() == GrouperIncrementalDataAction.insert) {
          // I dont think we need this case
          matchingIdsToInsert.add(key);
        } else if (grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().isCreate()) {
          matchingIdsToInsert.add(key);
        }
        
      }

      matchingIdsToInsert.removeAll(targetMatchingIdToTargetMembership.keySet());
      
      if (grouperProvisioningBehavior.isInsertMemberships()) {

        List<ProvisioningMembership> provisioningMembershipsToInsert = new ArrayList<ProvisioningMembership>();
        
        for (Object groupIdEntityIdToInsert: matchingIdsToInsert) {
          ProvisioningMembership membershipToInsert = grouperMatchingIdToTargetMembership.get(groupIdEntityIdToInsert);

          if (shouldSkipMembershipAttributeInsertDueToUnresolvableSubject(membershipToInsert, null, null)) {
            GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "unresolvableIgnoreMembership", 1);
            continue;
          }
          
          if (!membershipToInsert.getProvisioningMembershipWrapper().getProvisioningStateMembership().isInGrouper()) {
            GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "insertMembershipIgnoreNotInGrouper", 1);
            continue;
          }
          
          this.membershipAddCount++;
          countAddMembershipObjectCount(membershipToInsert);
          compareAttributesForInsert(membershipToInsert);
    
          provisioningMembershipsToInsert.add(membershipToInsert);
        }
    
        this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().setProvisioningMemberships(provisioningMembershipsToInsert);
      }      
    
      // memberships to delete
      Set<Object> groupIdEntityIdsToDelete = new HashSet<Object>();
      int membershipDeleteSkipsDueToGroupError = 0;
      int membershipDeleteSkipsDueToEntityError = 0;
      for (Object key : targetMatchingIdToTargetMembership.keySet()) {
        ProvisioningMembership grouperTargetMembership = targetMatchingIdToTargetMembership.get(key);
        if (grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().isSelectResultProcessed()
            && (grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().isDelete()
                || grouperTargetMembership.getProvisioningMembershipWrapper().getGrouperTargetMembership() == null)) {
          ProvisioningGroupWrapper provisioningGroupWrapper = grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningGroupWrapper();
          if (provisioningGroupWrapper != null && provisioningGroupWrapper.getErrorCode() != null) {
            membershipDeleteSkipsDueToGroupError++;
            continue;
          }
          ProvisioningEntityWrapper provisioningEntityWrapper = grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningEntityWrapper();
          if (provisioningEntityWrapper != null && provisioningEntityWrapper.getErrorCode() != null) {
            membershipDeleteSkipsDueToEntityError++;
            continue;
          }
          groupIdEntityIdsToDelete.add(key);
        }
      }
      if (membershipDeleteSkipsDueToGroupError > 0) {
        GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "membershipDeleteSkipsDueToGroupError", membershipDeleteSkipsDueToGroupError);
      }
      if (membershipDeleteSkipsDueToEntityError > 0) {
        GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "membershipDeleteSkipsDueToEntityError", membershipDeleteSkipsDueToEntityError);
      }
      for (Object key : grouperMatchingIdToTargetMembership.keySet()) {
        ProvisioningMembership grouperTargetMembership = grouperMatchingIdToTargetMembership.get(key);
        if (!grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().isSelectResultProcessed()) {
          if  (grouperTargetMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().isDelete()
                  && (grouperTargetMembership.getProvisioningMembershipWrapper().getTargetProvisioningMembership() != null 
                  || grouperTargetMembership.getProvisioningMembershipWrapper().getGcGrouperSyncMembership().isInTarget()
                  || (!this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsInGeneral()
                      && !this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isReplaceMemberships()))) {
            groupIdEntityIdsToDelete.add(key);
          }
        }
      }

      {
        List<ProvisioningMembership> provisioningMembershipsToDelete = new ArrayList<ProvisioningMembership>();

        for (Object matchingIdToDelete: groupIdEntityIdsToDelete) {
          ProvisioningMembership membershipToDelete = targetMatchingIdToTargetMembership.get(matchingIdToDelete);
          
          if (membershipToDelete == null) {
            // target probably doesn't allow retrieving memberships so we need to send membership delete based on grouper side only
            membershipToDelete = grouperMatchingIdToTargetMembership.get(matchingIdToDelete);
          }
          
          
          ProvisioningMembershipWrapper provisioningMembershipWrapper = membershipToDelete.getProvisioningMembershipWrapper();
          
          GcGrouperSyncMembership gcGrouperSyncMembership = provisioningMembershipWrapper.getGcGrouperSyncMembership();
          if (grouperProvisioningBehavior.isDeleteMembership(provisioningMembershipWrapper)) {
            this.membershipDeleteCount++;
            countDeleteMembershipObjectCount(provisioningMembershipWrapper.getGrouperProvisioningMembership());

//            boolean shouldDelete = false;
//            
//            if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteMembershipsIfNotExistInGrouper()) {
//              shouldDelete = true;
//            }
//            
//            if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteMembershipsIfGrouperDeleted()) {
//              
//              if (gcGrouperSyncMembership != null && gcGrouperSyncMembership.isInTarget()) {
//                shouldDelete = true;
//              }
//              
//            }
//            
//            if (this.grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteMembershipsIfGrouperCreated()) {
//              
//              if (gcGrouperSyncMembership != null && gcGrouperSyncMembership.isInTargetInsertOrExists() && gcGrouperSyncMembership.isInTarget()) {
//                shouldDelete = true;
//              }
//              
//            }
//            
//            if (!shouldDelete) {
//              continue;
//            }

            provisioningMembershipsToDelete.add(membershipToDelete);

            compareAttributesForDelete(membershipToDelete);
          }
        }

        this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().setProvisioningMemberships(provisioningMembershipsToDelete);
      }
      
      // memberships to update
      Set<Object> matchingIdsToUpdate = new HashSet<Object>(targetMatchingIdToTargetMembership.keySet());
      matchingIdsToUpdate.addAll(grouperMatchingIdToTargetMembership.keySet());
      matchingIdsToUpdate.removeAll(matchingIdsToInsert);
      matchingIdsToUpdate.removeAll(groupIdEntityIdsToDelete);
      
      if (grouperProvisioningBehavior.isUpdateMemberships()) {

        List<ProvisioningMembership> provisioningMembershipsToUpdate = new ArrayList<ProvisioningMembership>();
        
        for (Object matchingIdToUpdate: matchingIdsToUpdate) {
          ProvisioningMembership grouperTargetMembership = grouperMatchingIdToTargetMembership.get(matchingIdToUpdate);
          ProvisioningMembership targetProvisioningMembership = targetMatchingIdToTargetMembership.get(matchingIdToUpdate);
          
          compareAttributesForUpdate(provisioningMembershipsToUpdate, grouperTargetMembership == null ? null : grouperTargetMembership.retrieveAttributes(),
              targetProvisioningMembership == null ? null : targetProvisioningMembership.retrieveAttributes(), grouperTargetMembership, targetProvisioningMembership);
          
        }
        
        this.grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().setProvisioningMemberships(provisioningMembershipsToUpdate);
      }
    }
  }

  /**
   * 
   * @param grouperProvisioningMembership
   */
  private void countDeleteMembershipObjectCount(ProvisioningMembership grouperProvisioningMembership) {
    if (grouperProvisioningMembership == null) {
      return;
    }
    ProvisioningGroup provisioningGroup = grouperProvisioningMembership.getProvisioningGroup();
    if (provisioningGroup == null) {
      return;
    }
    String groupUuid = provisioningGroup.getId();
    if (StringUtils.isBlank(groupUuid)) {
      return;
    }
    Integer count = this.groupUuidToMembershipDeleteCount.get(groupUuid);
    if (count == null) {
      count = 0;
    }
    count++;
    this.groupUuidToMembershipDeleteCount.put(groupUuid, count);
  }


  public void compareTargetObjects() {

    this.matchErrorMembershipValues = null;
    compareTargetGroups(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers());
    compareTargetEntities(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers());
    compareTargetMemberships(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers());
    
    addGroupDefaultMembershipAttributeValueIfAllRemoved(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups());
    addEntityDefaultMembershipAttributeValueIfAllRemoved(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningEntities());
    
    removeGroupDefaultMembershipAttributeValueIfAnyAdded(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups());
    
    Map<String, Object> debugMap = this.getGrouperProvisioner().getDebugMap();
    
    {
      int groupInserts = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningGroups());
      if (groupInserts > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("groupInsertsAfterCompare", groupInserts);
      }
    }
    {
      int groupUpdates = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups());
      if (groupUpdates > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("groupUpdatesAfterCompare", groupUpdates);
      }
    }
    {
      int groupDeletes = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningGroups());
      if (groupDeletes > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("groupDeletesAfterCompare", groupDeletes);
      }
    }
    {
      int entityInserts = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningEntities());
      if (entityInserts > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("entityInsertsAfterCompare", entityInserts);
      }
    }
    {
      int entityUpdates = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningEntities());
      if (entityUpdates > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("entityUpdatesAfterCompare", entityUpdates);
      }
    }
    {
      int entityDeletes = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningEntities());
      if (entityDeletes > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("entityDeletesAfterCompare", entityDeletes);
      }
    }
    {
      int membershipInserts = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningMemberships());
      if (membershipInserts > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("membershipInsertsAfterCompare", membershipInserts);
      }
    }
    {
      int membershipUpdates = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningMemberships());
      if (membershipUpdates > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("membershipUpdatesAfterCompare", membershipUpdates);
      }
    }
    {
      int membershipDeletes = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningMemberships());
      if (membershipDeletes > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("membershipDeletesAfterCompare", membershipDeletes);
      }
    }
    {
      int membershipReplaces = GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningDataChanges().getTargetObjectReplaces().getProvisioningMemberships());
      if (membershipReplaces > 0 || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
        debugMap.put("membershipReplacesAfterCompare", membershipReplaces);
      }
    }
  
  }


  public void addGroupDefaultMembershipAttributeValueIfAllRemoved(List<ProvisioningGroup> grouperTargetGroupsForUpdate) {
    
    if (grouperTargetGroupsForUpdate == null || grouperTargetGroupsForUpdate.size() == 0) {
      return;
    }
   
    GrouperProvisioningBehaviorMembershipType grouperProvisioningBehaviorMembershipType = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType();
    
    if (grouperProvisioningBehaviorMembershipType != GrouperProvisioningBehaviorMembershipType.groupAttributes) {
      return;
    }
    
    String attributeForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
    
    GrouperProvisioningConfigurationAttribute attribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetGroupAttributeNameToConfig().get(attributeForMemberships);
    
    if (attribute == null || StringUtils.isBlank(attribute.getDefaultValue())) {
      return;
    }
    
    String defaultMassagedValue = attribute.getDefaultValue();
    if (StringUtils.equals(attribute.getDefaultValue(), "<emptyString>")) {
      defaultMassagedValue = "";
    }

    for (ProvisioningGroup grouperTargetGroupForUpdate : grouperTargetGroupsForUpdate) {
      
      boolean hasMembershipInsert = false;
      boolean hasMembershipInsertNonDefault = false;
      boolean hasMembershipDeleteDefault = false;

      int countMembershipDelete = 0;
      
      
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(grouperTargetGroupForUpdate.getInternal_objectChanges())) {
        
        if (!StringUtils.equals(attributeForMemberships, provisioningObjectChange.getAttributeName())) {
          continue;
        }
        
        if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.insert) {
          hasMembershipInsert = true;
          
          if (!StringUtils.equals(defaultMassagedValue, GrouperUtil.stringValue(provisioningObjectChange.getNewValue()))) {
            hasMembershipInsertNonDefault = true;
          }
          
        }
        
        if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.delete) {
          countMembershipDelete++;
          
          if (StringUtils.equals(defaultMassagedValue, GrouperUtil.stringValue(provisioningObjectChange.getOldValue()))) {
            hasMembershipDeleteDefault = true;
          }
          
        }
        
      }
      
      if (!hasMembershipInsertNonDefault && hasMembershipDeleteDefault) {
        Iterator<ProvisioningObjectChange> iterator = grouperTargetGroupForUpdate.getInternal_objectChanges().iterator();
        while (iterator.hasNext()) {
          ProvisioningObjectChange provisioningObjectChange = iterator.next();
          if (!StringUtils.equals(attributeForMemberships, provisioningObjectChange.getAttributeName())) {
            continue;
          }
          // remove inserts and deletes with membership and default value
          if ((provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.insert
              && StringUtils.equals(defaultMassagedValue, GrouperUtil.stringValue(provisioningObjectChange.getNewValue())))
              || (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.delete
                  && StringUtils.equals(defaultMassagedValue, GrouperUtil.stringValue(provisioningObjectChange.getOldValue())))) {
            iterator.remove();
          }
        }
      }
      
      if (countMembershipDelete == 0 || hasMembershipInsert == true) {
        continue;
      }
      
      int membershipCountForGroup = this.grouperProvisioner.retrieveGrouperDao().retrieveMembershipCountForGroup(grouperTargetGroupForUpdate.getProvisioningGroupWrapper());

      ProvisioningGroupWrapper provisioningGroupWrapper = grouperTargetGroupForUpdate.getProvisioningGroupWrapper();
      GcGrouperSyncGroup gcGrouperSyncGroup = provisioningGroupWrapper == null ? null : provisioningGroupWrapper.getGcGrouperSyncGroup();
      boolean groupProvisionable = gcGrouperSyncGroup == null || gcGrouperSyncGroup.isProvisionable();
      
      if (groupProvisionable && membershipCountForGroup > countMembershipDelete) {
        continue;
      }
      
      ProvisioningObjectChange defaultObjectChange = new ProvisioningObjectChange();
      defaultObjectChange.setAttributeName(attributeForMemberships);
      if (StringUtils.equals(attribute.getDefaultValue(), "<emptyString>")) {
        defaultObjectChange.setNewValue("");
      } else {
        defaultObjectChange.setNewValue(attribute.getDefaultValue());
      }
      defaultObjectChange.setProvisioningObjectChangeAction(ProvisioningObjectChangeAction.insert);
      grouperTargetGroupForUpdate.addInternal_objectChange(defaultObjectChange);
      
    }
    
    
  }
  
  public void removeGroupDefaultMembershipAttributeValueIfAnyAdded(List<ProvisioningGroup> grouperTargetGroupsForUpdate) {
    
    if (grouperTargetGroupsForUpdate == null || grouperTargetGroupsForUpdate.size() == 0) {
      return;
    }
   
    GrouperProvisioningBehaviorMembershipType grouperProvisioningBehaviorMembershipType = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType();
    
    if (grouperProvisioningBehaviorMembershipType != GrouperProvisioningBehaviorMembershipType.groupAttributes) {
      return;
    }
    
    String attributeForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
    
    GrouperProvisioningConfigurationAttribute attribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetGroupAttributeNameToConfig().get(attributeForMemberships);
    
    if (attribute == null || StringUtils.isBlank(attribute.getDefaultValue())) {
      return;
    }
    
    for (ProvisioningGroup grouperTargetGroupForUpdate : grouperTargetGroupsForUpdate) {
      
      boolean hasMembershipDelete = false;
      int countMembershipInsert = 0;
      
      
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(grouperTargetGroupForUpdate.getInternal_objectChanges())) {
        
        if (!StringUtils.equals(attributeForMemberships, provisioningObjectChange.getAttributeName())) {
          continue;
        }
        
        if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.delete) {
          hasMembershipDelete = true;
        }
        
        if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.insert) {
          countMembershipInsert++;
        }
        
      }
      
      if (countMembershipInsert == 0 || hasMembershipDelete == true) {
        continue;
      }
      
      int membershipCountForGroup = this.grouperProvisioner.retrieveGrouperDao().retrieveMembershipCountForGroup(grouperTargetGroupForUpdate.getProvisioningGroupWrapper());
      
      if (membershipCountForGroup > 0) {
        continue;
      }
      
      ProvisioningObjectChange defaultObjectChange = new ProvisioningObjectChange();
      defaultObjectChange.setAttributeName(attributeForMemberships);
      if (StringUtils.equals(attribute.getDefaultValue(), "<emptyString>")) {
        defaultObjectChange.setOldValue("");
      } else {
        defaultObjectChange.setOldValue(attribute.getDefaultValue());
      }
      defaultObjectChange.setProvisioningObjectChangeAction(ProvisioningObjectChangeAction.delete);
      grouperTargetGroupForUpdate.addInternal_objectChange(defaultObjectChange);
      
    }
    
    
  }
  
  
  public void addEntityDefaultMembershipAttributeValueIfAllRemoved(List<ProvisioningEntity> grouperTargetEntitiesForUpdate) {
    
    if (grouperTargetEntitiesForUpdate == null || grouperTargetEntitiesForUpdate.size() == 0) {
      return;
    }
    
    GrouperProvisioningBehaviorMembershipType grouperProvisioningBehaviorMembershipType = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType();
    
    if (grouperProvisioningBehaviorMembershipType != GrouperProvisioningBehaviorMembershipType.entityAttributes) {
      return;
    }
    
    String attributeForMemberships = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
    
    GrouperProvisioningConfigurationAttribute attribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetGroupAttributeNameToConfig().get(attributeForMemberships);
    
    if (attribute == null || StringUtils.isBlank(attribute.getDefaultValue())) {
      return;
    }
    
    for (ProvisioningEntity grouperTargetEntityForUpdate : grouperTargetEntitiesForUpdate) {
      
      boolean hasMembershipInsert = false;
      int countMembershipDelete = 0;
      
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(grouperTargetEntityForUpdate.getInternal_objectChanges())) {
        
        if (!StringUtils.equals(attributeForMemberships, provisioningObjectChange.getAttributeName())) {
          continue;
        }
        
        if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.insert) {
          hasMembershipInsert = true;
        }
        
        if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.delete) {
          countMembershipDelete++;
        }
        
      }
      
      if (countMembershipDelete == 0 || hasMembershipInsert == true) {
        continue;
      }
      
      int membershipCountForEntity = this.grouperProvisioner.retrieveGrouperDao().retrieveMembershipCountForEntity(grouperTargetEntityForUpdate.getProvisioningEntityWrapper());

      ProvisioningEntityWrapper provisioningEntityWrapper = grouperTargetEntityForUpdate.getProvisioningEntityWrapper();
      GcGrouperSyncMember gcGrouperSyncMember = provisioningEntityWrapper == null ? null : provisioningEntityWrapper.getGcGrouperSyncMember();
      boolean entityProvisionable = gcGrouperSyncMember == null || gcGrouperSyncMember.isProvisionable();
      
      if (entityProvisionable && membershipCountForEntity > countMembershipDelete) {
        continue;
      }

      if (membershipCountForEntity > countMembershipDelete) {
        continue;
      }
      
      ProvisioningObjectChange defaultObjectChange = new ProvisioningObjectChange();
      defaultObjectChange.setAttributeName(attributeForMemberships);
      if (StringUtils.equals(attribute.getDefaultValue(), "<emptyString>")) {
        defaultObjectChange.setNewValue("");
      } else {
        defaultObjectChange.setNewValue(attribute.getDefaultValue());
      }
      defaultObjectChange.setProvisioningObjectChangeAction(ProvisioningObjectChangeAction.insert);
      grouperTargetEntityForUpdate.addInternal_objectChange(defaultObjectChange);
      
    }
    
    
  }


  private void countAddMembershipObjectCount(ProvisioningAttribute provisioningAttribute, Object value) {
    
    if (provisioningAttribute == null) {
      return;
    }
      
    Map<Object, ProvisioningMembershipWrapper> valueToProvisioningMembershipWrapper = 
        provisioningAttribute.getValueToProvisioningMembershipWrapper();
  
    if (valueToProvisioningMembershipWrapper != null) {
      ProvisioningMembershipWrapper provisioningMembershipWrapper = valueToProvisioningMembershipWrapper.get(value);
      if (provisioningMembershipWrapper == null) {
        return;
      }
      countAddMembershipObjectCount(provisioningMembershipWrapper.getGrouperProvisioningMembership());
    }
  }


  /**
   * 
   * @param grouperProvisioningMembership
   */
  private void countAddMembershipObjectCount(ProvisioningMembership grouperProvisioningMembership) {
    if (grouperProvisioningMembership == null) {
      return;
    }
    ProvisioningGroup provisioningGroup = grouperProvisioningMembership.getProvisioningGroup();
    if (provisioningGroup == null) {
      return;
    }
    String groupUuid = provisioningGroup.getId();
    if (StringUtils.isBlank(groupUuid)) {
      return;
    }
    Integer count = this.groupUuidToMembershipAddCount.get(groupUuid);
    if (count == null) {
      count = 0;
    }
    count++;
    this.groupUuidToMembershipAddCount.put(groupUuid, count);
  }
  
  private void removeAllWithCaseSensitivityCheck(String attributeName, Collection c1, Collection c2, ProvisioningUpdatable provisioningUpdatable) {
    GrouperProvisioningConfigurationAttribute grouperProvisioningConfigurationAttribute = null;
    
    if (provisioningUpdatable instanceof ProvisioningEntity) {
      grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetEntityAttributeNameToConfig().get(attributeName);
    } else if (provisioningUpdatable instanceof ProvisioningGroup) {
      grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetGroupAttributeNameToConfig().get(attributeName);
    } else if (provisioningUpdatable instanceof ProvisioningMembership) {
      grouperProvisioningConfigurationAttribute = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getTargetMembershipAttributeNameToConfig().get(attributeName);
    }
    
    if (grouperProvisioningConfigurationAttribute == null || grouperProvisioningConfigurationAttribute.isCaseSensitiveCompare()) {
      c1.removeAll(c2);
      return;
    }

    Set<String> c2LowerCaseStrings = new HashSet<String>();
    for (Object obj2 : c2) {
      if (obj2 instanceof String) {
        c2LowerCaseStrings.add(((String)obj2).toLowerCase());
      }
    }
    
    Iterator iterator1 = c1.iterator();
    while (iterator1.hasNext()) {
      Object obj1 = iterator1.next();
      if (obj1 instanceof String) {
        String str1 = (String) obj1;
        if (c2LowerCaseStrings.contains(str1.toLowerCase())) {
          iterator1.remove();
        }
      } else {
        if (c2.contains(obj1)) {
          iterator1.remove();
        }
      }
    }
  }
}
