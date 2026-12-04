package edu.internet2.middleware.grouper.app.google;

import java.io.FileInputStream;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.RandomStringUtils;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.RSAKeyProvider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.app.duo.GrouperDuoLog;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.util.GrouperHttpClient;
import edu.internet2.middleware.grouper.util.GrouperHttpMethod;
import edu.internet2.middleware.grouper.util.GrouperHttpThrottlingCallback;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Morph;

public class GrouperGoogleApiCommands {
  
  
  /**
   * cache of token cache key (config id plus scopes, see {@link #tokenCacheKey(String, String)}) to encrypted
   * directory api bearer token
   */
  private static ExpirableCache<String, String> configKeyToExpiresOnAndBearerToken = new ExpirableCache<String, String>();

  /**
   * cache of token cache key (config id plus scopes, see {@link #tokenCacheKey(String, String)}) to encrypted
   * group settings api bearer token
   */
  private static ExpirableCache<String, String> configKeyToExpiresOnAndSettingsToken = new ExpirableCache<String, String>();

  /**
   * default scopes requested for Directory API calls (users, groups, memberships) when
   * grouper.googleConnector.&lt;configId&gt;.directoryScopes is blank.  This is what was hard-coded before
   * the scopes were configurable, so existing setups request the same token.
   */
  public static final String DIRECTORY_SCOPES_DEFAULT = "https://www.googleapis.com/auth/admin.directory.user "
      + "https://www.googleapis.com/auth/admin.directory.group https://www.googleapis.com/auth/admin.directory.group.member";

  /**
   * default scopes requested for Groups Settings API calls when
   * grouper.googleConnector.&lt;configId&gt;.groupSettingsScopes is blank
   */
  public static final String GROUP_SETTINGS_SCOPES_DEFAULT = "https://www.googleapis.com/auth/apps.groups.settings";

  /**
   * the full read/write Directory API user scope.  A provisioner that inserts, updates, or deletes users
   * needs this one; admin.directory.user.readonly is only enough to read users.
   */
  public static final String DIRECTORY_USER_SCOPE = "https://www.googleapis.com/auth/admin.directory.user";

  /**
   * scopes to request for Directory API calls for this external system.  Google rejects the whole token
   * request if any requested scope is not in the domain-wide delegation grant, so sites that only grant
   * e.g. admin.directory.user.readonly can configure exactly what they granted.
   * @param configId google external system config id
   * @return the space separated scopes, normalized (single spaces, trimmed), never blank
   */
  public static String directoryScopes(String configId) {
    return normalizeScopes(GrouperConfig.retrieveConfig().propertyValueString(
        "grouper.googleConnector." + configId + ".directoryScopes"), DIRECTORY_SCOPES_DEFAULT);
  }

  /**
   * scopes to request for Groups Settings API calls for this external system
   * @param configId google external system config id
   * @return the space separated scopes, normalized (single spaces, trimmed), never blank
   */
  public static String groupSettingsScopes(String configId) {
    return normalizeScopes(GrouperConfig.retrieveConfig().propertyValueString(
        "grouper.googleConnector." + configId + ".groupSettingsScopes"), GROUP_SETTINGS_SCOPES_DEFAULT);
  }

  /**
   * collapse whitespace (spaces, tabs, newlines, and also commas in case someone uses a comma list) to
   * single spaces, since the JWT scope claim is space separated
   * @param scopes configured value, may be blank
   * @param defaultScopes used if the configured value is blank
   * @return normalized scopes
   */
  static String normalizeScopes(String scopes, String defaultScopes) {
    if (StringUtils.isBlank(scopes)) {
      return defaultScopes;
    }
    return StringUtils.join(StringUtils.split(scopes, " \t\r\n,"), " ");
  }

  /**
   * see if a scope list grants the full read/write user scope.  Matches the exact scope only, so
   * admin.directory.user.readonly does not count.
   * @param scopes space separated scopes (normalized)
   * @return true if admin.directory.user is in the list
   */
  public static boolean scopesIncludeDirectoryUserWrite(String scopes) {
    if (StringUtils.isBlank(scopes)) {
      return false;
    }
    for (String scope : StringUtils.split(scopes, " \t\r\n,")) {
      if (DIRECTORY_USER_SCOPE.equals(scope)) {
        return true;
      }
    }
    return false;
  }

  /**
   * token cache key.  Includes the scopes so if the scopes config changes (e.g. in the UI without a
   * restart) a new token with the new scopes is requested instead of reusing the cached one.
   * @param configId google external system config id
   * @param scopes scopes requested for the token
   * @return the key
   */
  static String tokenCacheKey(String configId, String scopes) {
    return configId + "|" + scopes;
  }

  
  static class GoogleRsaKeyProvider implements RSAKeyProvider {
    
    private RSAPrivateKey privateKey;
    
    GoogleRsaKeyProvider(PrivateKey privateKey) {
     this.privateKey = (RSAPrivateKey)privateKey; 
    }
    
    @Override
    public RSAPublicKey getPublicKeyById(String keyId) {
      throw new RuntimeException("not implemented");
    }
    
    @Override
    public String getPrivateKeyId() {
      return "privateKeyId";
    }
    
    @Override
    public RSAPrivateKey getPrivateKey() {
      return privateKey;
    }
      
  }
  
