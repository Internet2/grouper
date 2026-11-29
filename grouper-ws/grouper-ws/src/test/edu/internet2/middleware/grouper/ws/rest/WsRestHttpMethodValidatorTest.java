/*******************************************************************************
 * Copyright 2026 Internet2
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
package edu.internet2.middleware.grouper.ws.rest;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.HashMap;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;

import junit.framework.TestCase;
import junit.textui.TestRunner;
import edu.internet2.middleware.grouper.ws.rest.group.WsRestGroupSaveLiteRequest;
import edu.internet2.middleware.grouper.ws.rest.member.WsRestAddMemberLiteRequest;
import edu.internet2.middleware.grouper.ws.rest.member.WsRestAddMemberRequest;
import edu.internet2.middleware.grouper.ws.rest.member.WsRestDeleteMemberLiteRequest;
import edu.internet2.middleware.grouper.ws.rest.member.WsRestGetMembersLiteRequest;

/**
 * <pre>
 * Tests that a WS REST write (add member, delete member, save) sent with HTTP GET or HEAD is
 * refused unless ws.rest.allowWritesWithGet is true, and that reads and writes sent with
 * POST / PUT / DELETE still work (security advisory C1).
 *
 * Plain unit test on WsRestHttpMethodValidator, no database or servlet container needed.
 * Before the fix this does not compile (WsRestHttpMethodValidator does not exist).  The servlet
 * wiring (the call right before dispatch in GrouperRestServlet) is covered by reading and the
 * compile checks.
 * </pre>
 */
public class WsRestHttpMethodValidatorTest extends TestCase {

  /**
   * run from eclipse or the command line
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(WsRestHttpMethodValidatorTest.class);
  }

  /**
   * @param name
   */
  public WsRestHttpMethodValidatorTest(String name) {
    super(name);
  }

  /**
   * writes sent with GET or HEAD are refused by default, for put and delete type operations,
   * whether built from params (lite) or a body
   */
  public void testWriteWithGetRefused() {
    WsRequestBean[] writes = new WsRequestBean[] {new WsRestAddMemberLiteRequest(),
        new WsRestDeleteMemberLiteRequest(), new WsRestGroupSaveLiteRequest(), new WsRestAddMemberRequest()};
    for (WsRequestBean write : writes) {
      for (String httpMethod : new String[] {"GET", "get", "HEAD"}) {
        assertTrue(httpMethod + " " + write.getClass().getSimpleName(),
            WsRestHttpMethodValidator.isWriteWithGet(httpMethod, write));
        try {
          WsRestHttpMethodValidator.assertHttpMethodAllowed(httpMethod, write, false, "test.subject.0", "127.0.0.1");
          fail("should refuse " + httpMethod + " " + write.getClass().getSimpleName());
        } catch (GrouperRestInvalidRequest grir) {
          // the message names the operation and what to send instead
          assertTrue(grir.getMessage(), grir.getMessage().contains(write.getClass().getSimpleName()));
          assertTrue(grir.getMessage(), grir.getMessage().contains("POST"));
        }
      }
    }
  }

  /**
   * with the override on, a write with GET is allowed (logged at WARN, throttled)
   */
  public void testWriteWithGetAllowedByOverride() {
    // twice: the second one is throttled (no log), but must still be allowed
    for (int i = 0; i < 2; i++) {
      WsRestHttpMethodValidator.assertHttpMethodAllowed("GET", new WsRestAddMemberLiteRequest(), true,
          "test.subject.0", "127.0.0.1");
    }
  }

  /**
   * writes sent with POST, PUT or DELETE are not affected (no PUT/DELETE rule for params, see the
   * advisory C1 decisions): grouperClient always sends POST with a body
   */
  public void testWriteWithOtherMethodsAllowed() {
    for (String httpMethod : new String[] {"POST", "PUT", "DELETE"}) {
      assertFalse(WsRestHttpMethodValidator.isWriteWithGet(httpMethod, new WsRestAddMemberLiteRequest()));
      WsRestHttpMethodValidator.assertHttpMethodAllowed(httpMethod, new WsRestAddMemberLiteRequest(), false, null, null);
      WsRestHttpMethodValidator.assertHttpMethodAllowed(httpMethod, new WsRestDeleteMemberLiteRequest(), false, null, null);
      WsRestHttpMethodValidator.assertHttpMethodAllowed(httpMethod, new WsRestAddMemberRequest(), false, null, null);
    }
  }

  /**
   * reads with GET (and any other method) are not affected, and no request object means the
   * servlet dispatches on the real HTTP method, so nothing to check
   */
  public void testReadsAndNoObjectAllowed() {
    for (String httpMethod : new String[] {"GET", "HEAD", "POST", "PUT"}) {
      assertFalse(WsRestHttpMethodValidator.isWriteWithGet(httpMethod, new WsRestGetMembersLiteRequest()));
      WsRestHttpMethodValidator.assertHttpMethodAllowed(httpMethod, new WsRestGetMembersLiteRequest(), false, null, null);
      assertFalse(WsRestHttpMethodValidator.isWriteWithGet(httpMethod, null));
      WsRestHttpMethodValidator.assertHttpMethodAllowed(httpMethod, null, false, null, null);
    }
    assertFalse(WsRestHttpMethodValidator.isWriteWithGet(null, new WsRestAddMemberLiteRequest()));
  }

