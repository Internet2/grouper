package edu.internet2.middleware.grouper.authentication;

import java.util.Base64;

import org.junit.Assert;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SessionHelper;
import edu.internet2.middleware.grouper.j2ee.Authentication;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.rijndael.MorphTestKeys;
import edu.internet2.middleware.morphString.MorphFormat;
import junit.textui.TestRunner;

public class AuthenticationTest extends GrouperTest {
  
  /**
   * 
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new AuthenticationTest("testAuthentication"));    
  }
  
  public AuthenticationTest() {
    super();
  }
  
  /**
   * 
   * @param name
   */
  public AuthenticationTest(String name) {
    super(name);
  }
  
  public void testAuthentication() {
    
    GrouperSession grouperSession = SessionHelper.getRootSession();
    
    GrouperPasswordSave grouperPasswordSave = new GrouperPasswordSave();
    grouperPasswordSave.assignUsername("GrouperSystem").assignPassword("admin123").assignEntityType("username");
    grouperPasswordSave.assignApplication(GrouperPassword.Application.UI).save();

    
    String base64Encoded = Base64.getEncoder().encodeToString("GrouperSystem:admin123".getBytes());
    String authHeader = "Basic "+base64Encoded;
    
    //when
    boolean isValid = new Authentication().authenticate(authHeader, GrouperPassword.Application.UI, "127.0.0.1");
    
    //then
    Assert.assertTrue(isValid);
    
  }

  /**
   * a password saved while Morph writes m2 (which encrypts the same value differently each time)
   * still authenticates, and a wrong password does not
   */
  public void testAuthenticationMorphM2() {

    GrouperSession grouperSession = SessionHelper.getRootSession();

    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    try {
      GrouperPasswordSave grouperPasswordSave = new GrouperPasswordSave();
      grouperPasswordSave.assignUsername("GrouperSystem").assignPassword("format2Pass123").assignEntityType("username");
      grouperPasswordSave.assignApplication(GrouperPassword.Application.WS).save();

      GrouperPassword grouperPassword = GrouperDAOFactory.getFactory().getGrouperPassword()
          .findByUsernameApplication("GrouperSystem", GrouperPassword.Application.WS.name());
      Assert.assertTrue(grouperPassword.getThePassword(), grouperPassword.getThePassword().startsWith(MorphFormat.M2.prefix()));

      String wrongHeader = "Basic " + Base64.getEncoder().encodeToString("GrouperSystem:notThePassword".getBytes());
      Assert.assertFalse(new Authentication().authenticate(wrongHeader, GrouperPassword.Application.WS, "127.0.0.1"));

      String authHeader = "Basic " + Base64.getEncoder().encodeToString("GrouperSystem:format2Pass123".getBytes());
      Assert.assertTrue(new Authentication().authenticate(authHeader, GrouperPassword.Application.WS, "127.0.0.1"));
      // second time can come from the authentication cache
      Assert.assertTrue(new Authentication().authenticate(authHeader, GrouperPassword.Application.WS, "127.0.0.1"));
    } finally {
      MorphTestKeys.removeKeys();
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * basic auth with a blank password is detected, and other requests are not
   */
  public void testIsBasicAuthWithBlankPassword() {

    // split on the last colon (default)
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.authentication.splitBasicAuthOnFirstColon", "false");
    try {
      // blank passwords
      Assert.assertTrue(Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("Basic", "jsmith:")));
      Assert.assertTrue(Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("Basic", "jsmith:   ")));
      Assert.assertTrue(Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("basic", "jsmith:")));
      Assert.assertTrue(Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("BASIC", "a:b:jsmith:")));

      // credentials which cannot be parsed
      Assert.assertTrue("no colon", Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("Basic", "jsmith")));
      Assert.assertTrue("no credentials", Authentication.isBasicAuthWithBlankPassword("Basic"));
      Assert.assertTrue("not base64", Authentication.isBasicAuthWithBlankPassword("Basic !!!"));

      // there is a password
      Assert.assertFalse(Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("Basic", "jsmith:pass")));
      Assert.assertFalse(Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("Basic", "a:b:jsmith:pass")));

      // not basic auth
      Assert.assertFalse(Authentication.isBasicAuthWithBlankPassword(null));
      Assert.assertFalse(Authentication.isBasicAuthWithBlankPassword("  "));
      Assert.assertFalse(Authentication.isBasicAuthWithBlankPassword("Bearer jwtUser_abc"));
      Assert.assertFalse(Authentication.isBasicAuthWithBlankPassword("Negotiate abc"));

      // split on the first colon, so a password can contain or end with a colon
      GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.authentication.splitBasicAuthOnFirstColon", "true");
      Assert.assertFalse(Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("Basic", "jsmith:pass:")));
      Assert.assertTrue(Authentication.isBasicAuthWithBlankPassword(basicAuthHeader("Basic", "jsmith:")));
    } finally {
      GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("grouper.authentication.splitBasicAuthOnFirstColon");
    }
  }

  /**
   * @param scheme e.g. Basic
   * @param credentials e.g. user:pass
   * @return the Authorization header
   */
  private static String basicAuthHeader(String scheme, String credentials) {
    return scheme + " " + Base64.getEncoder().encodeToString(credentials.getBytes());
  }

}
