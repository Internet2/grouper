package edu.internet2.middleware.grouper.app.emma;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.ddl.DdlUtilsChangeDatabase;
import edu.internet2.middleware.grouper.ddl.DdlVersionBean;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.ddl.GrouperMockDdl;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Database;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.internal.dao.GrouperDAOException;
import edu.internet2.middleware.grouper.internal.dao.QueryOptions;
import edu.internet2.middleware.grouper.internal.dao.QuerySort;
import edu.internet2.middleware.grouper.j2ee.Authentication;
import edu.internet2.middleware.grouper.j2ee.MockServiceHandler;
import edu.internet2.middleware.grouper.j2ee.MockServiceRequest;
import edu.internet2.middleware.grouper.j2ee.MockServiceResponse;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import io.netty.util.internal.ThreadLocalRandom;

/**
 * Mock of the Emma (e2ma) API for unit tests, mapped at /grouper/mockServices/emma/{accountId}/...
 * Data is in the self creating tables mock_emma_group, mock_emma_user, mock_emma_membership.
 *
 * <p>Test settings (grouper.properties):
 * <ul>
 * <li>grouperTest.exampleEmma.mockExternalSystem.configId: the WS bearer token external system config id, to check basic auth</li>
 * <li>grouperTest.exampleEmma.mock.throttleToken: set to a new value and the next call returns 403 Rate Limit Exceeded once</li>
 * </ul>
 */
public class EmmaMockServiceHandler extends MockServiceHandler {

  public EmmaMockServiceHandler() {
  }

  /** headers to not log */
  public static final Set<String> doNotLogHeaders = GrouperUtil.toSet("authorization");

  /** params to not log */
  public static final Set<String> doNotLogParameters = GrouperUtil.toSet();

  @Override
  public Set<String> doNotLogHeaders() {
    return doNotLogHeaders;
  }

  @Override
  public Set<String> doNotLogParameters() {
    return doNotLogParameters;
  }

  /** if the mock tables have been checked */
  private static boolean mockTablesThere = false;

  /** throttle tokens that already got their one 403 */
  private static Set<String> throttleTokensUsed = Collections.synchronizedSet(new HashSet<String>());

  /**
   * create the mock tables if they are not there
   */
  public static void ensureEmmaMockTables() {
    try {
      new GcDbAccess().sql("select count(*) from mock_emma_group").select(int.class);
      new GcDbAccess().sql("select count(*) from mock_emma_user").select(int.class);
      new GcDbAccess().sql("select count(*) from mock_emma_membership").select(int.class);
    } catch (Exception e) {

      GrouperDdlUtils.changeDatabase(GrouperMockDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {

        @Override
        public void changeDatabase(DdlVersionBean ddlVersionBean) {

          Database database = ddlVersionBean.getDatabase();
          EmmaGroup.createTableEmmaGroup(ddlVersionBean, database);
          EmmaUser.createTableEmmaUser(ddlVersionBean, database);
          EmmaMembership.createTableEmmaMembership(ddlVersionBean, database);

        }
      });

    }
  }

  /**
   * check basic auth: public API key is the user, private API key is the password
   * @param mockServiceRequest
   */
  public void checkAuthorization(MockServiceRequest mockServiceRequest) {
    String basicAuth = mockServiceRequest.getHttpServletRequest().getHeader("Authorization");

    String userName = Authentication.retrieveUsername(basicAuth);
    String password = Authentication.retrievePassword(basicAuth);

    String configId = GrouperConfig.retrieveConfig().propertyValueStringRequired("grouperTest.exampleEmma.mockExternalSystem.configId");

    String expectedUserName = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.wsBearerToken." + configId + ".basicAuthUser");
    String expectedPassword = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.wsBearerToken." + configId + ".basicAuthPassword");

    if (!StringUtils.equals(expectedUserName, userName)) {
      throw new RuntimeException("Username does not match with what is in grouper config");
    }
    if (!StringUtils.equals(expectedPassword, password)) {
      throw new RuntimeException("password does not match with what is in grouper config");
    }
  }

