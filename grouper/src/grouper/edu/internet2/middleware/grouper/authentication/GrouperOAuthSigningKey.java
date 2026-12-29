/*******************************************************************************
 * Copyright 2024 Internet2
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
 ******************************************************************************/
package edu.internet2.middleware.grouper.authentication;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTDecodeException;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.morphString.Morph;

/**
 * Manages the server RSA key pairs for signing and verifying OAuth JWT access tokens.
 *
 * <p>GRP-7652: there is a set of signing keys, not one.  Each key has a key id (kid), which is put in
 * the header of every token it signs, and an activation time.  The key that signs is the one with the
 * latest activation time that has already passed, so a new key can be published (every container
 * loads it) before it starts signing, and a retired key keeps verifying the tokens it signed until
 * they expire.  {@link GrouperOAuthSigningKeyRotate} creates and removes keys, and the
 * OTHER_JOB_oauthSigningKeyRotateDaemon calls it on a schedule.</p>
 *
 * <p>Keys are stored in grouper.properties (database-backed config), three entries per key:</p>
 * <pre>
 * grouper.oauth.signingKey.&lt;kid&gt;.privateKey       Base64 PKCS#8, stored encrypted (key name has "private")
 * grouper.oauth.signingKey.&lt;kid&gt;.publicKey        Base64 X.509
 * grouper.oauth.signingKey.&lt;kid&gt;.activateMillis   when the key starts signing, millis since 1970
 * </pre>
 *
 * <p>The key from before GRP-7652 (grouper.oauth.signingKey.privateKey and .publicKey, no kid) is still
 * read.  It is the "legacy" key: it signs (with no kid header) until a kid key activates, and it
 * verifies tokens with no kid header for as long as it exists, so tokens issued before the upgrade keep
 * working.  Rotation replaces it with a kid key and then removes it like any other retired key.</p>
 * @author mchyzer
 */
public class GrouperOAuthSigningKey {

  private static final Log LOG = GrouperUtil.getLog(GrouperOAuthSigningKey.class);

  /** prefix of every signing key config entry */
  static final String CONFIG_PREFIX = "grouper.oauth.signingKey.";

  /** legacy (no kid) config key for the private key (stored encrypted because name contains "private") */
  static final String CONFIG_KEY_PRIVATE_KEY = CONFIG_PREFIX + "privateKey";

  /** legacy (no kid) config key for the public key */
  static final String CONFIG_KEY_PUBLIC_KEY = CONFIG_PREFIX + "publicKey";

  /** suffix of the private key entry of a kid key */
  static final String SUFFIX_PRIVATE_KEY = ".privateKey";

  /** suffix of the public key entry of a kid key */
  static final String SUFFIX_PUBLIC_KEY = ".publicKey";

  /** suffix of the activation time entry of a kid key */
  static final String SUFFIX_ACTIVATE_MILLIS = ".activateMillis";

  /** finds the kid of every kid key, group 1 is the kid */
  private static final Pattern KID_PUBLIC_KEY_PATTERN =
      Pattern.compile("^grouper\\.oauth\\.signingKey\\.([^.]+)\\.publicKey$");

