/**
 * Copyright 2014 Internet2
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
/*--
$Id: SubjectImpl.java,v 1.1 2009-09-02 05:40:10 mchyzer Exp $
$Date: 2009-09-02 05:40:10 $
 
Copyright 2005 Internet2 and Stanford University.  All Rights Reserved.
See doc/license.txt in this distribution.
 */
package edu.internet2.middleware.subject.provider;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.collections.map.CaseInsensitiveMap;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.builder.HashCodeBuilder;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import edu.internet2.middleware.grouper.subj.GrouperJdbcSourceAdapter2_5;
import edu.internet2.middleware.grouper.subj.GrouperLdapSourceAdapter2_5;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.subject.Source;
import edu.internet2.middleware.subject.Subject;
import edu.internet2.middleware.subject.SubjectCaseInsensitiveMap;
import edu.internet2.middleware.subject.SubjectCaseInsensitiveMapImpl;
import edu.internet2.middleware.subject.SubjectCaseInsensitiveSet;
import edu.internet2.middleware.subject.SubjectCaseInsensitiveSetImpl;
import edu.internet2.middleware.subject.SubjectType;

import edu.internet2.middleware.subject.config.SubjectConfig;

/**
 * Base Subject implementation.  Subclass this to change behavior
 */
@SuppressWarnings("serial")
public class SubjectImpl implements Subject {

  /**
   * turn some strings into a map, every other is a name or value of attribute
   * @param strings
   * @return the map (never null)
   */
  public static Map<String, Set<String>> toAttributeMap(String... strings) {
    Map<String, Set<String>> map = new SubjectCaseInsensitiveMapImpl<String, Set<String>>();
    if (strings != null) {
      if (strings.length % 2 != 0) {
        throw new RuntimeException("Must pass in an odd number of strings: " + strings.length);
      }
      for (int i=0;i<strings.length;i+=2) {
        Set<String> set = new LinkedHashSet<String>();
        set.add(strings[i+1]);
        map.put(strings[i], set);
      }
    }
    return map;
  }
  
  /**
   * @see java.lang.Object#toString()
   */
  @Override
  public String toString() {
    return toStringStatic(this);
  }


  /**
   * toString
   * @param subject
   * @return string
   */
  public static String toStringStatic(Subject subject) {
    String name = subject.getName();
    return "Subject id: " + subject.getId() + ", sourceId: " + subject.getSourceId() + 
      (StringUtils.isBlank(name) ? "" : (", name: " + name));
  }

  /** */
  private static Log log = edu.internet2.middleware.grouper.util.GrouperUtil.getLog(SubjectImpl.class);

  /** */
  private String id;

  /** */
  private String typeName;

  
  /**
   * sourceId
   * @return the sourceId
   */
  public String getSourceId() {
    return this.sourceId;
  }

  
  /**
   * sourceId
   * @param sourceId1 the sourceId to set
   */
  public void setSourceId(String sourceId1) {
    this.sourceId = sourceId1;
  }

  /** sourceId */
  private String sourceId;
  
  /** nameAttribute */
  private String nameAttribute;
  
  /** descriptionAttribute */
  private String descriptionAttribute;
  
  /** nameOverride */
  private String nameOverride;
  
  /** descriptionOverride */
  private String descriptionOverride;
  
  /** */
  private Map<String, Set<String>> attributes = null;
  
  /** */
  private boolean isResolvedFromSource = false;
  
  /**
   * Constructor called by SourceManager.  Will create an empty map for attributes
   * @param id1 
   * @param name1 
   * @param description1 
   * @param typeName1 
   * @param sourceId1 
   */
  public SubjectImpl(String id1, String name1, String description1, String typeName1,
      String sourceId1) {
    this(id1, name1, description1, typeName1, sourceId1, new SubjectCaseInsensitiveMapImpl<String, Set<String>>());
  }