  // ==================== helpers ====================

  /**
   * check auth (and content type for POST/PUT with a body), else 401
   * @param mockServiceRequest
   * @param mockServiceResponse
   * @param checkContentType
   */
  private void checkAuthorizationOr401(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse, boolean checkContentType) {
    try {
      checkAuthorization(mockServiceRequest);
      if (checkContentType) {
        checkRequestContentType(mockServiceRequest);
      }
    } catch (RuntimeException e) {
      mockServiceResponse.setResponseCode(401);
      throw e;
    }
  }

  /**
   * 200 with a json body
   * @param mockServiceResponse
   * @param body
   */
  private static void ok(MockServiceResponse mockServiceResponse, String body) {
    mockServiceResponse.setResponseCode(200);
    mockServiceResponse.setContentType("application/json");
    mockServiceResponse.setResponseBody(body);
  }

  /**
   * if the deleted=true (or 1) param is there, include archived members
   * @param mockServiceRequest
   * @return true if include deleted
   */
  private static boolean includeDeleted(MockServiceRequest mockServiceRequest) {
    String deleted = mockServiceRequest.getHttpServletRequest().getParameter("deleted");
    return StringUtils.equalsIgnoreCase("true", deleted) || StringUtils.equals("1", deleted);
  }

  /**
   * apply start (inclusive) and end (exclusive) paging, max page size 500 like Emma
   * @param mockServiceRequest
   * @param list
   * @return the page
   */
  private static <T> List<T> page(MockServiceRequest mockServiceRequest, List<T> list) {
    String startString = mockServiceRequest.getHttpServletRequest().getParameter("start");
    String endString = mockServiceRequest.getHttpServletRequest().getParameter("end");
    int start = StringUtils.isBlank(startString) ? 0 : GrouperUtil.intValue(startString);
    int end = StringUtils.isBlank(endString) ? start + 500 : GrouperUtil.intValue(endString);
    end = Math.min(end, start + 500);
    end = Math.min(end, list.size());
    if (start >= end) {
      return new ArrayList<T>();
    }
    return list.subList(start, end);
  }

  /**
   * @param groupId
   * @return the group or null
   */
  private static EmmaGroup retrieveMockGroup(long groupId) {
    List<EmmaGroup> emmaGroups = HibernateSession.byHqlStatic()
        .createQuery("from EmmaGroup where id = :theId")
        .setLong("theId", groupId).list(EmmaGroup.class);
    return GrouperUtil.length(emmaGroups) == 0 ? null : emmaGroups.get(0);
  }

  /**
   * @param memberId
   * @return the user (archived or not) or null
   */
  private static EmmaUser retrieveMockUser(long memberId) {
    List<EmmaUser> emmaUsers = HibernateSession.byHqlStatic()
        .createQuery("from EmmaUser where id = :theId")
        .setLong("theId", memberId).list(EmmaUser.class);
    return GrouperUtil.length(emmaUsers) == 0 ? null : emmaUsers.get(0);
  }

  /**
   * the member ids from a {"member_ids": [...]} body
   * @param body
   * @return the ids
   */
  private static List<Long> memberIds(JsonNode body) {
    List<Long> result = new ArrayList<Long>();
    JsonNode memberIdsNode = body == null ? null : body.get("member_ids");
    for (int i = 0; i < (memberIdsNode == null ? 0 : memberIdsNode.size()); i++) {
      result.add(memberIdsNode.get(i).longValue());
    }
    return result;
  }

  /**
   * render a group as Emma group json
   * @param emmaGroup
   * @return the json
   */
  private static ObjectNode toEmmaJson(EmmaGroup emmaGroup) {
    ObjectNode node = GrouperUtil.jsonJacksonNode();
    node.put("member_group_id", emmaGroup.getId());
    node.put("group_name", emmaGroup.getName());
    node.put("group_type", "g");
    node.putNull("deleted_at");
    return node;
  }

