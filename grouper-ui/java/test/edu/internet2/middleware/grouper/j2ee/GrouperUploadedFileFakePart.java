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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import javax.servlet.http.Part;

/**
 * a multipart Part held in memory, for tests of GrouperUploadedFile, GrouperRequestWrapper and the upload callers
 * without a servlet container.  Not a test itself.
 */
public class GrouperUploadedFileFakePart implements Part {

  /** field name */
  private final String name;

  /** what the container returns from getSubmittedFileName(), null for a form field */
  private final String submittedFileName;

  /** Content-Disposition header as sent */
  private final String contentDisposition;

  /** content type of the part, may be null */
  private final String contentType;

  /** content */
  private final byte[] content;

  /** absolute paths write() was called with */
  private final List<String> writtenPaths = new ArrayList<String>();

  /** if delete() was called */
  private boolean deleted = false;

  /**
   * @param name field name
   * @param submittedFileName what the container returns from getSubmittedFileName(), null for a form field
   * @param contentDisposition header as sent
   * @param contentType may be null
   * @param content bytes
   */
  public GrouperUploadedFileFakePart(String name, String submittedFileName, String contentDisposition, String contentType, byte[] content) {
    this.name = name;
    this.submittedFileName = submittedFileName;
    this.contentDisposition = contentDisposition;
    this.contentType = contentType;
    this.content = content;
  }

  /**
   * a file part whose name has no backslash (the container returns it as sent)
   * @param name field name
   * @param fileName file name the browser sent
   * @param content bytes
   * @return the part
   */
  public static GrouperUploadedFileFakePart file(String name, String fileName, byte[] content) {
    return new GrouperUploadedFileFakePart(name, fileName, "form-data; name=\"" + name + "\"; filename=\"" + fileName + "\"",
        "text/plain", content);
  }

  /**
   * a form field part, no content type (what browsers send)
   * @param name field name
   * @param content bytes
   * @return the part
   */
  public static GrouperUploadedFileFakePart field(String name, byte[] content) {
    return new GrouperUploadedFileFakePart(name, null, "form-data; name=\"" + name + "\"", null, content);
  }

  @Override
  public InputStream getInputStream() throws IOException {
    return new ByteArrayInputStream(this.content);
  }

  @Override
  public String getContentType() {
    return this.contentType;
  }

  @Override
  public String getName() {
    return this.name;
  }

  @Override
  public String getSubmittedFileName() {
    return this.submittedFileName;
  }

  @Override
  public long getSize() {
    return this.content.length;
  }

  /**
   * writes the content to the path (the container would move its temp file there)
   */
  @Override
  public void write(String fileName) throws IOException {
    this.writtenPaths.add(fileName);
    Files.write(Paths.get(fileName), this.content);
  }

  @Override
  public void delete() throws IOException {
    this.deleted = true;
  }

  @Override
  public String getHeader(String headerName) {
    if ("Content-Disposition".equalsIgnoreCase(headerName)) {
      return this.contentDisposition;
    }
    if ("Content-Type".equalsIgnoreCase(headerName)) {
      return this.contentType;
    }
    return null;
  }

  @Override
  public Collection<String> getHeaders(String headerName) {
    String value = this.getHeader(headerName);
    if (value == null) {
      return Collections.emptyList();
    }
    return Collections.singletonList(value);
  }

  @Override
  public Collection<String> getHeaderNames() {
    List<String> headerNames = new ArrayList<String>();
    headerNames.add("Content-Disposition");
    if (this.contentType != null) {
      headerNames.add("Content-Type");
    }
    return headerNames;
  }

  /**
   * @return the paths write() was called with
   */
  public List<String> getWrittenPaths() {
    return this.writtenPaths;
  }

  /**
   * @return if delete() was called
   */
  public boolean isDeleted() {
    return this.deleted;
  }
}