  /**
   * get access token from google
   * @param debugMap
   * @param configId
   * @param scope
   * @return token in the first index and its expiry in the second index
   */
  private static Object[] generateAccessToken(Map<String, Object> debugMap, String configId, String scope) {
    
    long startedNanos = System.nanoTime();
    
    try {
      // we need to get another one
      GrouperHttpClient grouperHttpClient = new GrouperHttpClient();
      
      final String url = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".tokenUrl", "https://oauth2.googleapis.com/token");
      grouperHttpClient.assignGrouperHttpMethod(GrouperHttpMethod.post);
      grouperHttpClient.assignUrl(url);
      grouperHttpClient.assignDoNotLogResponseBody(true);
      grouperHttpClient.assignDoNotLogRequestBody(true);
      
      String proxyUrl = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".proxyUrl");
      String proxyType = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".proxyType");
      
      grouperHttpClient.assignProxyUrl(proxyUrl);
      grouperHttpClient.assignProxyType(proxyType);
      
      String signedJwt = null;

      String privateKeyFilePath = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".serviceAccountPKCS12FilePath");

      String privateKeyString = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".serviceAccountPrivateKeyPEM");
      
      String serviceAccountEmail = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".serviceAccountEmail");
      
      String serviceImpersonationUser = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".serviceImpersonationUser");
      
      PrivateKey privateKey = null;
      
      if (StringUtils.isNotBlank(privateKeyFilePath)) {
        try {
          KeyStore keyStore = KeyStore.getInstance("PKCS12");
          keyStore.load(new FileInputStream(privateKeyFilePath), "notasecret".toCharArray());
          privateKey = (PrivateKey) keyStore.getKey("privatekey", "notasecret".toCharArray());
        } catch (Exception e) {
          throw new RuntimeException("Could not construct private key from p12 file", e);
        }
      } else if (StringUtils.isNotBlank(privateKeyString)) {
        
        try {
          
          privateKeyString = privateKeyString.replaceAll("\n", "").replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "");
          PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKeyString));
          
          KeyFactory kf = KeyFactory.getInstance("RSA");
          privateKey = kf.generatePrivate(keySpec);
          
        } catch (NoSuchAlgorithmException e) {
          throw new RuntimeException("Could not reconstruct the private key, the given algorithm could not be found.", e);
        } catch (InvalidKeySpecException e) {
          throw new RuntimeException("Could not reconstruct the private key", e);
        }
        
      } else {
        throw new RuntimeException("Supply privateKeyFilePath or privateKeyFileString");
      }
      
      Algorithm algorithm = Algorithm.RSA256(new GoogleRsaKeyProvider(privateKey));
      
      long now = System.currentTimeMillis();

      signedJwt = JWT.create()
          .withKeyId("privateKeyId")
          .withIssuer(serviceAccountEmail)
          .withSubject(serviceImpersonationUser)
          .withAudience("https://oauth2.googleapis.com/token")
          .withClaim("scope", scope)
          .withIssuedAt(new Date(now))
          .withExpiresAt(new Date(now + 3600 * 1000L))
          .sign(algorithm);
      
      grouperHttpClient.addBodyParameter("assertion", signedJwt);
      grouperHttpClient.addBodyParameter("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");

      grouperHttpClient.assignDoNotLogParameters("assertion");
      
      int code = -1;
      String json = null;
  
      long httpCallStartMillis = System.currentTimeMillis();
      try {
        grouperHttpClient.executeRequest();
        code = grouperHttpClient.getResponseCode();
        // System.out.println(code + ", " + postMethod.getResponseBodyAsString());
        
        json = grouperHttpClient.getResponseBody();
      } catch (Exception e) {
        throw new RuntimeException("Error connecting to '" + url + "'", e);
      } finally {
        GrouperProvisioner.incrementCommandsCallsStats("google", 1,
            System.currentTimeMillis() - httpCallStartMillis);
      }
  
      if (code != 200) {
        throw new RuntimeException("Cant get access token from '" + url + "' " + code + ", " + json);
      }
      
      JsonNode jsonObject = GrouperUtil.jsonJacksonNode(json);
      int expiresInSeconds = GrouperUtil.jsonJacksonGetInteger(jsonObject, "expires_in");
      String accessToken = GrouperUtil.jsonJacksonGetString(jsonObject, "access_token");
      return new Object[] {accessToken, expiresInSeconds};
      
    } catch (RuntimeException re) {
      
      if (debugMap != null) {
        debugMap.put("googleTokenError", GrouperUtil.getFullStackTrace(re));
      }
      throw re;
  
    } finally {
      if (debugMap != null) {
        debugMap.put("googleTokenTookMillis", (System.nanoTime()-startedNanos)/1000000);
      }
    }
  }
  
  /**
   * Google tokens typically expire in 60 minutes. Cache well under that to avoid
   * expired tokens during long-running provisioning jobs with throttling delays.
   * If expiry > 35 min, cap at 30 min. If 6-35 min, use expiry minus a 5 min buffer. Otherwise use the
   * remaining lifetime minus a small buffer -- returned in SECONDS so a short-lived token still caches
   * (a whole-minutes calculation truncates a sub-minute token to 0, which ExpirableCache.put rejects).
   * @param expiresInSeconds token expiry from Google
   * @return cache time to live in seconds (always at least 1)
   */
  static int tokenCacheSeconds(int expiresInSeconds) {
    if (expiresInSeconds > 35 * 60) {
      return 30 * 60;
    }
    if (expiresInSeconds > 5 * 60) {
      return expiresInSeconds - (5 * 60);
    }
    return Math.max(1, expiresInSeconds - 5);
  }

  /**
   * get bearer token for google config id
   * @param configId
   * @return the bearer token
   */
  private static String retrieveBearerTokenForGoogleConfigId(Map<String, Object> debugMap, String configId) {

    // directory scopes are configurable, and part of the cache key so a scope change gets a new token
    String scopes = directoryScopes(configId);
    String cacheKey = tokenCacheKey(configId, scopes);

    String encryptedBearerToken = configKeyToExpiresOnAndBearerToken.get(cacheKey);

    if (StringUtils.isNotBlank(encryptedBearerToken)) {
      if (debugMap != null) {
        debugMap.put("googleCachedAccessToken", true);
      }
      return Morph.decrypt(encryptedBearerToken);
    }

    // synchronize to avoid multiple threads generating redundant tokens on a cache miss
    synchronized (configKeyToExpiresOnAndBearerToken) {
      // check again now that we have the lock, another thread may have populated the cache
      encryptedBearerToken = configKeyToExpiresOnAndBearerToken.get(cacheKey);
      if (StringUtils.isNotBlank(encryptedBearerToken)) {
        if (debugMap != null) {
          debugMap.put("googleCachedAccessToken", true);
        }
        return Morph.decrypt(encryptedBearerToken);
      }

      Object[] accessTokenAndExpiry = generateAccessToken(debugMap, configId, scopes);

      String accessToken = GrouperUtil.toStringSafe(accessTokenAndExpiry[0]);
      configKeyToExpiresOnAndBearerToken.put(cacheKey, Morph.encrypt(accessToken), tokenCacheSeconds((Integer) accessTokenAndExpiry[1]), ExpirableCache.ExpirableCacheUnit.SECOND);
      return accessToken;
    }
  }

  /**
   * get bearer token for google settings config id
   * @param configId
   * @return the bearer token
   */
  public static String retrieveBearerTokenForGoogleSettingsConfigId(Map<String, Object> debugMap, String configId) {

    // group settings scopes are configurable, and part of the cache key so a scope change gets a new token
    String scopes = groupSettingsScopes(configId);
    String cacheKey = tokenCacheKey(configId, scopes);

    String encryptedBearerToken = configKeyToExpiresOnAndSettingsToken.get(cacheKey);

    if (StringUtils.isNotBlank(encryptedBearerToken)) {
      if (debugMap != null) {
        debugMap.put("googleCachedAccessTokenForSettings", true);
      }
      return Morph.decrypt(encryptedBearerToken);
    }

    // synchronize to avoid multiple threads generating redundant tokens on a cache miss
    synchronized (configKeyToExpiresOnAndSettingsToken) {
      // check again now that we have the lock, another thread may have populated the cache
      encryptedBearerToken = configKeyToExpiresOnAndSettingsToken.get(cacheKey);
      if (StringUtils.isNotBlank(encryptedBearerToken)) {
        return Morph.decrypt(encryptedBearerToken);
      }

      Object[] accessTokenAndExpiry = generateAccessToken(debugMap, configId, scopes);

      String accessToken = GrouperUtil.toStringSafe(accessTokenAndExpiry[0]);
      configKeyToExpiresOnAndSettingsToken.put(cacheKey, Morph.encrypt(accessToken), tokenCacheSeconds((Integer) accessTokenAndExpiry[1]), ExpirableCache.ExpirableCacheUnit.SECOND);
      return accessToken;
    }
  }
  
  public static JsonNode executeGetMethod(Map<String, Object> debugMap, String debugLabel, String configId, String urlSuffix, boolean useSettingsBearerToken) {

    int[] returnCode = new int[] { -1 };
    JsonNode jsonNode = executeMethod(debugMap, debugLabel, "GET", configId, urlSuffix,
        GrouperUtil.toSet(200, 404), returnCode, null, useSettingsBearerToken);
    
    if (returnCode[0] == 404) {
      return null;
    }
    
    return jsonNode;
  }

  private static int[] buildAndExecuteHttpCall(Map<String, Object> debugMap, String debugLabel,
      String httpMethodName, String url, String bearerToken, String proxyUrl, String proxyType,
      String body, String[] jsonHolder) {

    GrouperHttpClient grouperHttpCall = new GrouperHttpClient();
    grouperHttpCall.assignDebugMap(debugMap);
    grouperHttpCall.assignProxyUrl(proxyUrl);
    grouperHttpCall.assignProxyType(proxyType);
    grouperHttpCall.assignUrl(url);
    grouperHttpCall.assignGrouperHttpMethod(httpMethodName);
    grouperHttpCall.addHeader("Content-Type", "application/json");
    grouperHttpCall.addHeader("Authorization", "Bearer " + bearerToken);
    grouperHttpCall.assignBody(body);

    grouperHttpCall.setRetryForThrottlingOrNetworkIssuesSleepMillis(120*1000L); // 2mins

    grouperHttpCall.setThrottlingCallback(new GrouperHttpThrottlingCallback() {

      @Override
      public boolean setupThrottlingCallback(GrouperHttpClient httpClient) {

        int responseCode = httpClient.getResponseCode();

        // these mean the request was rejected and not applied, so it is safe to retry any method
        if (responseCode == 403 || responseCode == 429 || responseCode == 503) {
          httpClient.setRetryForThrottlingOrNetworkIssuesSleepMillis(120*1000L); // 2mins
          httpClient.setRetryForThrottlingOrNetworkIssuesBackOffMillis(60*1000);
          GrouperUtil.mapAddValue(debugMap, "throttleCount", 1);
          return true;
        }

        // google returns a 500 backendError when something is transiently wrong on their side and
        // documents that it should be retried.  unlike a throttle, a 500 means the outcome is
        // unknown, so dont retry a POST since the object might have been created already and the
        // retry would come back as a duplicate.  google recommends backing off seconds, not
        // minutes, for a backend error
        if (responseCode == 500 && !StringUtils.equalsIgnoreCase("POST", httpMethodName)) {
          httpClient.setRetryForThrottlingOrNetworkIssuesSleepMillis(5000);
          httpClient.setRetryForThrottlingOrNetworkIssuesBackOffMillis(5000);
          GrouperUtil.mapAddValue(debugMap, "serverErrorRetryCount", 1);
          return true;
        }

        return false;
      }
    });

    long httpCallStartMillis = System.currentTimeMillis();
    try {
      grouperHttpCall.executeRequest();
    } finally {
      GrouperProvisioner.incrementCommandsCallsStats(debugLabel, 1,
          System.currentTimeMillis() - httpCallStartMillis);
    }

    try {
      int code = grouperHttpCall.getResponseCode();
      jsonHolder[0] = grouperHttpCall.getResponseBody();
      return new int[] { code };
    } catch (Exception e) {
      throw new RuntimeException("Error connecting to '" + url + "'", e);
    }
  }

  public static JsonNode executeMethod(Map<String, Object> debugMap, String debugLabel,
      String httpMethodName, String configId,
      String urlSuffix, Set<Integer> allowedReturnCodes, int[] returnCode, String body, boolean useSettingsBearerToken) {

    String bearerToken = null;
    String url =  null;
    if (useSettingsBearerToken) {
      String settingsApiBaseUrl = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".groupSettingsApiBaseUrl", "https://www.googleapis.com/groups/v1/groups");
      if (settingsApiBaseUrl.endsWith("/")) {
        settingsApiBaseUrl = settingsApiBaseUrl.substring(0, settingsApiBaseUrl.length() - 1);
      }
      url = settingsApiBaseUrl + urlSuffix;
      bearerToken = retrieveBearerTokenForGoogleSettingsConfigId(debugMap, configId);
    } else {
      String directoryApiBaseUrl = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".directoryApiBaseUrl", "https://admin.googleapis.com/admin/directory/v1");
      if (directoryApiBaseUrl.endsWith("/")) {
        directoryApiBaseUrl = directoryApiBaseUrl.substring(0, directoryApiBaseUrl.length() - 1);
      }
      url = directoryApiBaseUrl + urlSuffix;
      bearerToken = retrieveBearerTokenForGoogleConfigId(debugMap, configId);
    }

    String proxyUrl = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".proxyUrl");
    String proxyType = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".proxyType");

    debugMap.put("url", url);

    String[] jsonHolder = new String[] { null };
    int code = buildAndExecuteHttpCall(debugMap, debugLabel, httpMethodName, url, bearerToken,
        proxyUrl, proxyType, body, jsonHolder)[0];
    returnCode[0] = code;

    //mid session if we start receiving 401, we need to retrieve the auth token again and continue
    if (code == 401) {
      GrouperUtil.mapAddValue(debugMap, "tokenRefreshOn401", 1);
      if (useSettingsBearerToken) {
        configKeyToExpiresOnAndSettingsToken.remove(tokenCacheKey(configId, groupSettingsScopes(configId)));
        bearerToken = retrieveBearerTokenForGoogleSettingsConfigId(debugMap, configId);
      } else {
        configKeyToExpiresOnAndBearerToken.remove(tokenCacheKey(configId, directoryScopes(configId)));
        bearerToken = retrieveBearerTokenForGoogleConfigId(debugMap, configId);
      }

      jsonHolder[0] = null;
      code = buildAndExecuteHttpCall(debugMap, debugLabel, httpMethodName, url, bearerToken,
          proxyUrl, proxyType, body, jsonHolder)[0];
      returnCode[0] = code;

      if (code == 401) {
        debugMap.put("tokenRefreshFailed", true);
      }
    }

    String json = jsonHolder[0];

    if (!allowedReturnCodes.contains(code)) {
      throw new RuntimeException(
          "Invalid return code '" + code + "', expecting: " + GrouperUtil.setToString(allowedReturnCodes)
              + ". '" + debugMap.get("url") + "' " + json);
    }

    if (StringUtils.isBlank(json)) {
      return null;
    }

    try {
      JsonNode rootNode = GrouperUtil.jsonJacksonNode(json);
      return rootNode;
    } catch (Exception e) {
      throw new RuntimeException("Error parsing response: '" + json + "'", e);
    }

  }

  /**
   * create a group
   * @param grouperGoogleGroup
   * @return the result
   */
  public static GrouperGoogleGroup createGoogleGroup(String configId,
      GrouperGoogleGroup grouperGoogleGroup, Set<String> fieldsToInsert) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "createGoogleGroup");

    long startTime = System.nanoTime();

    try {

      JsonNode jsonToSend = grouperGoogleGroup.toJsonGroupOnly(fieldsToInsert);
      String jsonStringToSend = GrouperUtil.jsonJacksonToString(jsonToSend);
      
      //String url = "https://admin.googleapis.com/admin/directory/v1/groups";
      
//      grouper.googleConnector.myGoogle.directoryApiBaseUrl
      
      

      JsonNode jsonNode = executeMethod(debugMap, "createGoogleGroup", "POST", configId, "/groups", GrouperUtil.toSet(200), 
          new int[] { -1 }, jsonStringToSend, false);

      GrouperGoogleGroup grouperGoogleGroupResult = GrouperGoogleGroup.fromJson(jsonNode);
      
      //now save group settings
      //url = "https://www.googleapis.com/groups/v1/groups/"+grouperGoogleGroupResult.getEmail();
      
      jsonToSend = grouperGoogleGroup.toJsonGroupSettings(fieldsToInsert);
      
      if (jsonToSend.size() > 0) {
        jsonStringToSend = GrouperUtil.jsonJacksonToString(jsonToSend);
        JsonNode groupSettingsNode = executeMethod(debugMap, "createGoogleGroup", "PATCH", configId, "/"+grouperGoogleGroupResult.getEmail(), GrouperUtil.toSet(200), new int[] { -1 },
            jsonStringToSend, true);
        grouperGoogleGroupResult.populateGroupSettings(groupSettingsNode);
      }
      
      Set<String> managers = GrouperUtil.nonNull(grouperGoogleGroup.getManagers());
      Set<String> owners = GrouperUtil.nonNull(grouperGoogleGroup.getOwners());
      
      managers.removeAll(owners);
      
      for (String manager: managers) {
        createGoogleRoleMembership(configId, grouperGoogleGroupResult.getId(), manager, "MANAGER");
      }
      
      if (grouperGoogleGroup.getManagers() != null) {        
        grouperGoogleGroupResult.setManagers(new HashSet<>(grouperGoogleGroup.getManagers()));
      }
      
      for (String owner: owners) {
        createGoogleRoleMembership(configId, grouperGoogleGroupResult.getId(), owner, "OWNER");
      }
      
      if (grouperGoogleGroup.getOwners() != null) {        
        grouperGoogleGroupResult.setOwners(new HashSet<>(grouperGoogleGroup.getOwners()));
      }

      return grouperGoogleGroupResult;
      
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }
  
  /**
   * Build a single JSON object for generic-provisioner sync-back capture out of the two API reads
   * that make up a Google group: the Directory node (id/email/name/description) and the separate
   * Groups Settings node (whoCanAdd, moderation level, reply-to, etc.). Capturing only one node
   * would silently drop any field on the other -- the very lossiness the raw-JSON capture path
   * exists to remove. The Directory node is overlaid last so the identity fields (id/email/name)
   * always win; the settings-only fields are added on top. Null-safe: if either node is missing or
   * is not a JSON object, the other node is returned as-is.
   * @param directoryNode the admin Directory group node (authoritative for id/email/name)
   * @param settingsNode the Groups Settings node (may be null if the settings call returned nothing)
   * @return a merged object node, or whichever single node is usable
   */
  private static JsonNode mergeGoogleGroupJsonForCapture(JsonNode directoryNode, JsonNode settingsNode) {
    if (directoryNode == null || !directoryNode.isObject()) {
      return directoryNode;
    }
    if (settingsNode == null || !settingsNode.isObject()) {
      return directoryNode;
    }
    // settings as the base, Directory overlaid so the identity fields always win on the few
    // overlapping keys (id is Directory-only and must survive -- it is the target_group_id)
    ObjectNode merged = (ObjectNode) settingsNode.deepCopy();
    merged.setAll((ObjectNode) directoryNode);
    return merged;
  }

  //https://www.baeldung.com/java-generate-secure-password
  private static String generateRandomPassword() {
    String upperCaseLetters = RandomStringUtils.random(2, 65, 90, true, true);
    String lowerCaseLetters = RandomStringUtils.random(2, 97, 122, true, true);
    String numbers = RandomStringUtils.randomNumeric(2);
    String specialChar = RandomStringUtils.random(2, 33, 47, false, false);
    String totalChars = RandomStringUtils.randomAlphanumeric(2);
    String combinedChars = upperCaseLetters.concat(lowerCaseLetters)
      .concat(numbers)
      .concat(specialChar)
      .concat(totalChars);
    List<Character> pwdChars = combinedChars.chars()
      .mapToObj(c -> (char) c)
      .collect(Collectors.toList());
    Collections.shuffle(pwdChars);
    String password = pwdChars.stream()
      .collect(StringBuilder::new, StringBuilder::append, StringBuilder::append)
      .toString();
    return password;
  }
  
  /**
   * create a user
   * @param configId
   * @param grouperGoogleUser
   * @return
   */
  public static GrouperGoogleUser createGoogleUser(String configId, GrouperGoogleUser grouperGoogleUser) {
    
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "createGoogleUser");

    long startTime = System.nanoTime();

    try {
      
      String password = generateRandomPassword();
      grouperGoogleUser.setPassword(password);
      
      JsonNode jsonToSend = grouperGoogleUser.toJson(null);
      String jsonStringToSend = GrouperUtil.jsonJacksonToString(jsonToSend);

//      String url = "https://admin.googleapis.com/admin/directory/v1/users";
      
      JsonNode jsonNode = executeMethod(debugMap, "createGoogleUser", "POST", configId, "/users",
          GrouperUtil.toSet(200), new int[] { -1 }, jsonStringToSend, false);
      
      GrouperGoogleUser grouperGoogleUserResult = GrouperGoogleUser.fromJson(jsonNode);

      return grouperGoogleUserResult;
      
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperDuoLog.duoLog(debugMap, startTime);
    }
    
    
  }

  /**
   * create a membership
   *
   * @param configId
   * @param groupId
   * @param userId
   */
  public static void createGoogleMembership(String configId,
      String groupId, String userId) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "createGoogleMembership");

    long startTime = System.nanoTime();

    try {

      ObjectNode objectNode  = GrouperUtil.jsonJacksonNode();
      objectNode.put("id", userId);
      String jsonStringToSend = GrouperUtil.jsonJacksonToString(objectNode);

      //String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+groupId+"/members";
      String urlSuffix = "/groups/"+groupId+"/members";

      JsonNode jsonNode = executeMethod(debugMap, "createGoogleMembership", "POST", configId, urlSuffix, GrouperUtil.toSet(200, 409), 
          new int[] { -1 }, jsonStringToSend, false);
      
      if (jsonNode == null) {
        throw new RuntimeException("error creating google membership for groupId "+groupId+" userId "+userId);
      }

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }
  
  /**
   * create a membership
   * @param grouperGoogleGroup
   * @return the result
   */
  public static void createGoogleRoleMembership(String configId,
      String groupId, String userId, String role) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "createGoogleMembership");
    
    GrouperUtil.assertion(StringUtils.equals(role, "OWNER") || StringUtils.equals(role, "MANAGER"), "invalid role value: "+role);

    long startTime = System.nanoTime();

    try {

      ObjectNode objectNode  = GrouperUtil.jsonJacksonNode();
      objectNode.put("id", userId);
      objectNode.put("role", role);
      String jsonStringToSend = GrouperUtil.jsonJacksonToString(objectNode);

      //String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+groupId+"/members";
      String urlSuffix = "/groups/"+groupId+"/members";

      int[] returnCode = new int[] { -1 };
      JsonNode jsonNode = executeMethod(debugMap, "createGoogleMembership", "POST", configId, urlSuffix, GrouperUtil.toSet(200, 409), 
          returnCode, jsonStringToSend, false);
      
      if (jsonNode == null) {
        throw new RuntimeException("error creating google membership for groupId "+groupId+" id "+userId + " role "+role);
      }
      
      if (returnCode[0] == 409) { // 409 means user already exists in the group.
        String existingRole = retrieveGoogleMembershipRole(configId, groupId, userId);
        if ("MEMBER".equals(existingRole)) {
          // we need to update to MANAGER or OWNER
          updateGoogleRoleMembership(configId, groupId, userId, role);
        } else if ("MANAGER".equals(existingRole) && "OWNER".equals(role)) {
          // we need to update to OWNER
          updateGoogleRoleMembership(configId, groupId, userId, role);
        }
      }

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }
  
  /**
   * create a membership
   * @param grouperGoogleGroup
   * @return the result
   */
  public static void updateGoogleRoleMembership(String configId,
      String groupId, String userId, String role) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "updateGoogleRoleMembership");
    
    GrouperUtil.assertion(StringUtils.equals(role, "OWNER") || StringUtils.equals(role, "MANAGER") || StringUtils.equals(role, "MEMBER"), "invalid role value: "+role);

    long startTime = System.nanoTime();

    try {

      ObjectNode objectNode  = GrouperUtil.jsonJacksonNode();
      objectNode.put("id", userId);
      objectNode.put("role", role);
      String jsonStringToSend = GrouperUtil.jsonJacksonToString(objectNode);

      //String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+groupId+"/members/memberId";
      String urlSuffix = "/groups/"+groupId+"/members/"+userId;

      int[] returnCode = new int[] { -1 };
      JsonNode jsonNode = executeMethod(debugMap, "updateGoogleRoleMembership", "PUT", configId, urlSuffix, GrouperUtil.toSet(200), 
          returnCode, jsonStringToSend, false);
      
      if (jsonNode == null) {
        throw new RuntimeException("error updating google membership for groupId "+groupId+" id "+userId + " role "+role);
      }
      
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }

  public static void deleteGoogleUser(String configId, String userId) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "deleteGoogleUser");
    
    long startTime = System.nanoTime();

    try {
    
      if (StringUtils.isBlank(userId)) {
        throw new RuntimeException("id is null");
      }
      
//      String url = "https://admin.googleapis.com/admin/directory/v1/users/"+userId;
    
      executeMethod(debugMap, "deleteGoogleUser", "DELETE", configId, "/users/"+userId,
          GrouperUtil.toSet(200, 204, 404), new int[] { -1 }, null, false);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperDuoLog.duoLog(debugMap, startTime);
    }
  }

  /**
   * update a group except the managers and owners of the group
   * @param grouperGoogleGroup
   * @return the result
   */
  public static GrouperGoogleGroup updateGoogleGroup(String configId,
      GrouperGoogleGroup grouperGoogleGroup, Set<String> fieldsToUpdate) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "updateGoogleGroup");

    long startTime = System.nanoTime();

    try {

      String id = grouperGoogleGroup.getId();
      
      JsonNode jsonToSend = grouperGoogleGroup.toJsonGroupOnly(fieldsToUpdate);
      
      GrouperGoogleGroup updatedGoogleGroup = null;
      
      if (jsonToSend.size() > 0) {
//        String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+id;
        String urlSuffix = "/groups/"+id;
        
        String jsonStringToSend = GrouperUtil.jsonJacksonToString(jsonToSend);

        JsonNode jsonNode = executeMethod(debugMap, "updateGoogleGroup", "PUT", configId, urlSuffix,
            GrouperUtil.toSet(200), new int[] { -1 }, jsonStringToSend, false);

        updatedGoogleGroup = GrouperGoogleGroup.fromJson(jsonNode);
      }
      
      jsonToSend = grouperGoogleGroup.toJsonGroupSettings(fieldsToUpdate);
      if (jsonToSend.size() > 0) {
        
        if (updatedGoogleGroup == null) {
          // we need to get the group email because settings API only works with group email
          updatedGoogleGroup = retrieveGoogleGroup(configId, id, false, false);
        }
        // update group settings
//        String settingsUrl = "https://www.googleapis.com/groups/v1/groups/"+updatedGoogleGroup.getEmail();
        String settingsUrlSuffix = "/"+updatedGoogleGroup.getEmail();
        
        String jsonStringToSend = GrouperUtil.jsonJacksonToString(jsonToSend);
        JsonNode groupSettingsNode = executeMethod(debugMap, "updateGoogleGroup", "PATCH", configId, settingsUrlSuffix, GrouperUtil.toSet(200), new int[] { -1 }, 
            jsonStringToSend, true);
        updatedGoogleGroup.populateGroupSettings(groupSettingsNode);
      }

      return updatedGoogleGroup;
      
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }
  
  /**
   * update a user
   * @param grouperGoogleUser
   * @return the result
   */
  public static GrouperGoogleUser updateGoogleUser(String configId,
      GrouperGoogleUser grouperGoogleUser, Set<String> fieldsToUpdate) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "updateGoogleUser");

    long startTime = System.nanoTime();

    try {

      String id = grouperGoogleUser.getId();
      
      if (StringUtils.isBlank(id)) {
        throw new RuntimeException("id is null: " + grouperGoogleUser);
      }

      if (fieldsToUpdate.contains("id")) {
        throw new RuntimeException("Cant update the id field: " + grouperGoogleUser + ", " + GrouperUtil.setToString(fieldsToUpdate));
      }
      
//      String url = "https://admin.googleapis.com/admin/directory/v1/users/"+id;
      
      JsonNode jsonToSend = grouperGoogleUser.toJson(fieldsToUpdate);
      String jsonStringToSend = GrouperUtil.jsonJacksonToString(jsonToSend);

      JsonNode jsonNode = executeMethod(debugMap, "updateGoogleUser", "PUT", configId, "/users/"+id,
          GrouperUtil.toSet(200), new int[] { -1 }, jsonStringToSend, false);

      GrouperGoogleUser grouperGoogleUserResult = GrouperGoogleUser.fromJson(jsonNode);

      return grouperGoogleUserResult;
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }

  public static void deleteGoogleGroup(String configId,String groupId) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "deleteGoogleGroup");

    long startTime = System.nanoTime();

    try {
    
      if (StringUtils.isBlank(groupId)) {
        throw new RuntimeException("id is null");
      }
    
//      String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+groupId;
      
      executeMethod(debugMap, "deleteGoogleGroup", "DELETE", configId, "/groups/"+groupId,
          GrouperUtil.toSet(200, 204, 404), new int[] { -1 }, null, false);

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }
  }


  public static List<GrouperGoogleGroup> retrieveGoogleGroups(String configId, String fieldToSearchFor,
      String fieldValue, boolean lookupManagers, boolean lookupOwners) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "retrieveGoogleGroups");

    long startTime = System.nanoTime();

    try {

      List<GrouperGoogleGroup> results = new ArrayList<GrouperGoogleGroup>();
      
      String domain = GrouperConfig.retrieveConfig().propertyValueString("grouper.googleConnector." + configId + ".groupDomain");
      
      if (StringUtils.isBlank(domain)) {
    	  domain = GrouperConfig.retrieveConfig().propertyValueStringRequired("grouper.googleConnector." + configId + ".domain");
      }
      

      String nextPageToken = null;
      boolean firstRequest = true;
      
      
      int pageSize = GrouperConfig.retrieveConfig().propertyValueInt("grouper.googleConnector." + configId + ".pageSizeGroup", 200);
      
//      String url = "https://admin.googleapis.com/admin/directory/v1/groups?domain="+domain+"&maxResults=200&fields=nextPageToken,groups(id,email,name,description)";
      String urlSuffixConstant = "/groups?domain="+domain+"&maxResults="+pageSize+"&fields=nextPageToken,groups(id,email,name,description)";
      if (StringUtils.isNotBlank(fieldToSearchFor) && StringUtils.isNotBlank(fieldValue)) {
        String urlEncoded = GrouperUtil.escapeUrlEncode(fieldToSearchFor+"='"+fieldValue+"'");
        urlSuffixConstant = urlSuffixConstant +  "&query="+urlEncoded;
      }
      
      int maxCalls = Math.max(10000000/pageSize, 1);
      int numberOfCalls = 0;
      String previousPageToken = null;
      while (StringUtils.isNotBlank(nextPageToken) || firstRequest) {
        
        if (maxCalls-- < 0) {
          throw new RuntimeException("Endless loop detected! total results so far: " + results.size()
             + ", itemsPerPage: " + pageSize + ", numberOfCalls: " + numberOfCalls);
        }
        
        firstRequest = false;
        
        String urlSuffix = urlSuffixConstant;
        if (StringUtils.isNotBlank(nextPageToken)) {
          urlSuffix = urlSuffix + "&pageToken="+nextPageToken;
        }
        
        JsonNode jsonNode = executeGetMethod(debugMap, "retrieveGoogleGroups", configId, urlSuffix, false);
        numberOfCalls++;
        
        ArrayNode groupsArray = (ArrayNode) jsonNode.get("groups");
        
        JsonNode nextPageTokenNode = jsonNode.get("nextPageToken");
        if (nextPageTokenNode != null && nextPageTokenNode.asText() != null) {
          nextPageToken = nextPageTokenNode.asText();
        }
        
        if (groupsArray == null || groupsArray.size() == 0) {
          break;
        }

        for (int i = 0; i < (groupsArray == null ? 0 : groupsArray.size()); i++) {
          JsonNode groupNode = groupsArray.get(i);
          GrouperGoogleGroup grouperGoogleGroup = GrouperGoogleGroup.fromJson(groupNode);

          // for each group retrieve settings
          //String settingsUrl = "https://www.googleapis.com/groups/v1/groups/"+grouperGoogleGroup.getEmail()+"?alt=json";
          String settingsUrlSuffix = "/"+grouperGoogleGroup.getEmail()+"?alt=json";
          JsonNode groupSettingsNode = executeGetMethod(debugMap, "retrieveGoogleGroups", configId, settingsUrlSuffix, true);
          grouperGoogleGroup.populateGroupSettings(groupSettingsNode);

          // generic provisioner sync-back: capture the FULL group from raw JSON -- the Directory
          // node merged with the separate Groups Settings node -- so no settings field an operator
          // configured for sync-back is dropped (capturing only one node is the lossiness this path
          // exists to remove). Managers/owners are roles captured via the membership path, not here.
          // No-op outside a Google provisioning cycle.
          GrouperGoogleProvisioningTargetNativeSync.captureGroupJsonFromCurrentProvisioner(
              mergeGoogleGroupJsonForCapture(groupNode, groupSettingsNode));
          
          // retrieve roles of the members of the group (manager, owner)
          // https://admin.googleapis.com/admin/directory/v1/groups/{groupKey}/members
          if (lookupManagers) {
           Set<String> managerEmails = retrieveGoogleGroupMembersIds(configId, grouperGoogleGroup.getId(), "MANAGER");
           grouperGoogleGroup.setManagers(managerEmails);
          }
          if (lookupOwners) {
            Set<String> ownerEmails = retrieveGoogleGroupMembersIds(configId, grouperGoogleGroup.getId(), "OWNER");
            grouperGoogleGroup.setOwners(ownerEmails);
           }
          
          results.add(grouperGoogleGroup);
        }
        
        // live progress: pages groups over many slow WS calls with no total available, so report
        // count-so-far and page number.  Uses the existing thread-scoped current provisioner; null off a run.
        GrouperProvisioner currentProvisionerForGroups = GrouperProvisioner.retrieveCurrentGrouperProvisioner();
        if (currentProvisionerForGroups != null) {
          currentProvisionerForGroups.assignProgressLabelTarget("retrieving groups from target: " + results.size() + " so far (page " + numberOfCalls + ")");
        }

        if (StringUtils.isNotBlank(previousPageToken) && StringUtils.isNotBlank(nextPageToken) && StringUtils.equals(previousPageToken, nextPageToken)) {
          break;
        }
        previousPageToken = nextPageToken;
        
      }
      
      debugMap.put("size", GrouperClientUtils.length(results));

      return results;
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }

  public static List<GrouperGoogleUser> retrieveGoogleUsers(String configId) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "retrieveGoogleUsers");

    long startTime = System.nanoTime();

    try {

      List<GrouperGoogleUser> results = new ArrayList<GrouperGoogleUser>();
      
      String domain = GrouperConfig.retrieveConfig().propertyValueStringRequired("grouper.googleConnector." + configId + ".domain");

      String nextPageToken = null;
      boolean firstRequest = true;
      
      int pageSize = GrouperConfig.retrieveConfig().propertyValueInt("grouper.googleConnector." + configId + ".pageSizeUser", 500);

//      String url = "https://admin.googleapis.com/admin/directory/v1/users?domain="+domain+"&maxResults=500&fields=nextPageToken,users(id,primaryEmail,name)";
      
      String urlSuffixConstant = "/users?domain="+domain+"&maxResults="+pageSize+"&fields=nextPageToken,users(id,primaryEmail,name,orgUnitPath)";
      
      int maxCalls = Math.max(10000000/pageSize, 1);
      int numberOfCalls = 0;
      String previousPageToken = null;
      while (StringUtils.isNotBlank(nextPageToken) || firstRequest) {
        
        if (maxCalls-- < 0) {
          throw new RuntimeException("Endless loop detected! total results so far: " + results.size()
             + ", itemsPerPage: " + pageSize + ", numberOfCalls: " + numberOfCalls);
        }

        firstRequest = false;
        String urlSuffix = urlSuffixConstant;
        if (StringUtils.isNotBlank(nextPageToken)) {
          urlSuffix = urlSuffix + "&pageToken="+nextPageToken;
        }
        
        JsonNode jsonNode = executeGetMethod(debugMap, "retrieveGoogleUsers", configId, urlSuffix, false);
        numberOfCalls++;
        
        ArrayNode usersArray = (ArrayNode) jsonNode.get("users");
        
        if (usersArray == null || usersArray.size() == 0) {
          break;
        }

        JsonNode nextPageTokenNode = jsonNode.get("nextPageToken");
        if (nextPageTokenNode != null && nextPageTokenNode.asText() != null) {
          nextPageToken = nextPageTokenNode.asText();
        } else {
          nextPageToken = null;
        }

        for (int i = 0; i < (usersArray == null ? 0 : usersArray.size()); i++) {
          JsonNode userNode = usersArray.get(i);
          GrouperGoogleUser grouperGoogleUser = GrouperGoogleUser.fromJson(userNode);
          results.add(grouperGoogleUser);
          // generic provisioner sync-back: register the user from the raw JSON (full fidelity,
          // not the lossy typed bean) while the JSON node is in scope. No-op outside a Google
          // provisioning cycle.
          GrouperGoogleProvisioningTargetNativeSync.captureUserJsonFromCurrentProvisioner(userNode);
        }

        // live progress: pages users over many slow WS calls with no total available, so report
        // count-so-far and page number.  Uses the existing thread-scoped current provisioner; null off a run.
        GrouperProvisioner currentProvisionerForUsers = GrouperProvisioner.retrieveCurrentGrouperProvisioner();
        if (currentProvisionerForUsers != null) {
          currentProvisionerForUsers.assignProgressLabelTarget("retrieving users from target: " + results.size() + " so far (page " + numberOfCalls + ")");
        }

        if (StringUtils.isNotBlank(previousPageToken) && StringUtils.isNotBlank(nextPageToken) && StringUtils.equals(previousPageToken, nextPageToken)) {
          break;
        }
        previousPageToken = nextPageToken;

      }

      debugMap.put("size", GrouperClientUtils.length(results));

      return results;
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }

  /**
   * @param configId
   * @param id of the user
   * @return google user
   */
  public static GrouperGoogleUser retrieveGoogleUser(String configId, String id) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "retrieveGoogleUser");

    long startTime = System.nanoTime();

    try {

//      String url = "https://admin.googleapis.com/admin/directory/v1/users/"+id+"?fields=id,primaryEmail,name";
      String urlSuffix = "/users/"+id+"?fields=id,primaryEmail,name,orgUnitPath";
      JsonNode jsonNode = executeGetMethod(debugMap, "retrieveGoogleUser", configId, urlSuffix, false);
      
      /**
        {
          "id": "117982484919189471202",
          "primaryEmail": "liz@viveksachdeva.com",
          "name": {
              "givenName": "Elizabeth",
              "familyName": "Smith",
              "fullName": "Elizabeth Smith"
          }
        }
       */

      if (jsonNode == null) {
        return null;
      }

      GrouperGoogleUser grouperGoogleUser = GrouperGoogleUser.fromJson(jsonNode);

      // generic provisioner sync-back: register the user from the raw JSON while it is in scope
      // (single-user read by id/email). No-op outside a Google provisioning cycle.
      GrouperGoogleProvisioningTargetNativeSync.captureUserJsonFromCurrentProvisioner(jsonNode);

      return grouperGoogleUser;

    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }

  /**
   * @param configId
   * @param id of the user
   * @return google user
   */
  public static String retrieveGoogleMembershipRole(String configId, String groupId, String memberId) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "retrieveGoogleUser");

    long startTime = System.nanoTime();

    try {

      // GET https://admin.googleapis.com/admin/directory/v1/groups/groupKey/members/memberKey
      String urlSuffix = "/groups/"+groupId+"/members/"+memberId;
      JsonNode jsonNode = executeGetMethod(debugMap, "retrieveGoogleUser", configId, urlSuffix, false);
      
      /**
        {
         "kind": "directory#member",
         "id": "group member's unique ID",
         "email": "liz@example.com",
         "role": "MANAGER",
         "type": "GROUP"
        }
       */

      if (jsonNode == null) {
        return null;
      }
      
      return GrouperUtil.jsonJacksonGetString(jsonNode, "role");
      
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }

  /**
   * return user ids in the group
   * @param configId
   * @param groupId
   * @return user ids
   */
  public static Set<String> retrieveGoogleGroupMembers(String configId, String groupId)  {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "retrieveGoogleGroupMembers");

    long startTime = System.nanoTime();

    try {

      Set<String> memberIds = new HashSet<String>();
      
      String nextPageToken = null;
      boolean firstRequest = true;
      
      int pageSize = GrouperConfig.retrieveConfig().propertyValueInt("grouper.googleConnector." + configId + ".pageSizeMembership", 500);

//      String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+groupId+"/members?maxResults=200&fields=nextPageToken,members(id)";
      //String urlSuffixConstant = "/groups/"+groupId+"/members?maxResults="+pageSize+"&roles=MEMBER&fields=nextPageToken,members(id)";
      String urlSuffixConstant = "/groups/"+groupId+"/members?maxResults="+pageSize+"&fields=nextPageToken,members(id)";

      
      int maxCalls = Math.max(10000000/pageSize, 1);
      int numberOfCalls = 0;
      String previousPageToken = null;
      while (StringUtils.isNotBlank(nextPageToken) || firstRequest) {
        
        if (maxCalls-- < 0) {
          throw new RuntimeException("Endless loop detected! total results so far: " + memberIds.size()
             + ", itemsPerPage: " + pageSize + ", numberOfCalls: " + numberOfCalls);
        }
        
        firstRequest = false;
        String urlSuffix = urlSuffixConstant;
        if (StringUtils.isNotBlank(nextPageToken)) {
          urlSuffix = urlSuffix + "&pageToken="+nextPageToken;
        }
        
        JsonNode jsonNode = executeGetMethod(debugMap, "retrieveGoogleGroupMembers", configId, urlSuffix, false);
        
        ArrayNode membersArray = (ArrayNode) jsonNode.get("members");
        
        if (membersArray == null || membersArray.size() == 0) {
          break;
        }

        JsonNode nextPageTokenNode = jsonNode.get("nextPageToken");
        if (nextPageTokenNode != null && nextPageTokenNode.asText() != null) {
          nextPageToken = nextPageTokenNode.asText();
        }

        for (int i = 0; i < (membersArray == null ? 0 : membersArray.size()); i++) {
          JsonNode memberNode = membersArray.get(i);
          
          String memberId = GrouperUtil.jsonJacksonGetString(memberNode, "id");
          
          memberIds.add(memberId);
        }
        
        // live progress: pages memberships over many slow WS calls with no total available, so report
        // count-so-far and page number.  Uses the existing thread-scoped current provisioner; null off a run.
        GrouperProvisioner currentProvisionerForMembers = GrouperProvisioner.retrieveCurrentGrouperProvisioner();
        if (currentProvisionerForMembers != null) {
          currentProvisionerForMembers.assignProgressLabelTarget("retrieving memberships from target: " + memberIds.size() + " so far (page " + numberOfCalls + ")");
        }

        if (StringUtils.isNotBlank(previousPageToken) && StringUtils.isNotBlank(nextPageToken) && StringUtils.equals(previousPageToken, nextPageToken)) {
          break;
        }
        previousPageToken = nextPageToken;
        
      }
      
      debugMap.put("size", GrouperClientUtils.length(memberIds));

      return memberIds;
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }
  }
  
  
  /**
   * return user ids in the group
   * @param configId
   * @param groupId
   * @return user ids
   */
  public static Set<String> retrieveGoogleGroupMembersIds(String configId, String groupId, String role)  {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "retrieveGoogleGroupMembers");
    
    GrouperUtil.assertion(StringUtils.equals(role, "OWNER") || StringUtils.equals(role, "MANAGER"), "invalid role value: "+role);

    long startTime = System.nanoTime();

    try {

      Set<String> memberIds = new HashSet<String>();
      
      String nextPageToken = null;
      boolean firstRequest = true;
      
      int pageSize = GrouperConfig.retrieveConfig().propertyValueInt("grouper.googleConnector." + configId + ".pageSizeMembership", 500);

//      String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+groupId+"/members?maxResults=200&fields=nextPageToken,members(id)";
      String urlSuffixConstant = "/groups/"+groupId+"/members?maxResults="+pageSize+"&roles="+role+"&fields=nextPageToken,members(id)";
      
      
      int maxCalls = Math.max(10000000/pageSize, 1);
      int numberOfCalls = 0;
      String previousPageToken = null;
      while (StringUtils.isNotBlank(nextPageToken) || firstRequest) {
        
        if (maxCalls-- < 0) {
          throw new RuntimeException("Endless loop detected! total results so far: " + memberIds.size()
             + ", itemsPerPage: " + pageSize + ", numberOfCalls: " + numberOfCalls);
        }
        
        firstRequest = false;
        String urlSuffix = urlSuffixConstant;
        if (StringUtils.isNotBlank(nextPageToken)) {
          urlSuffix = urlSuffix + "&pageToken="+nextPageToken;
        }
        
        JsonNode jsonNode = executeGetMethod(debugMap, "retrieveGoogleGroupMembers", configId, urlSuffix, false);
        
        ArrayNode membersArray = (ArrayNode) jsonNode.get("members");
        
        if (membersArray == null || membersArray.size() == 0) {
          break;
        }

        JsonNode nextPageTokenNode = jsonNode.get("nextPageToken");
        if (nextPageTokenNode != null && nextPageTokenNode.asText() != null) {
          nextPageToken = nextPageTokenNode.asText();
        }

        for (int i = 0; i < (membersArray == null ? 0 : membersArray.size()); i++) {
          JsonNode memberNode = membersArray.get(i);
          
          String memberId = GrouperUtil.jsonJacksonGetString(memberNode, "id");
          
          memberIds.add(memberId);
        }
        
        // live progress: pages memberships over many slow WS calls with no total available, so report
        // count-so-far and page number.  Uses the existing thread-scoped current provisioner; null off a run.
        GrouperProvisioner currentProvisionerForMemberIds = GrouperProvisioner.retrieveCurrentGrouperProvisioner();
        if (currentProvisionerForMemberIds != null) {
          currentProvisionerForMemberIds.assignProgressLabelTarget("retrieving memberships from target: " + memberIds.size() + " so far (page " + numberOfCalls + ")");
        }

        if (StringUtils.isNotBlank(previousPageToken) && StringUtils.isNotBlank(nextPageToken) && StringUtils.equals(previousPageToken, nextPageToken)) {
          break;
        }
        previousPageToken = nextPageToken;
        
      }
      
      debugMap.put("size", GrouperClientUtils.length(memberIds));

      return memberIds;
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }
    
    
  }

  /**
   * @param configId
   * @param id is the group id
   * @return the google group
   */
  public static GrouperGoogleGroup retrieveGoogleGroup(String configId, 
      String id, boolean lookupManagers, boolean lookupOwners) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "retrieveGoogleGroup");

    long startTime = System.nanoTime();

    try {

//      String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+id+"?fields=id,email,name,description";
      
      String urlSuffix = "/groups/"+id+"?fields=id,email,name,description";
      JsonNode jsonNode = executeGetMethod(debugMap, "retrieveGoogleGroup", configId, urlSuffix, false);
      
      /**
       {
          "id": "02fk6b3p14s9iie",
          "email": "test-group@viveksachdeva.com",
          "name": "test-group",
          "description": "test group for grouper"
        }
       */

      if (jsonNode == null) {
        return null;
      }

      GrouperGoogleGroup grouperGoogleGroup = GrouperGoogleGroup.fromJson(jsonNode);

      // retrieve settings now
      // url = "https://www.googleapis.com/groups/v1/groups/"+grouperGoogleGroup.getEmail()+"?alt=json";
      urlSuffix = "/"+grouperGoogleGroup.getEmail()+"?alt=json";
      JsonNode groupSettingsNode = executeGetMethod(debugMap, "retrieveGoogleGroup", configId, urlSuffix, true);
      grouperGoogleGroup.populateGroupSettings(groupSettingsNode);

      // generic provisioner sync-back: capture the FULL group from raw JSON -- the Directory node
      // merged with the separate Groups Settings node -- so no operator-configured settings field is
      // dropped. Managers/owners are roles captured via the membership path, not here. No-op outside
      // a Google provisioning cycle.
      GrouperGoogleProvisioningTargetNativeSync.captureGroupJsonFromCurrentProvisioner(
          mergeGoogleGroupJsonForCapture(jsonNode, groupSettingsNode));
      
      // retrieve roles of the members of the group (manager, owner)
      // https://admin.googleapis.com/admin/directory/v1/groups/{groupKey}/members
      if (lookupManagers) {
       Set<String> managerEmails = retrieveGoogleGroupMembersIds(configId, id, "MANAGER");
       grouperGoogleGroup.setManagers(managerEmails);
      }
      if (lookupOwners) {
        Set<String> ownerEmails = retrieveGoogleGroupMembersIds(configId, id, "OWNER");
        grouperGoogleGroup.setOwners(ownerEmails);
      }
      
      return grouperGoogleGroup;
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }

  }



  /**
   * delete membership
   * @param grouperGoogleGroup
   * @return the result
   */
  public static void deleteGoogleMembership(String configId, String groupId, String userId) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "deleteGoogleMembership");

    long startTime = System.nanoTime();

    try {
      
      String existingRole = retrieveGoogleMembershipRole(configId, groupId, userId);
      if (StringUtils.isNotBlank(existingRole) && (existingRole.equals("MANAGER") || existingRole.equals("OWNER"))) {
       //ignore it because user is already manager or owner
      } else {
      // String url = "https://admin.googleapis.com/admin/directory/v1/groups/"+groupId+"/members/"+userId;
      executeMethod(debugMap, "deleteGoogleMembership", "DELETE", configId, "/groups/"+groupId+"/members/"+userId,
          GrouperUtil.toSet(200, 204, 404), new int[] { -1 }, null, false);
      }
  
  
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }
  }
  
  /**
   * delete membership role
   * @param configId
   * @param groupId
   * @param userId
   * @param role
   * @return
   */
  public static void deleteGoogleRoleMembership(String configId, String groupId, String userId, String role, boolean addBackManager, boolean addBackMember) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();

    debugMap.put("method", "deleteGoogleMembership");

    long startTime = System.nanoTime();
    
    try {
      String existingRole = retrieveGoogleMembershipRole(configId, groupId, userId);
      if (StringUtils.isBlank(existingRole)) {
        
        if (addBackManager) {
          createGoogleRoleMembership(configId, groupId, userId, "MANAGER");
        }
        if (!addBackManager && addBackMember && StringUtils.isNotBlank(userId)) {
          createGoogleMembership(configId, groupId, userId);
        }
        
      } else {
        if (role.equals("MANAGER") && addBackManager) {
          return;
        } 
        
        if (addBackManager) {
          updateGoogleRoleMembership(configId, groupId, userId, "MANAGER");
          return;
        }
        
        if (!addBackManager && addBackMember) {
          updateGoogleRoleMembership(configId, groupId, userId, "MEMBER");
          return;
        } 
        
        executeMethod(debugMap, "deleteGoogleMembership", "DELETE", configId, "/groups/"+groupId+"/members/"+userId,
            GrouperUtil.toSet(200, 204, 404), new int[] { -1 }, null, false);

      }
  
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperClientUtils.getFullStackTrace(re));
      throw re;
    } finally {
      GrouperGoogleLog.googleLog(debugMap, startTime);
    }
  
  }

}
