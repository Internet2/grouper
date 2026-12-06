package edu.internet2.middleware.grouper.authentication;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.codec.binary.Base64;
import org.apache.commons.lang3.StringUtils;

import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.SignatureVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;

import edu.internet2.middleware.grouper.authentication.GrouperPassword.EncryptionType;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * Key types and signing algorithms for self-service (local entity) WS JWT authentication.
 *
 * The public key is stored base64 X.509 (SubjectPublicKeyInfo) in grouper_password.the_password.
 * The key type is read from the key itself, and must agree with the family (RSA or EC) of the
 * row's encryption type.  The token's alg header must be on the allow-list
 * (grouper.selfService.jwt.allowedAlgorithms) and must fit the key: RSA keys sign with RS* or PS*,
 * and each EC curve signs with exactly one ES* algorithm (RFC 7518).
 *
 * RS* and ES* are verified with the auth0 library.  PS* is not in that library, so it is
 * verified with the JDK RSASSA-PSS signature (MGF1 with the same hash, salt length = hash length,
 * as RFC 7518 section 3.5 requires).
 */
public class GrouperSelfServiceJwtKeys {

  /**
   * config key: comma separated JWT alg values that are accepted
   */
  public static final String ALLOWED_ALGORITHMS_CONFIG_KEY = "grouper.selfService.jwt.allowedAlgorithms";

  /**
   * config key: encryption type (enum name) of keys the UI generates by default
   */
  public static final String DEFAULT_KEY_TYPE_CONFIG_KEY = "grouper.selfService.jwt.defaultKeyType";

  /**
   * every alg value this code can verify, in the order they are listed in the default config.
   * none and HS* are never supported: the key is public, so an HMAC "secret" would be known to anyone
   */
  public static final List<String> SUPPORTED_ALGORITHMS = Collections.unmodifiableList(Arrays.asList(
      "RS256", "RS384", "RS512", "PS256", "PS384", "PS512", "ES256", "ES384", "ES512"));

  /**
   * default of grouper.selfService.jwt.allowedAlgorithms, must match grouper.base.properties
   */
  public static final String ALLOWED_ALGORITHMS_DEFAULT = "RS256, RS384, RS512, PS256, PS384, PS512, ES256, ES384, ES512";

  /**
   * default of grouper.selfService.jwt.defaultKeyType, must match grouper.base.properties.
   * RSA 3072 works with the same client code as RSA 2048 (same RS256 signing and key parsing)
   */
  public static final EncryptionType DEFAULT_KEY_TYPE_DEFAULT = EncryptionType.RS_3072;

  /**
   * key family name for RSA keys (also the JCA algorithm name)
   */
  public static final String FAMILY_RSA = "RSA";

  /**
   * key family name for EC keys (also the JCA algorithm name)
   */
  public static final String FAMILY_EC = "EC";

  // ---------------------------------------------------------------------------------------------
  // config
  // ---------------------------------------------------------------------------------------------

  /**
   * parse an allow-list value: trim, upper case, keep only supported algorithms
   * @param configValue comma separated value, blank means the default
   * @return the supported algorithms in the value (may be empty)
   */
  public static Set<String> parseAllowedAlgorithms(String configValue) {
    String value = StringUtils.isBlank(configValue) ? ALLOWED_ALGORITHMS_DEFAULT : configValue;
    Set<String> result = new LinkedHashSet<String>();
    for (String alg : GrouperUtil.splitTrim(value, ",")) {
      String algUpper = StringUtils.upperCase(StringUtils.trim(alg));
      if (SUPPORTED_ALGORITHMS.contains(algUpper)) {
        result.add(algUpper);
      }
    }
    return result;
  }

  /**
   * values in an allow-list that are not supported (e.g. HS256, none, typos)
   * @param configValue comma separated value
   * @return the unsupported entries, as typed
   */
  public static List<String> unsupportedAlgorithms(String configValue) {
    List<String> result = new ArrayList<String>();
    if (StringUtils.isBlank(configValue)) {
      return result;
    }
    for (String alg : GrouperUtil.splitTrim(configValue, ",")) {
      if (StringUtils.isBlank(alg)) {
        continue;
      }
      if (!SUPPORTED_ALGORITHMS.contains(StringUtils.upperCase(StringUtils.trim(alg)))) {
        result.add(alg);
      }
    }
    return result;
  }