  /**
   * Constructor called by SourceManager.
   * @param id1 
   * @param name1 
   * @param description1 
   * @param typeName1 
   * @param sourceId1 
   * @param attributes1 
   */
  public SubjectImpl(String id1, String name1, String description1, String typeName1,
      String sourceId1, Map<String, Set<String>> attributes1) {
    this.id = id1;
    this.nameOverride = name1;
    this.typeName = typeName1;
    this.descriptionOverride = description1;
    this.sourceId = sourceId1;
    this.setAttributes(attributes1);
  }

  private SubjectImpl() {
    
  }
  
  /**
   * 
   * @param subject
   * @return the cloned subject
   */
  public static Subject cloneSubject(Subject subject) {

    if (subject == null) {
      return null;
    }
    
    if (subject instanceof SubjectImpl) {

      SubjectImpl source = (SubjectImpl) subject;
      SubjectImpl clonedSubject = new SubjectImpl();
      // synchronize on the source: initAttributesIfNeeded() mutates 'attributes'
      // under synchronized(this), so without this lock a concurrent virtual-attribute
      // init can throw ConcurrentModificationException while we iterate it here.
      synchronized (source) {
        clonedSubject.id = source.id;
        clonedSubject.typeName = source.typeName;
        clonedSubject.sourceId = source.sourceId;
        clonedSubject.nameAttribute = source.nameAttribute;
        clonedSubject.descriptionAttribute = source.descriptionAttribute;
        clonedSubject.nameOverride = source.nameOverride;
        clonedSubject.descriptionOverride = source.descriptionOverride;
        clonedSubject.attributes =
            new SubjectCaseInsensitiveMapImpl<String, Set<String>>(GrouperUtil.nonNull(source.attributes));
        clonedSubject.translationMap = new CaseInsensitiveMap(GrouperUtil.nonNull(source.translationMap));
        // a copy of a filtered subject stays filtered: without this the recalculation below computes a hidden
        // translated attribute again.  Only filtered subjects have hidden names (caches copy unfiltered ones)
        if (source.attributeNamesHidden != null) {
          clonedSubject.attributeNamesHidden = new SubjectCaseInsensitiveSetImpl<String>(source.attributeNamesHidden);
        }
      }
      clonedSubject.attributesInitted = false;
      return clonedSubject;
    }
    
    Subject clonedSubject = new SubjectImpl(subject.getId(), subject.getName(), 
        subject.getDescription(), subject.getTypeName(), subject.getSourceId(), 
        new SubjectCaseInsensitiveMapImpl<String, Set<String>>(GrouperUtil.nonNull(subject.getAttributes(false))));
    clonedSubject.setTranslationMap(new CaseInsensitiveMap(GrouperUtil.nonNull(subject.getTranslationMap())));
    return clonedSubject;
  }

  /**
   * Constructor called by SourceManager.  Will create an empty map for attributes
   * @param id1 
   * @param name1 
   * @param description1 
   * @param typeName1 
   * @param sourceId1 
   * @param nameAttribute1 
   * @param descriptionAttribute1 
   */
  public SubjectImpl(String id1, String name1, String description1, String typeName1,
      String sourceId1, String nameAttribute1, String descriptionAttribute1) {
    this(id1, name1, description1, typeName1, sourceId1, new SubjectCaseInsensitiveMapImpl<String, Set<String>>(), 
        nameAttribute1, descriptionAttribute1);
  }

  /**
   * Constructor called by SourceManager.
   * @param id1 
   * @param name1 
   * @param description1 
   * @param typeName1 
   * @param sourceId1 
   * @param attributes1 
   * @param nameAttribute1 
   * @param descriptionAttribute1 
   */
  public SubjectImpl(String id1, String name1, String description1, String typeName1,
      String sourceId1, Map<String, Set<String>> attributes1,
      String nameAttribute1, String descriptionAttribute1) {
    this.id = id1;
    this.typeName = typeName1;
    this.sourceId = sourceId1;
    this.nameAttribute = nameAttribute1;
    this.descriptionAttribute = descriptionAttribute1;
    this.nameOverride = name1;
    this.descriptionOverride = description1;
    this.setAttributes(attributes1);
  }

