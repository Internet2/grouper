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

import java.io.File;

import javax.servlet.MultipartConfigElement;

import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.internal.util.GrouperUuid;
import edu.internet2.middleware.grouper.ui.util.GrouperUiConfigInApi;
import junit.textui.TestRunner;

/**
 * GRP-7705: the UI servlet's multipart config (the container parses uploads now) comes from the same
 * grouper-ui.properties keys commons-fileupload used: file.upload.max.bytes and file.upload.temp.dir.
 */
public class CommonServletContainerInitializerMultipartTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(CommonServletContainerInitializerMultipartTest.class);
  }

  /** */
  public CommonServletContainerInitializerMultipartTest() {
    super();
  }

  /**
   * @param name
   */
  public CommonServletContainerInitializerMultipartTest(String name) {
    super(name);
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    GrouperUiConfigInApi.retrieveConfig().propertiesOverrideMap().remove("file.upload.max.bytes");
    GrouperUiConfigInApi.retrieveConfig().propertiesOverrideMap().remove("file.upload.temp.dir");
    super.tearDown();
  }

  /**
   * defaults: 10000000 bytes per request, no limit per file, 100000 bytes in memory, java.io.tmpdir
   */
  public void testDefaults() {
    GrouperUiConfigInApi.retrieveConfig().propertiesOverrideMap().put("file.upload.max.bytes", "");
    GrouperUiConfigInApi.retrieveConfig().propertiesOverrideMap().put("file.upload.temp.dir", "");

    MultipartConfigElement multipartConfigElement = CommonServletContainerInitializer.uiServletMultipartConfigElement();

    assertEquals(10000000L, multipartConfigElement.getMaxRequestSize());
    assertEquals(-1L, multipartConfigElement.getMaxFileSize());
    assertEquals(100000, multipartConfigElement.getFileSizeThreshold());
    assertEquals(new File(System.getProperty("java.io.tmpdir")).getAbsolutePath(), multipartConfigElement.getLocation());
  }

  /**
   * configured: the max bytes, and the temp dir as an absolute path that is created if missing
   */
  public void testConfigured() {
    File tempDir = new File(System.getProperty("java.io.tmpdir"), "grouperUploadTempDirTest" + GrouperUuid.getUuid());
    assertFalse(tempDir.exists());
    GrouperUiConfigInApi.retrieveConfig().propertiesOverrideMap().put("file.upload.max.bytes", "12345");
    GrouperUiConfigInApi.retrieveConfig().propertiesOverrideMap().put("file.upload.temp.dir", tempDir.getAbsolutePath());
    try {
      MultipartConfigElement multipartConfigElement = CommonServletContainerInitializer.uiServletMultipartConfigElement();

      assertEquals(12345L, multipartConfigElement.getMaxRequestSize());
      assertEquals(-1L, multipartConfigElement.getMaxFileSize());
      assertEquals(tempDir.getAbsolutePath(), multipartConfigElement.getLocation());
      assertTrue("created, Tomcat does not create it", tempDir.isDirectory());
    } finally {
      tempDir.delete();
    }
  }
}
