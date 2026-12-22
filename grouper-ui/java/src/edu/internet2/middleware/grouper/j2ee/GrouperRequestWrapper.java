/*******************************************************************************
 * Copyright 2012 Internet2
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
/*
 * @author mchyzer
 * $Id: GrouperRequestWrapper.java,v 1.5 2009-10-16 12:16:32 isgwb Exp $
 */
package edu.internet2.middleware.grouper.j2ee;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletRequestWrapper;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import edu.internet2.middleware.grouper.grouperUi.beans.SessionContainer;
import edu.internet2.middleware.grouper.ui.GrouperUiFilter;
import edu.internet2.middleware.grouper.ui.SessionInitialiser;
import edu.internet2.middleware.grouper.ui.util.GrouperUiConfig;
import edu.internet2.middleware.grouper.ui.util.MapWrapper;
import edu.internet2.middleware.grouper.util.GrouperUtil;


/**
 * wrap request so we can customize
 */
public class GrouperRequestWrapper extends HttpServletRequestWrapper {

  /**
   * get the grouper request wrapper
   * @return
   */
  public static GrouperRequestWrapper retrieveGrouperRequestWrapper(ServletRequest servletRequest) {
    
    if (servletRequest instanceof GrouperRequestWrapper) {
      return (GrouperRequestWrapper)servletRequest;
    }
    
    HttpServletRequest httpServletRequest2 = GrouperUiFilter.retrieveHttpServletRequest();
    if (httpServletRequest2 instanceof GrouperRequestWrapper) {
      return (GrouperRequestWrapper)httpServletRequest2;
    }

    throw new RuntimeException("Cannot find GrouperRequestWrapper from " 
        + (servletRequest == null ? null : servletRequest.getClass().getName())
        + ", " + (httpServletRequest2 == null ? null : httpServletRequest2.getClass().getName()));

  }
  
  /**
   * 
   */
  @Override
  public String getRemoteAddr() {
    String forwardedFor = GrouperUiConfig.retrieveConfig().propertyValueString("grouperUi.reverseProxyForwardedForHeader");
    if (!StringUtils.isBlank(forwardedFor)) {
      String header = this.getHeader(forwardedFor);
      if (!StringUtils.isBlank(header)) {
        return header;
      }
    }
    return super.getRemoteAddr();
  }


  /** keep a reference to this */
  HttpServletRequest wrapped = null;
  
  /** wrapper around session */
  private GrouperSessionWrapper grouperSessionWrapper = null;
  
  /** if this is a multipart form which accesses parameters differently */
  boolean multipart;
  
  /**
   * if is multipart request
   * @return
   */
  public boolean isMultipart() {
    return this.multipart;
  }
  
    /**
   * @see javax.servlet.ServletRequestWrapper#getAttribute(java.lang.String)
   */
  @Override
  public Object getAttribute(String name) {
    return super.getAttribute(name);
  }

  /**
   * get a param from file request as an uploaded file
   * @param name
   * @return the uploaded file or null if there is no file with that name
   */
  public GrouperUploadedFile getParameterUploadedFile(String name) {
    Object object = this.parameterMap.get(name);
    if (object instanceof GrouperUploadedFile) {
      return (GrouperUploadedFile)object;
    }
    // sometimes this is an arraylist for some reason
    return null;
  }
  
  
  /**
   * <pre>
   * problem with tomcat and request wrappers, so stash this and
   * get back later:
   * http://brian.pontarelli.com/2008/01/16/httpservletrequestwrapper-tomcat-and-forwards/
   * </pre>
   */
  private StringBuffer requestURL = null;
  
  /** map of multipart mime data.  From String of the name submitted to either a GrouperUploadedFile or a List<String> of data */
  private java.util.Map<String,Object> parameterMap;

  /** logger */
  private static final Log LOG = edu.internet2.middleware.grouper.util.GrouperUtil.getLog(GrouperUiRestServlet.class);

  /**
   * @param request
   */
  public GrouperRequestWrapper(HttpServletRequest request) {
    super(request);
    this.wrapped = request;
  }

  /**
   * init
   */
  public void init() {
    this.requestURL = super.getRequestURL();
    this.initMultipart();

    SessionContainer sessionContainer = null;
    try {
      sessionContainer = SessionContainer.retrieveFromSession();
      if (!sessionContainer.isInitted()) {
        SessionInitialiser.init(this);
      }
    } finally {
      if (sessionContainer != null) {
        sessionContainer.setInitted(true);
      }
    }    
  }
  