  /**
   * init new style virtual (translated) attributes
   */
  private void initVirtualAttributes() {
    
    Map<String, String> virtualAttributes = BaseSourceAdapter.virtualAttributesForSource(this.getSource());

    if (GrouperUtil.length(virtualAttributes) == 0) {
      return;
    }

    // subjects not built by BaseSourceAdapter (e.g. an UnresolvableSubject for a member
    // that is no longer in the source) never had a translation map set, so start with an
    // empty one instead of throwing an NPE
    if (this.translationMap == null) {
      this.translationMap = new CaseInsensitiveMap();
    }

    // remove the virtual attributes
    for (String virtualAttributeName : virtualAttributes.keySet()) {
      this.translationMap.remove(virtualAttributeName);
    }
    
    //do these in order of config
    for (String virtualAttributeName : virtualAttributes.keySet()) {

      // hidden from the caller: do not compute it (later translations do not see a value either)
      if (this.attributeNameHidden(virtualAttributeName)) {
        continue;
      }

      String translation = virtualAttributes.get(virtualAttributeName);
      
      String value = runScriptStatic(translation, this.translationMap);
      this.attributes.put(virtualAttributeName, GrouperUtil.toSet(value));
      this.translationMap.put("subject_attribute__" + virtualAttributeName.toLowerCase(), value);
      
    }
  }
  
  public static String runScriptStatic(String script, Map<String, Object> translationMap) {
    
    Object valueObject = GrouperUtil.substituteExpressionLanguageScript(script, translationMap, true, false, true);
    String value = GrouperUtil.stringValue(valueObject);
    return value;
  }
  

  /**
   * {@inheritDoc}
   */
  public String getId() {
    return this.id;
  }

  /**
   * {@inheritDoc}
   */
  public SubjectType getType() {
    return SubjectTypeEnum.valueOf(this.typeName);
  }

  /**
   * {@inheritDoc}
   */
  public String getName() {
    
    if (nameOverride != null) {
      return nameOverride;
    }
    
    if (StringUtils.isBlank(nameAttribute)) {
      return null;
    }
    
    if (attributes != null && attributes.containsKey(nameAttribute) && GrouperUtil.length(attributes.get(nameAttribute)) > 0) {
      return attributes.get(nameAttribute).iterator().next();
    }
    
    // ok in case it's a virtual attribute and hasn't been init'ed
    return getAttributeValue(nameAttribute, false);
  }

  /**
   * {@inheritDoc}
   */
  public String getDescription() {
    
    if (descriptionOverride != null) {
      return descriptionOverride;
    }
    
    if (StringUtils.isBlank(descriptionAttribute)) {
      return null;
    }
    
    if (attributes != null && attributes.containsKey(descriptionAttribute) && GrouperUtil.length(attributes.get(descriptionAttribute)) > 0) {
      return attributes.get(descriptionAttribute).iterator().next();
    }
    
    // ok in case it's a virtual attribute and hasn't been init'ed
    return getAttributeValue(descriptionAttribute, false);
  }

  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributeValue(java.lang.String, boolean)
   */
  public String getAttributeValue(String name1) {
    return getAttributeValue(name1, true);
  }
  
  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributeValue(java.lang.String, boolean)
   */
  public String getAttributeValue(String name1, boolean excludeInternalAttributes) {
    this.initAttributesIfNeeded();
    if (this.attributes == null) {
      return null;
    }
    
    if (excludeInternalAttributes && !StringUtils.isBlank(this.sourceId) && getSource().getInternalAttributes().contains(name1)) {
      return null;
    }
    
    Set<String> values = this.attributes.get(name1);
    if (values != null && values.size() > 0) {
      //return the first, no matter how many there are
      return values.iterator().next();
    }
    return null;
  }

  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributeValues(java.lang.String)
   */
  public Set<String> getAttributeValues(String name1) {
    return getAttributeValues(name1, true);
  }
  
  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributeValues(java.lang.String, boolean)
   */
  public Set<String> getAttributeValues(String name1, boolean excludeInternalAttributes) {
    this.initAttributesIfNeeded();
    if (this.attributes == null) {
      return new LinkedHashSet<String>();
    }
    
    if (excludeInternalAttributes && !StringUtils.isBlank(this.sourceId) && getSource().getInternalAttributes().contains(name1)) {
      return null;
    }
    
    return this.attributes.get(name1);
  }

