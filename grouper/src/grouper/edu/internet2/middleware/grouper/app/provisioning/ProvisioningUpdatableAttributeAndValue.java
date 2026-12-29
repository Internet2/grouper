package edu.internet2.middleware.grouper.app.provisioning;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.builder.EqualsBuilder;
import org.apache.commons.lang3.builder.HashCodeBuilder;

import edu.internet2.middleware.grouper.misc.GrouperCloneable;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;

/**
 * 
 * @author mchyzer
 *
 */
public class ProvisioningUpdatableAttributeAndValue implements GrouperCloneable {

  private GrouperProvisioner grouperProvisioner;
  
  /**
   * compare value might be different than the actual value
   */
  private String compareValue;
  
  /**
   * compare value might be different than the actual value
   * @return
   */
  public String getCompareValue() {
    return compareValue;
  }

  /**
   * compare value might be different than the actual value
   * @param compareValue
   */
  public void setCompareValue(String compareValue) {
    this.compareValue = compareValue;
  }

  /**
   * for a membership matching id that is a MultiKey: the keys as strings, compared instead of a compareValue string of
   * the whole MultiKey to save memory.  This is the MultiKey itself if its keys are all strings
   */
  private MultiKey compareMultiKey;

  /**
   * @param multiKey
   * @return the multiKey if its keys are all strings, else a MultiKey of each key as a string, like MultiKey.toString()
   */
  private static MultiKey compareMultiKey(MultiKey multiKey) {
    boolean allStrings = true;
    for (int i = 0; i < multiKey.size(); i++) {
      if (!(multiKey.getKey(i) instanceof String)) {
        allStrings = false;
        break;
      }
    }
    if (allStrings) {
      return multiKey;
    }
    Object[] keys = new Object[multiKey.size()];
    for (int i = 0; i < multiKey.size(); i++) {
      keys[i] = String.valueOf(multiKey.getKey(i));
    }
    return new MultiKey(keys);
  }

  /** 
   * clone an object (deep clone, on fields that make sense)
   * @see Object#clone()
   * @return the clone of the object
   */
  public Object clone() {
    ProvisioningUpdatableAttributeAndValue clone = new ProvisioningUpdatableAttributeAndValue();
    clone.grouperProvisioner = this.grouperProvisioner;
    clone.attributeName = this.attributeName;
    clone.attributeValue = this.attributeValue;
    clone.compareValue = this.compareValue;
    clone.compareMultiKey = this.compareMultiKey;
    clone.currentValue = this.currentValue;
    return clone;
  }

  
  @Override
  public String toString() {
    return "[" + this.attributeName + ", val: " + this.attributeValue + ", compareVal: " + (this.compareMultiKey != null ? this.compareMultiKey : this.compareValue) + (this.currentValue == null ? "" : (", currentValue: " + this.currentValue) ) + "]";
  }

  /**
   * 
   */
  private ProvisioningUpdatableAttributeAndValue() {
  }

  /**
   * 
   * @param attributeName
   * @param attributeValue
   */
  public ProvisioningUpdatableAttributeAndValue(GrouperProvisioner grouperProvisioner, String attributeName, Object attributeValue, 
      GrouperProvisioningConfigurationAttributeType grouperProvisioningConfigurationAttributeType) {
    super();
    this.grouperProvisioner = grouperProvisioner;
    this.attributeName = attributeName;
    this.attributeValue = attributeValue;
    
    if (grouperProvisioningConfigurationAttributeType == GrouperProvisioningConfigurationAttributeType.group) {
      this.compareValue = this.grouperProvisioner
          .retrieveGrouperProvisioningCompare().attributeValueForCompareGroup(
          attributeName, attributeValue);
    } else if (grouperProvisioningConfigurationAttributeType == GrouperProvisioningConfigurationAttributeType.entity) {
      this.compareValue = this.grouperProvisioner
          .retrieveGrouperProvisioningCompare().attributeValueForCompareEntity(
          attributeName, attributeValue);
    } else if (grouperProvisioningConfigurationAttributeType == GrouperProvisioningConfigurationAttributeType.membership) {
      if (attributeValue instanceof MultiKey) {
        this.compareMultiKey = compareMultiKey((MultiKey)attributeValue);
      } else {
        this.compareValue = GrouperUtil.stringValue(attributeValue);
      }
    } else {
      throw new RuntimeException("Not expecting type: " + grouperProvisioningConfigurationAttributeType);
    }
  }

  /**
   * if this is a current value or a past value.  This is only applicable on the Grouper side which holds past values
   */
  private Boolean currentValue = null;

  /**
   * if this is a current value or a past value.  This is only applicable on the Grouper side which holds past values
   * @return
   */
  public Boolean getCurrentValue() {
    return currentValue;
  }

  /**
   * if this is a current value or a past value.  This is only applicable on the Grouper side which holds past values
   * @param currentValue
   */
  public void setCurrentValue(Boolean currentValue) {
    this.currentValue = currentValue;
  }

  /**
   * attribute name
   */
  private String attributeName;

  /**
   * this is generally a string, perhaps and integer, or a multikey
   */
  private Object attributeValue;

  /**
   * 
   * @return
   */
  public String getAttributeName() {
    return attributeName;
  }

  public void setAttributeName(String attributeName) {
    this.attributeName = attributeName;
    this.hashCode = -1;
  }

  public Object getAttributeValue() {
    return attributeValue;
  }

  public void setAttributeValue(Object attributeValue) {
    this.attributeValue = attributeValue;
    this.hashCode = -1;
  }

  private int hashCode = -1;
  
  @Override
  public int hashCode() {
    if (this.hashCode == -1) {
      // the default multiplier (37) and MultiKey.hashCode() have many collisions if the keys are short numeric ids,
      // which makes matching many memberships slow, so use a large one and append each key
      HashCodeBuilder hashCodeBuilder = new HashCodeBuilder(17, 1000003)
          .append( this.attributeName)
          .append( this.compareValue);
      if (this.compareMultiKey != null) {
        for (int i = 0; i < this.compareMultiKey.size(); i++) {
          hashCodeBuilder.append(this.compareMultiKey.getKey(i));
        }
      }
      this.hashCode = hashCodeBuilder.toHashCode();
    }
    return this.hashCode;
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj)
      return true;
    if (obj == null)
      return false;
    if (getClass() != obj.getClass())
      return false;
    ProvisioningUpdatableAttributeAndValue other = (ProvisioningUpdatableAttributeAndValue) obj;

    return new EqualsBuilder()
      .append(this.attributeName, other.attributeName)
      .append(this.compareValue, other.compareValue)
      .append(this.compareMultiKey, other.compareMultiKey)
      .isEquals();
  }
  
  
  
}
