package edu.internet2.middleware.grouper.authentication;

import java.util.Base64;

import org.junit.Assert;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SessionHelper;
import edu.internet2.middleware.grouper.j2ee.Authentication;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.morphString.Crypto;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphStringConfig;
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
   * a password saved while Morph writes format 2 (which encrypts the same value differently each time)
   * still authenticates, and a wrong password does not
   */
  public void testAuthenticationMorphFormat2() {

    GrouperSession grouperSession = SessionHelper.getRootSession();

    MorphStringConfig.retrieveConfig().propertiesOverrideMap().put(Morph.WRITE_VERSION, "2");
    try {
      GrouperPasswordSave grouperPasswordSave = new GrouperPasswordSave();
      grouperPasswordSave.assignUsername("GrouperSystem").assignPassword("format2Pass123").assignEntityType("username");
      grouperPasswordSave.assignApplication(GrouperPassword.Application.WS).save();

      GrouperPassword grouperPassword = GrouperDAOFactory.getFactory().getGrouperPassword()
          .findByUsernameApplication("GrouperSystem", GrouperPassword.Application.WS.name());
      Assert.assertTrue(grouperPassword.getThePassword(), grouperPassword.getThePassword().startsWith(Crypto.FORMAT_2_PREFIX));

      String wrongHeader = "Basic " + Base64.getEncoder().encodeToString("GrouperSystem:notThePassword".getBytes());
      Assert.assertFalse(new Authentication().authenticate(wrongHeader, GrouperPassword.Application.WS, "127.0.0.1"));

      String authHeader = "Basic " + Base64.getEncoder().encodeToString("GrouperSystem:format2Pass123".getBytes());
      Assert.assertTrue(new Authentication().authenticate(authHeader, GrouperPassword.Application.WS, "127.0.0.1"));
      // second time can come from the authentication cache
      Assert.assertTrue(new Authentication().authenticate(authHeader, GrouperPassword.Application.WS, "127.0.0.1"));
    } finally {
      MorphStringConfig.retrieveConfig().propertiesOverrideMap().remove(Morph.WRITE_VERSION);
      GrouperSession.stopQuietly(grouperSession);
    }
  }

}