  /** if we have initted the attributes */
  private boolean attributesInitted = false;

  /**
   * attribute names hidden from the caller (requireGroupNameForView): never returned, and translated
   * (virtual) attributes with these names are not computed again when the attributes are recalculated
   */
  private Set<String> attributeNamesHidden = null;

  /**
   * hide attributes from the caller: remove them, and recalculate the translated (virtual) attributes
   * without them, so a translation cannot compute a hidden attribute again, and translations which use a
   * hidden attribute do not see its value
   * @param attributeNames names to hide
   */
  public void attributeNamesHide(Collection<String> attributeNames) {
    if (GrouperUtil.length(attributeNames) == 0) {
      return;
    }
    synchronized (this) {
      // make sure the attributes are there first, so the recalculation below starts from a known state
      this.initAttributesIfNeeded();
      if (this.attributeNamesHidden == null) {
        this.attributeNamesHidden = new SubjectCaseInsensitiveSetImpl<String>();
      }
      this.attributeNamesHidden.addAll(attributeNames);
      for (String attributeName : attributeNames) {
        this.attributes.remove(attributeName);
        if (this.translationMap != null) {
          this.translationMap.remove("subject_attribute__" + attributeName.toLowerCase());
        }
      }
      // recalculate the translated attributes, which skips the hidden ones
      this.attributesInittedClear();
      this.initAttributesIfNeeded();
    }
  }

  /**
   * @param attributeName
   * @return true if the attribute is hidden from the caller
   */
  private boolean attributeNameHidden(String attributeName) {
    return this.attributeNamesHidden != null && this.attributeNamesHidden.contains(attributeName);
  }
  
  /**
   * 
   */
  private Map<String, Object> translationMap;
  
  
  public Map<String, Object> getTranslationMap() {
    return translationMap;
  }

  
  public void setTranslationMap(Map<String, Object> translationMap) {
    this.translationMap = translationMap;
  }

  /**
   * 
   */
  private void initAttributesIfNeeded() {
    
    //if no source, cant init
    //maybe we are just creating the subject or something...
    if (StringUtils.isBlank(this.sourceId)) {
      return;
    }
    
    if (!this.attributesInitted) {
      synchronized(this) {
        if (!this.attributesInitted) {
          //NOTE we get endless loops without this
          this.attributesInitted = true;
          
          // legacy
          this.initVirtualAttributesLegacy();
          this.initVirtualAttributes();
        }
      }
    }
  }

  /**
   * clear the state for attributes initted, i.e. recalculated them
   */
  public void attributesInittedClear() {
    this.attributesInitted = false;
    
    Map<String, String> virtualAttributes = BaseSourceAdapter.virtualAttributesForSource(this.getSource());

    if (GrouperUtil.length(virtualAttributes) == 0) {
      return;
    }

    // remove the virtual attributes
    for (String virtualAttributeName : virtualAttributes.keySet()) {
      this.attributes.remove(virtualAttributeName);
      // translation map is null for subjects not built by a source adapter (e.g. unresolvable)
      if (this.translationMap != null) {
        this.translationMap.remove("subject_attribute__" + virtualAttributeName.toLowerCase());
      }
    }
  }
  
