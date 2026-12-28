package edu.internet2.middleware.grouper.app.emma;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.app.externalSystem.WsBearerTokenExternalSystem;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChangeAction;
import edu.internet2.middleware.grouper.misc.GrouperStartup;
import edu.internet2.middleware.grouper.util.GrouperHttpClient;
import edu.internet2.middleware.grouper.util.GrouperHttpThrottlingCallback;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;

/**
 * All HTTP calls to the Emma (e2ma) API, https://api.myemma.com/
 *
 * <p>The endpoint is configured in a WS bearer token external system and must include the account id,
 * e.g. https://api.e2ma.net/123456 (for an HQ account, a subaccount id).  Authentication is HTTP basic auth
 * with the public API key as the user and the private API key as the password.
 *
 * <p>Emma pages with start (inclusive) and end (exclusive) URL params, max page size 500.  Emma allows 180
 * calls per minute and signals rate limiting with HTTP 403 (not 429), so 403 (and 429) are retried
 * with a back off.
 */
public class EmmaApiCommands {

  /** Emma max page size */
  private static final int MAX_PAGE_SIZE = 500;

  /** headers that should not be logged */
  public static final Set<String> doNotLogHeaders = GrouperUtil.toSet("authorization");

  /** params that should not be logged */
  public static final Set<String> doNotLogParameters = GrouperUtil.toSet();

  /**
   * unit tests can set this to not wait a minute after a 403 rate limit (throttle) response.  null means
   * use the GrouperHttpClient default (1 minute, plus 1 minute more for each retry)
   */
  static Long throttleSleepMillisForTesting = null;

  public static void main(String[] args) {

    GrouperStartup.startup();

    try {
      String configId = "emmaDev";

      List<EmmaGroup> groups = retrieveEmmaGroups(configId);
      for (EmmaGroup group : GrouperUtil.nonNull(groups)) {
        System.out.println("Group: " + group.toString());
      }

      System.out.println("done");

    } catch (Exception e) {
      System.out.println("Error: " + GrouperClientUtils.getFullStackTrace(e));
    }
    System.exit(0);
  }

  /**
   * page size from the external system config (pageSize), default and max is 500
   * @param configId
   * @return the page size
   */
  private static int pageSize(String configId) {
    int pageSize = GrouperLoaderConfig.retrieveConfig().propertyValueInt("grouper.wsBearerToken." + configId + ".pageSize", MAX_PAGE_SIZE);
    if (pageSize <= 0 || pageSize > MAX_PAGE_SIZE) {
      pageSize = MAX_PAGE_SIZE;
    }
    return pageSize;
  }