  /**
   * 
   * @see javax.servlet.http.HttpServletRequestWrapper#getSession()
   */
  @Override
  public HttpSession getSession() {
    HttpSession session = super.getSession();
    
    if (this.grouperSessionWrapper == null 
        || this.grouperSessionWrapper.getHttpSession() != session) {
      this.grouperSessionWrapper = new GrouperSessionWrapper(session);
    }
    
    return this.grouperSessionWrapper;
  }

  /**
   * 
   * @see javax.servlet.http.HttpServletRequestWrapper#getSession(boolean)
   */
  @Override
  public HttpSession getSession(boolean create) {
    HttpSession session = super.getSession(create);
    
    if (session != null) {
    if (this.grouperSessionWrapper == null 
        || this.grouperSessionWrapper.getHttpSession() != session) {
      this.grouperSessionWrapper = new GrouperSessionWrapper(session);
      }
    }
    
    return this.grouperSessionWrapper;
  }
  /**
   * <pre>
   * problem with tomcat and request wrappers, so stash this and
   * get back later:
   * http://brian.pontarelli.com/2008/01/16/httpservletrequestwrapper-tomcat-and-forwards/
   * </pre>
   * @see javax.servlet.http.HttpServletRequestWrapper#getRequestURL()
   */
  @Override
  public StringBuffer getRequestURL() {
    return this.requestURL;
  }

  /**
   * see if this is a multipart request and if so read its parts into the parameter map
   */
  void initMultipart() {
    this.multipart = isMultipartContent(this);

    if (this.multipart) {
      this.initMultipartMap();
    }
  }

  /**
   * same test as commons-fileupload ServletFileUpload.isMultipartContent(): a POST with a multipart/ content type
   * @param request
   * @return true if multipart
   */
  static boolean isMultipartContent(HttpServletRequest request) {
    if (!"POST".equalsIgnoreCase(request.getMethod())) {
      return false;
    }
    String contentType = request.getContentType();
    return contentType != null && contentType.toLowerCase(Locale.ENGLISH).startsWith("multipart/");
  }

  /**
   * make sure the multipart mime map is initted (if so, dont do it again).
   * The container parses the request (size limits and temp dir are the multipart config of the servlet,
   * see CommonServletContainerInitializer)
   */
  private synchronized void initMultipartMap() {
    //if initted, dont worry about it
    if (this.parameterMap != null) {
      return;
    }

    Collection<Part> parts = null;
    try {
      parts = this.getParts();
    } catch (IOException ioe) {
      throw new RuntimeException("Error uploading files or params: " + uploadErrorMessage(ioe), ioe);
    } catch (ServletException se) {
      throw new RuntimeException("Error uploading files or params: " + uploadErrorMessage(se), se);
    } catch (IllegalStateException ise) {
      // e.g. over file.upload.max.bytes, or the servlet has no multipart config
      throw new RuntimeException("Error uploading files or params: " + uploadErrorMessage(ise), ise);
    }

    this.parameterMap = multipartParameterMap(parts, this.getCharacterEncoding());
  }

  /**
   * Tomcat wraps the parser exception (e.g. the size limit) in an IllegalStateException or ServletException whose
   * message is the class name and message of the cause, so use the message of the cause like before GRP-7705
   * @param exception from getParts()
   * @return the message
   */
  private static String uploadErrorMessage(Exception exception) {
    if (!(exception instanceof IOException) && exception.getCause() != null) {
      return exception.getCause().getMessage();
    }
    return exception.getMessage();
  }

