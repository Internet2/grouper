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
package edu.internet2.middleware.grouper.util.rijndael;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Crypto;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * A standalone grouperClient which has encrypt.key in grouper.client.properties and no morphString.properties.  The
 * tests' own classpath has a morphString.properties, so the client is loaded again in a class loader which hides it
 */
public class MorphStandaloneClientTest extends TestCase {

  /** key in grouper.client.properties */
  private static final String CLIENT_KEY = "h4Tz9QmX2wLc7RvB";

  /** the file the client does not have */
  private static final String MORPH_STRING_PROPERTIES = "morphString.properties";

  /** folder with grouper.client.properties and the pass file */
  private File folder = null;

  /** loads grouperClient without morphString.properties */
  private StandaloneClientClassLoader classLoader = null;

  /**
   * @param name
   */
  public MorphStandaloneClientTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MorphStandaloneClientTest("testPassFile"));
  }

  /**
   * class loader with only the grouperClient classes and jars, which cannot find morphString.properties
   */
  private static class StandaloneClientClassLoader extends URLClassLoader {

    /**
     * @param urls
     */
    private StandaloneClientClassLoader(URL[] urls) {
      // the parent only has the JDK
      super(urls, ClassLoader.getSystemClassLoader().getParent());
    }

    @Override
    public URL getResource(String name) {
      return MORPH_STRING_PROPERTIES.equals(name) ? null : super.getResource(name);
    }

    @Override
    public Enumeration<URL> getResources(String name) throws IOException {
      return MORPH_STRING_PROPERTIES.equals(name) ? Collections.<URL>emptyEnumeration() : super.getResources(name);
    }
  }

  /**
   * @see junit.framework.TestCase#setUp()
   */
  @Override
  protected void setUp() throws Exception {
    super.setUp();
    this.folder = File.createTempFile("morphStandaloneClient", "");
    assertTrue(this.folder.delete());
    assertTrue(this.folder.mkdir());
    GrouperClientUtils.saveStringIntoFile(new File(this.folder, "grouper.client.properties"),
        "encrypt.key = " + CLIENT_KEY + "\n");

    List<URL> urls = new ArrayList<URL>();
    // first, so it is used instead of another grouper.client.properties
    urls.add(this.folder.toURI().toURL());
    urls.add(GrouperClientUtils.class.getProtectionDomain().getCodeSource().getLocation());
    for (String path : System.getProperty("java.class.path").split(File.pathSeparator)) {
      if (path.endsWith(".jar")) {
        urls.add(new File(path).toURI().toURL());
      }
    }
    this.classLoader = new StandaloneClientClassLoader(urls.toArray(new URL[0]));
  }

  /**
   * @see junit.framework.TestCase#tearDown()
   */
  @Override
  protected void tearDown() throws Exception {
    if (this.classLoader != null) {
      this.classLoader.close();
    }
    if (this.folder != null) {
      for (File file : GrouperClientUtils.nonNull(this.folder.listFiles(), File.class)) {
        file.delete();
      }
      this.folder.delete();
    }
    super.tearDown();
  }

  /**
   * a pass file which was encrypted with the key in grouper.client.properties is read, more than once in the same
   * JVM (the keys are cached after the first time)
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testPassFile() throws Exception {
    File passFile = new File(this.folder, "ws.pass");
    GrouperClientUtils.saveStringIntoFile(passFile, new Crypto(CLIENT_KEY).encrypt("wsPass3"));

    Class<?> clientUtilsClass = this.classLoader.loadClass(GrouperClientUtils.class.getName());
    assertNotSame(GrouperClientUtils.class, clientUtilsClass);

    for (int i = 0; i < 3; i++) {
      Object pass = clientUtilsClass.getMethod("decryptFromFileIfFileExists", String.class, StringBuilder.class)
          .invoke(null, passFile.getAbsolutePath(), null);
      assertEquals("time " + i, "wsPass3", pass);
    }
  }

  /**
   * GrouperClient --operation=encryptPassword uses the key in grouper.client.properties when it gets this exception,
   * so it must be the same type each time
   * @throws Exception
   */
  public void testNotConfiguredEachTime() throws Exception {
    Class<?> morphKeysClass = this.classLoader.loadClass("edu.internet2.middleware.morphString.MorphKeys");

    for (int i = 0; i < 3; i++) {
      try {
        morphKeysClass.getMethod("retrieve").invoke(null);
        fail("expected no keys");
      } catch (InvocationTargetException ite) {
        assertEquals("time " + i, "edu.internet2.middleware.morphString.MorphKeys$MorphKeysNotConfiguredException",
            ite.getCause().getClass().getName());
      }
    }
  }

}
