package edu.internet2.middleware.grouper.authentication;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.PSSParameterSpec;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.commons.codec.binary.Base64;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.authentication.GrouperPassword.EncryptionType;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.group.TypeOfGroup;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.subject.Subject;
import junit.textui.TestRunner;

/**
 * GRP-7653: self-service JWT key types (RSA 2048/3072/4096, EC P-256/384/521) and signing algorithms
 * (RS*, PS*, ES*), the alg allow-list, and the alg / key type check.
 *
 * Most tests verify against an in-memory credential row (GrouperSelfServiceJwtKeys.verify), the save
 * tests and the end-to-end tests use the database.
 */
public class GrouperSelfServiceJwtKeysTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperSelfServiceJwtKeysTest("testEndToEndEcKey"));
  }

  /**
   *
   */
  public GrouperSelfServiceJwtKeysTest() {
    super();
  }

  /**
   * @param name
   */
  public GrouperSelfServiceJwtKeysTest(String name) {
    super(name);
  }

  /** root session */
  private GrouperSession grouperSession;

  @Override
  protected void setUp() {
    super.setUp();
    this.grouperSession = GrouperSession.startRootSession();
    GrouperPublicPrivateKeyJwt.clearCache();
  }

  @Override
  protected void tearDown() {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY);
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY);
    GrouperPublicPrivateKeyJwt.clearCache();
    GrouperSession.stopQuietly(this.grouperSession);
    super.tearDown();
  }

  // ---------------------------------------------------------------------------------------------
  // helpers
  // ---------------------------------------------------------------------------------------------

  /**
   * in-memory credential row for a public key
   * @param encryptionType stored type
   * @param publicKey base64 X.509
   * @return the row
   */
  private static GrouperPassword credential(EncryptionType encryptionType, String publicKey) {
    GrouperPassword grouperPassword = new GrouperPassword();
    grouperPassword.setEncryptionType(encryptionType);
    grouperPassword.setThePassword(publicKey);
    return grouperPassword;
  }

  /**
   * @param privateKeyBase64 PKCS#8
   * @param family RSA or EC
   * @return the private key
   */
  private static PrivateKey privateKey(String privateKeyBase64, String family) {
    try {
      return KeyFactory.getInstance(family).generatePrivate(new PKCS8EncodedKeySpec(Base64.decodeBase64(privateKeyBase64)));
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * base64url without padding
   * @param bytes
   * @return string
   */
  private static String b64url(byte[] bytes) {
    return Base64.encodeBase64URLSafeString(bytes);
  }

  /**
   * sign a token with the auth0 library (RS* and ES*)
   * @param alg JWT alg
   * @param keyPair public, private
   * @return the token
   */
  private static String signWithLibrary(String alg, String[] keyPair) {
    Algorithm algorithm = null;
    if (alg.startsWith("RS")) {
      RSAPrivateKey rsaPrivateKey = (RSAPrivateKey)privateKey(keyPair[1], "RSA");
      if ("RS256".equals(alg)) {
        algorithm = Algorithm.RSA256((RSAPublicKey)null, rsaPrivateKey);
      } else if ("RS384".equals(alg)) {
        algorithm = Algorithm.RSA384((RSAPublicKey)null, rsaPrivateKey);
      } else {
        algorithm = Algorithm.RSA512((RSAPublicKey)null, rsaPrivateKey);
      }
    } else {
      ECPrivateKey ecPrivateKey = (ECPrivateKey)privateKey(keyPair[1], "EC");
      if ("ES256".equals(alg)) {
        algorithm = Algorithm.ECDSA256((ECPublicKey)null, ecPrivateKey);
      } else if ("ES384".equals(alg)) {
        algorithm = Algorithm.ECDSA384((ECPublicKey)null, ecPrivateKey);
      } else {
        algorithm = Algorithm.ECDSA512((ECPublicKey)null, ecPrivateKey);
      }
    }
    return JWT.create().withIssuedAt(new Date()).sign(algorithm);
  }

  /**
   * sign a PS* token with the JDK, with any alg header (or none if headerAlg is null)
   * @param pssAlg PS256, PS384 or PS512, which decides the signature
   * @param headerAlg value of the alg header, null for no alg header
   * @param keyPair RSA public, private
   * @return the token
   */
  private static String signPss(String pssAlg, String headerAlg, String[] keyPair) {
    try {
      String header = headerAlg == null ? "{\"typ\":\"JWT\"}" : "{\"alg\":\"" + headerAlg + "\",\"typ\":\"JWT\"}";
      String payload = "{\"iat\":" + (System.currentTimeMillis() / 1000) + "}";
      String signingInput = b64url(header.getBytes(StandardCharsets.UTF_8)) + "." + b64url(payload.getBytes(StandardCharsets.UTF_8));
      String hash = "SHA-" + pssAlg.substring(2);
      MGF1ParameterSpec mgf1 = "PS256".equals(pssAlg) ? MGF1ParameterSpec.SHA256
          : ("PS384".equals(pssAlg) ? MGF1ParameterSpec.SHA384 : MGF1ParameterSpec.SHA512);
      int saltLength = Integer.parseInt(pssAlg.substring(2)) / 8;
      Signature signature = Signature.getInstance("RSASSA-PSS");
      signature.setParameter(new PSSParameterSpec(hash, "MGF1", mgf1, saltLength, 1));
      signature.initSign(privateKey(keyPair[1], "RSA"));
      signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
      return signingInput + "." + b64url(signature.sign());
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * replace the alg header of a token, keeping its signature
   * @param jwt token
   * @param headerAlg new alg, null for no alg
   * @return the token
   */
  private static String withHeaderAlg(String jwt, String headerAlg) {
    String header = headerAlg == null ? "{\"typ\":\"JWT\"}" : "{\"alg\":\"" + headerAlg + "\",\"typ\":\"JWT\"}";
    return b64url(header.getBytes(StandardCharsets.UTF_8)) + jwt.substring(jwt.indexOf('.'));
  }

  /**
   * verify and return the reason
   * @param grouperPassword row
   * @param jwt token
   * @return null if verified, else the reason
   */
  private static String verifyReason(GrouperPassword grouperPassword, String jwt) {
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    boolean verified = GrouperSelfServiceJwtKeys.verify(grouperPassword, JWT.decode(jwt), debugMap);
    String reason = (String)debugMap.get("selfServiceJwtReason");
    assertEquals("verified and reason disagree: " + debugMap, verified, reason == null);
    return reason;
  }

  /**
   * make a local entity
   * @param name group name
   * @return the member of the entity
   */
  private Member newEntityMember(String name) {
    Group entity = new GroupSave(this.grouperSession).assignName(name).assignTypeOfGroup(TypeOfGroup.entity)
        .assignCreateParentStemsIfNotExist(true).save();
    return MemberFinder.findBySubject(this.grouperSession, entity.toSubject(), true);
  }

  /**
   * save a WS JWT key for an entity the way the UI does
   * @param member entity member
   * @param encryptionType type to assign, can be null
   * @param publicKey base64 X.509
   */
  private void saveKey(Member member, EncryptionType encryptionType, String publicKey) {
    new GrouperPasswordSave()
      .assignAllowedFromCidrs("0.0.0.0/0")
      .assignApplication(GrouperPassword.Application.WS)
      .assignEncryptionType(encryptionType)
      .assignEntityType("localEntity")
      .assignExpiresAt(System.currentTimeMillis() + 24L * 60 * 60 * 1000)
      .assignMemberIdWhoSetPassword(this.grouperSession.getMember().getId())
      .assignPublicKey(publicKey)
      .assignUsername(member.getId())
      .assignMemberId(member.getId())
      .save();
  }

  /**
   * authenticate a token through the WS bearer token path
   * @param member entity member
   * @param jwt token
   * @return the subject or null
   */
  private static Subject authenticate(Member member, String jwt) {
    String b64 = new String(new Base64().encode(member.getId().getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
    return new GrouperPublicPrivateKeyJwt().assignBearerTokenHeader("Bearer jwtUser_" + b64 + "_" + jwt).decode("127.0.0.1");
  }

  // ---------------------------------------------------------------------------------------------
  // key types
  // ---------------------------------------------------------------------------------------------

  /**
   * each generated key is read back as the type it was made as
   */
  public void testGenerateAndDetectKeyTypes() {
    for (EncryptionType encryptionType : EncryptionType.values()) {
      if (!encryptionType.isPublicKey()) {
        continue;
      }
      String[] keyPair = GrouperSelfServiceJwtKeys.generateKeypair(encryptionType);
      assertEquals(encryptionType, GrouperSelfServiceJwtKeys.encryptionTypeForKey(GrouperSelfServiceJwtKeys.parsePublicKey(keyPair[0])));
    }
    assertFalse(EncryptionType.SHA_256.isPublicKey());
  }

  /**
   * unsupported keys are rejected
   */
  public void testUnsupportedKeys() {
    try {
      GrouperSelfServiceJwtKeys.encryptionTypeForKey(GrouperSelfServiceJwtKeys.parsePublicKey(GrouperUtil.generateRsaKeypair(1024)[0]));
      fail("RSA 1024 should not be supported");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("not supported"));
    }
    try {
      GrouperSelfServiceJwtKeys.parsePublicKey("bm90IGEga2V5");
      fail("garbage should not parse");
    } catch (RuntimeException re) {
      // ok
    }
  }

  // ---------------------------------------------------------------------------------------------
  // algorithms
  // ---------------------------------------------------------------------------------------------

  /**
   * every supported algorithm verifies with a key it fits
   */
  public void testEachAlgorithmVerifies() {
    String[] rsa2048 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_2048);
    String[] rsa3072 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_3072);
    String[] rsa4096 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_4096);
    String[] ec256 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P256);
    String[] ec384 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P384);
    String[] ec521 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P521);

    for (String alg : new String[] {"RS256", "RS384", "RS512"}) {
      assertNull(alg, verifyReason(credential(EncryptionType.RS_2048, rsa2048[0]), signWithLibrary(alg, rsa2048)));
      assertNull(alg, verifyReason(credential(EncryptionType.RS_3072, rsa3072[0]), signWithLibrary(alg, rsa3072)));
      assertNull(alg, verifyReason(credential(EncryptionType.RS_4096, rsa4096[0]), signWithLibrary(alg, rsa4096)));
    }
    for (String alg : new String[] {"PS256", "PS384", "PS512"}) {
      assertNull(alg, verifyReason(credential(EncryptionType.RS_2048, rsa2048[0]), signPss(alg, alg, rsa2048)));
      assertNull(alg, verifyReason(credential(EncryptionType.RS_3072, rsa3072[0]), signPss(alg, alg, rsa3072)));
    }
    assertNull(verifyReason(credential(EncryptionType.EC_P256, ec256[0]), signWithLibrary("ES256", ec256)));
    assertNull(verifyReason(credential(EncryptionType.EC_P384, ec384[0]), signWithLibrary("ES384", ec384)));
    assertNull(verifyReason(credential(EncryptionType.EC_P521, ec521[0]), signWithLibrary("ES512", ec521)));
  }

  /**
   * a signature from another key fails
   */
  public void testWrongKeyFails() {
    String[] rsa = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_2048);
    String[] rsaOther = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_2048);
    String[] ec = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P256);
    String[] ecOther = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P256);
    assertEquals("signatureInvalid", verifyReason(credential(EncryptionType.RS_2048, rsa[0]), signWithLibrary("RS256", rsaOther)));
    assertEquals("signatureInvalid", verifyReason(credential(EncryptionType.RS_2048, rsa[0]), signPss("PS256", "PS256", rsaOther)));
    assertEquals("signatureInvalid", verifyReason(credential(EncryptionType.EC_P256, ec[0]), signWithLibrary("ES256", ecOther)));
  }

  /**
   * the alg header has to fit the key type, and its signature has to match the alg
   */
  public void testAlgorithmMustFitKey() {
    String[] rsa = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_2048);
    String[] ec256 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P256);
    String[] ec384 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P384);

    // EC alg with an RSA key, RSA alg with an EC key
    assertEquals("algKeyMismatch", verifyReason(credential(EncryptionType.RS_2048, rsa[0]), withHeaderAlg(signWithLibrary("RS256", rsa), "ES256")));
    assertEquals("algKeyMismatch", verifyReason(credential(EncryptionType.EC_P256, ec256[0]), withHeaderAlg(signWithLibrary("ES256", ec256), "RS256")));

    // each curve with only its own ES alg
    assertEquals("algKeyMismatch", verifyReason(credential(EncryptionType.EC_P256, ec256[0]), withHeaderAlg(signWithLibrary("ES256", ec256), "ES384")));
    assertEquals("algKeyMismatch", verifyReason(credential(EncryptionType.EC_P384, ec384[0]), withHeaderAlg(signWithLibrary("ES384", ec384), "ES256")));

    // the header says RS512 but the signature is RS256: the header decides, so the signature fails
    assertEquals("signatureInvalid", verifyReason(credential(EncryptionType.RS_2048, rsa[0]), withHeaderAlg(signWithLibrary("RS256", rsa), "RS512")));
  }

  /**
   * a missing alg, none, HMAC, and lower case are refused
   */
  public void testAlgorithmMissingOrUnsupported() {
    String[] rsa = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_2048);
    GrouperPassword row = credential(EncryptionType.RS_2048, rsa[0]);
    String jwt = signWithLibrary("RS256", rsa);
    assertEquals("algMissing", verifyReason(row, withHeaderAlg(jwt, null)));
    assertEquals("algNotAllowed", verifyReason(row, withHeaderAlg(jwt, "none")));
    assertEquals("algNotAllowed", verifyReason(row, withHeaderAlg(jwt, "HS256")));
    // alg is case sensitive (RFC 7515)
    assertEquals("algNotAllowed", verifyReason(row, withHeaderAlg(jwt, "rs256")));
  }

  /**
   * only algorithms on the allow-list are accepted
   */
  public void testAllowList() {
    String[] rsa = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_2048);
    GrouperPassword row = credential(EncryptionType.RS_2048, rsa[0]);

    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY, "ps256, ES256, HS256");
    assertEquals("algNotAllowed", verifyReason(row, signWithLibrary("RS256", rsa)));
    assertNull(verifyReason(row, signPss("PS256", "PS256", rsa)));
    assertEquals("algNotAllowed", verifyReason(row, signPss("PS384", "PS384", rsa)));

    // the allow-list never lets in an unsupported value
    assertFalse(GrouperSelfServiceJwtKeys.allowedAlgorithms().contains("HS256"));
    assertEquals(2, GrouperSelfServiceJwtKeys.allowedAlgorithms().size());

    // blank is the default, which includes RS256
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY, "");
    assertNull(verifyReason(row, signWithLibrary("RS256", rsa)));
    assertEquals(GrouperSelfServiceJwtKeys.SUPPORTED_ALGORITHMS.size(), GrouperSelfServiceJwtKeys.allowedAlgorithms().size());
  }

  /**
   * the stored type has to be the same family as the stored key
   */
  public void testStoredTypeMustMatchKey() {
    String[] rsa = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_2048);
    String[] rsa4096 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_4096);
    String[] ec256 = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P256);

    assertEquals("keyTypeMismatch", verifyReason(credential(EncryptionType.EC_P256, rsa[0]), signWithLibrary("RS256", rsa)));
    assertEquals("keyTypeMismatch", verifyReason(credential(EncryptionType.RS_2048, ec256[0]), signWithLibrary("ES256", ec256)));
    assertEquals("keyTypeMismatch", verifyReason(credential(EncryptionType.EC_P384, ec256[0]), signWithLibrary("ES256", ec256)));
    assertEquals("encryptionTypeNotPublicKey", verifyReason(credential(EncryptionType.SHA_256, rsa[0]), signWithLibrary("RS256", rsa)));

    // legacy: RS_2048 rows only compare the family, so another RSA size saved in the past still works
    assertNull(verifyReason(credential(EncryptionType.RS_2048, rsa4096[0]), signWithLibrary("RS256", rsa4096)));
  }

  /**
   * replacing a key keeps the family and moves RSA up to the default size
   */
  public void testReplacementKeyType() {
    // default RS_3072
    assertEquals(EncryptionType.RS_3072, GrouperSelfServiceJwtKeys.defaultKeyType());
    assertEquals(EncryptionType.RS_3072, GrouperSelfServiceJwtKeys.replacementKeyType(EncryptionType.RS_2048));
    assertEquals(EncryptionType.RS_4096, GrouperSelfServiceJwtKeys.replacementKeyType(EncryptionType.RS_4096));
    assertEquals(EncryptionType.EC_P256, GrouperSelfServiceJwtKeys.replacementKeyType(EncryptionType.EC_P256));
    assertEquals(EncryptionType.RS_3072, GrouperSelfServiceJwtKeys.replacementKeyType(null));

    // an EC default does not turn an RSA key into an EC key
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY, "EC_P384");
    assertEquals(EncryptionType.EC_P384, GrouperSelfServiceJwtKeys.defaultKeyType());
    assertEquals(EncryptionType.RS_2048, GrouperSelfServiceJwtKeys.replacementKeyType(EncryptionType.RS_2048));
    assertEquals(EncryptionType.EC_P384, GrouperSelfServiceJwtKeys.replacementKeyType(EncryptionType.EC_P256));

    // invalid falls back to RS_3072
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY, "SHA_256");
    assertEquals(EncryptionType.RS_3072, GrouperSelfServiceJwtKeys.defaultKeyType());
  }

  // ---------------------------------------------------------------------------------------------
  // save and end to end (database)
  // ---------------------------------------------------------------------------------------------

  /**
   * the stored type comes from the key; a different family, a small RSA key, and a password type are refused
   */
  public void testSaveSetsTypeFromKey() {
    Member member = newEntityMember("test:jwtKeysSave");

    // EC key with no type assigned is stored as EC_P384
    saveKey(member, null, GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P384)[0]);
    GrouperPassword grouperPassword = GrouperDAOFactory.getFactory().getGrouperPassword().findByUsernameApplication(member.getId(), "WS");
    assertEquals(EncryptionType.EC_P384, grouperPassword.getEncryptionType());

    // replace with an RSA 3072 key: the type follows the key
    new GrouperPasswordSave().assignPublicKey(GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_3072)[0])
      .assignSaveMode(SaveMode.UPDATE).assignMemberId(member.getId()).assignReplaceAllSettings(false)
      .assignUuid(grouperPassword.getId()).save();
    grouperPassword = GrouperDAOFactory.getFactory().getGrouperPassword().findById(grouperPassword.getId(), true);
    assertEquals(EncryptionType.RS_3072, grouperPassword.getEncryptionType());

    // RS_2048 assigned with an RSA 4096 key: same family, stored as RS_4096 (old callers keep working)
    Member member2 = newEntityMember("test:jwtKeysSave2");
    saveKey(member2, EncryptionType.RS_2048, GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_4096)[0]);
    assertEquals(EncryptionType.RS_4096, GrouperDAOFactory.getFactory().getGrouperPassword()
        .findByUsernameApplication(member2.getId(), "WS").getEncryptionType());

    // different family
    Member member3 = newEntityMember("test:jwtKeysSave3");
    try {
      saveKey(member3, EncryptionType.RS_2048, GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P256)[0]);
      fail("RSA type with an EC key should be refused");
    } catch (RuntimeException re) {
      assertTrue(GrouperUtil.getFullStackTrace(re), GrouperUtil.getFullStackTrace(re).contains("does not match"));
    }

    // RSA 1024
    try {
      saveKey(member3, null, GrouperUtil.generateRsaKeypair(1024)[0]);
      fail("RSA 1024 should be refused");
    } catch (RuntimeException re) {
      assertTrue(GrouperUtil.getFullStackTrace(re), GrouperUtil.getFullStackTrace(re).contains("not supported"));
    }

    // password type for a public key
    try {
      saveKey(member3, EncryptionType.SHA_256, GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.RS_2048)[0]);
      fail("SHA_256 should be refused for a public key");
    } catch (RuntimeException re) {
      // ok
    }
  }

  /**
   * an EC key authenticates through the WS bearer token path, and a wrong alg is denied
   */
  public void testEndToEndEcKey() {
    Member member = newEntityMember("test:jwtKeysEc");
    String[] ec = GrouperSelfServiceJwtKeys.generateKeypair(EncryptionType.EC_P256);
    saveKey(member, EncryptionType.EC_P256, ec[0]);

    Subject subject = authenticate(member, signWithLibrary("ES256", ec));
    assertNotNull(subject);
    assertEquals(member.getSubjectId(), subject.getId());

    GrouperPublicPrivateKeyJwt.clearCache();
    assertNull(authenticate(member, withHeaderAlg(signWithLibrary("ES256", ec), "RS256")));
  }

  /**
   * an RSA 2048 key saved as RS_2048 with an RS256 token works as before, and PS256 works too
   */
  public void testEndToEndLegacyRsa2048() {
    Member member = newEntityMember("test:jwtKeysRsa");
    String[] rsa = GrouperUtil.generateRsaKeypair(2048);
    saveKey(member, EncryptionType.RS_2048, rsa[0]);
    assertEquals(EncryptionType.RS_2048, GrouperDAOFactory.getFactory().getGrouperPassword()
        .findByUsernameApplication(member.getId(), "WS").getEncryptionType());

    assertNotNull(authenticate(member, signWithLibrary("RS256", rsa)));
    GrouperPublicPrivateKeyJwt.clearCache();
    assertNotNull(authenticate(member, signPss("PS256", "PS256", rsa)));
  }

}