  /**
   * <pre>
   * the parameter map of a multipart request: form field name to List&lt;String&gt; of its values (in request order),
   * file field name to GrouperUploadedFile (last one wins).  A part is a file if it has a filename, even an empty one.
   * The query string is not in here.
   * </pre>
   * @param parts from the container
   * @param requestCharacterEncoding encoding of form field values that do not say which they use, may be null
   * @return the map
   */
  @SuppressWarnings("unchecked")
  static Map<String, Object> multipartParameterMap(Collection<Part> parts, String requestCharacterEncoding) {

    Map<String, Object> parameterMap = new HashMap<String, Object>();

    //now, loop through array and process the items
    for (Part part : parts) {

      //this means not an upload file
      if (GrouperUploadedFile.submittedFileName(part) == null) {

        String fieldValue = multipartFieldValue(part, requestCharacterEncoding);

        //see if there is something there already
        Object existing = parameterMap.get(part.getName());
        if (existing != null) {

          //see if we have a vector
          if (existing instanceof List) {
            ((List) existing).add(fieldValue);

            //else we need a new vector and add the existing item
          } else {
            throw new RuntimeException("Why is this not a list??? " + existing.getClass());
          }

          //else we can just insert it since there is nothing there
        } else {
          List<String> itemList = new ArrayList<String>();
          itemList.add(fieldValue);
          //put this vector in the pace of the existing value
          parameterMap.put(part.getName(), itemList);
        }

      } else {
        //just store as uploaded file
        parameterMap.put(part.getName(), new GrouperUploadedFile(part));
      }

    }
    return parameterMap;
  }

  /**
   * <pre>
   * value of a multipart form field.  Decoded with the charset of the part's content type if it has one, else with the
   * request character encoding (UTF-8, GrouperUiFilter sets it; Tomcat uses the same for its own parameter map), else
   * ISO-8859-1.  Browsers send no part charset and encode the value as UTF-8.  commons-fileupload decoded such values as
   * ISO-8859-1, so non-ASCII text (e.g. in a GSH template input or the group import list) arrived garbled.
   * </pre>
   * @param part
   * @param requestCharacterEncoding may be null
   * @return the value
   */
  static String multipartFieldValue(Part part, String requestCharacterEncoding) {
    byte[] bytes = null;
    InputStream inputStream = null;
    try {
      inputStream = part.getInputStream();
      bytes = IOUtils.toByteArray(inputStream);
    } catch (IOException ioe) {
      throw new RuntimeException("Error uploading files or params: " + ioe.getMessage(), ioe);
    } finally {
      GrouperUtil.closeQuietly(inputStream);
    }
    String charset = contentTypeCharset(part.getContentType());
    if (StringUtils.isBlank(charset)) {
      charset = requestCharacterEncoding;
    }
    if (StringUtils.isBlank(charset)) {
      charset = "ISO-8859-1";
    }
    try {
      return new String(bytes, charset);
    } catch (UnsupportedEncodingException uee) {
      // same as commons-fileupload DiskFileItem.getString()
      return "";
    }
  }

  /**
   * @param contentType e.g. text/plain; charset=UTF-8, may be null
   * @return the charset parameter or null
   */
  static String contentTypeCharset(String contentType) {
    if (contentType == null) {
      return null;
    }
    for (String parameter : contentType.split(";")) {
      int equalsIndex = parameter.indexOf('=');
      if (equalsIndex > 0 && "charset".equals(parameter.substring(0, equalsIndex).trim().toLowerCase(Locale.ROOT))) {
        String charset = parameter.substring(equalsIndex + 1).trim();
        if (charset.length() >= 2 && charset.startsWith("\"") && charset.endsWith("\"")) {
          charset = charset.substring(1, charset.length() - 1);
        }
        return charset;
      }
    }
    return null;
  }

  /**
   * find the request parameter names by prefix
   * @param prefix
   * @return the set, never null
   */
  @SuppressWarnings("unchecked")
  public Set<String> requestParameterNamesByPrefix(String prefix) {
    Set<String> result = new LinkedHashSet<String>();
    Enumeration<String> paramNames = this.getParameterNames();
    
    //cycle through all
    while(paramNames.hasMoreElements()) {
      String paramName = paramNames.nextElement();
      
      //see if starts with
      if (paramName.startsWith(prefix)) {
        result.add(paramName);
      }
    }
    
    
    return result;
  }

  /**
   * Get the parameter names from the fast request
   * 
   * @return get parameter names passed in
   */
  @Override
  public Enumeration getParameterNames() {
  
    if (!this.multipart) {
      return super.getParameterNames();
    }
    return new SetToEnumeration(this.parameterMap.keySet());
  }

