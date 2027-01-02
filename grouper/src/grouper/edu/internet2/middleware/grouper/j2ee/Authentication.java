/**
 * 
 */
package edu.internet2.middleware.grouper.j2ee;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.StringTokenizer;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.morphString.MorphStringPasswordOverride;
import edu.internet2.middleware.grouper.authentication.GrouperPassword;
import edu.internet2.middleware.grouper.authentication.GrouperPassword.EncryptionType;
import edu.internet2.middleware.grouper.authentication.GrouperPasswordCredentialPolicy;
import edu.internet2.middleware.grouper.authentication.GrouperPasswordRecentlyUsed;
import edu.internet2.middleware.grouper.authentication.GrouperPasswordSave;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.GrouperHibernateConfig;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.morphString.Morph;

/**
 * @author vsachdeva
 *
 */
public class Authentication {
  
  public static void main(String[] args) {
    System.out.println("indexOfFirst a:b:c:sddfgdfgdfgdfg: " + colonIndexOf("a:b:c:sddfgdfgdfgdfg", true));
    System.out.println("indexOfLast a:b:c:sddfgdfgdfgdfg: " + colonIndexOf("a:b:c:sddfgdfgdfgdfg", false));
    System.out.println("unescapeTrue a&#x3a;b&#x3a;c: " + unescapeColons("a&#x3a;b&#x3a;c", true));
    System.out.println("unescapeFalse a&#x3a;b&#x3a;c: " + unescapeColons("a&#x3a;b&#x3a;c", false));
    
  }
  
  private static ExpirableCache<MultiKey, GrouperPassword> grouperPasswordCache = new ExpirableCache<MultiKey, GrouperPassword>(1);
  
  /** logger */
  private static final Log LOG = GrouperUtil.getLog(Authentication.class);
  
  /**
   * 
   * @param credentials
   * @return the index of the right colon
   */
  public static int colonIndexOf(String credentials) {
    //  # when splitting basic auth header (which doesnt handle colons well), split on first or last colon
    //  # first colon means usernames dont have colons, but passwords do. 
    //  # splitting on last colon means usernames have colons (e.g. local entities), but passwords dont
    //  # note you can also escape colons
    //  # {valueType: "boolean", defaultValue : "false"}
    //  grouper.authentication.splitBasicAuthOnFirstColon = false 
    boolean splitBasicAuthOnFirstColon = GrouperConfig.retrieveConfig().propertyValueBoolean("grouper.authentication.splitBasicAuthOnFirstColon", false);
    return colonIndexOf(credentials, splitBasicAuthOnFirstColon);
  }
  /**
   * 
   * @param credentials
   * @return the index of the right colon
   */
  private static int colonIndexOf(String credentials, boolean splitBasicAuthOnFirstColon) {
    if (splitBasicAuthOnFirstColon) {
      return credentials.indexOf(":");
    }
    return credentials.lastIndexOf(":");

  }

  /**
   * if configured to unescape colons, unescape colons
   * @param userOrPass
   * @return the unescaped user or pass
   */
  public static String unescapeColons(String userOrPass) {
    //  # You can escape colons in usernames and passwords, and they will be unescaped.  escape with &#x3a;
    //  # set this to false to not unescape colons
    //  # {valueType: "boolean", defaultValue : "false"}
    //  grouper.authentication.basicAuthUnescapeColon = true 
    boolean basicAuthUnescapeColon = GrouperConfig.retrieveConfig().propertyValueBoolean("grouper.authentication.basicAuthUnescapeColon", true);
    return unescapeColons(userOrPass, basicAuthUnescapeColon);
  }

  /**
   * if configured to unescape colons, unescape colons
   * @param userOrPass
   * @return the unescaped user or pass
   */
  private static String unescapeColons(String userOrPass, boolean basicAuthUnescapeColon) {
    if (userOrPass == null) {
      return userOrPass;
    }
    

    if (basicAuthUnescapeColon) {
      return StringUtils.replace(userOrPass, "&#x3a;", ":");
    }
    return userOrPass;
  }
  