  /**
   * render a user as Emma member json
   * @param emmaUser
   * @return the json
   */
  private static ObjectNode toEmmaJson(EmmaUser emmaUser) {
    ObjectNode node = GrouperUtil.jsonJacksonNode();
    node.put("member_id", emmaUser.getId());
    node.put("email", emmaUser.getEmail());
    String memberStatusId = StringUtils.defaultIfBlank(emmaUser.getMemberStatusId(), "a");
    node.put("member_status_id", memberStatusId);
    node.put("status", StringUtils.equals("o", memberStatusId) ? "opt-out" : (StringUtils.equals("e", memberStatusId) ? "error" : "active"));
    if (Boolean.TRUE.equals(emmaUser.getDeleted())) {
      node.put("deleted_at", "@D:2026-01-01T00:00:00");
    } else {
      node.putNull("deleted_at");
    }
    // first_name, last_name, and custom fields are in the fields object
    ObjectNode fieldsNode = GrouperUtil.jsonJacksonNode();
    EmmaUser fieldsOnly = new EmmaUser();
    fieldsOnly.setFirstName(emmaUser.getFirstName());
    fieldsOnly.setLastName(emmaUser.getLastName());
    fieldsOnly.setCustomFields(emmaUser.getCustomFields());
    JsonNode fieldsFromBean = fieldsOnly.toJson(null).get("fields");
    if (fieldsFromBean != null) {
      fieldsNode.setAll((ObjectNode) fieldsFromBean);
    }
    node.set("fields", fieldsNode);
    return node;
  }

  /**
   * merge a json "fields" object into a user, null removes a custom field
   * @param emmaUser
   * @param fieldsNode
   */
  private static void mergeFields(EmmaUser emmaUser, JsonNode fieldsNode) {
    if (fieldsNode == null || !fieldsNode.isObject()) {
      return;
    }
    Map<String, Object> customFields = new HashMap<String, Object>(GrouperUtil.nonNull(emmaUser.getCustomFields()));
    Iterator<String> fieldNames = fieldsNode.fieldNames();
    while (fieldNames.hasNext()) {
      String fieldName = fieldNames.next();
      JsonNode valueNode = fieldsNode.get(fieldName);
      String stringValue = valueNode == null || valueNode.isNull() ? null : valueNode.asText();
      if ("first_name".equals(fieldName)) {
        emmaUser.setFirstName(stringValue);
      } else if ("last_name".equals(fieldName)) {
        emmaUser.setLastName(stringValue);
      } else if (valueNode == null || valueNode.isNull()) {
        customFields.remove(fieldName);
      } else if (valueNode.isBoolean()) {
        customFields.put(fieldName, valueNode.booleanValue());
      } else if (valueNode.isIntegralNumber()) {
        customFields.put(fieldName, valueNode.longValue());
      } else {
        customFields.put(fieldName, stringValue);
      }
    }
    emmaUser.setCustomFields(customFields);
  }

  /**
   * save with a random id, retry on collision
   * @param object EmmaGroup, EmmaUser, or EmmaMembership
   */
  private static void saveWithRandomId(Object object) {
    while (true) {
      long id = ThreadLocalRandom.current().nextLong(1, 99999999);
      if (object instanceof EmmaGroup) {
        ((EmmaGroup) object).setId(id);
      } else if (object instanceof EmmaUser) {
        ((EmmaUser) object).setId(id);
      } else {
        ((EmmaMembership) object).setId(id);
      }
      try {
        HibernateSession.byObjectStatic().save(object);
        return;
      } catch (GrouperDAOException e) {
        // id collision, try again
      }
    }
  }

  // ==================== Group operations ====================