  /**
   * Return an array of strings for an input parameter
   * 
   * @param name
   * @return parameter values based on name
   */
  @Override
  public String[] getParameterValues(String name) {
    String[] values = this.getParameterValuesHelper(name);
    // security: the focusOnElementName param is concatenated into javascript, see isSafeFocusOnElementName()
    if (values != null && isFocusOnElementNameParam(name)) {
      for (String value : values) {
        if (value != null && !isSafeFocusOnElementName(value)) {
          LOG.debug("Ignoring unsafe focusOnElementName param value");
          return null;
        }
      }
    }
    return values;
  }

  /**
   * get the param values without the focusOnElementName check
   * @param name
   * @return parameter values based on name
   */
  @SuppressWarnings("unchecked")
  private String[] getParameterValuesHelper(String name) {
    if (!this.multipart) {
      return super.getParameterValues(name);
    }
    Object objectSubmitted = this.parameterMap.get(name);
    //if not found, then return null
    if (objectSubmitted == null) {
      return null;
    }
    //if a vector, return the array
    if (objectSubmitted instanceof List) {
      List<String> objectSubmittedList = (List) objectSubmitted;
      return (String[]) GrouperUtil.toArray(objectSubmittedList);
    }
  
    //now see if we are dealing with a file
    if (objectSubmitted instanceof File) {
      objectSubmitted = ((File) objectSubmitted).getPath();
    }
  
    //not expecting
    //throw new RuntimeException("Not expecting type: " + name + ", " + objectSubmitted.getClass());
    return super.getParameterValues(name);
  }

  /**
   * param boolean for EL
   * @return the boolean value of param
   */
  @SuppressWarnings("unchecked")
  public Map getParameter() {
    
    if (this.parameterMap == null) {
      this.parameterMap = new MapWrapper() {
        /**
         * @see MapWrapper#get(java.lang.Object)
         */
        @Override
        public Object get(Object key) {
          return GrouperRequestWrapper.this.getParameter((String)key);
        }
      };
    }
    return this.parameterMap;
  }

  private static String owaspCsrfTokenHeader = null;
  
  @Override
  public String getHeader(String name) {
    
    // if the cached value is null then read it from the configs, first Owasp.CsrfGuard.overlay.properties, then the default: Owasp.CsrfGuard.properties
    
    if (StringUtils.equals(owaspCsrfTokenHeader(), name)) {
      String value = this.wrapped.getHeader(name);
      if (value != null && value.contains(",")) {
        return GrouperUtil.prefixOrSuffix(value, ",", true).trim();
      }
    }

    return this.wrapped.getHeader(name);
  }

  public String owaspCsrfTokenHeader() {
    if (owaspCsrfTokenHeader == null) {
      Properties properties = GrouperUtil.propertiesFromResourceName("Owasp.CsrfGuard.overlay.properties", false, false);
      if (properties != null) {
        owaspCsrfTokenHeader = properties.getProperty("org.owasp.csrfguard.TokenName");
      }
      if (StringUtils.isBlank(owaspCsrfTokenHeader)) {
        properties = GrouperUtil.propertiesFromResourceName("Owasp.CsrfGuard.properties", false, false);
        if (properties != null) {
          owaspCsrfTokenHeader = properties.getProperty("org.owasp.csrfguard.TokenName");
        }
      }
      if (StringUtils.isBlank(owaspCsrfTokenHeader)) {
        // default value
        owaspCsrfTokenHeader = "OWASPCSRFTOKEN";
      }
    }
    return owaspCsrfTokenHeader;
  }

  /**
   * Use this instead of request.getParameter as it will handle file uploads.
   * 
   * If the parameter is in fast a file, this method will return the filepath.
   * However, please do not call this method for files, please use
   * getParameterFile(name).
   * 
   * @param name
   * @return get a certain param
   */
  @Override
  public String getParameter(String name) {
    String value = this.getParameterHelper(name);
    // security: the focusOnElementName param is concatenated into javascript, see isSafeFocusOnElementName()
    if (value != null && isFocusOnElementNameParam(name) && !isSafeFocusOnElementName(value)) {
      LOG.debug("Ignoring unsafe focusOnElementName param value");
      return null;
    }
    return value;
  }

  /** name of the request param the config screens use to say which field to focus after an ajax refresh */
  public static final String FOCUS_ON_ELEMENT_NAME_PARAM = "focusOnElementName";

  /** a field name: letters, digits, underscore, dot, dash.  Nothing that can end a javascript string or a jquery selector */
  private static final java.util.regex.Pattern SAFE_FOCUS_ON_ELEMENT_NAME_PATTERN = java.util.regex.Pattern.compile("^[A-Za-z0-9_.\\-]{1,200}$");