  /**
   * call the Emma API
   * @param debugMap
   * @param debugLabel label for command stats
   * @param httpMethodName GET, POST, PUT, DELETE
   * @param configId external system config id
   * @param urlSuffix suffix after the endpoint (which has the account id), e.g. groups/123
   * @param allowedReturnCodes
   * @param returnCode the return code is put in index 0
   * @param bodyParam json body or null
   * @param start paging start (inclusive) or null for no paging
   * @param end paging end (exclusive) or null for no paging
   * @return the json or null if blank
   */
  private static JsonNode executeMethod(final Map<String, Object> debugMap, String debugLabel,
      String httpMethodName, String configId, String urlSuffix, Set<Integer> allowedReturnCodes,
      int[] returnCode, String bodyParam, Integer start, Integer end) {

    GrouperHttpClient grouperHttpClient = new GrouperHttpClient();

    grouperHttpClient.assignDoNotLogHeaders(doNotLogHeaders).assignDoNotLogParameters(doNotLogParameters);

    // do not cache this in a static, the config object is replaced when config is reloaded, so a
    // cached instance never sees external systems added after this class was loaded in this JVM
    GrouperLoaderConfig grouperLoaderConfig = GrouperLoaderConfig.retrieveConfig();

    WsBearerTokenExternalSystem.attachAuthenticationToHttpClient(grouperHttpClient, configId, grouperLoaderConfig, debugMap);

    String url = grouperLoaderConfig.propertyValueStringRequired("grouper.wsBearerToken." + configId + ".endpoint");

    if (url.endsWith("/")) {
      url = url.substring(0, url.length() - 1);
    }
    url += (urlSuffix.startsWith("/") ? "" : "/") + urlSuffix;
    debugMap.put("url", url);

    grouperHttpClient.assignUrl(url);
    grouperHttpClient.assignGrouperHttpMethod(httpMethodName);

    if (StringUtils.isNotBlank(bodyParam)) {
      grouperHttpClient.assignBody(bodyParam);
    }

    if (start != null && end != null) {
      grouperHttpClient.addUrlParameter("start", Integer.toString(start));
      grouperHttpClient.addUrlParameter("end", Integer.toString(end));
    }

    if (httpMethodName.equals("POST") || httpMethodName.equals("PUT")) {
      grouperHttpClient.addHeader("Content-Type", "application/json; charset=utf-8");
    }

    // Emma returns 403 "Rate Limit Exceeded" when over 180 calls per minute.  Setting a callback replaces
    // the default 429 handling, so handle both here.  GrouperHttpClient sleeps and retries (5 times by default)
    grouperHttpClient.setThrottlingCallback(new GrouperHttpThrottlingCallback() {

      @Override
      public boolean setupThrottlingCallback(GrouperHttpClient httpClient) {
        int code = httpClient.getResponseCode();
        boolean isThrottle = code == 403 || code == 429;
        if (isThrottle) {
          GrouperUtil.mapAddValue(debugMap, "throttleCount", 1);
        }
        return isThrottle;
      }
    });

    if (throttleSleepMillisForTesting != null) {
      grouperHttpClient.setRetryForThrottlingOrNetworkIssuesSleepMillis(throttleSleepMillisForTesting);
      grouperHttpClient.setRetryForThrottlingOrNetworkIssuesBackOffMillis(throttleSleepMillisForTesting.intValue());
    }

    long httpCallStartMillis = System.currentTimeMillis();
    try {
      grouperHttpClient.executeRequest();
    } finally {
      GrouperProvisioner.incrementCommandsCallsStats(debugLabel, 1,
          System.currentTimeMillis() - httpCallStartMillis);
    }

    int code = -1;
    String json = null;

    try {
      code = grouperHttpClient.getResponseCode();
      returnCode[0] = code;
      json = grouperHttpClient.getResponseBody();
    } catch (Exception e) {
      throw new RuntimeException("Error connecting to '" + debugMap.get("url") + "'", e);
    }

    if (!allowedReturnCodes.contains(code)) {
      throw new RuntimeException(
          "Invalid return code '" + code + "', expecting: " + GrouperUtil.setToString(allowedReturnCodes)
              + ". '" + debugMap.get("url") + "' " + json);
    }

    if (StringUtils.isBlank(json)) {
      return null;
    }

    try {
      return GrouperUtil.jsonJacksonNode(json);
    } catch (Exception e) {
      throw new RuntimeException("Error parsing response: '" + json + "'", e);
    }
  }

  /**
   * json body {"member_ids": [1, 2, 3]}
   * @param memberIds
   * @return the json string
   */
  private static String memberIdsJson(Collection<Long> memberIds) {
    ObjectNode body = GrouperUtil.jsonJacksonNode();
    ArrayNode memberIdsArray = GrouperUtil.jsonJacksonArrayNode();
    for (Long memberId : GrouperUtil.nonNull(memberIds)) {
      memberIdsArray.add(memberId.longValue());
    }
    body.set("member_ids", memberIdsArray);
    return GrouperUtil.jsonJacksonToString(body);
  }

  /**
   * set a progress label on the current provisioner (if in a provisioner run) while paging, since there is no total
   * @param label
   */
  private static void assignProgressLabel(String label) {
    GrouperProvisioner currentProvisioner = GrouperProvisioner.retrieveCurrentGrouperProvisioner();
    if (currentProvisioner != null) {
      currentProvisioner.assignProgressLabelTarget(label);
    }
  }

  // ==================== Group methods ====================

