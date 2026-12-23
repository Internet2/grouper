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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.servlet.http.Part;

/**
 * <pre>
 * A file uploaded in a multipart request (a part that has a filename), from GrouperRequestWrapper.getParameterUploadedFile().
 * Wraps the servlet container's Part so UI code does not use the Servlet API (or a parser library) for uploads directly.
 *
 * The file name is what commons-fileupload 1.6.0 FileItem.getName() returned before GRP-7705, read from the part's
 * Content-Disposition header (see submittedFileName()), not from Part.getSubmittedFileName(): Tomcat treats a backslash
 * in the file name as an escape character, so a full Windows path (old IE sends C:\dir\file.txt) would lose its
 * separators (C:dirfile.txt) and Grouper's basename handling (GRP-2836) would not work.
 * </pre>
 */
public class GrouperUploadedFile {

  /** the part from the servlet container */
  private final Part part;

  /**
   * @param part a part that has a filename (see submittedFileName())
   */
  public GrouperUploadedFile(Part part) {
    this.part = part;
  }

  /**
   * @return the name of the form field the file was uploaded with
   */
  public String getFieldName() {
    return this.part.getName();
  }

  /**
   * file name the browser sent, may be a full path, may be empty.  Do not trust it: it comes from the client.
   * @return the file name, never null for an uploaded file
   * @throws RuntimeException if the file name has a NUL character (like commons-fileupload InvalidFileNameException)
   */
  public String getFileName() {
    String fileName = submittedFileName(this.part);
    if (fileName != null && fileName.indexOf('\u0000') >= 0) {
      throw new RuntimeException("Invalid file name: " + fileName.replace("\u0000", "\\0"));
    }
    return fileName;
  }

  /**
   * @return the content of the upload, caller closes it
   * @throws IOException
   */
  public InputStream getInputStream() throws IOException {
    return this.part.getInputStream();
  }

  /**
   * @return size of the upload in bytes
   */
  public long getSize() {
    return this.part.getSize();
  }

  /**
   * write (or move) the upload to this file.  Do not call it twice for the same upload.
   * @param file absolute or relative to the working directory
   * @throws IOException
   */
  public void write(File file) throws IOException {
    // Part.write() resolves a relative name against the multipart location, so always pass an absolute path
    this.part.write(file.getAbsolutePath());
  }

  /**
   * delete the container's temporary copy of the upload (the container also does this at the end of the request)
   * @throws IOException
   */
  public void delete() throws IOException {
    this.part.delete();
  }

  /**
   * <pre>
   * the filename the browser sent for a part, or null if the part is a form field.  A part is a file if and only if its
   * Content-Disposition has a filename (or filename*) parameter, even an empty one, like commons-fileupload.
   * From the Content-Disposition header, like commons-fileupload 1.6.0 FileUploadBase.getFileName():
   *   - only a form-data or attachment header has a file name,
   *   - filename* (RFC 2231 / 5987, charset'language'percent-encoded) wins,
   *   - else filename, surrounding quotes removed, backslashes kept as they are,
   *   - trimmed, and "" if the parameter has no value (filename="").
   * A filename with a MIME encoded word (=?charset?B?...?=, browsers do not send it) is left to the container, which
   * decodes it the same way commons-fileupload did.
   * </pre>
   * @param part
   * @return the file name or null
   */
  static String submittedFileName(Part part) {
    String contentDisposition = part.getHeader("Content-Disposition");
    if (contentDisposition == null) {
      // Tomcat always has the header, this is for a container that does not give part headers
      return part.getSubmittedFileName();
    }
    Map<String, String> parameters = contentDispositionParameters(contentDisposition);
    if (parameters.containsKey("filename*")) {
      String value = parameters.get("filename*");
      return value == null ? "" : decodeRfc2231(value).trim();
    }
    if (parameters.containsKey("filename")) {
      String value = parameters.get("filename");
      if (value == null) {
        return "";
      }
      if (value.contains("=?")) {
        return part.getSubmittedFileName();
      }
      return value.trim();
    }
    return null;
  }

  /**
   * parameters of a form-data or attachment Content-Disposition header, tokenized like commons-fileupload
   * ParameterParser: names trimmed and lower case, values trimmed with surrounding quotes removed, nothing unescaped,
   * null for a parameter without a value or with an empty value
   * @param contentDisposition header value
   * @return the parameters, empty if not form-data or attachment
   */
  static Map<String, String> contentDispositionParameters(String contentDisposition) {
    Map<String, String> parameters = new HashMap<String, String>();
    String contentDispositionLower = contentDisposition.toLowerCase(Locale.ROOT);
    if (!contentDispositionLower.startsWith("form-data") && !contentDispositionLower.startsWith("attachment")) {
      return parameters;
    }
    int length = contentDisposition.length();
    int pos = 0;
    while (pos < length) {

      // name, up to = or ;
      int nameStart = pos;
      while (pos < length && contentDisposition.charAt(pos) != '=' && contentDisposition.charAt(pos) != ';') {
        pos++;
      }
      String name = contentDisposition.substring(nameStart, pos).trim().toLowerCase(Locale.ROOT);

      // value, up to a ; that is not in quotes
      String value = null;
      if (pos < length && contentDisposition.charAt(pos) == '=') {
        pos++;
        int valueStart = pos;
        boolean quoted = false;
        boolean charEscaped = false;
        while (pos < length) {
          char theChar = contentDisposition.charAt(pos);
          if (!quoted && theChar == ';') {
            break;
          }
          if (!charEscaped && theChar == '"') {
            quoted = !quoted;
          }
          charEscaped = !charEscaped && theChar == '\\';
          pos++;
        }
        value = contentDisposition.substring(valueStart, pos).trim();
        if (value.length() >= 2 && value.charAt(0) == '"' && value.charAt(value.length() - 1) == '"') {
          value = value.substring(1, value.length() - 1);
        }
        if (value.length() == 0) {
          value = null;
        }
      }
      if (pos < length && contentDisposition.charAt(pos) == ';') {
        pos++;
      }
      if (name.length() > 0) {
        parameters.put(name, value);
      }
    }
    return parameters;
  }

  /**
   * decode an RFC 2231 / 5987 value (charset'language'percent-encoded), like commons-fileupload RFC2231Utility:
   * returned as is if it has no charset and language, or the charset is not known
   * @param value e.g. UTF-8''r%C3%A9sum%C3%A9.csv
   * @return the decoded value
   */
  static String decodeRfc2231(String value) {
    int charsetEnd = value.indexOf('\'');
    if (charsetEnd == -1) {
      return value;
    }
    int languageEnd = value.indexOf('\'', charsetEnd + 1);
    if (languageEnd == -1) {
      return value;
    }
    String charset = value.substring(0, charsetEnd);
    String encoded = value.substring(languageEnd + 1);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream(encoded.length());
    int i = 0;
    while (i < encoded.length()) {
      char theChar = encoded.charAt(i);
      i++;
      if (theChar == '%') {
        if (i > encoded.length() - 2) {
          // unterminated sequence
          break;
        }
        int high = Character.digit(encoded.charAt(i), 16);
        int low = Character.digit(encoded.charAt(i + 1), 16);
        i += 2;
        bytes.write(((high < 0 ? 0 : high) << 4) | (low < 0 ? 0 : low));
      } else {
        bytes.write((byte)theChar);
      }
    }
    try {
      return bytes.toString(charset);
    } catch (UnsupportedEncodingException uee) {
      // same as commons-fileupload: keep the original value
      return value;
    }
  }
}
