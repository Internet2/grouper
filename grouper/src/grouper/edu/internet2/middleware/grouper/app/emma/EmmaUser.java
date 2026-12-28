package edu.internet2.middleware.grouper.app.emma;

import java.sql.Types;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.ddl.DdlVersionBean;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Database;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Table;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;

/**
 * An Emma audience member (an entity in Grouper).
 *
 * <p>Emma JSON looks like:
 * <pre>
 * {"member_id": 123, "email": "a@b.edu", "member_status_id": "a", "deleted_at": null,
 *  "fields": {"first_name": "Ann", "last_name": "Smith", "someCustomField": "abc"}}
 * </pre>
 *
 * <p>first_name and last_name are standard Emma fields that live in the "fields" object,
 * they are modeled directly as firstName and lastName.  Every other Emma field (by its
 * shortcut name) is a provisioning entity attribute named customField_&lt;shortcutName&gt;.
 *
 * <p>Also the hibernate bean for the mock table mock_emma_user.
 */
public class EmmaUser {

  /**
   * create the mock table for unit tests if it is not there
   * @param ddlVersionBean
   * @param database
   */
  public static void createTableEmmaUser(DdlVersionBean ddlVersionBean, Database database) {

    final String tableName = "mock_emma_user";

    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "email", Types.VARCHAR, "256", false, true);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "first_name", Types.VARCHAR, "256", false, false);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "last_name", Types.VARCHAR, "256", false, false);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "id", Types.BIGINT, "20", true, true);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "member_status_id", Types.VARCHAR, "1", false, false);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "custom_fields", Types.VARCHAR, "4000", false, false);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "deleted", Types.VARCHAR, "1", false, false);

      GrouperDdlUtils.ddlutilsFindOrCreateIndex(database, tableName, "mock_emma_user_email_idx", true, "email");
    }

  }

  /** Prefix for provisioning entity attributes which represent an Emma custom field (by shortcut name). */
  public static final String CUSTOM_FIELD_ATTRIBUTE_PREFIX = "customField_";

  /** Emma member_id */
  private Long id;

  /** Emma email (the key Emma uses on member add) */
  private String email;

  /** Emma fields.first_name */
  private String firstName;

  /** Emma fields.last_name */
  private String lastName;

  /**
   * Emma member_status_id: a (active), o (opt-out), e (error), f (forwarded).  Read only, Emma manages
   * this (e.g. when someone unsubscribes)
   */
  private String memberStatusId;

  /**
   * if the member is soft deleted in Emma (deleted_at is set)
   */
  private Boolean deleted;

  /**
   * other Emma fields (by shortcut name).  Values are String, Long, or Boolean.
   */
  private Map<String, Object> customFields = new HashMap<>();

  /**
   * from the response of a member add: true if Emma added the member, false if a member with that email was already there
   * (or was archived).  Null if not from a member add.  Not a column in the mock table
   */
  private Boolean added;

  /**
   * from the response of a member add: true if Emma added the member, false if a member with that email was already there
   * (or was archived).  Null if not from a member add
   * @return if added
   */
  public Boolean getAdded() {
    return added;
  }

  /**
   * from the response of a member add: true if Emma added the member, false if a member with that email was already there
   * (or was archived).  Null if not from a member add
   * @param added
   */
  public void setAdded(Boolean added) {
    this.added = added;
  }

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getFirstName() {
    return firstName;
  }

  public void setFirstName(String firstName) {
    this.firstName = firstName;
  }

  public String getLastName() {
    return lastName;
  }

  public void setLastName(String lastName) {
    this.lastName = lastName;
  }

  public String getMemberStatusId() {
    return memberStatusId;
  }

  public void setMemberStatusId(String memberStatusId) {
    this.memberStatusId = memberStatusId;
  }

  public Boolean getDeleted() {
    return deleted;
  }

  public void setDeleted(Boolean deleted) {
    this.deleted = deleted;
  }

  /**
   * Hibernate friendly T/F mapping for the mock table
   * @return T, F, or null
   */
  public String getDeletedString() {
    return this.deleted == null ? null : (this.deleted ? "T" : "F");
  }

  /**
   * Hibernate friendly T/F mapping for the mock table
   * @param deletedString
   */
  public void setDeletedString(String deletedString) {
    this.deleted = GrouperUtil.isBlank(deletedString) ? null : GrouperUtil.booleanValue(deletedString);
  }

  public Map<String, Object> getCustomFields() {
    return customFields;
  }

  public void setCustomFields(Map<String, Object> customFields) {
    this.customFields = customFields == null ? new HashMap<String, Object>() : normalizeCustomFields(customFields);
  }

  /**
   * Hibernate mapping helper: persist customFields map as JSON in the custom_fields column of the mock table.
   * @return the json or null
   */
  public String getCustomFieldsJson() {
    if (this.customFields == null || this.customFields.isEmpty()) {
      return null;
    }
    try {
      return GrouperUtil.objectMapper.writeValueAsString(this.customFields);
    } catch (Exception e) {
      throw new RuntimeException("Unable to serialize EmmaUser.customFields to JSON", e);
    }
  }

  /**
   * Hibernate mapping helper: load customFields map from JSON stored in the custom_fields column of the mock table.
   * @param customFieldsJson
   */
  public void setCustomFieldsJson(String customFieldsJson) {
    if (GrouperUtil.isBlank(customFieldsJson)) {
      this.customFields = new HashMap<>();
      return;
    }
    try {
      Map<String, Object> customFieldsMap = GrouperUtil.objectMapper.readValue(customFieldsJson,
          new TypeReference<Map<String, Object>>() {
          });
      this.customFields = customFieldsMap == null ? new HashMap<String, Object>() : normalizeCustomFields(customFieldsMap);
    } catch (Exception e) {
      throw new RuntimeException("Unable to parse EmmaUser.customFieldsJson. json='" + customFieldsJson + "'", e);
    }
  }

  /**
   * Convert to a Grouper provisioning entity
   * @return the converted entity
   */
  public ProvisioningEntity toProvisioningEntity() {
    ProvisioningEntity targetEntity = new ProvisioningEntity(false);

    if (this.id != null) {
      targetEntity.assignAttributeValue("id", this.id);
    }
    targetEntity.assignAttributeValue("email", this.email);
    targetEntity.assignAttributeValue("firstName", this.firstName);
    targetEntity.assignAttributeValue("lastName", this.lastName);
    targetEntity.assignAttributeValue("memberStatusId", this.memberStatusId);

    // custom fields are individual provisioning attributes: customField_<shortcutName>
    if (this.customFields != null && !this.customFields.isEmpty()) {
      for (Map.Entry<String, Object> entry : this.customFields.entrySet()) {
        String fieldName = entry.getKey();
        Object value = entry.getValue();
        if (GrouperUtil.isBlank(fieldName) || value == null) {
          continue;
        }
        targetEntity.assignAttributeValue(CUSTOM_FIELD_ATTRIBUTE_PREFIX + fieldName, value);
      }
    }

    return targetEntity;
  }

  /**
   * Convert from a provisioning entity to an EmmaUser
   * @param targetEntity the Grouper provisioning entity to convert
   * @param fieldNamesToSet the field names to be set, null for all
   * @return the EmmaUser created from the provisioning entity
   */
  public static EmmaUser fromProvisioningEntity(ProvisioningEntity targetEntity, Set<String> fieldNamesToSet) {
    EmmaUser emmaUser = new EmmaUser();

    if (fieldNamesToSet == null || fieldNamesToSet.contains("id")) {
      if (targetEntity.getId() == null) {
        emmaUser.setId(null);
      } else {
        emmaUser.setId(Long.parseLong(targetEntity.getId()));
      }
    }

    if (fieldNamesToSet == null || fieldNamesToSet.contains("email")) {
      emmaUser.setEmail(targetEntity.retrieveAttributeValueString("email"));
    }

    if (fieldNamesToSet == null || fieldNamesToSet.contains("firstName")) {
      emmaUser.setFirstName(targetEntity.retrieveAttributeValueString("firstName"));
    }

    if (fieldNamesToSet == null || fieldNamesToSet.contains("lastName")) {
      emmaUser.setLastName(targetEntity.retrieveAttributeValueString("lastName"));
    }

    // memberStatusId is read only (Emma manages it), so it is not copied to the bean that is sent

    // custom fields: provisioned as attributes named customField_<shortcutName>
    Set<String> attributeNames = fieldNamesToSet == null ? targetEntity.retrieveAttributes().keySet() : fieldNamesToSet;
    Map<String, Object> customFieldsToSet = null;
    for (String attributeName : attributeNames) {
      if (GrouperUtil.isBlank(attributeName) || !attributeName.startsWith(CUSTOM_FIELD_ATTRIBUTE_PREFIX)) {
        continue;
      }
      String fieldName = attributeName.substring(CUSTOM_FIELD_ATTRIBUTE_PREFIX.length());
      if (GrouperUtil.isBlank(fieldName)) {
        continue;
      }
      Object value = targetEntity.retrieveAttributeValue(attributeName);
      if (value == null) {
        continue;
      }
      if (customFieldsToSet == null) {
        customFieldsToSet = new HashMap<>();
      }
      customFieldsToSet.put(fieldName, value);
    }
    if (customFieldsToSet != null) {
      emmaUser.setCustomFields(customFieldsToSet);
    }

    return emmaUser;
  }

  /**
   * Get an EmmaUser object from an Emma member JSON node
   * @param entityNode the node containing the member
   * @return the EmmaUser object
   */
  public static EmmaUser fromJson(JsonNode entityNode) {
    if (entityNode == null || entityNode.isNull()) {
      return null;
    }

    EmmaUser emmaUser = new EmmaUser();

    emmaUser.id = GrouperUtil.jsonJacksonGetLong(entityNode, "member_id");
    emmaUser.email = GrouperUtil.jsonJacksonGetString(entityNode, "email");
    emmaUser.memberStatusId = GrouperUtil.jsonJacksonGetString(entityNode, "member_status_id");

    // a soft deleted member has a deleted_at timestamp
    JsonNode deletedAtNode = entityNode.get("deleted_at");
    emmaUser.deleted = deletedAtNode != null && !deletedAtNode.isNull() && !GrouperUtil.isBlank(deletedAtNode.asText());

    // first_name / last_name and every other field live in the "fields" object
    JsonNode fieldsNode = entityNode.get("fields");
    if (fieldsNode != null && fieldsNode.isObject()) {
      Iterator<Map.Entry<String, JsonNode>> fieldsIterator = fieldsNode.fields();
      while (fieldsIterator.hasNext()) {
        Map.Entry<String, JsonNode> fieldEntry = fieldsIterator.next();
        String fieldName = fieldEntry.getKey();
        JsonNode fieldValueNode = fieldEntry.getValue();
        if ("first_name".equals(fieldName)) {
          emmaUser.firstName = fieldValueNode == null || fieldValueNode.isNull() ? null : fieldValueNode.asText();
          continue;
        }
        if ("last_name".equals(fieldName)) {
          emmaUser.lastName = fieldValueNode == null || fieldValueNode.isNull() ? null : fieldValueNode.asText();
          continue;
        }
        Object value = scalarValue(fieldValueNode);
        if (value != null) {
          emmaUser.customFields.put(fieldName, value);
        }
      }
    }

    return emmaUser;
  }

  /**
   * convert a scalar json value to String, Long, or Boolean.  Decimals become a String.  Arrays (e.g. Emma
   * "select multiple" fields) and objects are not modeled as provisioning attributes and return null, they are
   * never sent back so they are not changed in Emma.  Note: dont throw here, one odd field on one member
   * should not break retrieving all members.
   * @param valueNode
   * @return the value or null
   */
  private static Object scalarValue(JsonNode valueNode) {
    if (valueNode == null || valueNode.isNull() || valueNode.isContainerNode()) {
      return null;
    }
    if (valueNode.isBoolean()) {
      return valueNode.booleanValue();
    }
    if (valueNode.isIntegralNumber()) {
      return valueNode.longValue();
    }
    return valueNode.asText();
  }

  /**
   * Convert to the JSON body for Emma member add (POST /members/add) or update (PUT /members/{id}):
   * {"email": ..., "fields": {"first_name": ..., "last_name": ..., "customField": ...}}
   * @param fieldNamesToSet the provisioning attribute names to send, null for all.  Custom fields
   * are named customField_&lt;shortcutName&gt;
   * @return the json
   */
  public ObjectNode toJson(Set<String> fieldNamesToSet) {
    ObjectNode result = GrouperUtil.jsonJacksonNode();

    if (fieldNamesToSet == null || fieldNamesToSet.contains("email")) {
      if (!GrouperUtil.isBlank(this.email)) {
        result.put("email", this.email);
      }
    }

    ObjectNode fieldsNode = GrouperUtil.jsonJacksonNode();

    if (fieldNamesToSet == null || fieldNamesToSet.contains("firstName")) {
      if (fieldNamesToSet != null || this.firstName != null) {
        fieldsNode.put("first_name", this.firstName);
      }
    }
    if (fieldNamesToSet == null || fieldNamesToSet.contains("lastName")) {
      if (fieldNamesToSet != null || this.lastName != null) {
        fieldsNode.put("last_name", this.lastName);
      }
    }

    if (fieldNamesToSet == null) {
      for (Map.Entry<String, Object> entry : GrouperUtil.nonNull(this.customFields).entrySet()) {
        putCustomField(fieldsNode, entry.getKey(), entry.getValue());
      }
    } else {
      // only send the custom fields that are being set.  If there is no value (e.g. removed) send null
      for (String attributeName : fieldNamesToSet) {
        if (GrouperUtil.isBlank(attributeName) || !attributeName.startsWith(CUSTOM_FIELD_ATTRIBUTE_PREFIX)) {
          continue;
        }
        String fieldName = attributeName.substring(CUSTOM_FIELD_ATTRIBUTE_PREFIX.length());
        if (GrouperUtil.isBlank(fieldName)) {
          continue;
        }
        putCustomField(fieldsNode, fieldName, GrouperUtil.nonNull(this.customFields).get(fieldName));
      }
    }

    if (fieldsNode.size() > 0) {
      result.set("fields", fieldsNode);
    }

    return result;
  }

  /**
   * put a custom field value in the fields node by type
   * @param fieldsNode
   * @param fieldName
   * @param value
   */
  private static void putCustomField(ObjectNode fieldsNode, String fieldName, Object value) {
    if (GrouperUtil.isBlank(fieldName)) {
      return;
    }
    if (value == null) {
      fieldsNode.putNull(fieldName);
    } else if (value instanceof Boolean) {
      fieldsNode.put(fieldName, ((Boolean) value).booleanValue());
    } else if (value instanceof Long || value instanceof Integer) {
      fieldsNode.put(fieldName, ((Number) value).longValue());
    } else {
      fieldsNode.put(fieldName, GrouperUtil.stringValue(value));
    }
  }

  /**
   * make sure custom field values are String, Long, or Boolean
   * @param customFieldsMap
   * @return the normalized map
   */
  private static Map<String, Object> normalizeCustomFields(Map<String, Object> customFieldsMap) {
    Map<String, Object> result = new HashMap<>();
    for (Map.Entry<String, Object> entry : customFieldsMap.entrySet()) {
      String key = entry.getKey();
      Object value = entry.getValue();

      if (value == null || value instanceof String || value instanceof Boolean || value instanceof Long) {
        result.put(key, value);
      } else if (value instanceof Integer || value instanceof Short || value instanceof Byte) {
        result.put(key, ((Number) value).longValue());
      } else {
        // decimals or anything else are kept as strings
        result.put(key, GrouperUtil.stringValue(value));
      }
    }
    return result;
  }

  @Override
  public String toString() {
    return GrouperClientUtils.toStringReflection(this);
  }

}