  /**
   * GET /groups - array of groups (paged)
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void getGroups(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, false);

    QueryOptions queryOptions = new QueryOptions();
    queryOptions.sort(new QuerySort("id", true));

    List<EmmaGroup> emmaGroups = HibernateSession.byHqlStatic()
        .createQuery("from EmmaGroup").options(queryOptions).list(EmmaGroup.class);

    ArrayNode groupsArray = GrouperUtil.jsonJacksonArrayNode();
    for (EmmaGroup emmaGroup : page(mockServiceRequest, emmaGroups)) {
      groupsArray.add(toEmmaJson(emmaGroup));
    }

    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(groupsArray));
  }

  /**
   * GET /groups/{id} - one group, 404 if not there
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void getGroup(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, false);

    EmmaGroup emmaGroup = retrieveMockGroup(GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]));
    if (emmaGroup == null) {
      mockServiceResponse.setResponseCode(404);
      return;
    }
    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(toEmmaJson(emmaGroup)));
  }

  /**
   * POST /groups - body {"groups": [{"group_name": ...}]}, returns [{"member_group_id": ..., "group_name": ...}]
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void postGroups(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, true);

    JsonNode body = GrouperUtil.jsonJacksonNode(mockServiceRequest.getRequestBody());
    JsonNode groupsToCreate = body.get("groups");

    ArrayNode resultArray = GrouperUtil.jsonJacksonArrayNode();

    for (int i = 0; i < (groupsToCreate == null ? 0 : groupsToCreate.size()); i++) {
      String groupName = GrouperUtil.jsonJacksonGetString(groupsToCreate.get(i), "group_name");
      GrouperUtil.assertion(StringUtils.isNotBlank(groupName), "group_name is required");

      EmmaGroup emmaGroup = new EmmaGroup();
      emmaGroup.setName(groupName);
      saveWithRandomId(emmaGroup);

      ObjectNode resultNode = GrouperUtil.jsonJacksonNode();
      resultNode.put("member_group_id", emmaGroup.getId());
      resultNode.put("group_name", emmaGroup.getName());
      resultArray.add(resultNode);
    }

    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(resultArray));
  }

  /**
   * PUT /groups/{id} - body {"group_name": ...}, returns true
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void putGroup(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, true);

    EmmaGroup emmaGroup = retrieveMockGroup(GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]));
    if (emmaGroup == null) {
      mockServiceResponse.setResponseCode(404);
      return;
    }

    JsonNode body = GrouperUtil.jsonJacksonNode(mockServiceRequest.getRequestBody());
    String groupName = GrouperUtil.jsonJacksonGetString(body, "group_name");
    GrouperUtil.assertion(StringUtils.isNotBlank(groupName), "group_name is required");
    emmaGroup.setName(groupName);
    HibernateSession.byObjectStatic().saveOrUpdate(emmaGroup);

    ok(mockServiceResponse, "true");
  }

  /**
   * DELETE /groups/{id} - delete the group (members stay), returns true
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void deleteGroup(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, false);

    long groupId = GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]);
    if (retrieveMockGroup(groupId) == null) {
      mockServiceResponse.setResponseCode(404);
      return;
    }

    HibernateSession.byHqlStatic()
        .createQuery("delete from EmmaMembership where groupId = :groupId")
        .setLong("groupId", groupId).executeUpdateInt();
    HibernateSession.byHqlStatic()
        .createQuery("delete from EmmaGroup where id = :theId")
        .setLong("theId", groupId).executeUpdateInt();

    ok(mockServiceResponse, "true");
  }

  // ==================== Member operations ====================

  /**
   * GET /members - array of (not archived unless deleted=true) members, paged
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void getMembers(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, false);

    QueryOptions queryOptions = new QueryOptions();
    queryOptions.sort(new QuerySort("id", true));

    List<EmmaUser> emmaUsers = HibernateSession.byHqlStatic()
        .createQuery("from EmmaUser").options(queryOptions).list(EmmaUser.class);

    boolean includeDeleted = includeDeleted(mockServiceRequest);
    List<EmmaUser> filtered = new ArrayList<EmmaUser>();
    for (EmmaUser emmaUser : emmaUsers) {
      if (includeDeleted || !Boolean.TRUE.equals(emmaUser.getDeleted())) {
        filtered.add(emmaUser);
      }
    }

    ArrayNode membersArray = GrouperUtil.jsonJacksonArrayNode();
    for (EmmaUser emmaUser : page(mockServiceRequest, filtered)) {
      membersArray.add(toEmmaJson(emmaUser));
    }

    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(membersArray));
  }

  /**
   * GET /members/{id} - one member (404 if not found or archived unless deleted=true)
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void getMember(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, false);

    EmmaUser emmaUser = retrieveMockUser(GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]));

    if (emmaUser == null || (Boolean.TRUE.equals(emmaUser.getDeleted()) && !includeDeleted(mockServiceRequest))) {
      mockServiceResponse.setResponseCode(404);
      return;
    }
    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(toEmmaJson(emmaUser)));
  }

  /**
   * GET /members/email/{email} - one member by email (404 if not found or archived unless deleted=true)
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void getMemberByEmail(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, false);

    String email = GrouperUtil.escapeUrlDecode(mockServiceRequest.getPostMockNamePaths()[2]);

    List<EmmaUser> emmaUsers = HibernateSession.byHqlStatic()
        .createQuery("from EmmaUser where lower(email) = :theEmail")
        .setString("theEmail", StringUtils.lowerCase(email)).list(EmmaUser.class);

    EmmaUser emmaUser = GrouperUtil.length(emmaUsers) == 0 ? null : emmaUsers.get(0);
    if (emmaUser == null || (Boolean.TRUE.equals(emmaUser.getDeleted()) && !includeDeleted(mockServiceRequest))) {
      mockServiceResponse.setResponseCode(404);
      return;
    }
    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(toEmmaJson(emmaUser)));
  }

  /**
   * POST /members/add - body {"email": ..., "fields": {...}}.  Keyed on email: adds, or updates the
   * member with that email (an archived member is un-archived).
   * Returns {"status": "a", "added": true, "member_id": 123} where status is the member status
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void postMemberAdd(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, true);

    JsonNode body = GrouperUtil.jsonJacksonNode(mockServiceRequest.getRequestBody());
    String email = GrouperUtil.jsonJacksonGetString(body, "email");

    if (StringUtils.isBlank(email)) {
      mockServiceResponse.setResponseCode(400);
      mockServiceResponse.setResponseBody("{\"error\":\"email is required\"}");
      return;
    }

    List<EmmaUser> existing = HibernateSession.byHqlStatic()
        .createQuery("from EmmaUser where lower(email) = :theEmail")
        .setString("theEmail", StringUtils.lowerCase(email)).list(EmmaUser.class);

    boolean added = GrouperUtil.length(existing) == 0;
    EmmaUser emmaUser = added ? new EmmaUser() : existing.get(0);
    emmaUser.setEmail(email);
    emmaUser.setDeleted(false);
    if (StringUtils.isBlank(emmaUser.getMemberStatusId())) {
      emmaUser.setMemberStatusId("a");
    }
    mergeFields(emmaUser, body.get("fields"));

    if (added) {
      saveWithRandomId(emmaUser);
    } else {
      HibernateSession.byObjectStatic().saveOrUpdate(emmaUser);
    }

    ObjectNode resultNode = GrouperUtil.jsonJacksonNode();
    resultNode.put("status", emmaUser.getMemberStatusId());
    resultNode.put("added", added);
    resultNode.put("member_id", emmaUser.getId());
    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(resultNode));
  }

  /**
   * PUT /members/{id} - body {"email": ..., "status_to": "a|e|o", "fields": {...}}, only what is sent
   * is changed (works on archived members too), returns true
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void putMember(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, true);

    EmmaUser emmaUser = retrieveMockUser(GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]));
    if (emmaUser == null) {
      mockServiceResponse.setResponseCode(404);
      return;
    }

    JsonNode body = GrouperUtil.jsonJacksonNode(mockServiceRequest.getRequestBody());

    if (body.has("email")) {
      String email = GrouperUtil.jsonJacksonGetString(body, "email");
      GrouperUtil.assertion(StringUtils.isNotBlank(email), "email cannot be blank");
      emmaUser.setEmail(email);
    }
    if (body.has("status_to")) {
      String statusTo = GrouperUtil.jsonJacksonGetString(body, "status_to");
      if (!GrouperUtil.toSet("a", "e", "o").contains(statusTo)) {
        mockServiceResponse.setResponseCode(400);
        return;
      }
      emmaUser.setMemberStatusId(statusTo);
    }
    mergeFields(emmaUser, body.get("fields"));

    HibernateSession.byObjectStatic().saveOrUpdate(emmaUser);
    ok(mockServiceResponse, "true");
  }

  /**
   * DELETE /members/{id} - archive the member (still in its groups, but not listed), returns true
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void deleteMember(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, false);

    EmmaUser emmaUser = retrieveMockUser(GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]));
    if (emmaUser == null) {
      mockServiceResponse.setResponseCode(404);
      return;
    }

    emmaUser.setDeleted(true);
    HibernateSession.byObjectStatic().saveOrUpdate(emmaUser);

    ok(mockServiceResponse, "true");
  }

  /**
   * POST /members/purge - body {"member_ids": [...]}, permanently delete the members, returns true
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void postMembersPurge(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, true);

    JsonNode body = GrouperUtil.jsonJacksonNode(mockServiceRequest.getRequestBody());
    for (Long memberId : memberIds(body)) {
      HibernateSession.byHqlStatic()
          .createQuery("delete from EmmaMembership where userId = :userId")
          .setLong("userId", memberId).executeUpdateInt();
      HibernateSession.byHqlStatic()
          .createQuery("delete from EmmaUser where id = :theId")
          .setLong("theId", memberId).executeUpdateInt();
    }

    ok(mockServiceResponse, "true");
  }

  // ==================== Membership operations ====================

  /**
   * GET /groups/{id}/members - array of (not archived unless deleted=true) members in a group, paged
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void getGroupMembers(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, false);

    long groupId = GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]);
    if (retrieveMockGroup(groupId) == null) {
      mockServiceResponse.setResponseCode(404);
      return;
    }

    List<EmmaUser> emmaUsers = HibernateSession.byHqlStatic()
        .createQuery("select u from EmmaUser u, EmmaMembership m where m.userId = u.id and m.groupId = :theGroupId order by u.id")
        .setLong("theGroupId", groupId).list(EmmaUser.class);

    boolean includeDeleted = includeDeleted(mockServiceRequest);
    List<EmmaUser> filtered = new ArrayList<EmmaUser>();
    for (EmmaUser emmaUser : emmaUsers) {
      if (includeDeleted || !Boolean.TRUE.equals(emmaUser.getDeleted())) {
        filtered.add(emmaUser);
      }
    }

    ArrayNode membersArray = GrouperUtil.jsonJacksonArrayNode();
    for (EmmaUser emmaUser : page(mockServiceRequest, filtered)) {
      membersArray.add(toEmmaJson(emmaUser));
    }

    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(membersArray));
  }

  /**
   * PUT /groups/{id}/members - body {"member_ids": [...]}, returns the array of ids added
   * (ids already in the group or not valid are not returned)
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void putGroupMembers(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, true);

    long groupId = GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]);
    if (retrieveMockGroup(groupId) == null) {
      mockServiceResponse.setResponseCode(404);
      return;
    }

    JsonNode body = GrouperUtil.jsonJacksonNode(mockServiceRequest.getRequestBody());
    ArrayNode addedArray = GrouperUtil.jsonJacksonArrayNode();

    for (Long memberId : memberIds(body)) {
      if (retrieveMockUser(memberId) == null) {
        continue;
      }
      List<EmmaMembership> existing = HibernateSession.byHqlStatic()
          .createQuery("from EmmaMembership where groupId = :groupId and userId = :userId")
          .setLong("groupId", groupId).setLong("userId", memberId).list(EmmaMembership.class);
      if (GrouperUtil.length(existing) == 0) {
        EmmaMembership emmaMembership = new EmmaMembership();
        emmaMembership.setGroupId(groupId);
        emmaMembership.setUserId(memberId);
        saveWithRandomId(emmaMembership);
        addedArray.add(memberId);
      }
    }

    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(addedArray));
  }

  /**
   * PUT /groups/{id}/members/remove - body {"member_ids": [...]}, returns the array of ids removed
   * @param mockServiceRequest
   * @param mockServiceResponse
   */
  public void putGroupMembersRemove(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {
    checkAuthorizationOr401(mockServiceRequest, mockServiceResponse, true);

    long groupId = GrouperUtil.longValue(mockServiceRequest.getPostMockNamePaths()[1]);
    if (retrieveMockGroup(groupId) == null) {
      mockServiceResponse.setResponseCode(404);
      return;
    }

    JsonNode body = GrouperUtil.jsonJacksonNode(mockServiceRequest.getRequestBody());
    ArrayNode removedArray = GrouperUtil.jsonJacksonArrayNode();

    for (Long memberId : memberIds(body)) {
      int deleted = HibernateSession.byHqlStatic()
          .createQuery("delete from EmmaMembership where groupId = :groupId and userId = :userId")
          .setLong("groupId", groupId).setLong("userId", memberId).executeUpdateInt();
      if (deleted > 0) {
        removedArray.add(memberId);
      }
    }

    ok(mockServiceResponse, GrouperUtil.jsonJacksonToString(removedArray));
  }

  // ==================== Request routing ====================

  @Override
  public void handleRequest(MockServiceRequest mockServiceRequest, MockServiceResponse mockServiceResponse) {

    if (!mockTablesThere) {
      ensureEmmaMockTables();
    }
    mockTablesThere = true;

    // the config id must be there, it might be a caching issue, so loop 10 times and wait a second each time
    String throttleToken = null;
    for (int i = 0; i < 10; i++) {
      ConfigPropertiesCascadeBase.clearCache();
      String configId = GrouperConfig.retrieveConfig().propertyValueString("grouperTest.exampleEmma.mockExternalSystem.configId");
      if (!StringUtils.isBlank(configId)) {
        throttleToken = GrouperConfig.retrieveConfig().propertyValueString("grouperTest.exampleEmma.mock.throttleToken");
        break;
      }
      if (i >= 9) {
        throw new RuntimeException("grouper.properties grouperTest.exampleEmma.mockExternalSystem.configId must be set to the configId of the external system used by mock!");
      }
      GrouperUtil.sleep(1000);
    }

    // simulate the Emma rate limit (403, not 429) once per throttle token
    if (!StringUtils.isBlank(throttleToken) && throttleTokensUsed.add(throttleToken)) {
      mockServiceResponse.setResponseCode(403);
      mockServiceResponse.setResponseBody("Rate Limit Exceeded");
      return;
    }

    if (GrouperUtil.length(mockServiceRequest.getPostMockNamePaths()) == 0) {
      throw new RuntimeException("Pass in a path!");
    }

    List<String> mockNamePaths = GrouperUtil.toList(mockServiceRequest.getPostMockNamePaths());

    // strip the account id, the first path element (the endpoint is e.g. https://api.e2ma.net/123456)
    GrouperUtil.assertion(mockNamePaths.size() >= 2, "Must start with {accountId}/");
    GrouperUtil.assertion(StringUtils.isNumeric(mockNamePaths.get(0)), "first path must be the numeric account id");

    mockNamePaths = mockNamePaths.subList(1, mockNamePaths.size());

    String[] paths = new String[mockNamePaths.size()];
    paths = mockNamePaths.toArray(paths);

    mockServiceRequest.setPostMockNamePaths(paths);

    String httpMethod = mockServiceRequest.getHttpServletRequest().getMethod();
    String first = mockNamePaths.get(0);
    int size = mockNamePaths.size();

    if (StringUtils.equals("GET", httpMethod)) {
      // GET /groups
      if ("groups".equals(first) && size == 1) {
        getGroups(mockServiceRequest, mockServiceResponse);
        return;
      }
      // GET /groups/{id}
      if ("groups".equals(first) && size == 2) {
        getGroup(mockServiceRequest, mockServiceResponse);
        return;
      }
      // GET /groups/{id}/members
      if ("groups".equals(first) && size == 3 && "members".equals(mockNamePaths.get(2))) {
        getGroupMembers(mockServiceRequest, mockServiceResponse);
        return;
      }
      // GET /members
      if ("members".equals(first) && size == 1) {
        getMembers(mockServiceRequest, mockServiceResponse);
        return;
      }
      // GET /members/email/{email}
      if ("members".equals(first) && size == 3 && "email".equals(mockNamePaths.get(1))) {
        getMemberByEmail(mockServiceRequest, mockServiceResponse);
        return;
      }
      // GET /members/{id}
      if ("members".equals(first) && size == 2) {
        getMember(mockServiceRequest, mockServiceResponse);
        return;
      }
    }

    if (StringUtils.equals("POST", httpMethod)) {
      // POST /groups
      if ("groups".equals(first) && size == 1) {
        postGroups(mockServiceRequest, mockServiceResponse);
        return;
      }
      // POST /members/add
      if ("members".equals(first) && size == 2 && "add".equals(mockNamePaths.get(1))) {
        postMemberAdd(mockServiceRequest, mockServiceResponse);
        return;
      }
      // POST /members/purge
      if ("members".equals(first) && size == 2 && "purge".equals(mockNamePaths.get(1))) {
        postMembersPurge(mockServiceRequest, mockServiceResponse);
        return;
      }
    }

    if (StringUtils.equals("PUT", httpMethod)) {
      // PUT /groups/{id}/members/remove
      if ("groups".equals(first) && size == 4 && "members".equals(mockNamePaths.get(2)) && "remove".equals(mockNamePaths.get(3))) {
        putGroupMembersRemove(mockServiceRequest, mockServiceResponse);
        return;
      }
      // PUT /groups/{id}/members
      if ("groups".equals(first) && size == 3 && "members".equals(mockNamePaths.get(2))) {
        putGroupMembers(mockServiceRequest, mockServiceResponse);
        return;
      }
      // PUT /groups/{id}
      if ("groups".equals(first) && size == 2) {
        putGroup(mockServiceRequest, mockServiceResponse);
        return;
      }
      // PUT /members/{id}
      if ("members".equals(first) && size == 2) {
        putMember(mockServiceRequest, mockServiceResponse);
        return;
      }
    }

    if (StringUtils.equals("DELETE", httpMethod)) {
      // DELETE /groups/{id}
      if ("groups".equals(first) && size == 2) {
        deleteGroup(mockServiceRequest, mockServiceResponse);
        return;
      }
      // DELETE /members/{id}
      if ("members".equals(first) && size == 2) {
        deleteMember(mockServiceRequest, mockServiceResponse);
        return;
      }
    }

    throw new RuntimeException("Not expecting request: '" + httpMethod
        + "', '" + mockServiceRequest.getPostMockNamePath() + "'");
  }

  /**
   * POST and PUT must send json
   * @param mockServiceRequest
   */
  private void checkRequestContentType(MockServiceRequest mockServiceRequest) {
    if (!StringUtils.equals(mockServiceRequest.getHttpServletRequest().getContentType(), "application/json")
        && !StringUtils.startsWith(mockServiceRequest.getHttpServletRequest().getContentType(), "application/json;")) {
      throw new RuntimeException("Content type must be application/json");
    }
  }

}
