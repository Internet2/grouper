/**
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
 */
package edu.internet2.middleware.grouper.j2ee;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.Part;

import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * GRP-7705: GrouperRequestWrapper reads multipart requests from the container's parts (getParts()) instead of
 * commons-fileupload, with the same parameter semantics: only the multipart items (not the query string), form
 * fields as lists of strings, files as GrouperUploadedFile.  No servlet container needed, but it needs the test
 * database: loading GrouperRequestWrapper reads the Grouper configuration, which includes configuration stored in the
 * database.
 */
public class GrouperRequestWrapperMultipartTest extends TestCase {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(GrouperRequestWrapperMultipartTest.class);
  }

  /**
   * @param name
   */
  public GrouperRequestWrapperMultipartTest(String name) {
    super(name);
  }

  /** a non-ASCII value, the way a browser sends it (UTF-8, no charset on the part) */
  private static final String NON_ASCII = "Jos\u00e9 M\u00fcller";

  /**
   * @return what the wrapper gives for NON_ASCII sent without a part charset in a UTF-8 request: the value intact
   * (commons-fileupload gave it garbled, decoded as ISO-8859-1)
   */
  private static String nonAsciiReceived() {
    return NON_ASCII;
  }

  /**
   * a POST with a multipart/ content type, like commons-fileupload ServletFileUpload.isMultipartContent()
   */
  public void testIsMultipartContent() {
    assertTrue(GrouperRequestWrapper.isMultipartContent(fakeRequest("POST", "multipart/form-data; boundary=abc", null, null)));
    assertTrue(GrouperRequestWrapper.isMultipartContent(fakeRequest("post", "Multipart/Mixed; boundary=abc", null, null)));
    assertFalse(GrouperRequestWrapper.isMultipartContent(fakeRequest("GET", "multipart/form-data; boundary=abc", null, null)));
    assertFalse(GrouperRequestWrapper.isMultipartContent(fakeRequest("POST", "application/x-www-form-urlencoded", null, null)));
    assertFalse(GrouperRequestWrapper.isMultipartContent(fakeRequest("POST", null, null, null)));
  }

  /**
   * fields are lists of their values in request order, files are uploaded files
   */
  public void testMultipartParameterMap() {
    List<Part> parts = new ArrayList<Part>();
    parts.add(GrouperUploadedFileFakePart.field("multi", "1".getBytes(StandardCharsets.UTF_8)));
    parts.add(GrouperUploadedFileFakePart.field("text", NON_ASCII.getBytes(StandardCharsets.UTF_8)));
    parts.add(GrouperUploadedFileFakePart.field("multi", "2".getBytes(StandardCharsets.UTF_8)));
    parts.add(GrouperUploadedFileFakePart.file("upload", "a.csv", "x".getBytes(StandardCharsets.UTF_8)));

    Map<String, Object> parameterMap = GrouperRequestWrapper.multipartParameterMap(parts, "UTF-8");

    assertEquals(3, parameterMap.size());
    assertEquals(Arrays.asList("1", "2"), parameterMap.get("multi"));
    assertEquals(Arrays.asList(nonAsciiReceived()), parameterMap.get("text"));
    assertTrue(parameterMap.get("upload") instanceof GrouperUploadedFile);
    assertEquals("a.csv", ((GrouperUploadedFile)parameterMap.get("upload")).getFileName());
  }

  /**
   * a field after a file with the same name fails, like before
   */
  public void testFieldAfterFileWithSameNameFails() {
    List<Part> parts = new ArrayList<Part>();
    parts.add(GrouperUploadedFileFakePart.file("same", "a.csv", new byte[0]));
    parts.add(GrouperUploadedFileFakePart.field("same", new byte[0]));
    try {
      GrouperRequestWrapper.multipartParameterMap(parts, "UTF-8");
      fail("should fail");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().startsWith("Why is this not a list???"));
    }
  }

  /**
   * <pre>
   * the charset of the part if it has one, else the request character encoding (UTF-8 from GrouperUiFilter), else
   * ISO-8859-1.  commons-fileupload used ISO-8859-1 for a part without a charset (non-ASCII came out garbled), the
   * request encoding is what Tomcat uses for its own parameter map.
   * </pre>
   */
  public void testMultipartFieldValueCharset() {
    byte[] utf8 = NON_ASCII.getBytes(StandardCharsets.UTF_8);
    assertEquals(nonAsciiReceived(), GrouperRequestWrapper.multipartFieldValue(GrouperUploadedFileFakePart.field("f", utf8), "UTF-8"));
    assertEquals(new String(utf8, StandardCharsets.ISO_8859_1),
        GrouperRequestWrapper.multipartFieldValue(GrouperUploadedFileFakePart.field("f", utf8), null));

    byte[] latin1 = NON_ASCII.getBytes(StandardCharsets.ISO_8859_1);
    Part latin1Part = new GrouperUploadedFileFakePart("f", null, "form-data; name=\"f\"", "text/plain; charset=\"ISO-8859-1\"", latin1);
    assertEquals(NON_ASCII, GrouperRequestWrapper.multipartFieldValue(latin1Part, "UTF-8"));

    Part unknownCharsetPart = new GrouperUploadedFileFakePart("f", null, "form-data; name=\"f\"", "text/plain; charset=nope", latin1);
    assertEquals("", GrouperRequestWrapper.multipartFieldValue(unknownCharsetPart, "UTF-8"));

    assertEquals("UTF-8", GrouperRequestWrapper.contentTypeCharset("text/plain;Charset=UTF-8"));
    assertNull(GrouperRequestWrapper.contentTypeCharset("text/plain"));
    assertNull(GrouperRequestWrapper.contentTypeCharset(null));
  }

  /**
   * the wrapper answers parameters of a multipart request from the parts only: not the query string
   */
  public void testWrapperUsesOnlyMultipartItems() {
    List<Part> parts = new ArrayList<Part>();
    parts.add(GrouperUploadedFileFakePart.field("multi", "1".getBytes(StandardCharsets.UTF_8)));
    parts.add(GrouperUploadedFileFakePart.field("multi", "2".getBytes(StandardCharsets.UTF_8)));
    parts.add(GrouperUploadedFileFakePart.field("text", NON_ASCII.getBytes(StandardCharsets.UTF_8)));
    parts.add(GrouperUploadedFileFakePart.file("upload", "a.csv", "x".getBytes(StandardCharsets.UTF_8)));

    Map<String, String> queryString = new HashMap<String, String>();
    queryString.put("fromQueryString", "q");

    GrouperRequestWrapper wrapper = new GrouperRequestWrapper(
        fakeRequest("POST", "multipart/form-data; boundary=abc", parts, queryString));
    wrapper.initMultipart();

    assertTrue(wrapper.isMultipart());
    assertEquals(nonAsciiReceived(), wrapper.getParameter("text"));
    assertTrue(Arrays.equals(new String[] {"1", "2"}, wrapper.getParameterValues("multi")));
    assertNull("query string is not used for multipart", wrapper.getParameter("fromQueryString"));
    assertNull("a file is not a string param", wrapper.getParameter("upload"));
    assertNull(wrapper.getParameter("missing"));
    assertNull(wrapper.getParameterUploadedFile("text"));
    assertNull(wrapper.getParameterUploadedFile("missing"));
    assertEquals("a.csv", wrapper.getParameterUploadedFile("upload").getFileName());

    Set<String> names = new HashSet<String>();
    Enumeration<?> parameterNames = wrapper.getParameterNames();
    while (parameterNames.hasMoreElements()) {
      names.add((String)parameterNames.nextElement());
    }
    assertEquals(new HashSet<String>(Arrays.asList("multi", "text", "upload")), names);

    try {
      wrapper.getParameter("multi");
      fail("a multi-list is not a single param");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().startsWith("This is a multi-list"));
    }
  }

  /**
   * a request that is not multipart does not read parts
   */
  public void testWrapperNotMultipart() {
    Map<String, String> params = new HashMap<String, String>();
    params.put("a", "b");
    GrouperRequestWrapper wrapper = new GrouperRequestWrapper(fakeRequest("POST", "application/x-www-form-urlencoded", null, params));
    wrapper.initMultipart();
    assertFalse(wrapper.isMultipart());
    assertEquals("b", wrapper.getParameter("a"));
  }

  /**
   * a parse error (e.g. over file.upload.max.bytes) is an error with the message of the parser, like before
   */
  public void testParseErrorMessage() {
    // what Tomcat throws from getParts() when the request is over the multipart config maxRequestSize
    String sizeMessage = "the request was rejected because its size (20000) exceeds the configured maximum (10000)";
    RuntimeException sizeException = new IllegalStateException(new Exception(sizeMessage));
    GrouperRequestWrapper wrapper = new GrouperRequestWrapper(fakeRequest("POST", "multipart/form-data; boundary=abc", sizeException, null));
    try {
      wrapper.initMultipart();
      fail("should fail");
    } catch (RuntimeException re) {
      assertEquals("Error uploading files or params: " + sizeMessage, re.getMessage());
      assertSame(sizeException, re.getCause());
    }

    // what Tomcat throws when the servlet has no multipart config
    String noConfigMessage = "Unable to process parts as no multi-part configuration has been provided";
    wrapper = new GrouperRequestWrapper(fakeRequest("POST", "multipart/form-data; boundary=abc", new IllegalStateException(noConfigMessage), null));
    try {
      wrapper.initMultipart();
      fail("should fail");
    } catch (RuntimeException re) {
      assertEquals("Error uploading files or params: " + noConfigMessage, re.getMessage());
    }
  }

  /**
   * @param method
   * @param contentType
   * @param partsOrException a Collection of parts for getParts(), or a RuntimeException it throws
   * @param params for getParameter, may be null
   * @return the request
   */
  private static HttpServletRequest fakeRequest(final String method, final String contentType,
      final Object partsOrException, final Map<String, String> params) {
    InvocationHandler handler = new InvocationHandler() {

      @Override
      public Object invoke(Object proxy, Method theMethod, Object[] args) throws Throwable {
        String methodName = theMethod.getName();
        if ("getMethod".equals(methodName)) {
          return method;
        }
        if ("getContentType".equals(methodName)) {
          return contentType;
        }
        if ("getCharacterEncoding".equals(methodName)) {
          return "UTF-8";
        }
        if ("getParts".equals(methodName)) {
          if (partsOrException instanceof RuntimeException) {
            throw (RuntimeException)partsOrException;
          }
          return (Collection<?>)partsOrException;
        }
        if ("getParameter".equals(methodName)) {
          return params == null ? null : params.get((String)args[0]);
        }
        if ("hashCode".equals(methodName)) {
          return System.identityHashCode(proxy);
        }
        if ("equals".equals(methodName)) {
          return proxy == args[0];
        }
        if ("toString".equals(methodName)) {
          return "fakeRequest";
        }
        // not used by these tests
        return null;
      }
    };
    return (HttpServletRequest)Proxy.newProxyInstance(GrouperRequestWrapperMultipartTest.class.getClassLoader(),
        new Class[] {HttpServletRequest.class}, handler);
  }
}