  /**
   * make sure the virtual attributes are setup for the subject
   */
  private void initVirtualAttributesLegacy() {
    
    Source source = this.getSource();
    Map<String, String> virtualAttributes = BaseSourceAdapter.virtualAttributesForSourceLegacy(source);
    if (GrouperUtil.length(virtualAttributes) == 0) {
      return;
    }
    
    Map<String, Object> variableMap = new HashMap<String, Object>();
    variableMap.put("subject", this);

    Map<String, String> virtualAttributeVariables = BaseSourceAdapter.virtualAttributeVariablesForSourceLegacy(source);
    if (GrouperUtil.length(virtualAttributeVariables) > 0) {
      for (String name : virtualAttributeVariables.keySet()) {
        
        String className = virtualAttributeVariables.get(name);
        Class<?> theClass = GrouperUtil.forName(className);
        Object instance = GrouperUtil.newInstance(theClass);
        variableMap.put(name, instance);
      }
    }
    
    if (this.getTranslationMap() != null ) {
      variableMap.putAll(this.getTranslationMap());
    }
    variableMap.put("subjectUtils", new GrouperUtil());
    variableMap.put("grouperUtil", new GrouperUtil());
    
    //take each attribute and init it
    for (String attributeName : virtualAttributes.keySet()) {

      // hidden from the caller: do not compute it
      if (this.attributeNameHidden(attributeName)) {
        continue;
      }

      String el = virtualAttributes.get(attributeName);

      String value =  GrouperUtil.substituteExpressionLanguage(el, variableMap, true, true, true);
      Set<String> valueSet = new HashSet<String>();
      valueSet.add(value);
      this.getAttributes(false).put(attributeName, valueSet);
    }
    
    
  }

  
  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributes()
   */
  public Map<String, Set<String>> getAttributes() {
    Map<String, Set<String>> result = getAttributes(true);
    if (!(result instanceof SubjectCaseInsensitiveMap)) {
      log.error("Why is attribute map not case insensitive???? " + this, new RuntimeException());
    }
    return result;
  }
  
  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributes(boolean)
   */
  public Map<String, Set<String>> getAttributes(boolean excludeInternalAttributes) {
    this.initAttributesIfNeeded();
    
    //note, it is assume that if not excluding that the actual
    //map will be returned so it can be modified
    if (!excludeInternalAttributes || StringUtils.isBlank(this.sourceId)) {
      return this.attributes;
    }
    
    Set<String> internalAttributes = getSource().getInternalAttributes();
    
    if (!(internalAttributes instanceof SubjectCaseInsensitiveSet)) {
      internalAttributes = new SubjectCaseInsensitiveSetImpl<String>(internalAttributes);
    }
    
    Map<String, Set<String>> nonInternalAttributes = new SubjectCaseInsensitiveMapImpl<String, Set<String>>();
    
    for (String attribute : attributes.keySet()) {
      if (!internalAttributes.contains(attribute)) {
        nonInternalAttributes.put(attribute, attributes.get(attribute));
      }
    }
    
    return nonInternalAttributes;
  }

  /**
   * {@inheritDoc}
   */
  public Source getSource() {
    return SourceManager.getInstance().getSource(this.sourceId);
  }

  /**
   * 
   * @param attributes1
   */
  public void setAttributes(Map<String, Set<String>> attributes1) {
    if (attributes1 == null || attributes1 instanceof SubjectCaseInsensitiveMap) {
      this.attributes = attributes1;
    } else {
      this.attributes = new SubjectCaseInsensitiveMapImpl<String, Set<String>>(attributes1);
    }
    this.attributesInitted = false;
  }


  /**
   * @see edu.internet2.middleware.subject.Subject#getTypeName()
   */
  public String getTypeName() {
    return this.typeName;
  }


  
  /**
   * @param id1 the id to set
   */
  public void setId(String id1) {
    this.id = id1;
  }


  
  /**
   * @param typeName1 the typeName to set
   */
  public void setTypeName(String typeName1) {
    this.typeName = typeName1;
  }


  /**
   * @see java.lang.Object#equals(java.lang.Object)
   */
  @Override
  public boolean equals(Object obj) {
    return equalsStatic(this, obj);
  }


  /**
   * @param subject 
   * @param obj
   * @return true if equal
   */
  public static boolean equalsStatic(Subject subject, Object obj) {
    if (subject == obj) {
      return true;
    }
    //this catches null too
    if (!(obj instanceof Subject)) {
      return false;
    }
    Subject otherObj = (Subject) obj;
    return StringUtils.equals(subject.getId(), otherObj.getId()) 
      && StringUtils.equals(subject.getSourceId(), otherObj.getSourceId());
  }


  /**
   * @see java.lang.Object#hashCode()
   */
  @Override
  public int hashCode() {
    return hashcodeStatic(this);
  }