  /**
   * @return the algorithms allowed by the current config
   */
  public static Set<String> allowedAlgorithms() {
    return parseAllowedAlgorithms(GrouperConfig.retrieveConfig().propertyValueString(ALLOWED_ALGORITHMS_CONFIG_KEY, ALLOWED_ALGORITHMS_DEFAULT));
  }

  /**
   * @param configValue enum name of a public key type, blank means the default
   * @return the type, or null if the value is not a public key type
   */
  public static EncryptionType parseKeyType(String configValue) {
    if (StringUtils.isBlank(configValue)) {
      return DEFAULT_KEY_TYPE_DEFAULT;
    }
    for (EncryptionType encryptionType : EncryptionType.values()) {
      if (encryptionType.isPublicKey() && encryptionType.name().equalsIgnoreCase(StringUtils.trim(configValue))) {
        return encryptionType;
      }
    }
    return null;
  }

  /**
   * @return the key type the UI generates by default (falls back to RSA 3072 if the config is invalid,
   * the configuration review shows an error in that case)
   */
  public static EncryptionType defaultKeyType() {
    EncryptionType encryptionType = parseKeyType(GrouperConfig.retrieveConfig().propertyValueString(DEFAULT_KEY_TYPE_CONFIG_KEY, null));
    return encryptionType == null ? DEFAULT_KEY_TYPE_DEFAULT : encryptionType;
  }

  /**
   * key type to use when the UI replaces an existing key.  Keep the family of the current key so
   * client code that parses one kind of key keeps working; within RSA, move up to the default size
   * if the default is a bigger RSA key.  To change family, delete the key and create a new one.
   * @param current type of the key being replaced (null treated as RSA 2048)
   * @return the type of the new key
   */
  public static EncryptionType replacementKeyType(EncryptionType current) {
    if (current == null || !current.isPublicKey()) {
      current = EncryptionType.RS_2048;
    }
    EncryptionType defaultType = defaultKeyType();
    if (StringUtils.equals(defaultType.getKeyFamily(), current.getKeyFamily()) && defaultType.getKeySize() > current.getKeySize()) {
      return defaultType;
    }
    return current;
  }

  // ---------------------------------------------------------------------------------------------
  // keys
  // ---------------------------------------------------------------------------------------------

  /**
   * parse a base64 X.509 public key, RSA or EC
   * @param publicKeyBase64 stored key
   * @return the key, never null
   * @throws RuntimeException if it is not an RSA or EC public key
   */
  public static PublicKey parsePublicKey(String publicKeyBase64) {
    if (StringUtils.isBlank(publicKeyBase64)) {
      throw new RuntimeException("public key is blank");
    }
    byte[] publicKeyBytes = Base64.decodeBase64(StringUtils.trim(publicKeyBase64));
    // the X.509 structure names its algorithm, so only the matching factory accepts it
    for (String family : new String[] {FAMILY_RSA, FAMILY_EC}) {
      try {
        return KeyFactory.getInstance(family).generatePublic(new X509EncodedKeySpec(publicKeyBytes));
      } catch (GeneralSecurityException e) {
        // try the next family
      }
    }
    throw new RuntimeException("public key is not a base64 X.509 RSA or EC public key");
  }

  /**
   * @param publicKey parsed key
   * @return RSA, EC, or null
   */
  public static String keyFamily(PublicKey publicKey) {
    if (publicKey instanceof RSAPublicKey) {
      return FAMILY_RSA;
    }
    if (publicKey instanceof ECPublicKey) {
      return FAMILY_EC;
    }
    return null;
  }

  /**
   * @param publicKey parsed key
   * @return RSA modulus bits, or EC curve field size bits (256, 384, 521), or 0
   */
  public static int keySize(PublicKey publicKey) {
    if (publicKey instanceof RSAPublicKey) {
      return ((RSAPublicKey)publicKey).getModulus().bitLength();
    }
    if (publicKey instanceof ECPublicKey) {
      return ((ECPublicKey)publicKey).getParams().getCurve().getField().getFieldSize();
    }
    return 0;
  }

  /**
   * the encryption type for a key, used when a key is saved
   * @param publicKey parsed key
   * @return the type
   * @throws RuntimeException if the key type or size is not supported
   */
  public static EncryptionType encryptionTypeForKey(PublicKey publicKey) {
    String family = keyFamily(publicKey);
    int size = keySize(publicKey);
    for (EncryptionType encryptionType : EncryptionType.values()) {
      if (encryptionType.isPublicKey() && StringUtils.equals(family, encryptionType.getKeyFamily())
          && size == encryptionType.getKeySize()) {
        return encryptionType;
      }
    }
    throw new RuntimeException("Public key type is not supported: " + family + " " + size
        + " bits.  Use RSA 2048, 3072 or 4096, or EC P-256, P-384 or P-521.");
  }