  /** a kid we generate or accept from config: letters, digits, dash and underscore */
  private static final Pattern KID_ALLOWED_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,100}$");

  /** RSA key size for new keys */
  private static final int KEY_SIZE = 2048;

  /**
   * when a token names a kid this JVM does not know (a key created on another node, then activated
   * immediately), reload the keys, but not more often than this
   */
  private static final long UNKNOWN_KID_RELOAD_MILLIS = 30 * 1000L;

  /**
   * one signing key, immutable
   */
  static class SigningKey {

    /** key id, null for the legacy key */
    private final String kid;

    /** public key */
    private final RSAPublicKey publicKey;

    /** private key */
    private final RSAPrivateKey privateKey;

    /** when this key starts signing, 0 for the legacy key */
    private final long activateMillis;

    /** signs with the private key */
    private final Algorithm signingAlgorithm;

    /** verifies with the public key */
    private final Algorithm verificationAlgorithm;

    /**
     * @param kid1 null for legacy
     * @param publicKey1
     * @param privateKey1
     * @param activateMillis1
     */
    SigningKey(String kid1, RSAPublicKey publicKey1, RSAPrivateKey privateKey1, long activateMillis1) {
      this.kid = kid1;
      this.publicKey = publicKey1;
      this.privateKey = privateKey1;
      this.activateMillis = activateMillis1;
      this.signingAlgorithm = Algorithm.RSA256(publicKey1, privateKey1);
      this.verificationAlgorithm = Algorithm.RSA256(publicKey1, null);
    }

    /**
     * @return key id, null for the legacy key
     */
    String getKid() {
      return this.kid;
    }

    /**
     * @return true if this is the key from before GRP-7652, with no kid
     */
    boolean isLegacy() {
      return this.kid == null;
    }

    /**
     * @return when this key starts signing, 0 for the legacy key
     */
    long getActivateMillis() {
      return this.activateMillis;
    }

    /**
     * @return the public key
     */
    RSAPublicKey getPublicKey() {
      return this.publicKey;
    }

    /**
     * @return signs with the private key
     */
    Algorithm getSigningAlgorithm() {
      return this.signingAlgorithm;
    }

    /**
     * @return for logs and GSH output: the kid, or "legacy"
     */
    String label() {
      return this.kid == null ? "legacy" : this.kid;
    }
  }

  /**
   * the keys loaded from config, sorted by activation time (then kid), immutable
   */
  static class SigningKeySet {

    /** sorted oldest activation first */
    private final List<SigningKey> keys;

    /** the config object these keys were read from.  a config change replaces the config object */
    private final GrouperConfig loadedFromConfig;

    /**
     * @param keys1 any order
     * @param loadedFromConfig1 the config object the keys were read from
     */
    SigningKeySet(List<SigningKey> keys1, GrouperConfig loadedFromConfig1) {
      this.loadedFromConfig = loadedFromConfig1;
      List<SigningKey> sorted = new ArrayList<SigningKey>(keys1);
      Collections.sort(sorted, new Comparator<SigningKey>() {

        @Override
        public int compare(SigningKey a, SigningKey b) {
          if (a.activateMillis != b.activateMillis) {
            return a.activateMillis < b.activateMillis ? -1 : 1;
          }
          // same activation time (two nodes created a first key at once): order by kid so every node
          // picks the same one.  legacy (null kid) sorts first
          return StringUtils.defaultString(a.kid).compareTo(StringUtils.defaultString(b.kid));
        }
      });
      this.keys = Collections.unmodifiableList(sorted);
    }

    /**
     * @return all keys, oldest activation first
     */
    List<SigningKey> getKeys() {
      return this.keys;
    }

    /**
     * @return true if there are no keys
     */
    boolean isEmpty() {
      return this.keys.isEmpty();
    }

    /**
     * the key that signs at this time: the one with the latest activation time that has passed.
     * If every key is still waiting to activate (only possible after config was edited by hand), the
     * earliest one is used so tokens can still be issued.
     * @param nowMillis
     * @return the key, or null if there are no keys
     */
    SigningKey signingKey(long nowMillis) {
      SigningKey result = null;
      for (SigningKey key : this.keys) {
        if (key.activateMillis <= nowMillis) {
          result = key;
        }
      }
      if (result == null && !this.keys.isEmpty()) {
        result = this.keys.get(0);
        LOG.warn("No OAuth signing key is active yet, signing with the earliest one: " + result.label());
      }
      return result;
    }

    /**
     * @param kid the kid from a token header, or null for a token with no kid (legacy key)
     * @return the key or null if not found
     */
    SigningKey findByKid(String kid) {
      for (SigningKey key : this.keys) {
        if (StringUtils.equals(kid, key.kid)) {
          return key;
        }
      }
      return null;
    }

    /**
     * @return the key with the latest activation time, pending or not, or null if none
     */
    SigningKey newestKey() {
      return this.keys.isEmpty() ? null : this.keys.get(this.keys.size() - 1);
    }
  }

  /**
   * cache so keys are not parsed for every token.  The keys are read again when the config object
   * they came from has been replaced, see {@link #retrieveCachedKeySet()}, or after 5 minutes
   */
  private static ExpirableCache<Boolean, SigningKeySet> keySetCache = new ExpirableCache<Boolean, SigningKeySet>(5);

  /** last time the key set was reloaded because a token named an unknown kid */
  private static volatile long lastUnknownKidReloadMillis = 0;

  /**
   * Retrieve the current key set, loading from config, and generating a first key if there is none.
   * Thread-safe.  Keys are re-read as soon as this JVM has reloaded its config, so a key created or
   * removed on another container is seen here once the config change notification arrives
   * (grouper.cache.database.checkIncrementalAfterSeconds, 5 seconds by default).
   * @return the key set (never empty)
   */
  static SigningKeySet retrieveKeySet() {
    SigningKeySet keySet = retrieveCachedKeySet();
    if (keySet != null) {
      return keySet;
    }
    synchronized (GrouperOAuthSigningKey.class) {
      // double-check after acquiring lock
      keySet = retrieveCachedKeySet();
      if (keySet != null) {
        return keySet;
      }
      keySet = loadKeySetFromConfig();
      if (keySet.isEmpty()) {
        keySet = createFirstKey();
      }
      keySetCache.put(Boolean.TRUE, keySet);
      return keySet;
    }
  }

  /**
   * the cached keys, unless the config was reloaded since they were read.  Comparing the config object
   * (rather than clearing this cache on a config change) also covers a reload which happens while the
   * keys are being read, which could otherwise leave a removed key in the cache.
   * @return the key set or null if it needs to be loaded
   */
  private static SigningKeySet retrieveCachedKeySet() {
    SigningKeySet keySet = keySetCache.get(Boolean.TRUE);
    if (keySet == null || keySet.loadedFromConfig != GrouperConfig.retrieveConfig()) {
      return null;
    }
    return keySet;
  }

  /**
   * drop the cached keys so the next use reads them from config again
   */
  static void clearKeySetCache() {
    keySetCache.clear();
  }

  /**
   * There are no keys at all (OAuth was never used): generate one which signs right away.  Nothing
   * has been signed or published yet, so there is no need to wait.  If two containers do this at
   * once, each saves its own key under its own kid; both verify, and every node signs with the same
   * one (see the sort in {@link SigningKeySet}).
   * @return the key set with the new key
   */
  private static SigningKeySet createFirstKey() {
    GrouperSession grouperSession = null;
    try {
      grouperSession = GrouperSession.startRootSession();
      SigningKey signingKey = createKey(System.currentTimeMillis());
      LOG.info("OAuth signing key generated on first use and stored in grouper.properties config, kid="
          + signingKey.getKid());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    // read back, which also picks up a key another container created at the same time
    GrouperConfigHibernate.clearConfigsInMemory(ConfigFileName.GROUPER_PROPERTIES.getConfigFileName());
    SigningKeySet keySet = loadKeySetFromConfig();
    if (keySet.isEmpty()) {
      throw new RuntimeException("Failed to create or load OAuth signing key");
    }
    return keySet;
  }

  /**
   * load every complete key from config.  A key whose entries are missing or do not parse is logged
   * and skipped, so one bad key does not stop token signing.
   * @return the key set, possibly empty
   */
  static SigningKeySet loadKeySetFromConfig() {

    GrouperConfig grouperConfig = GrouperConfig.retrieveConfig();
    List<SigningKey> keys = new ArrayList<SigningKey>();

    // ---- keys with a kid
    for (String kid : grouperConfig.propertyConfigIds(KID_PUBLIC_KEY_PATTERN)) {

      if (!KID_ALLOWED_PATTERN.matcher(kid).matches()) {
        LOG.error("Skipping OAuth signing key with an invalid kid (letters, digits, dash, underscore only): " + kid);
        continue;
      }

      String base64PrivateKey = grouperConfig.propertyValueString(CONFIG_PREFIX + kid + SUFFIX_PRIVATE_KEY);
      String base64PublicKey = grouperConfig.propertyValueString(CONFIG_PREFIX + kid + SUFFIX_PUBLIC_KEY);
      String activateMillisString = grouperConfig.propertyValueString(CONFIG_PREFIX + kid + SUFFIX_ACTIVATE_MILLIS);

      // the entries are written one at a time, and the activation time is deleted first when a key is
      // removed, so a key which is half written or half deleted is skipped
      if (StringUtils.isBlank(base64PrivateKey) || StringUtils.isBlank(base64PublicKey)
          || StringUtils.isBlank(activateMillisString)) {
        if (LOG.isDebugEnabled()) {
          LOG.debug("Skipping incomplete OAuth signing key, kid=" + kid);
        }
        continue;
      }

      try {
        long activateMillis = Long.parseLong(activateMillisString.trim());
        keys.add(parseKey(kid, base64PublicKey, base64PrivateKey, activateMillis));
      } catch (Exception e) {
        LOG.error("Skipping OAuth signing key which cannot be parsed, kid=" + kid, e);
      }
    }

    // ---- the key from before GRP-7652, with no kid
    // Note: private key is auto-decrypted by config framework
    String legacyPrivateKey = grouperConfig.propertyValueString(CONFIG_KEY_PRIVATE_KEY);
    String legacyPublicKey = grouperConfig.propertyValueString(CONFIG_KEY_PUBLIC_KEY);
    if (StringUtils.isNotBlank(legacyPrivateKey) && StringUtils.isNotBlank(legacyPublicKey)) {
      try {
        keys.add(parseKey(null, legacyPublicKey, legacyPrivateKey, 0L));
      } catch (Exception e) {
        LOG.error("Skipping legacy OAuth signing key which cannot be parsed", e);
      }
    }

    SigningKeySet keySet = new SigningKeySet(keys, grouperConfig);

    if (GrouperConfig.retrieveConfig().propertyValueBoolean("grouper.oauth.logAuthDebug", false)) {
      StringBuilder message = new StringBuilder("OAuth signing keys loaded from config:");
      for (SigningKey key : keySet.getKeys()) {
        message.append(" ").append(key.label()).append(" (activate ").append(key.getActivateMillis())
          .append(", publicKey hash ")
          .append(GrouperUtil.encryptSha(java.util.Base64.getEncoder().encodeToString(key.getPublicKey().getEncoded())).substring(0, 12))
          .append(")");
      }
      LOG.warn(message.toString());
    }

    return keySet;
  }

  /**
   * @param kid null for legacy
   * @param base64PublicKey
   * @param base64PrivateKey
   * @param activateMillis
   * @return the key
   * @throws Exception if it does not parse
   */
  private static SigningKey parseKey(String kid, String base64PublicKey, String base64PrivateKey,
      long activateMillis) throws Exception {
    byte[] privateKeyBytes = java.util.Base64.getDecoder().decode(base64PrivateKey.trim());
    byte[] publicKeyBytes = java.util.Base64.getDecoder().decode(base64PublicKey.trim());

    KeyFactory kf = KeyFactory.getInstance("RSA");
    RSAPrivateKey privateKey = (RSAPrivateKey) kf.generatePrivate(new PKCS8EncodedKeySpec(privateKeyBytes));
    RSAPublicKey publicKey = (RSAPublicKey) kf.generatePublic(new X509EncodedKeySpec(publicKeyBytes));
    return new SigningKey(kid, publicKey, privateKey, activateMillis);
  }

  /**
   * a new kid: the UTC creation time (readable, sorts in creation order) and some random characters
   * (unique even if two containers create a key in the same second), e.g. 20261205T143000Z-1a2b3c4d
   * @return the kid
   */
  static String generateKid() {
    SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'");
    simpleDateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
    String random = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    return simpleDateFormat.format(new Date()) + "-" + random;
  }

  /**
   * Generate a key pair and save it in config under a new kid.  Call from a root session.  The
   * activation time is written last, so other containers never load a key with only some of its entries.
   * @param activateMillis when the key starts signing
   * @return the new key
   */
  static SigningKey createKey(long activateMillis) {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(KEY_SIZE);
      KeyPair keyPair = generator.generateKeyPair();
      RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
      RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();

      String kid = generateKid();

      // save private key - encrypted at rest because key name contains "private"
      saveConfigValue(CONFIG_PREFIX + kid + SUFFIX_PRIVATE_KEY,
          java.util.Base64.getEncoder().encodeToString(privateKey.getEncoded()));
      saveConfigValue(CONFIG_PREFIX + kid + SUFFIX_PUBLIC_KEY,
          java.util.Base64.getEncoder().encodeToString(publicKey.getEncoded()));
      saveConfigValue(CONFIG_PREFIX + kid + SUFFIX_ACTIVATE_MILLIS, Long.toString(activateMillis));

      return new SigningKey(kid, publicKey, privateKey, activateMillis);
    } catch (RuntimeException re) {
      throw re;
    } catch (Exception e) {
      throw new RuntimeException("Failed to generate OAuth signing key", e);
    }
  }

  /**
   * Delete a key's entries from config.  Call from a root session.  The activation time is deleted
   * first, so other containers skip the key from then on (see {@link #loadKeySetFromConfig()}).
   * @param signingKey
   */
  static void deleteKey(SigningKey signingKey) {
    if (signingKey.isLegacy()) {
      deleteConfigValue(CONFIG_KEY_PRIVATE_KEY);
      deleteConfigValue(CONFIG_KEY_PUBLIC_KEY);
      return;
    }
    deleteConfigValue(CONFIG_PREFIX + signingKey.getKid() + SUFFIX_ACTIVATE_MILLIS);
    deleteConfigValue(CONFIG_PREFIX + signingKey.getKid() + SUFFIX_PRIVATE_KEY);
    deleteConfigValue(CONFIG_PREFIX + signingKey.getKid() + SUFFIX_PUBLIC_KEY);
  }

  /**
   * Save a config value to the grouper.properties DB config.  Password-type values (which the
   * private key is, because its config key contains "private") are stored encrypted with
   * {@link Morph#encrypt(String)} and flagged config_encrypted, exactly as the UI/GSH config
   * editor (DbConfigEngine) would store them.  The config framework decrypts these transparently
   * on read, so {@link #loadKeySetFromConfig()} still reads back the plain base64.
   * @param configKey
   * @param value
   */
  static void saveConfigValue(String configKey, String value) {

    // treat the value as a password by the same rule the config framework uses: the private key's
    // config key contains "private", so isPassword is true and the value is encrypted at rest.  the
    // public key key has no password-related word, so it is stored in the clear (it is public).
    // callers always pass raw base64 key material (never our ciphertext), so encrypt unconditionally
    // when it is a password.
    boolean isPassword = GrouperConfigHibernate.isPassword(
        ConfigFileName.GROUPER_PROPERTIES, null, configKey, value, true, null);

    String valueToSave = isPassword ? Morph.encrypt(value) : value;

    Set<GrouperConfigHibernate> existing = GrouperDAOFactory.getFactory().getConfig()
        .findAll(ConfigFileName.GROUPER_PROPERTIES, null, configKey);

    if (GrouperUtil.length(existing) == 0) {
      GrouperConfigHibernate grouperConfigHibernate = new GrouperConfigHibernate();
      grouperConfigHibernate.setConfigEncrypted(isPassword);
      grouperConfigHibernate.setConfigFileHierarchyDb("INSTITUTION");
      grouperConfigHibernate.setConfigFileNameDb(ConfigFileName.GROUPER_PROPERTIES.getConfigFileName());
      grouperConfigHibernate.setConfigKey(configKey);
      grouperConfigHibernate.setValueToSave(valueToSave);
      grouperConfigHibernate.saveOrUpdate(true);
    } else {
      GrouperConfigHibernate grouperConfigHibernate = existing.iterator().next();
      grouperConfigHibernate.setConfigEncrypted(isPassword);
      grouperConfigHibernate.setValueToSave(valueToSave);
      grouperConfigHibernate.saveOrUpdate(false);
    }
  }

  /**
   * delete a config value from the grouper.properties DB config, if it is there.  The delete is
   * audited and notifies the other containers like any config delete.
   * @param configKey
   */
  static void deleteConfigValue(String configKey) {
    Set<GrouperConfigHibernate> existing = GrouperDAOFactory.getFactory().getConfig()
        .findAll(ConfigFileName.GROUPER_PROPERTIES, null, configKey);
    if (existing == null) {
      return;
    }
    for (GrouperConfigHibernate grouperConfigHibernate : existing) {
      grouperConfigHibernate.delete();
    }
  }

  /**
   * Get the public key of the key which signs now
   * @return the RSA public key
   */
  public static RSAPublicKey getPublicKey() {
    return retrieveKeySet().signingKey(System.currentTimeMillis()).getPublicKey();
  }

  /**
   * load the keys (generating a first key if there is none), so problems show up early
   */
  public static void initializeIfNeeded() {
    retrieveKeySet();
  }

  /**
   * Create a signed JWT access token.
   *
   * @param issuer ignored.  The issuer is read from configuration instead, because
   *   {@link #verifyAndDecodeJwt(String)} checks the claim against that same configured value,
   *   so a token stamped with anything else would fail the moment it was presented.
   * @param subjectId the Grouper subject ID
   * @param subjectSourceId the Grouper subject source ID
   * @param clientId the OAuth client ID
   * @param consentDetails JSON string with granted scopes from consent, or null
   * @return the signed JWT string
   * @deprecated use {@link #createSignedJwt(String, String, String, String)}, which does not
   *   take an issuer
   */
  @Deprecated
  public static String createSignedJwt(String issuer, String subjectId,
      String subjectSourceId, String clientId, String consentDetails) {
    return createSignedJwt(subjectId, subjectSourceId, clientId, consentDetails);
  }

  /**
   * Create a signed JWT access token
   * @param subjectId the Grouper subject ID
   * @param subjectSourceId the Grouper subject source ID
   * @param clientId the OAuth client ID
   * @param consentDetails JSON string with granted scopes from consent, or null
   * @return the signed JWT string
   */
  public static String createSignedJwt(String subjectId,
      String subjectSourceId, String clientId, String consentDetails) {

    long nowMillis = System.currentTimeMillis();

    SigningKey signingKey = retrieveKeySet().signingKey(nowMillis);

    int expirationSeconds = GrouperConfig.retrieveConfig().propertyValueInt(
        "grouper.oauth.accessToken.expirationSeconds", 3600);

    com.auth0.jwt.JWTCreator.Builder jwtBuilder = JWT.create()
        .withSubject(subjectId)
        .withClaim("subjectSourceId", subjectSourceId)
        .withClaim("client_id", clientId)
        .withIssuedAt(new Date(nowMillis))
        .withExpiresAt(new Date(nowMillis + (long) expirationSeconds * 1000))
        .withJWTId(UUID.randomUUID().toString());

    // name the key which signed this, so verification picks the right key after a rotation.  the
    // legacy key has no kid, and its tokens are verified with it when the header has no kid
    if (!signingKey.isLegacy()) {
      jwtBuilder.withKeyId(signingKey.getKid());
    }

    // Say who issued this, taken from configuration rather than from the request which asked
    // for the token.  verifyAndDecodeJwt checks this claim against the same configured value,
    // so an issuer worked out from the request would make every token obtained through any
    // hostname other than the configured one fail on the very next call.
    jwtBuilder.withIssuer(GrouperOAuthStore.retrieveIssuerIdentifier());

    // bind the token to the resource it is for, so that it cannot be used against a different
    // resource which happens to trust the same signing key
    jwtBuilder.withAudience(GrouperOAuthStore.retrieveMcpResourceIdentifier());

    // add granted scope claims from consent details JSON
    if (StringUtils.isNotBlank(consentDetails)) {
      try {
        com.fasterxml.jackson.databind.JsonNode consentNode =
            new com.fasterxml.jackson.databind.ObjectMapper().readTree(consentDetails);
        if (consentNode.has("readonly") && consentNode.get("readonly").asBoolean()) {
          jwtBuilder.withClaim("grouper_readonly", true);
        }
        if (consentNode.has("readwrite") && consentNode.get("readwrite").asBoolean()) {
          jwtBuilder.withClaim("grouper_readwrite", true);
        }
        if (consentNode.has("sqlReadonly") && consentNode.get("sqlReadonly").asBoolean()) {
          jwtBuilder.withClaim("grouper_sql_readonly", true);
        }
        if (consentNode.has("adminReadonly") && consentNode.get("adminReadonly").asBoolean()) {
          jwtBuilder.withClaim("grouper_admin_readonly", true);
        }
        if (consentNode.has("adminReadwrite") && consentNode.get("adminReadwrite").asBoolean()) {
          jwtBuilder.withClaim("grouper_admin_readwrite", true);
        }

        // readwrite scope restrictions (folder/group/subject lists)
        if (consentNode.has("readwriteFolders") && consentNode.get("readwriteFolders").isArray()) {
          List<String> folders = new ArrayList<String>();
          for (com.fasterxml.jackson.databind.JsonNode item : consentNode.get("readwriteFolders")) {
            folders.add(item.asText());
          }
          if (!folders.isEmpty()) {
            jwtBuilder.withClaim("grouper_readwrite_folders", folders);
          }
        }
        if (consentNode.has("readwriteGroups") && consentNode.get("readwriteGroups").isArray()) {
          List<String> groups = new ArrayList<String>();
          for (com.fasterxml.jackson.databind.JsonNode item : consentNode.get("readwriteGroups")) {
            groups.add(item.asText());
          }
          if (!groups.isEmpty()) {
            jwtBuilder.withClaim("grouper_readwrite_groups", groups);
          }
        }
        if (consentNode.has("readwriteSubjects") && consentNode.get("readwriteSubjects").isArray()) {
          List<String> subjects = new ArrayList<String>();
          for (com.fasterxml.jackson.databind.JsonNode item : consentNode.get("readwriteSubjects")) {
            subjects.add(item.asText());
          }
          if (!subjects.isEmpty()) {
            jwtBuilder.withClaim("grouper_readwrite_subjects", subjects);
          }
        }
      } catch (Exception e) {
        throw new RuntimeException("Failed to parse consent details for JWT, "
            + "refusing to issue token without scope restrictions: " + e.getMessage(), e);
      }
    }

    return jwtBuilder.sign(signingKey.getSigningAlgorithm());
  }

  /**
   * Verify that the public and private keys in config form valid pairs by signing
   * and verifying a test JWT with each key.  Call from GSH to diagnose MCP authentication issues.
   * Prints results to stdout for easy use in GSH.
   * @return true if every key matches
   */
  public static boolean verifyKeyPair() {

    SigningKeySet keySet = retrieveKeySet();
    SigningKey signingKey = keySet.signingKey(System.currentTimeMillis());

    boolean allValid = true;
    for (SigningKey key : keySet.getKeys()) {
      String description = key.label() + " (activateMillis " + key.getActivateMillis()
          + (key == signingKey ? ", signing now" : "") + ")";
      try {
        String testJwt = JWT.create()
            .withSubject("keyPairTest")
            .withIssuedAt(new Date())
            .withExpiresAt(new Date(System.currentTimeMillis() + 60000))
            .sign(key.signingAlgorithm);

        JWTVerifier verifier = JWT.require(key.verificationAlgorithm).build();
        verifier.verify(testJwt);

        System.out.println("OAuth signing key pair " + description + " is valid - sign and verify succeeded");
      } catch (Exception e) {
        System.out.println("OAuth signing key pair " + description + " MISMATCH - " + e.getMessage());
        allValid = false;
      }
    }
    return allValid;
  }

  /**
   * Verify and decode a JWT access token.  The key is picked by the kid in the token header; a token
   * with no kid is verified with the legacy key, if it still exists.
   * @param jwt the JWT string
   * @return the decoded JWT, or null if invalid
   */
  public static DecodedJWT verifyAndDecodeJwt(String jwt) {

    try {
      // the header is read before the signature is checked only to choose the key.  nothing from it
      // is trusted: the signature is then checked with our own key for that kid, and a kid we do not
      // have is refused
      String kid = JWT.decode(jwt).getKeyId();

      SigningKey signingKey = retrieveKeySet().findByKid(kid);

      if (signingKey == null && kid != null) {
        signingKey = findKeyAfterReload(kid);
      }

      if (signingKey == null) {
        LOG.warn("OAuth JWT verification failed: no signing key for kid '" + (kid == null ? "(none)" : kid) + "'");
        return null;
      }

      com.auth0.jwt.interfaces.Verification verification =
          JWT.require(signingKey.verificationAlgorithm);

      // a valid signature only says this Grouper minted the token.  it must also have been
      // minted by this issuer for this resource, otherwise a token issued for something else
      // which trusts the same key would be accepted here
      verification = verification.withIssuer(GrouperOAuthStore.retrieveIssuerIdentifier());

      verification = verification.withAudience(GrouperOAuthStore.retrieveMcpResourceIdentifier());

      JWTVerifier verifier = verification.build();
      return verifier.verify(jwt);
    } catch (JWTDecodeException e) {
      LOG.warn("OAuth JWT verification failed, cannot decode: " + e.getMessage());
      return null;
    } catch (JWTVerificationException e) {
      LOG.warn("OAuth JWT verification failed: " + e.getMessage());
      return null;
    }
  }

  /**
   * A token names a kid this JVM has not loaded.  It may be a key another node just created and
   * activated right away (an immediate rotation), so reload the keys from config, but not more often
   * than every {@link #UNKNOWN_KID_RELOAD_MILLIS} so tokens with made-up kids cannot force a reload on
   * every request.
   * @param kid
   * @return the key after the reload, or null
   */
  private static SigningKey findKeyAfterReload(String kid) {
    long now = System.currentTimeMillis();
    synchronized (GrouperOAuthSigningKey.class) {
      if (now - lastUnknownKidReloadMillis < UNKNOWN_KID_RELOAD_MILLIS) {
        return null;
      }
      lastUnknownKidReloadMillis = now;
      clearKeySetCache();
    }
    return retrieveKeySet().findByKid(kid);
  }
}