  public static final String retrieveUsername(final String authHeader) {
    
    if (StringUtils.isBlank(authHeader)) {
      return null;
    }
    
    try {
      StringTokenizer st = new StringTokenizer(authHeader);
      
      if (st.hasMoreTokens()) {
        String basic = st.nextToken();
        if (basic.equalsIgnoreCase("Basic")) {
          
          String credentials = new String(Base64.getDecoder().decode(st.nextToken()), "UTF-8");
          int p = colonIndexOf(credentials);
          if (p != -1) {
            String user = credentials.substring(0, p).trim();
            user = unescapeColons(user);
            return user;
          }
          
        }
        
      }
    } catch (Exception e) {
      LOG.error("Error retrieving username from authHeader");
      return null;
    }
    return null;
  }
  
  public static final String retrievePassword(final String authHeader) {
    
    if (StringUtils.isBlank(authHeader)) {
      return null;
    }
    
    try {
      StringTokenizer st = new StringTokenizer(authHeader);
      
      if (st.hasMoreTokens()) {
        String basic = st.nextToken();
        if (basic.equalsIgnoreCase("Basic")) {
          
          String credentials = new String(Base64.getDecoder().decode(st.nextToken()), "UTF-8");
          int p = colonIndexOf(credentials);
          if (p != -1) {
            String password = credentials.substring(p + 1).trim();
            password = unescapeColons(password);
            return password;
          }
          
        }
        
      }
    } catch (Exception e) {
      LOG.error("Error retrieving username from authHeader");
      return null;
    }
    return null;
  }
  
  /**
   * see if a request sends basic auth credentials without a password.  Some authentication back ends treat
   * a blank password as a successful login (e.g. an LDAP unauthenticated bind, RFC 4513 5.1.2), so callers
   * refuse these before any authentication runs.  The password is parsed in the same way as for
   * authentication, see {@link #retrievePassword(String)}
   * @param authHeader the Authorization header, can be null
   * @return true if this is basic auth and the password is blank, or the credentials cannot be parsed.
   * false if there is a password, or if this is not basic auth (no header, a bearer token, etc)
   */
  public static boolean isBasicAuthWithBlankPassword(final String authHeader) {

    if (StringUtils.isBlank(authHeader)) {
      return false;
    }

    // the scheme is not case sensitive
    String scheme = new StringTokenizer(authHeader).nextToken();
    if (!scheme.equalsIgnoreCase("Basic")) {
      return false;
    }

    // null if there is no colon or the credentials are not valid base64
    return StringUtils.isBlank(retrievePassword(authHeader));
  }

  /**
   * system enum, user, and HMAC of the password (see {@link #passwordCacheKey(String)})
   */
  private static Map<GrouperPassword.Application, ExpirableCache<MultiKey, Boolean>> authenticationCache = 
      new HashMap<GrouperPassword.Application, ExpirableCache<MultiKey, Boolean>>();

  /**
   * random key for this JVM, for the HMAC of the password in the authentication cache key
   */
  private static final byte[] passwordCacheKeyHmacKey = new byte[32];

  static {
    new SecureRandom().nextBytes(passwordCacheKeyHmacKey);
  }