  /**
   * if this param name is focusOnElementName (also with the brackets that radios send)
   * @param name
   * @return true if the focusOnElementName param
   */
  private static boolean isFocusOnElementNameParam(String name) {
    return StringUtils.equals(FOCUS_ON_ELEMENT_NAME_PARAM, name)
        || StringUtils.equals(FOCUS_ON_ELEMENT_NAME_PARAM + "[]", name);
  }

  /**
   * <pre>
   * Security: UiV2SubjectSource.addSubjectSource() / editSubjectSource() and
   * UiV2ProvisionerConfiguration.addProvisionerConfiguration() / editProvisionerConfiguration()
   * concatenate the focusOnElementName request param into a GuiScreenAction.newScript()
   * javascript string, which the browser runs with eval().  So a crafted link could run
   * script in a wheel user's session (reflected XSS).  The param is only ever a form field name
   * (e.g. config_targetGroupAttribute.0.name, provisionerConfigType, sourceConfigType), so only allow
   * field name characters.  Anything else is dropped (the screen just does not focus a field).
   * </pre>
   * @param value
   * @return true if the value is a safe field name
   */
  public static boolean isSafeFocusOnElementName(String value) {
    if (value == null) {
      return false;
    }
    return SAFE_FOCUS_ON_ELEMENT_NAME_PATTERN.matcher(value).matches();
  }

  /**
   * get a param without the focusOnElementName check, handles file uploads
   * @param name
   * @return get a certain param
   */
  private String getParameterHelper(String name) {

    if (StringUtils.equals(owaspCsrfTokenHeader(), name)) {
      String value = this.wrapped.getParameter(name);
      if (value != null && value.contains(",")) {
        return GrouperUtil.prefixOrSuffix(value, ",", true).trim();
      }
    }
    
    //radios give a name as brackets????  add them if it helps
    if (this.wrapped.getParameter(name) == null && this.wrapped.getParameter(name+"[]") != null) {
      name = name+"[]";
    }
    //remove brackets if that helps...
    if (this.wrapped.getParameter(name) == null && StringUtils.defaultString(name).endsWith("[]")) {
      String tempName = name.substring(0,name.length()-2);
      if (this.wrapped.getParameter(tempName) != null) {
        name = tempName;
      }
    }
    
    if (!this.multipart) {
      String param = this.wrapped.getParameter(name);
      if (param != null && StringUtils.equals("GET", this.getMethod()) && GrouperUiConfig.retrieveConfig().propertyValueBoolean("convertInputToUtf8", true)) {
        try {
          byte[] bytes = param.getBytes("ISO-8859-1");
          param = new String(bytes, "UTF-8");
        } catch (Exception e) {
          throw new RuntimeException(e);
        }
      }
      return param;
    }
  
    Object objectSubmitted = this.parameterMap.get(name);
    //if not found, then return null
    if (objectSubmitted == null) {
      return null;
    }
    //if a vector, use the first one
    if (objectSubmitted instanceof List) {
      if (((List)objectSubmitted).size() > 1) {
        throw new RuntimeException("This is a multi-list, should be single: " + name + ", " + ((List)objectSubmitted).size());
      }
      return (String)((List) objectSubmitted).get(0);
    }
    if (objectSubmitted instanceof GrouperUploadedFile) {
    	return null; 
    }
    throw new RuntimeException("Not expecting type: " + (objectSubmitted == null ? null : objectSubmitted.getClass()));
    
  }

  /**
   * Get a boolean from the input.  must be true or false or not existent.
   * For expression language, just use getParameter as string
   * 
   * @param name
   * @return TRUE or FALSE or null
   */
  public Boolean getParameterBoolean(String name) {
    String param = getParameter(name);
    //this handles null
    return GrouperUtil.booleanObjectValue(param);
  }

  /**
   * Get a boolean from the input.  mus tbe true or false or not existent.
   * 
   * @param name
   * @param theDefault is what to return if param not there (usually false)
   * @return TRUE or FALSE or null
   */
  public boolean getParameterBoolean(String name, boolean theDefault) {
    Boolean param = getParameterBoolean(name);
    if (param == null) {
      return theDefault;
    }
    return param.booleanValue();
  }
  
  
  
}