  /**
   * generate a key pair
   * @param encryptionType public key type
   * @return base64 X.509 public key, base64 PKCS#8 private key
   */
  public static String[] generateKeypair(EncryptionType encryptionType) {
    if (encryptionType == null || !encryptionType.isPublicKey()) {
      throw new RuntimeException("Not a public key type: " + encryptionType);
    }
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance(encryptionType.getKeyFamily());
      if (FAMILY_EC.equals(encryptionType.getKeyFamily())) {
        generator.initialize(new ECGenParameterSpec(encryptionType.getCurveName()));
      } else {
        generator.initialize(encryptionType.getKeySize());
      }
      KeyPair pair = generator.generateKeyPair();
      return new String[] {
          java.util.Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
          java.util.Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()) };
    } catch (GeneralSecurityException e) {
      throw new RuntimeException("Cannot generate key pair " + encryptionType, e);
    }
  }

  // ---------------------------------------------------------------------------------------------
  // algorithms
  // ---------------------------------------------------------------------------------------------

  /**
   * if an alg fits a key: RSA keys with RS* and PS*, EC P-256 with ES256, P-384 with ES384,
   * P-521 with ES512
   * @param alg JWT alg (upper case)
   * @param keyFamily RSA or EC
   * @param keySize key size bits
   * @return true if it fits
   */
  public static boolean isAlgorithmCompatible(String alg, String keyFamily, int keySize) {
    if (alg == null) {
      return false;
    }
    if (FAMILY_RSA.equals(keyFamily)) {
      return alg.startsWith("RS") || alg.startsWith("PS");
    }
    if (FAMILY_EC.equals(keyFamily)) {
      return ("ES256".equals(alg) && keySize == 256)
          || ("ES384".equals(alg) && keySize == 384)
          || ("ES512".equals(alg) && keySize == 521);
    }
    return false;
  }

  /**
   * algorithms that fit a key type and are allowed now, for UI hints
   * @param encryptionType public key type
   * @return comma separated list, may be empty
   */
  public static String allowedAlgorithmsForKeyType(EncryptionType encryptionType) {
    StringBuilder result = new StringBuilder();
    if (encryptionType == null || !encryptionType.isPublicKey()) {
      return "";
    }
    for (String alg : allowedAlgorithms()) {
      if (isAlgorithmCompatible(alg, encryptionType.getKeyFamily(), encryptionType.getKeySize())) {
        if (result.length() > 0) {
          result.append(", ");
        }
        result.append(alg);
      }
    }
    return result.toString();
  }

  /**
   * verify a self-service JWT against a stored key.  Fails closed: any problem returns false
   * with a short reason in the debug map (key selfServiceJwtReason).  The signature is only checked
   * after the alg header passes the allow-list and fits the key.
   * @param grouperPassword the credential row
   * @param decodedJwt decoded (not yet verified) token
   * @param debugMap can be null
   * @return true if verified
   */
  public static boolean verify(GrouperPassword grouperPassword, DecodedJWT decodedJwt, Map<String, Object> debugMap) {
    String reason = verifyReason(grouperPassword, decodedJwt, debugMap);
    if (debugMap != null && reason != null) {
      debugMap.put("selfServiceJwtReason", reason);
    }
    return reason == null;
  }

  /**
   * @param grouperPassword credential row
   * @param decodedJwt token
   * @param debugMap can be null
   * @return null if verified, else a short reason for the debug log
   */
  private static String verifyReason(GrouperPassword grouperPassword, DecodedJWT decodedJwt, Map<String, Object> debugMap) {

    if (grouperPassword == null || decodedJwt == null) {
      return "missingCredentialOrToken";
    }

    // ---- the row must be a public key row
    EncryptionType encryptionType = grouperPassword.getEncryptionType();
    if (encryptionType == null || !encryptionType.isPublicKey()) {
      return "encryptionTypeNotPublicKey";
    }

    // ---- read the key type from the key, and require the family of the stored type.  For RSA only
    // the family is compared: rows saved before key sizes were checked may have any RSA size
    PublicKey publicKey = null;
    try {
      publicKey = parsePublicKey(grouperPassword.getThePassword());
    } catch (RuntimeException re) {
      return "publicKeyInvalid";
    }
    String keyFamily = keyFamily(publicKey);
    int keySize = keySize(publicKey);
    if (debugMap != null) {
      debugMap.put("keyType", keyFamily + "_" + keySize);
    }
    if (!StringUtils.equals(keyFamily, encryptionType.getKeyFamily())) {
      return "keyTypeMismatch";
    }
    if (FAMILY_EC.equals(keyFamily) && keySize != encryptionType.getKeySize()) {
      return "keyTypeMismatch";
    }

    // ---- the alg header must be there, allowed, and fit the key
    String alg = decodedJwt.getAlgorithm();
    if (debugMap != null) {
      debugMap.put("alg", StringUtils.abbreviate(alg, 20));
    }
    if (StringUtils.isBlank(alg)) {
      return "algMissing";
    }
    // alg values are case sensitive (RFC 7515), so do not upper case the header
    if (!allowedAlgorithms().contains(alg)) {
      return "algNotAllowed";
    }
    if (!isAlgorithmCompatible(alg, keyFamily, keySize)) {
      return "algKeyMismatch";
    }

    // ---- signature
    if (!verifySignature(alg, publicKey, decodedJwt)) {
      return "signatureInvalid";
    }
    return null;
  }

  /**
   * check the signature with the given (already checked) alg
   * @param alg JWT alg
   * @param publicKey key that fits the alg
   * @param decodedJwt token
   * @return true if the signature is valid
   */
  private static boolean verifySignature(String alg, PublicKey publicKey, DecodedJWT decodedJwt) {

    if (alg.startsWith("PS")) {
      return verifyPss(alg, (RSAPublicKey)publicKey, decodedJwt);
    }

    Algorithm algorithm = null;
    if ("RS256".equals(alg)) {
      algorithm = Algorithm.RSA256((RSAPublicKey)publicKey, null);
    } else if ("RS384".equals(alg)) {
      algorithm = Algorithm.RSA384((RSAPublicKey)publicKey, null);
    } else if ("RS512".equals(alg)) {
      algorithm = Algorithm.RSA512((RSAPublicKey)publicKey, null);
    } else if ("ES256".equals(alg)) {
      algorithm = Algorithm.ECDSA256((ECPublicKey)publicKey, null);
    } else if ("ES384".equals(alg)) {
      algorithm = Algorithm.ECDSA384((ECPublicKey)publicKey, null);
    } else if ("ES512".equals(alg)) {
      algorithm = Algorithm.ECDSA512((ECPublicKey)publicKey, null);
    } else {
      return false;
    }
    try {
      algorithm.verify(decodedJwt);
      return true;
    } catch (SignatureVerificationException e) {
      return false;
    }
  }

  /**
   * verify an RSASSA-PSS (PS256 / PS384 / PS512) signature with the JDK
   * @param alg PS256, PS384 or PS512
   * @param publicKey RSA key
   * @param decodedJwt token
   * @return true if valid
   */
  private static boolean verifyPss(String alg, RSAPublicKey publicKey, DecodedJWT decodedJwt) {
    String hashName = null;
    MGF1ParameterSpec mgf1 = null;
    int saltLength = 0;
    if ("PS256".equals(alg)) {
      hashName = "SHA-256";
      mgf1 = MGF1ParameterSpec.SHA256;
      saltLength = 32;
    } else if ("PS384".equals(alg)) {
      hashName = "SHA-384";
      mgf1 = MGF1ParameterSpec.SHA384;
      saltLength = 48;
    } else if ("PS512".equals(alg)) {
      hashName = "SHA-512";
      mgf1 = MGF1ParameterSpec.SHA512;
      saltLength = 64;
    } else {
      return false;
    }
    try {
      Signature signature = Signature.getInstance("RSASSA-PSS");
      signature.setParameter(new PSSParameterSpec(hashName, "MGF1", mgf1, saltLength, 1));
      signature.initVerify(publicKey);
      // the signing input is the base64url header and payload exactly as sent
      signature.update((decodedJwt.getHeader() + "." + decodedJwt.getPayload()).getBytes(StandardCharsets.US_ASCII));
      byte[] signatureBytes = Base64.decodeBase64(decodedJwt.getSignature());
      return signature.verify(signatureBytes);
    } catch (GeneralSecurityException e) {
      return false;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

}