  /**
   * Create a group in Emma.
   * POST /groups with body {"groups": [{"group_name": ...}]}, returns [{"member_group_id": ..., "group_name": ...}]
   * @param configId the id of the external system
   * @param emmaGroup the group to create
   * @return the created group with its id
   */
  public static EmmaGroup createEmmaGroup(String configId, EmmaGroup emmaGroup) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "createEmmaGroup");
    long startTime = System.nanoTime();

    try {
      // Emma creates groups in bulk, so wrap the one group in the {"groups": [...]} envelope
      ObjectNode body = GrouperUtil.jsonJacksonNode();
      ArrayNode groupsArray = GrouperUtil.jsonJacksonArrayNode();
      groupsArray.add(emmaGroup.toJson(null));
      body.set("groups", groupsArray);

      JsonNode jsonNode = executeMethod(debugMap, "createEmmaGroup", "POST", configId, "groups",
          GrouperUtil.toSet(200, 201), new int[] { -1 }, GrouperUtil.jsonJacksonToString(body), null, null);

      if (jsonNode == null || !jsonNode.isArray() || jsonNode.size() == 0) {
        throw new RuntimeException("Unexpected response creating Emma group: " + jsonNode);
      }

      return EmmaGroup.fromJson(jsonNode.get(0));

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Update a group in Emma (GET then PUT).  The only writable group field is group_name.
   * PUT /groups/{member_group_id} with body {"group_name": ...}, returns true
   * @param configId the id of the external system
   * @param emmaGroup the group with new values (must have id set)
   * @param fieldsToUpdate field names (name) and actions to update
   */
  public static void updateEmmaGroup(String configId, EmmaGroup emmaGroup, Map<String, ProvisioningObjectChangeAction> fieldsToUpdate) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "updateEmmaGroup");
    long startTime = System.nanoTime();

    try {
      if (emmaGroup == null) {
        throw new RuntimeException("emmaGroup is null");
      }
      Long groupId = emmaGroup.getId();
      if (groupId == null || groupId == 0L) {
        throw new RuntimeException("groupId is null or 0 (unset)");
      }

      EmmaGroup emmaGroupCurrentState = retrieveEmmaGroup(configId, groupId);
      if (emmaGroupCurrentState == null) {
        throw new RuntimeException("Cannot update Emma group that does not exist in target. id=" + groupId);
      }

      // start from the current state and overlay the updated fields
      ObjectNode jsonToSend = emmaGroupCurrentState.toJson(null);

      for (String fieldName : GrouperUtil.nonNull(fieldsToUpdate).keySet()) {
        if ("name".equals(fieldName)) {
          if (fieldsToUpdate.get(fieldName) == ProvisioningObjectChangeAction.delete || StringUtils.isBlank(emmaGroup.getName())) {
            // Emma requires a group name
            throw new RuntimeException("Emma group name cannot be removed. id=" + groupId);
          }
          jsonToSend.put("group_name", emmaGroup.getName());
        }
      }

      if (StringUtils.equals(GrouperUtil.jsonJacksonGetString(jsonToSend, "group_name"), emmaGroupCurrentState.getName())) {
        debugMap.put("noChange", true);
        return;
      }

      executeMethod(debugMap, "updateEmmaGroup", "PUT", configId, "groups/" + groupId,
          GrouperUtil.toSet(200), new int[] { -1 }, GrouperUtil.jsonJacksonToString(jsonToSend), null, null);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Delete a group in Emma.  Members are not deleted, only removed from the group.
   * DELETE /groups/{member_group_id}, returns true.  404 is ok (already gone).
   * @param configId the id of the external system
   * @param groupId the id of the group to delete
   */
  public static void deleteEmmaGroup(String configId, Long groupId) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "deleteEmmaGroup");
    long startTime = System.nanoTime();

    try {
      if (groupId == null) {
        throw new RuntimeException("groupId is null");
      }
      executeMethod(debugMap, "deleteEmmaGroup", "DELETE", configId, "groups/" + groupId,
          GrouperUtil.toSet(200, 204, 404), new int[] { -1 }, null, null, null);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Get a group by id.
   * GET /groups/{member_group_id}
   * @param configId the id of the external system
   * @param id the group id
   * @return the group, or null if it does not exist
   */
  public static EmmaGroup retrieveEmmaGroup(String configId, Long id) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "retrieveEmmaGroup");
    long startTime = System.nanoTime();

    try {
      int[] returnCode = new int[] { -1 };
      JsonNode jsonNode = executeMethod(debugMap, "retrieveEmmaGroup", "GET", configId, "groups/" + id,
          GrouperUtil.toSet(200, 404), returnCode, null, null, null);

      if (returnCode[0] == 404 || jsonNode == null) {
        return null;
      }
      // generic provisioner sync-back: register from the raw JSON while it is in scope, no-op outside an Emma provisioning cycle
      EmmaProvisioningTargetNativeSync.captureGroupJsonFromCurrentProvisioner(jsonNode);
      return EmmaGroup.fromJson(jsonNode);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Get all (regular, i.e. group_type g) groups.
   * GET /groups?start=0&amp;end=500
   * @param configId the id of the external system
   * @return list of all groups
   */
  public static List<EmmaGroup> retrieveEmmaGroups(String configId) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "retrieveEmmaGroups");
    List<EmmaGroup> results = new ArrayList<EmmaGroup>();
    long startTime = System.nanoTime();

    try {
      int pageSize = pageSize(configId);
      int start = 0;
      int page = 1;

      while (true) {
        JsonNode jsonNode = executeMethod(debugMap, "retrieveEmmaGroups", "GET", configId, "groups",
            GrouperUtil.toSet(200), new int[] { -1 }, null, start, start + pageSize);

        int returned = jsonNode != null && jsonNode.isArray() ? jsonNode.size() : 0;
        for (int i = 0; i < returned; i++) {
        // generic provisioner sync-back: register from the raw JSON while it is in scope, no-op outside an Emma provisioning cycle
          EmmaProvisioningTargetNativeSync.captureGroupJsonFromCurrentProvisioner(jsonNode.get(i));
          results.add(EmmaGroup.fromJson(jsonNode.get(i)));
        }

        // live progress: there is no total without another call, so report count so far and page
        assignProgressLabel("retrieving groups from target: " + results.size() + " so far (page " + page + ")");

        if (returned < pageSize) {
          break;
        }
        start += pageSize;
        page++;
      }
      debugMap.put("size", results.size());

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }

    return results;
  }

  // ==================== User (member) methods ====================

  /**
   * Add a member to Emma.  Emma keys this on email: if a member with that email exists it is updated.
   * POST /members/add with body {"email": ..., "fields": {...}}, returns {"status": "a", "added": true, "member_id": 123}
   * where status is the member status (a active, e error, o opt-out)
   * @param configId the id of the external system
   * @param emmaUser the user to add
   * @return the user with id, memberStatusId, and added from the response
   */
  public static EmmaUser createEmmaUser(String configId, EmmaUser emmaUser) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "createEmmaUser");
    long startTime = System.nanoTime();

    try {
      if (emmaUser == null || StringUtils.isBlank(emmaUser.getEmail())) {
        throw new RuntimeException("email is required to add an Emma member");
      }

      String jsonStringToSend = GrouperUtil.jsonJacksonToString(emmaUser.toJson(null));

      JsonNode jsonNode = executeMethod(debugMap, "createEmmaUser", "POST", configId, "members/add",
          GrouperUtil.toSet(200, 201), new int[] { -1 }, jsonStringToSend, null, null);

      Long memberId = GrouperUtil.jsonJacksonGetLong(jsonNode, "member_id");
      if (memberId == null) {
        throw new RuntimeException("Emma member add did not return a member_id: " + jsonNode);
      }
      emmaUser.setId(memberId);
      emmaUser.setMemberStatusId(GrouperUtil.jsonJacksonGetString(jsonNode, "status"));
      emmaUser.setAdded(GrouperUtil.jsonJacksonGetBoolean(jsonNode, "added"));
      debugMap.put("added", emmaUser.getAdded());
      debugMap.put("memberId", memberId);
      return emmaUser;

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Update a member in Emma (GET then PUT).  Only the changed values are sent, Emma does not touch the
   * fields that are not in the body.  The email can be changed this way (not with members/add).
   * PUT /members/{member_id} with body {"email": ..., "fields": {...}}, returns true
   * @param configId the id of the external system
   * @param emmaUser the user with the new values (must have id set)
   * @param fieldsToUpdate provisioning attribute names to update: email, firstName, lastName, customField_*
   */
  public static void updateEmmaUser(String configId, EmmaUser emmaUser, Set<String> fieldsToUpdate) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "updateEmmaUser");
    long startTime = System.nanoTime();

    try {
      if (emmaUser == null) {
        throw new RuntimeException("emmaUser is null");
      }
      Long memberId = emmaUser.getId();
      if (memberId == null || memberId == 0L) {
        throw new RuntimeException("memberId is null or 0 (unset)");
      }

      EmmaUser emmaUserCurrentState = retrieveEmmaUserById(configId, memberId);
      if (emmaUserCurrentState == null) {
        throw new RuntimeException("Cannot update Emma member that does not exist in target. id=" + memberId);
      }

      // memberStatusId and id are read only
      Set<String> fieldsToSend = new TreeSet<String>(GrouperUtil.nonNull(fieldsToUpdate));
      fieldsToSend.remove("id");
      fieldsToSend.remove("memberStatusId");

      // dont send the email if it is not changing
      if (fieldsToSend.contains("email") && StringUtils.equalsIgnoreCase(emmaUser.getEmail(), emmaUserCurrentState.getEmail())) {
        fieldsToSend.remove("email");
      }
      if (fieldsToSend.contains("email") && StringUtils.isBlank(emmaUser.getEmail())) {
        throw new RuntimeException("Emma member email cannot be removed. id=" + memberId);
      }

      ObjectNode jsonToSend = emmaUser.toJson(fieldsToSend);
      if (jsonToSend.size() == 0) {
        debugMap.put("noChange", true);
        return;
      }

      executeMethod(debugMap, "updateEmmaUser", "PUT", configId, "members/" + memberId,
          GrouperUtil.toSet(200), new int[] { -1 }, GrouperUtil.jsonJacksonToString(jsonToSend), null, null);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Archive a member.  Emma keeps it in Archived Items, it is not returned in member listings.
   * DELETE /members/{member_id}, returns true.  404 is ok (already gone).
   * @param configId the id of the external system
   * @param memberId the member id
   */
  public static void archiveEmmaUser(String configId, Long memberId) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "archiveEmmaUser");
    long startTime = System.nanoTime();

    try {
      if (memberId == null) {
        throw new RuntimeException("memberId is null");
      }
      executeMethod(debugMap, "archiveEmmaUser", "DELETE", configId, "members/" + memberId,
          GrouperUtil.toSet(200, 204, 404), new int[] { -1 }, null, null, null);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Opt out a member (the member stays in Emma and in its groups, but gets no more mailings).
   * PUT /members/{member_id} with body {"status_to": "o"}, returns true
   * @param configId the id of the external system
   * @param memberId the member id
   */
  public static void optOutEmmaUser(String configId, Long memberId) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "optOutEmmaUser");
    long startTime = System.nanoTime();

    try {
      if (memberId == null) {
        throw new RuntimeException("memberId is null");
      }
      ObjectNode body = GrouperUtil.jsonJacksonNode();
      body.put("status_to", "o");
      executeMethod(debugMap, "optOutEmmaUser", "PUT", configId, "members/" + memberId,
          GrouperUtil.toSet(200, 404), new int[] { -1 }, GrouperUtil.jsonJacksonToString(body), null, null);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Purge members (permanent delete, e.g. GDPR erasure).  This cannot be undone.
   * POST /members/purge with body {"member_ids": [...]}, returns true
   * @param configId the id of the external system
   * @param memberIds the member ids
   */
  public static void purgeEmmaUsers(String configId, Collection<Long> memberIds) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "purgeEmmaUsers");
    long startTime = System.nanoTime();

    try {
      if (GrouperUtil.length(memberIds) == 0) {
        return;
      }
      debugMap.put("count", GrouperUtil.length(memberIds));
      executeMethod(debugMap, "purgeEmmaUsers", "POST", configId, "members/purge",
          GrouperUtil.toSet(200), new int[] { -1 }, memberIdsJson(memberIds), null, null);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Get all (not archived) members.
   * GET /members?start=0&amp;end=500
   * @param configId the id of the external system
   * @return list of all members
   */
  public static List<EmmaUser> retrieveEmmaUsers(String configId) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "retrieveEmmaUsers");
    List<EmmaUser> results = new ArrayList<EmmaUser>();
    long startTime = System.nanoTime();

    try {
      int pageSize = pageSize(configId);
      int start = 0;
      int page = 1;

      while (true) {
        JsonNode jsonNode = executeMethod(debugMap, "retrieveEmmaUsers", "GET", configId, "members",
            GrouperUtil.toSet(200), new int[] { -1 }, null, start, start + pageSize);

        int returned = jsonNode != null && jsonNode.isArray() ? jsonNode.size() : 0;
        for (int i = 0; i < returned; i++) {
        // generic provisioner sync-back: register from the raw JSON while it is in scope, no-op outside an Emma provisioning cycle
          EmmaProvisioningTargetNativeSync.captureUserJsonFromCurrentProvisioner(jsonNode.get(i));
          results.add(EmmaUser.fromJson(jsonNode.get(i)));
        }

        // live progress: there is no total without another call, so report count so far and page
        assignProgressLabel("retrieving users from target: " + results.size() + " so far (page " + page + ")");

        if (returned < pageSize) {
          break;
        }
        start += pageSize;
        page++;
      }
      debugMap.put("size", results.size());

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }

    return results;
  }

  /**
   * Get a member by id (not archived).
   * GET /members/{member_id}
   * @param configId the id of the external system
   * @param id the member id
   * @return the member, or null if not found
   */
  public static EmmaUser retrieveEmmaUserById(String configId, Long id) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "retrieveEmmaUserById");
    long startTime = System.nanoTime();

    try {
      if (id == null) {
        return null;
      }
      int[] returnCode = new int[] { -1 };
      JsonNode jsonNode = executeMethod(debugMap, "retrieveEmmaUserById", "GET", configId, "members/" + id,
          GrouperUtil.toSet(200, 404), returnCode, null, null, null);

      if (returnCode[0] == 404 || jsonNode == null) {
        return null;
      }
      // generic provisioner sync-back: register from the raw JSON while it is in scope, no-op outside an Emma provisioning cycle
      EmmaProvisioningTargetNativeSync.captureUserJsonFromCurrentProvisioner(jsonNode);
      return EmmaUser.fromJson(jsonNode);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Get a member by email (not archived).
   * GET /members/email/{email}
   * @param configId the id of the external system
   * @param email the email address
   * @return the member, or null if not found
   */
  public static EmmaUser retrieveEmmaUserByEmail(String configId, String email) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "retrieveEmmaUserByEmail");
    long startTime = System.nanoTime();

    try {
      if (StringUtils.isBlank(email)) {
        return null;
      }
      int[] returnCode = new int[] { -1 };
      JsonNode jsonNode = executeMethod(debugMap, "retrieveEmmaUserByEmail", "GET", configId,
          "members/email/" + GrouperUtil.escapeUrlEncode(email),
          GrouperUtil.toSet(200, 404), returnCode, null, null, null);

      if (returnCode[0] == 404 || jsonNode == null) {
        return null;
      }
      // generic provisioner sync-back: register from the raw JSON while it is in scope, no-op outside an Emma provisioning cycle
      EmmaProvisioningTargetNativeSync.captureUserJsonFromCurrentProvisioner(jsonNode);
      return EmmaUser.fromJson(jsonNode);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Get a member by a provisioning attribute.  id and email are direct lookups.  Emma has no simple
   * lookup by field, so customField_* scans all members (expensive, prefer matching on id or email).
   * @param configId the id of the external system
   * @param attributeName id, email, or customField_&lt;shortcutName&gt;
   * @param attributeValue the value to search for
   * @return the member if found, else null
   */
  public static EmmaUser retrieveEmmaUserByAttribute(String configId, String attributeName, Object attributeValue) {
    if (StringUtils.isBlank(attributeName)) {
      throw new RuntimeException("attributeName is required");
    }
    if (attributeValue == null || StringUtils.isBlank(GrouperUtil.stringValue(attributeValue))) {
      return null;
    }

    if ("id".equals(attributeName)) {
      return retrieveEmmaUserById(configId, GrouperUtil.longValue(attributeValue));
    }
    if ("email".equals(attributeName)) {
      return retrieveEmmaUserByEmail(configId, GrouperUtil.stringValue(attributeValue));
    }
    if (attributeName.startsWith(EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX)) {
      String fieldName = attributeName.substring(EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX.length());
      String valueString = GrouperUtil.stringValue(attributeValue);
      EmmaUser result = null;
      for (EmmaUser emmaUser : retrieveEmmaUsers(configId)) {
        if (StringUtils.equals(valueString, GrouperUtil.stringValue(emmaUser.getCustomFields().get(fieldName)))) {
          if (result != null) {
            throw new RuntimeException("Multiple Emma members have " + attributeName + " = '" + valueString + "'");
          }
          result = emmaUser;
        }
      }
      return result;
    }
    throw new RuntimeException("Unsupported attributeName for Emma member lookup: '" + attributeName
        + "'. Expected id, email, or " + EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "<shortcutName>");
  }

  // ==================== Membership methods ====================

  /**
   * Add members to a group.  Members already in the group are ignored by Emma.
   * PUT /groups/{member_group_id}/members with body {"member_ids": [...]}, returns the array of ids added
   * @param configId the id of the external system
   * @param groupId the group gaining members
   * @param memberIds the members to add
   */
  public static void addEmmaGroupMemberships(String configId, Long groupId, Collection<Long> memberIds) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "addEmmaGroupMemberships");
    long startTime = System.nanoTime();

    try {
      if (groupId == null) {
        throw new RuntimeException("groupId is null");
      }
      if (GrouperUtil.length(memberIds) == 0) {
        return;
      }
      debugMap.put("groupId", groupId);
      debugMap.put("count", GrouperUtil.length(memberIds));

      executeMethod(debugMap, "addEmmaGroupMemberships", "PUT", configId, "groups/" + groupId + "/members",
          GrouperUtil.toSet(200), new int[] { -1 }, memberIdsJson(memberIds), null, null);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Remove members from a group.  The members themselves are not changed.
   * PUT /groups/{member_group_id}/members/remove with body {"member_ids": [...]}, returns the array of ids removed
   * @param configId the id of the external system
   * @param groupId the group losing members
   * @param memberIds the members to remove
   */
  public static void removeEmmaGroupMemberships(String configId, Long groupId, Collection<Long> memberIds) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "removeEmmaGroupMemberships");
    long startTime = System.nanoTime();

    try {
      if (groupId == null) {
        throw new RuntimeException("groupId is null");
      }
      if (GrouperUtil.length(memberIds) == 0) {
        return;
      }
      debugMap.put("groupId", groupId);
      debugMap.put("count", GrouperUtil.length(memberIds));

      executeMethod(debugMap, "removeEmmaGroupMemberships", "PUT", configId, "groups/" + groupId + "/members/remove",
          GrouperUtil.toSet(200), new int[] { -1 }, memberIdsJson(memberIds), null, null);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }
  }

  /**
   * Get the (not archived) members of a group.
   * GET /groups/{member_group_id}/members?start=0&amp;end=500
   * @param configId the id of the external system
   * @param groupId the group
   * @return the members in the group
   */
  public static List<EmmaUser> retrieveEmmaGroupMembers(String configId, Long groupId) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    debugMap.put("method", "retrieveEmmaGroupMembers");
    debugMap.put("groupId", groupId);
    List<EmmaUser> results = new ArrayList<EmmaUser>();
    long startTime = System.nanoTime();

    try {
      int pageSize = pageSize(configId);
      int start = 0;

      while (true) {
        int[] returnCode = new int[] { -1 };
        JsonNode jsonNode = executeMethod(debugMap, "retrieveEmmaGroupMembers", "GET", configId,
            "groups/" + groupId + "/members", GrouperUtil.toSet(200, 404), returnCode, null, start, start + pageSize);

        // group is gone, so no members
        if (returnCode[0] == 404) {
          break;
        }

        int returned = jsonNode != null && jsonNode.isArray() ? jsonNode.size() : 0;
        for (int i = 0; i < returned; i++) {
          results.add(EmmaUser.fromJson(jsonNode.get(i)));
        }

        if (returned < pageSize) {
          break;
        }
        start += pageSize;
      }
      debugMap.put("size", results.size());

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      EmmaLog.emmaLog(debugMap, startTime);
    }

    return results;
  }

}
