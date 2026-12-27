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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.apache.commons.io.IOUtils;

import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * GRP-7705: GrouperUploadedFile wraps the container's Part and gives the same file name commons-fileupload
 * FileItem.getName() gave.  No database needed.
 */
public class GrouperUploadedFileTest extends TestCase {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(GrouperUploadedFileTest.class);
  }

  /**
   * @param name
   */
  public GrouperUploadedFileTest(String name) {
    super(name);
  }

  /**
   * @param contentDisposition header as sent
   * @param containerFileName what the container returns from getSubmittedFileName()
   * @return GrouperUploadedFile.submittedFileName() of a part with that header
   */
  private static String fileName(String contentDisposition, String containerFileName) {
    return GrouperUploadedFile.submittedFileName(
        new GrouperUploadedFileFakePart("f", containerFileName, contentDisposition, "text/plain", new byte[0]));
  }

  /**
   * the file name comes from the Content-Disposition header, tokenized like commons-fileupload ParameterParser,
   * nothing unescaped, not from the container
   */
  public void testFileNameFromContentDisposition() {
    assertEquals("a.txt", fileName("form-data; name=\"f\"; filename=\"a.txt\"", "ignored"));
    assertEquals("a.txt", fileName("form-data; name=\"f\"; FILENAME=a.txt", "ignored"));
    assertEquals("a.txt", fileName("Form-Data; name=\"f\"; filename=\" a.txt \"", "ignored"));
    assertEquals("a.txt", fileName("attachment; filename=\"a.txt\"", "ignored"));
    assertEquals("/home/x/a.txt", fileName("form-data; name=\"f\"; filename=\"/home/x/a.txt\"", "ignored"));
    assertEquals("a;b.txt", fileName("form-data; name=\"f\"; filename=\"a;b.txt\"", "ignored"));
    // a backslash-escaped quote is kept as sent (Tomcat would give quo"te.csv)
    assertEquals("quo\\\"te.csv", fileName("form-data; name=\"f\"; filename=\"quo\\\"te.csv\"", "quo\"te.csv"));

    // a form field, or not form-data: not a file
    assertNull(fileName("form-data; name=\"f\"", null));
    assertNull(fileName("inline; filename=\"a.txt\"", null));
  }

  /**
   * Tomcat unescapes backslashes in the file name (C:\Users\x\a.csv becomes C:Usersxa.csv, C:\\ becomes C:\, and a
   * name ending in a backslash becomes null, i.e. a form field), commons-fileupload did not: keep the name as sent
   * (GRP-2836 basename handling, GshTemplateFileUpload.sanitizeFileName)
   */
  public void testFileNameKeepsBackslashes() {
    assertEquals("C:\\Users\\x\\a.csv", fileName("form-data; name=\"f\"; filename=\"C:\\Users\\x\\a.csv\"", "C:Usersxa.csv"));
    GrouperUploadedFileFakePart part = new GrouperUploadedFileFakePart("f", "C:Usersxa.csv",
        "form-data; name=\"f\"; filename=\"C:\\Users\\x\\a.csv\"", "text/plain", new byte[0]);
    assertEquals("C:\\Users\\x\\a.csv", new GrouperUploadedFile(part).getFileName());

    assertEquals("C:\\\\Users\\\\a.csv", fileName("form-data; name=\"f\"; filename=\"C:\\\\Users\\\\a.csv\"", "C:\\Users\\a.csv"));
    assertEquals("..\\..\\a.txt", fileName("form-data; name=\"f\"; filename=\"..\\..\\a.txt\"", "....a.txt"));
    assertEquals("still a file", "dir\\", fileName("form-data; name=\"f\"; filename=\"dir\\\"", null));
  }

  /**
   * a file input sent with no file chosen (filename="") is still a file with name "", like commons-fileupload: never
   * decided by size
   */
  public void testEmptyFileNameIsAFile() {
    assertEquals("", fileName("form-data; name=\"f\"; filename=\"\"", ""));
    assertEquals("", fileName("form-data; name=\"f\"; filename=", ""));
    assertEquals("", fileName("form-data; name=\"f\"; filename", ""));
    GrouperUploadedFileFakePart part = GrouperUploadedFileFakePart.file("f", "", new byte[0]);
    assertEquals("", new GrouperUploadedFile(part).getFileName());
    assertEquals(0, new GrouperUploadedFile(part).getSize());
  }

  /**
   * filename* (RFC 2231 / 5987) wins over filename, and is decoded
   */
  public void testFileNameStar() {
    String decoded = "r\u00e9sum\u00e9_\u6f22\u5b57.csv";
    String encoded = "UTF-8''r%C3%A9sum%C3%A9_%E6%BC%A2%E5%AD%97.csv";
    assertEquals(decoded, fileName("form-data; name=\"f\"; filename*=" + encoded, decoded));
    assertEquals(decoded, fileName("form-data; name=\"f\"; filename=\"fallback.csv\"; filename*=" + encoded, decoded));
    assertEquals(decoded, fileName("form-data; name=\"f\"; filename*=\"" + encoded + "\"; filename=\"fallback.csv\"", decoded));
    // no charset and language, or an unknown charset: as sent
    assertEquals("a.csv", fileName("form-data; name=\"f\"; filename*=a.csv", "a.csv"));
    assertEquals("nope''a.csv", fileName("form-data; name=\"f\"; filename*=nope''a.csv", "x"));
    assertEquals("", fileName("form-data; name=\"f\"; filename*=", ""));
  }

  /**
   * a MIME encoded word in filename (browsers do not send it) is decoded by the container, like commons-fileupload did
   */
  public void testFileNameEncodedWordFromContainer() {
    assertEquals("a.csv", fileName("form-data; name=\"f\"; filename=\"=?UTF-8?B?YS5jc3Y=?=\"", "a.csv"));
  }

  /**
   * a part without a Content-Disposition header (not from Tomcat) uses the container's file name
   */
  public void testNoHeaderUsesContainer() {
    assertEquals("a.csv", fileName(null, "a.csv"));
    assertNull(fileName(null, null));
  }

  /**
   * a part without a filename is a form field, a traversal name is returned as sent (GshTemplateFileUpload sanitizes it)
   */
  public void testFieldAndTraversalName() {
    assertNull(GrouperUploadedFile.submittedFileName(GrouperUploadedFileFakePart.field("f", new byte[0])));
    GrouperUploadedFileFakePart part = GrouperUploadedFileFakePart.file("f", "../a.txt", new byte[0]);
    assertEquals("../a.txt", new GrouperUploadedFile(part).getFileName());
  }

  /**
   * a NUL in the file name is refused, like commons-fileupload InvalidFileNameException
   */
  public void testFileNameWithNulRefused() {
    GrouperUploadedFileFakePart part = GrouperUploadedFileFakePart.file("f", "a\u0000.txt", new byte[0]);
    assertNotNull("still a file", GrouperUploadedFile.submittedFileName(part));
    try {
      new GrouperUploadedFile(part).getFileName();
      fail("should refuse");
    } catch (RuntimeException re) {
      assertEquals("Invalid file name: a\\0.txt", re.getMessage());
    }
  }

  /**
   * field name, size, content, write (always an absolute path), delete
   * @throws Exception
   */
  public void testDelegatesToPart() throws Exception {
    byte[] content = "some content".getBytes(StandardCharsets.UTF_8);
    GrouperUploadedFileFakePart part = GrouperUploadedFileFakePart.file("importCsvFile", "a.csv", content);
    GrouperUploadedFile uploadedFile = new GrouperUploadedFile(part);

    assertEquals("importCsvFile", uploadedFile.getFieldName());
    assertEquals(content.length, uploadedFile.getSize());
    InputStream inputStream = uploadedFile.getInputStream();
    try {
      assertEquals("some content", IOUtils.toString(inputStream, StandardCharsets.UTF_8));
    } finally {
      inputStream.close();
    }

    File directory = Files.createTempDirectory("grouperUploadedFileTest").toFile();
    File target = new File(directory, "a.csv");
    try {
      uploadedFile.write(target);
      assertEquals(target.getAbsolutePath(), part.getWrittenPaths().get(0));
      assertEquals("some content", new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8));
    } finally {
      target.delete();
      directory.delete();
    }

    // a relative file is made absolute against the working directory, not the multipart location
    File relative = new File("grouperUploadedFileTest" + System.nanoTime() + ".txt");
    try {
      uploadedFile.write(relative);
      assertEquals(relative.getAbsolutePath(), part.getWrittenPaths().get(1));
    } finally {
      relative.getAbsoluteFile().delete();
    }

    assertFalse(part.isDeleted());
    uploadedFile.delete();
    assertTrue(part.isDeleted());
  }
}