  /**
   * a fake servlet request (no mock library needed): attributes, X-Forwarded-For, remote address
   * and container principal, everything else returns null
   * @param attributes request attributes
   * @param xForwardedFor X-Forwarded-For header or null
   * @param remoteAddr remote address or null
   * @param principalName container principal name or null
   * @return the request
   */
  private static HttpServletRequest fakeRequest(final Map<String, Object> attributes,
      final String xForwardedFor, final String remoteAddr, final String principalName) {
    return (HttpServletRequest)Proxy.newProxyInstance(WsRestHttpMethodValidatorTest.class.getClassLoader(),
        new Class<?>[] {HttpServletRequest.class}, new InvocationHandler() {

          public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("getAttribute".equals(name)) {
              return attributes.get(args[0]);
            }
            if ("getHeader".equals(name)) {
              return "X-Forwarded-For".equalsIgnoreCase((String)args[0]) ? xForwardedFor : null;
            }
            if ("getRemoteAddr".equals(name)) {
              return remoteAddr;
            }
            if ("getMethod".equals(name)) {
              return "GET";
            }
            if ("getUserPrincipal".equals(name)) {
              if (principalName == null) {
                return null;
              }
              return new Principal() {

                public String getName() {
                  return principalName;
                }
              };
            }
            return null;
          }
        });
  }

  /**
   * the log names the user WS authenticated: REMOTE_USER (JWT, OIDC, basic), then grouperRemoteUser
   * (custom authentication class, e.g. kerberos, which does not set the container principal), then
   * the container principal.  Before the fix a custom auth caller logged as "wsUser: null"
   */
  public void testWsUser() {
    Map<String, Object> attributes = new HashMap<String, Object>();

    // nobody
    assertNull(WsRestHttpMethodValidator.wsUser(fakeRequest(attributes, null, "10.0.0.1", null)));

    // container auth
    assertEquals("containerUser", WsRestHttpMethodValidator.wsUser(fakeRequest(attributes, null, "10.0.0.1", "containerUser")));

    // custom authentication class, set by GrouperServiceJ2ee.doFilter, wins over the container principal
    attributes.put(WsRestHttpMethodValidator.GROUPER_REMOTE_USER_ATTRIBUTE, "someApp/sas.upenn.edu");
    assertEquals("someApp/sas.upenn.edu", WsRestHttpMethodValidator.wsUser(fakeRequest(attributes, null, "10.0.0.1", "containerUser")));
    assertEquals("someApp/sas.upenn.edu", WsRestHttpMethodValidator.wsUser(fakeRequest(attributes, null, "10.0.0.1", null)));

    // blank is ignored
    attributes.put("REMOTE_USER", " ");
    assertEquals("someApp/sas.upenn.edu", WsRestHttpMethodValidator.wsUser(fakeRequest(attributes, null, "10.0.0.1", null)));

    // token or grouper basic auth wins, like GrouperServiceJ2ee.retrieveSubjectLoggedInFromRequest
    attributes.put("REMOTE_USER", "jdbc::::test.subject.0");
    assertEquals("jdbc::::test.subject.0", WsRestHttpMethodValidator.wsUser(fakeRequest(attributes, null, "10.0.0.1", "containerUser")));
  }

  /**
   * the client IP is X-Forwarded-For (load balancer in front) like the remoteAddr in grouper_ws.log,
   * with the proxy address too when they differ.  Before the fix the load balancer IP was logged
   */
  public void testClientIp() {
    Map<String, Object> attributes = new HashMap<String, Object>();
    assertEquals("10.128.224.5", WsRestHttpMethodValidator.clientIp(fakeRequest(attributes, null, "10.128.224.5", null)));
    assertEquals("10.128.224.5", WsRestHttpMethodValidator.clientIp(fakeRequest(attributes, " ", "10.128.224.5", null)));
    assertEquals("130.91.210.231 (via proxy 10.128.224.5)",
        WsRestHttpMethodValidator.clientIp(fakeRequest(attributes, "130.91.210.231", "10.128.224.5", null)));
    // RemoteIpValve style: remote address is already the client
    assertEquals("130.91.210.231", WsRestHttpMethodValidator.clientIp(fakeRequest(attributes, "130.91.210.231", "130.91.210.231", null)));
    assertEquals("130.91.210.231", WsRestHttpMethodValidator.clientIp(fakeRequest(attributes, "130.91.210.231", null, null)));
    assertNull(WsRestHttpMethodValidator.clientIp(fakeRequest(attributes, null, null, null)));
  }

  /**
   * the allowed GET write WARN is throttled once per user and operation, so a second user of the
   * same operation is still logged
   */
  public void testWarnThrottlePerUser() {
    // unique keys so other tests (or a rerun in the same JVM) do not interfere
    String suffix = "|WsRestAddMemberLiteRequest|" + System.nanoTime();
    assertTrue(WsRestHttpMethodValidator.shouldWarn("userA" + suffix));
    assertFalse(WsRestHttpMethodValidator.shouldWarn("userA" + suffix));
    assertTrue(WsRestHttpMethodValidator.shouldWarn("userB" + suffix));
    assertFalse(WsRestHttpMethodValidator.shouldWarn("userB" + suffix));
  }

  /**
   * request values in the log line cannot forge extra log lines
   */
  public void testSanitizeForLog() {
    assertEquals("a_b_c", WsRestHttpMethodValidator.sanitizeForLog("a\nb\rc"));
    assertNull(WsRestHttpMethodValidator.sanitizeForLog(null));
    StringBuilder longValue = new StringBuilder();
    for (int i = 0; i < 500; i++) {
      longValue.append('x');
    }
    assertEquals(200, WsRestHttpMethodValidator.sanitizeForLog(longValue.toString()).length());
  }

}