  /**
   * @param subject 
   * @return hash code
   */
  public static int hashcodeStatic(Subject subject) {
    return new HashCodeBuilder().append(subject.getId()).append(subject.getSourceId()).toHashCode();
  }

  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributeValueOrCommaSeparated(java.lang.String)
   */
  public String getAttributeValueOrCommaSeparated(String attributeName) {
    return getAttributeValueOrCommaSeparated(attributeName, true);
  }
  
  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributeValueOrCommaSeparated(java.lang.String, boolean)
   */
  public String getAttributeValueOrCommaSeparated(String attributeName, boolean excludeInternalAttributes) {
    this.initAttributesIfNeeded();
    return attributeValueOrCommaSeparated(this, attributeName, excludeInternalAttributes);
  }

  /**
   * @see Subject#getAttributeValueOrCommaSeparated(String)
   * @param subject shouldnt be null
   * @param attributeName
   * @return the string
   */
  public static String attributeValueOrCommaSeparated(Subject subject, String attributeName) {
    return attributeValueOrCommaSeparated(subject, attributeName, true);
  }

  /**
   * @see Subject#getAttributeValueOrCommaSeparated(String, boolean)
   * @param subject shouldnt be null
   * @param attributeName
   * @param excludeInternalAttributes 
   * @return the string
   */
  public static String attributeValueOrCommaSeparated(Subject subject, String attributeName, boolean excludeInternalAttributes) {
    if (excludeInternalAttributes && !StringUtils.isBlank(subject.getSourceId()) && subject.getSource().getInternalAttributes().contains(attributeName)) {
      return null;
    }
    
    Set<String> attributeValues = subject.getAttributeValues(attributeName);
    if (attributeValues == null || attributeValues.size() == 0) {
      return null;
    }
    return StringUtils.join(attributeValues.iterator(), ", ");
  }
  
  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributeValueSingleValued(java.lang.String)
   */
  public String getAttributeValueSingleValued(String attributeName) {
    return getAttributeValueSingleValued(attributeName, true);
  }
  
  /**
   * @see edu.internet2.middleware.subject.Subject#getAttributeValueSingleValued(java.lang.String, boolean)
   */
  public String getAttributeValueSingleValued(String attributeName, boolean excludeInternalAttributes) {
    this.initAttributesIfNeeded();
    if (this.attributes == null) {
      return null;
    }
    
    if (excludeInternalAttributes && !StringUtils.isBlank(this.sourceId) && getSource().getInternalAttributes().contains(attributeName)) {
      return null;
    }
    
    Set<String> values = this.attributes.get(attributeName);
    if (values != null) {
      if (values.size() > 1) {
        throw new RuntimeException(
            "This is not a single valued attribute, it is multivalued: '" + attributeName + "', " + values.size());
      }
      return values.iterator().next();
    }
    return null;
  }

  
  /**
   * @return the nameOverride
   */
  public String getNameOverride() {
    return nameOverride;
  }

  
  /**
   * @param nameOverride the nameOverride to set
   */
  public void setName(String nameOverride) {
    this.nameOverride = nameOverride;
  }

  
  /**
   * @return the descriptionOverride
   */
  public String getDescriptionOverride() {
    return descriptionOverride;
  }

  
  /**
   * @param descriptionOverride the descriptionOverride to set
   */
  public void setDescription(String descriptionOverride) {
    this.descriptionOverride = descriptionOverride;
  }

  /**
   * @return true if resolved from source (rather than cache)
   */
  public boolean isResolvedFromSource() {
    return isResolvedFromSource;
  }

  /**
   * true if resolved from source (rather than cache)
   * @param isResolvedFromSource
   */
  public void setResolvedFromSource(boolean isResolvedFromSource) {
    this.isResolvedFromSource = isResolvedFromSource;
  }
  
  public void internalAssignAttribute(String attributeName, Set<String> attributeValues) {
    if (this.attributes == null) {
      this.attributes = new SubjectCaseInsensitiveMapImpl<String, Set<String>>();
    }

    this.attributes.put(attributeName, attributeValues);
    
  }
}