  /**
   * the password part of the authentication cache key.  This used to be Morph.encrypt(password), which
   * only works while Morph writes the same output for the same input (format 1)
   * @param password
   * @return HMAC-SHA256 of the password with a random key for this JVM, base64
   */
  private static String passwordCacheKey(String password) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(passwordCacheKeyHmacKey, "HmacSHA256"));
      return Base64.getEncoder().encodeToString(mac.doFinal(password.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new RuntimeException("Error computing authentication cache key", e);
    }
  }

  /**
   * @param generatedHash hash of the salt and the password which was sent
   * @param storedEncryptedHash the_password from grouper_password, encrypted with Morph
   * @return true if the stored hash decrypts to the generated hash.  Decrypts and compares rather than
   * encrypting and comparing the ciphertext, since Morph format 2 encrypts the same value differently each time
   */
  private static boolean storedHashMatches(String generatedHash, String storedEncryptedHash) {
    String storedHash = null;
    try {
      storedHash = Morph.decrypt(storedEncryptedHash);
    } catch (RuntimeException re) {
      LOG.error("Cannot decrypt the stored password hash", re);
      return false;
    }
    return MessageDigest.isEqual(storedHash.getBytes(StandardCharsets.UTF_8), generatedHash.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * 
   * @return the cache
   */
  private static ExpirableCache<MultiKey, Boolean> authenticationCache(GrouperPassword.Application application) {

    GrouperUtil.assertion(application != null, "application cant be null");
    
    //  # if we should cache UI authns
    //  # {valueType: "boolean", required : true}
    //  grouper.authentication.UI.cache = false
    //
    //  # if we should cache WS authns
    //  # {valueType: "boolean", required : true}
    //  grouper.authentication.WS.cache = false
    //
    //  # {valueType: "integer", required: true}
    //  grouper.authentication.UI.cacheTimeMinutes = 2
    //
    //  # {valueType: "integer", required: true}
    //  grouper.authentication.WS.cacheTimeMinutes = 2
    ExpirableCache<MultiKey, Boolean> localAuthenticationCache = null;
    if (GrouperConfig.retrieveConfig().propertyValueBoolean("grouper.authentication." + application.name() + ".cache", true)) {
      localAuthenticationCache = authenticationCache.get(application);
      if (localAuthenticationCache == null) {
        localAuthenticationCache = new ExpirableCache<MultiKey, Boolean>(GrouperConfig.retrieveConfig().propertyValueInt(
            "grouper.authentication." + application.name() + ".cacheTimeMinutes", 2));
        authenticationCache.put(application, localAuthenticationCache);
      }
    }
    return localAuthenticationCache;
  }
  
  public boolean authenticate(final String authHeader, GrouperPassword.Application application, String requesterIpAddress) {
    
    if (StringUtils.isBlank(authHeader)) {
      return false;
    }
    
    long attemptMillis = System.currentTimeMillis();
    
    ExpirableCache<MultiKey, Boolean> authenticationCache = authenticationCache(application);
    
    GrouperPasswordRecentlyUsed grouperPasswordRecentlyUsed = new GrouperPasswordRecentlyUsed();
    grouperPasswordRecentlyUsed.setAttemptMillis(attemptMillis);
    grouperPasswordRecentlyUsed.setIpAddress(requesterIpAddress);
    
    try {
      StringTokenizer st = new StringTokenizer(authHeader);
      if (st.hasMoreTokens()) {
        String basic = st.nextToken();

        if (basic.equalsIgnoreCase("Basic")) {
          String credentials = new String(Base64.getDecoder().decode(st.nextToken()), "UTF-8");
          // last index of since the local entity might contain a colon
          int p = colonIndexOf(credentials);
          if (p != -1) {
            String user = credentials.substring(0, p).trim();
            String password = credentials.substring(p + 1).trim();
            
            user = unescapeColons(user);
            password = unescapeColons(password);

            if (StringUtils.isBlank(password)) {
              return false;
            }
            
            MultiKey cacheKey = null;
            
            if (authenticationCache != null) {
              
              cacheKey = new MultiKey(application, user, passwordCacheKey(password));
              Boolean result = authenticationCache.get(cacheKey);
              if (result != null && result) {
                
                MultiKey multiKey = new MultiKey(user, application.name());
                GrouperPassword grouperPassword = grouperPasswordCache.get(multiKey);
                if (grouperPassword != null) {
                  // a restricted row is read again so an edit to its expiration or networks (or a delete)
                  // applies right away, not when the row cache expires
                  if (GrouperPasswordCredentialPolicy.hasRestriction(grouperPassword)) {
                    grouperPassword = GrouperDAOFactory.getFactory().getGrouperPassword().findByUsernameApplication(user, application.name());
                    if (grouperPassword == null) {
                      return false;
                    }
                    grouperPasswordCache.put(multiKey, grouperPassword);
                  }
                  grouperPasswordRecentlyUsed.setGrouperPasswordId(grouperPassword.getId());
                  grouperPasswordRecentlyUsed.setStatus('S');
                } else {
                  grouperPassword = GrouperDAOFactory.getFactory().getGrouperPassword().findByUsernameApplication(user, application.name());
                  if (grouperPassword == null) {
                    return false;
                  }
                  
                  grouperPasswordCache.put(multiKey, grouperPassword);
                }
                
                // a cached password match must still pass the row's expiration and allowed networks
                // (same checks as the database path below); refused like a wrong password
                if (!GrouperPasswordCredentialPolicy.allowed(grouperPassword, requesterIpAddress)) {
                  grouperPasswordRecentlyUsed.setGrouperPasswordId(grouperPassword.getId());
                  grouperPasswordRecentlyUsed.setStatus('F');
                  return false;
                }
                
                return true;
              }
              
            }
            
            GrouperPassword grouperPassword = GrouperDAOFactory.getFactory().getGrouperPassword().findByUsernameApplication(user, application.name());
                
            boolean correctPassword = false;
            
            if (grouperPassword != null) {
              String generatedHash = grouperPassword.getEncryptionType().generateHash(grouperPassword.getTheSalt()+password);
              
              if (StringUtils.isBlank(grouperPassword.getThePassword())) {
                return false;
              }
              
              correctPassword = storedHashMatches(generatedHash, grouperPassword.getThePassword());
              
              // the right password is still refused (same result as a wrong password, recorded as a failed
              // attempt) when the row is expired or the request is not from one of its allowed networks,
              // like the JWT path in GrouperPublicPrivateKeyJwt.decode
              if (correctPassword && !GrouperPasswordCredentialPolicy.allowed(grouperPassword, requesterIpAddress)) {
                correctPassword = false;
              }
              
              if (correctPassword) {
                grouperPasswordRecentlyUsed.setGrouperPasswordId(grouperPassword.getId());
                grouperPasswordRecentlyUsed.setStatus('S');
              } else {
                grouperPasswordRecentlyUsed.setGrouperPasswordId(grouperPassword.getId());
                grouperPasswordRecentlyUsed.setStatus('F');
              }
              
            } else {
              String configKey = "grouperPasswordConfigOverride_" + application.name() + "_" + user+ "_pass";
              String configPassword = GrouperHibernateConfig.retrieveConfig().propertyValueString(configKey);
              // decrypts it if encrypted.  Null if there is none, or it is refused since it has no m2: or plain: prefix
              // and morphString key 1 is not in use
              configPassword = MorphStringPasswordOverride.retrievePassword(configKey, configPassword);

              if (StringUtils.isBlank(configPassword)) {
                return false;
              }
              
              correctPassword = StringUtils.equals(password, configPassword);
            }
            if (correctPassword && authenticationCache != null) {
              authenticationCache.put(cacheKey, true);
            }
            return correctPassword;

          }
        }
      }
    } catch (Exception e) {
      LOG.error("Error authenticating", e);
      grouperPasswordRecentlyUsed.setStatus('E');
      return false;
    } finally {
      if (StringUtils.isNotBlank(grouperPasswordRecentlyUsed.getGrouperPasswordId())) {
        GrouperDAOFactory.getFactory().getGrouperPasswordRecentlyUsed().saveOrUpdate(grouperPasswordRecentlyUsed);
      }
    }
    
    return false;
    
  }
  
  public void assignUserPassword(GrouperPasswordSave grouperPasswordSave) {
    grouperPasswordSave.save();
  }

  
}
