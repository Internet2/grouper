/**
 * Copyright 2014 Internet2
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
/**
 *
 */
package edu.internet2.middleware.grouper.util;

import java.beans.PropertyDescriptor;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.io.Reader;
import java.io.StringWriter;
import java.io.UnsupportedEncodingException;
import java.io.Writer;
import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.CodeSource;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.text.DateFormat;
import java.text.DecimalFormat;
import java.text.Normalizer;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.apache.commons.beanutils.PropertyUtils;
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.io.FileUtils;
import org.apache.commons.jexl2.Expression;
import org.apache.commons.jexl2.JexlContext;
import org.apache.commons.jexl2.JexlEngine;
import org.apache.commons.jexl2.JexlException;
import org.apache.commons.jexl2.MapContext;
import org.apache.commons.jexl2.Script;
import org.apache.commons.jexl2.parser.JexlNode;
import org.apache.commons.jexl3.JexlBuilder;
import org.apache.commons.jexl3.JxltEngine;
import org.apache.commons.jexl3.introspection.JexlPermissions;
import org.apache.commons.jexl3.JxltEngine.Template;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.commons.validator.routines.EmailValidator;
import org.apache.commons.validator.routines.InetAddressValidator;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.appender.ConsoleAppender;
import org.apache.logging.log4j.core.appender.FileAppender;
import org.apache.logging.log4j.core.appender.RollingFileAppender;
import org.codehaus.groovy.tools.shell.ExitNotification;
import org.hibernate.Session;
import org.hibernate.Transaction;
import org.hibernate.cfg.Configuration;
import org.hibernate.resource.transaction.spi.TransactionStatus;
import org.ldaptive.dn.DefaultAttributeValueEscaper;
import org.ldaptive.dn.DefaultRDnNormalizer;
import org.ldaptive.dn.Dn;
import org.ldaptive.dn.MinimalAttributeValueEscaper;
import org.ldaptive.dn.RDn;
import org.ldaptive.filter.FilterUtils;

import com.fasterxml.jackson.annotation.JsonInclude.Include;
import com.fasterxml.jackson.core.JsonParser.Feature;
import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.NumericNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.googlecode.ipv6.IPv6Address;
import com.googlecode.ipv6.IPv6Network;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.app.gsh.GrouperGroovyRuntime;
import edu.internet2.middleware.grouper.app.gsh.GrouperGroovysh;
import edu.internet2.middleware.grouper.cache.GrouperCache;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.GrouperHibernateConfig;
import edu.internet2.middleware.grouper.exception.ExpressionLanguageMissingVariableException;
import edu.internet2.middleware.grouper.hibernate.HibUtils;
import edu.internet2.middleware.grouper.hooks.logic.HookVeto;
import edu.internet2.middleware.grouper.ldap.LdapSessionUtils;
import edu.internet2.middleware.grouper.misc.GrouperCloneable;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.misc.GrouperId;
import edu.internet2.middleware.grouper.misc.GrouperShutdown;
import edu.internet2.middleware.grouper.misc.GrouperStartup;
import edu.internet2.middleware.grouper.subj.GrouperSubject;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.grouperClient.util.GrouperClientCommonUtils;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.grouperClient.util.JsonIndenter;
import edu.internet2.middleware.grouperClient.util.XmlIndenter;
import edu.internet2.middleware.subject.Source;
import edu.internet2.middleware.subject.Subject;
import edu.internet2.middleware.subject.provider.SourceManager;
import javassist.util.proxy.ProxyObject;


/**
 * utility methods for grouper.  Generally these are static methods.
 *
 * @author mchyzer
 *
 */
public class GrouperUtil {

  /**
   * Compile a regex, reusing the compiled Pattern if this regex has been compiled recently. Use
   * this instead of Pattern.compile when the regex is not a static final constant, for example
   * when it comes from config or metadata, and especially inside a loop. Delegates to
   * GrouperClientCommonUtils so that grouperClient code shares the same cache.
   * @param regex to compile, null returns null
   * @return the compiled pattern
   */
  public static Pattern patternCompile(String regex) {
    return GrouperClientCommonUtils.patternCompile(regex);
  }

  public static void main(String[] args) throws Exception {

    GrouperStartup.startup();

    try {
//    System.out.println(ldapBushyDn("Juicy\\, Fruit:b:c", "cn", "o\\u", true, false));
//    System.out.println(ldapBushyDn("Juicy, Fruit:b:c", "cn", "ou", true, false));

//    System.out.println(javax.naming.ldap.Rdn.escapeValue("Juicy\\, Fruit:b:c"));
//    System.out.println(javax.naming.ldap.Rdn.escapeValue("Juicy, Fruit:b:c"));
//    
//    String dn = "cn=First\\, Last,ou=whatever,ou=edu";
//    String cn = new javax.naming.ldap.LdapName(dn).getRdn(
//        new javax.naming.ldap.LdapName(dn).getRdns().size()-1).getValue().toString() ;
//    System.out.println(cn);
    
//    ProvisioningGroup grouperProvisioningGroup = new ProvisioningGroup();
//    grouperProvisioningGroup.setName("org:flint:app:Flint_AD:service:policy:Flint_AD_Alumni_Folder:Flint_AD_Alumni");
//    Map<String, Object> variableMap = new HashMap<String, Object>();
//    variableMap.put("grouperProvisioningGroup", grouperProvisioningGroup);

//    String result = (String)GrouperUtil.substituteExpressionLanguageScript(
//        "${edu.internet2.middleware.grouper.util.GrouperUtil.ldapBushyDn(edu.internet2.middleware.grouper.util.GrouperUtil.stripPrefix(grouperProvisioningGroup.name, 'org:flint:'), 'cn', 'ou', true, false) +  ',OU=Grouper,DC=ads,DC=umflint,DC=net'}"
//        , variableMap, true, false, false);

//    grouperProvisioningGroup.assignAttributeValue("gidNumber", "123456");
//    variableMap.put("targetGroup", grouperProvisioningGroup);
//    String result = (String)GrouperUtil.substituteExpressionLanguageScript(
//      "${'(&(gidNumber='+targetGroup.retrieveAttributeValue('gidNumber')+')(objectClass=posixGroup))'}"
//      , variableMap, true, false, false);

    
    
//    edu.internet2.middleware.grouper.util.GrouperUtil.substituteExpressionLanguage@10253![33,110]: ''(samAccountLink=' + grouperUtil.ldapFilterEscape(targetEntity.retrieveAttributeValueString('samAccountName')) + ')';' unknown, ambiguous or inaccessible method 
    
//    ProvisioningEntity targetEntity = new ProvisioningEntity();
//    targetEntity.assignAttributeValue("samAccountName", "mchyzer");
//    variableMap.put("targetEntity", targetEntity);
    
//    String result = (String)GrouperUtil.substituteExpressionLanguageScript(
//      "${'(samAccountName=' + edu.internet2.middleware.grouper.util.GrouperUtil.ldapFilterEscape(targetEntity.retrieveAttributeValueString('samAccountName')) + ')'}"
//      , variableMap, true, false, false);
    
//    System.out.println(result);

    // 5341, 3120
//    long startMillis = System.currentTimeMillis();
//    String result = GrouperUtil.gshRunScript("if (true) {\n  System.err.println('true');\n} else {\n  System.out.println('false');\n}", false);
//    System.out.println("Result: " + result);
//    System.out.println("Took millis: " + (System.currentTimeMillis() - startMillis));

//    final String[] scripts = new String[11];
//    Thread[] threads = new Thread[11];
//    long mainStart = System.nanoTime();
//    for (int i=0;i<11;i++) {
//      scripts[i] = "";
////      scripts[i] += GrouperUtil.readResourceIntoString("groovy.profile", false) + "\n";
//      
//      
//      GrouperGroovyInput grouperGroovyInput = new GrouperGroovyInput();
//      grouperGroovyInput.assignInputValueObject("i", i);
//      int sleepMillis = (int)(Math.random() * 1000);
//      grouperGroovyInput.assignInputValueObject("sleepMillis", sleepMillis);
//      scripts[i] += "int i = grouperGroovyRuntime.retrieveInputValueInteger(\"i\");\n";
//      scripts[i] += "int sleepMillis = grouperGroovyRuntime.retrieveInputValueInteger(\"sleepMillis\");\n";
//      scripts[i] += "String script = \"script\" + i;\n";
//      scripts[i] += "int count = i;\n";
//      scripts[i] += "//GrouperUtil.sleep(sleepMillis);\n";
//      scripts[i] += "count++;\n";
//      scripts[i] += "grouperGroovyRuntime.debugMap(\"i\", i);\n";
//      scripts[i] += "grouperGroovyRuntime.debugMap(\"count\", count);\n";
//      scripts[i] += "grouperGroovyRuntime.debugMap(\"script\", script);\n";
//      scripts[i] += "grouperGroovyRuntime.println(script + \": \" + count + \": \" + sleepMillis);\n";
//      grouperGroovyInput.assignScript(scripts[i].toString());
//      GrouperGroovyResult grouperGroovyResult = new GrouperGroovyResult();
//
//      final int INDEX = i;
//      threads[i] = new Thread(new Runnable() {
//        
//        @Override
//        public void run() {
//          try {
//            GrouperSession.startRootSession();
//            
//            long start = System.nanoTime();
//            GrouperGroovysh.runScript(grouperGroovyInput, grouperGroovyResult);
//            System.out.println(grouperGroovyResult.fullOutput());
////            ScriptEngineManager factory = new ScriptEngineManager();
////            ScriptEngine engine = factory.getEngineByName("groovy");
////            CompiledScript compiledScript = ((Compilable)engine).compile(scripts[INDEX]);
////            System.out.println("Compile: " + ((System.nanoTime()-start) / 1000000));
////            start = System.nanoTime();
////            compiledScript.eval();
//            System.out.println("Run: " + ((System.nanoTime()-start) / 1000000));
//          } catch (Exception e) {
//            LOG.error("error", e);
//          }
//        }
//      });
//      if (i==0) {
//        threads[i].start();
//      }
//    }
//    threads[0].join();
//
//    mainStart = System.nanoTime();
//    for (int i=1;i<11;i++) {
//      threads[i].start();
//    }
//    
//    for (int i=1;i<11;i++) {
//      threads[i].join();
//    }
//    System.out.println("All: " + ((System.nanoTime()-mainStart) / 1000000));
    
//    GrouperSession.startRootSession();
//    OtherJobScript otherJobScript = new OtherJobScript();
//    otherJobScript.execute("OTHER_JOB_deleteNgssWsProxyCache", null);

//    Map<String, Object> envVars = new HashMap<String, Object>();
//
//    Map<String, Object> groupAttributes = new HashMap<String, Object>();
//    envVars.put("groupAttributes", groupAttributes);
//    String result = null;
//    //dont be lenient on undefined variables
//    result = GrouperUtil.substituteExpressionLanguage("${groupAttributes['umichdescription'] ? groupAttributes['umichdescription'] : ''}", envVars, false, false, false);
//    
//    System.out.println("Result: '" + result + "'");
    
//    GrouperAbacEntity grouperAbacEntity = new GrouperAbacEntity();
//    {
//      Map<String, String> singleValuedGroupExtensionInFolder = new HashMap<String, String>();
//      singleValuedGroupExtensionInFolder.put("ref:primaryAffiliation", "faculty");
//      grouperAbacEntity.setSingleValuedGroupExtensionInFolder(singleValuedGroupExtensionInFolder);
//    }    
//    {
//      Set<String> dept = toSet("math", "english");
//      Map<String, Set<String>> multiValuedGroupExtensionInFolder = new HashMap<String, Set<String>>();
//      multiValuedGroupExtensionInFolder.put("ref:dept", dept);
//      grouperAbacEntity.setMultiValuedGroupExtensionInFolder(multiValuedGroupExtensionInFolder);
//    }
//    
//    // String script = "${entity.singleValuedAttr['primaryAffiliation'] = 'faculty' && entity.multiValuedAttr['dept'].contains('math') }";
//    // String script = "${entity.singleValuedGroupExtensionInFolder['ref:primaryAffiliation'] == 'faculty' && entity.multiValuedGroupExtensionInFolder['ref:dept'].contains('math')}";
//    String script = "${entity.multiValuedGroupExtensionInFolder['ref:primaryAffiliation'].contains('faculty') && entity.multiValuedGroupExtensionInFolder['ref:dept'].containsAny('math', 'physics')"
//        + "&& entity.memberOf('ref:employee') && entity.hasPrivOnGroup('ref:something', 'read') && entity.singleValuedAttributeResolver('mySqlUserAttrs', 'address_street').toLowerCase() =~ '^.*main st$'"
//        + "&& entity.multiValuedAttributeResolver('myLdapUserAttrs', 'objectClass').contains('person') && entity.singleValuedSubjectAttribute('name').toLowerCase() =~ '^(tom|thomas)$' }";
//    
//    ExpressionImpl expression = (ExpressionImpl)jexlEngines.get(new MultiKey(false, true)).createScript(script.substring(2, script.length()-1));
//    
//    ASTJexlScript astJexlScript = (ASTJexlScript)GrouperUtil.fieldValue(expression, "script");
//    substituteExpressionPrintNode(astJexlScript, "");
//    
//    Map<String, Object> variableMap = new HashMap<String, Object>();
//    
//    variableMap.put("entity", grouperAbacEntity);
//    
//    
//    Object result = substituteExpressionLanguageScript(script, variableMap, true, false, true);
//    System.out.println(result);
//    
//    // loader with jexl script
//    // entity.memberOf('ref:staff') && entity.memberOf('ref:payroll:fullTime') && entity.memberOf('ref:mfaEnrolled')

//    String json = readFileIntoString(new File("C:/git/grouper_prod/grouper/temp/file.json"));
//    JsonNode jsonNode = jsonJacksonNode(json);
//    
//    JsonNode jsonNode2 = jsonNode.at("/WsFindGroupsResults/groupResults");
//    String resultCode = jsonJacksonGetStringFromJsonPointer(jsonNode, "/WsFindGroupsResults/resultMetadata/resultCode");
//    
//    List<Object[]> listObjectArray = jsonJacksonListObjectArrayFromJsonPointers(jsonNode, "/WsFindGroupsResults/groupResults",
//        GrouperUtil.toList("/extension", "/name"));
//    
//    System.out.println(GrouperUtil.toStringForLog(listObjectArray));
    
//    Map<String, Object> variableMap = new HashMap<String, Object>();
//    ProvisioningGroup grouperProvisioningGroup = new ProvisioningGroup();
//    grouperProvisioningGroup.setName("w:e:r:t");
//    variableMap.put("grouperProvisioningGroup", grouperProvisioningGroup);
//
//    String result = (String)GrouperUtil.substituteExpressionLanguageScript(
//        "${edu.internet2.middleware.grouper.util.GrouperUtil.ldapBushyDn(edu.internet2.middleware.grouper.util.GrouperUtil.stripPrefix(grouperProvisioningGroup.name, 'w:e:'), 'cn', 'ou', true, false) + ',ou=groups,dc=school,dc=edu'}"
//        , variableMap, true, false, false);
//
//    System.out.println(result);
    
//    System.out.println(GrouperUtil.stringFormatNameReverseReplaceTruncate("penn:isc:ait:apps:twoFactor:groups:requiredUsersStaff:twoFactorStaff", ".", 64));
  
//    ProvisioningGroup grouperProvisioningGroup = new ProvisioningGroup();
//    grouperProvisioningGroup.setName("First:Second");
//    Map<String, Object> elVariableMap = new HashMap<String, Object>();
//    elVariableMap.put("grouperProvisioningGroup", true);
//    Object result = GrouperUtil.substituteExpressionLanguageScript(
//        "${grouperProvisioningGroup.name}", elVariableMap, true, false, false);
//    System.out.println(result);
    
//      ProvisioningGroup grouperProvisioningGroup = new ProvisioningGroup();
//      grouperProvisioningGroup.setName("First:Second");
//      //grouperProvisioningGroup.assignAttributeValue("displayName", "a:b");
//      Map<String, Object> elVariableMap = new HashMap<String, Object>();
//      elVariableMap.put("grouperProvisioningGroup", grouperProvisioningGroup);
//      Object result = GrouperUtil.substituteExpressionLanguageScript(
//          "${ var extensionExists = grouperProvisioningGroup.extension ? true : false;  var idIndexExists = grouperProvisioningGroup.idIndex ? true : false;  if (extensionExists && idIndexExists) { edu.internet2.middleware.grouper.util.GrouperUtil.ldapEscapeRdnValue(grouperProvisioningGroup.extension + '-' + grouperProvisioningGroup.idIndex) ; } else {null;} } ", 
//          elVariableMap, true, false, false);
//      System.out.println(result);

//  ProvisioningGroup grouperProvisioningGroup = new ProvisioningGroup();
//  grouperProvisioningGroup.setName("First:Second");
//  //grouperProvisioningGroup.assignAttributeValue("displayName", "a:b");
//  Map<String, Object> elVariableMap = new HashMap<String, Object>();
//  //elVariableMap.put("grouperProvisioningGroup", grouperProvisioningGroup);
//  Object result = GrouperUtil.substituteExpressionLanguageScript(
//      "${ grouperProvisioningGroup.name != null }", 
//      elVariableMap, true, false, true);
//  System.out.println(result);

//      ProvisioningEntity provisioningEntity = new ProvisioningEntity();
//      provisioningEntity.setSubjectIdentifier0("hello");
//
//    Map<String, Object> elVariableMap = new HashMap<String, Object>();
//      elVariableMap.put("provisioningEntity", provisioningEntity);
//      
//      String el = "${provisioningEntity.subjectIdentifier0 ? provisioningEntity.subjectIdentifier0 : null}";
//      
//      boolean silent = false;
//      boolean lenient = false;
//      boolean allowStaticClasses = true;
//
//      Object result = substituteExpressionLanguageScript(el,elVariableMap, allowStaticClasses, silent, lenient);
//    System.out.println(result);

//      * allow: 2023-06-29T18:27:01.227972Z
//      * @param timestamp
//      * @return timestamp string
//      */
//     public static Timestamp timestampIsoUtcSecondsConvertFromString(String string) {
      String time = "2023-10-03T17:03:41Z";
    
      System.out.println(timestampIsoUtcSecondsConvertFromString(time));
      
      time = "2023-06-29T18:27:01.227972Z";

      System.out.println(timestampIsoUtcSecondsConvertFromString(time));
      
      
      
    } finally {
      GrouperShutdown.shutdown();
    }
  }

  /**
   * Object mapper to serialize and deserialize json string and beans
   */
  public static final ObjectMapper objectMapper = new ObjectMapper(); 
  
  static {
    objectMapper.configure(Feature.ALLOW_UNQUOTED_FIELD_NAMES, true);
    objectMapper.configure(Feature.ALLOW_SINGLE_QUOTES, true);
    objectMapper.configure(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES, true);
    objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    
    objectMapper.setSerializationInclusion(Include.NON_NULL);
  }

  /**
   * start the sub field with JSON_NODE_ROOT if you want the pointer from root node instead of array node
   * @param rootJsonNode
   * @param jsonPointerOfArrayNode json path that returns a list e.g. /a/b
   * @param jsonPointersOfSubFields from the perspective of the array node, e.g. /c/d
   * @return the list of object arrays not null
   */
  public static List<Object[]> jsonJacksonListObjectArrayFromJsonPointers(JsonNode rootJsonNode, String jsonPointerOfArrayNode,
      List<String> jsonPointersOfSubFields) {
    
    List<Object[]> results = new ArrayList<Object[]>();
    
    if (rootJsonNode != null) {
      
      JsonNode arrayNodeJsonNode = rootJsonNode;
      // traverse down a tad
      if (!StringUtils.isBlank(jsonPointerOfArrayNode)) {
        arrayNodeJsonNode = rootJsonNode.at(jsonPointerOfArrayNode);
      }
      
      if (arrayNodeJsonNode != null) {
        if (!(arrayNodeJsonNode instanceof ArrayNode)) {
          throw new RuntimeException("ArrayNode not found at '" + jsonPointerOfArrayNode + "'");
        }
        ArrayNode arrayNode = (ArrayNode)arrayNodeJsonNode;
        
        for (int i=0;i<arrayNode.size();i++) {
          JsonNode objectIterated = arrayNode.get(i);
          Object[] row = new Object[length(jsonPointersOfSubFields)];
          results.add(row);
          int j=0;
          for (String jsonPointerOfSubField : nonNull(jsonPointersOfSubFields)) {
            JsonNode dataValueNode = null;
            if (jsonPointerOfSubField.startsWith("JSON_NODE_ROOT")) {
              jsonPointerOfSubField = prefixOrSuffix(jsonPointerOfSubField, "JSON_NODE_ROOT", false);
              dataValueNode = rootJsonNode.at(jsonPointerOfSubField);
            } else {
              dataValueNode = objectIterated.at(jsonPointerOfSubField);
            }
            
            if (dataValueNode != null && !(dataValueNode instanceof NullNode)) {

              if (dataValueNode.isInt() || dataValueNode.isLong()) {
                row[j] = dataValueNode.asLong();
              } else if (dataValueNode.isDouble() || dataValueNode.isFloat()) {
                row[j] = dataValueNode.asDouble();
              } else if (dataValueNode.isBoolean()) {
                row[j] = dataValueNode.asBoolean();
              } else {
                row[j] = dataValueNode.asText();
              }
            }        
            j++;
          }
        }
      }
    }
    
    return results;
  }

  public static void substituteExpressionPrintNode(JexlNode jexlNode, String prefix) {
    System.out.println(prefix + jexlNode.getClass().getSimpleName() + (StringUtils.isBlank(jexlNode.image) ? "" : (": " + jexlNode.image)));
    String newPrefix = StringUtils.isBlank(prefix) ? "- " : ("  " + prefix);
    for (int i=0;i<jexlNode.jjtGetNumChildren();i++) {
      substituteExpressionPrintNode(jexlNode.jjtGetChild(i), newPrefix);
    }
  }
  
  /**
   * generate RSA key public private pair.
   * @param keySize e.g 2048
   * @return
   */
  public static String[] generateRsaKeypair(int keySize) {
    
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(keySize);
      KeyPair pair = generator.generateKeyPair();
      
      PrivateKey privateKey = pair.getPrivate();
      PublicKey publicKey = pair.getPublic();
      
      return new String[] { java.util.Base64.getEncoder().encodeToString(publicKey.getEncoded()), java.util.Base64.getEncoder().encodeToString(privateKey.getEncoded()) };
      
    } catch(Exception e) {
      throw new RuntimeException(e);
    }
    
  }

  /**
   * run a GSH script
   * @param script
   * @param lightWeight will use an abbreviated groovysh.profile for faster speed.  built in commands
   * arent there and imports largely arent there
   * @return the output
   */
  public static String gshRunScript(String script) {
    return gshRunScript(script, false);
  }

  /**
   * run a GSH script
   * @param script
   * @param lightWeight will use an abbreviated groovysh.profile for faster speed.  built in commands
   * arent there and imports largely arent there
   * @param inputMap puts variables in a context to be retrieved with GrouperUtil.gshRetrieveInputValueObject(),
   * GrouperUtil.gshRetrieveInputValueString(), GrouperUtil.gshRetrieveInputValueInteger(), GrouperUtil.gshRetrieveInputValueBoolean()
   * @return the full output
   */
  public static String gshRunScript(String script, boolean lightWeight) {
    GrouperGroovysh.GrouperGroovyResult grouperGroovyResult = GrouperGroovysh.runScript(script, lightWeight);
    if (grouperGroovyResult.getException() != null) {
      throw grouperGroovyResult.getException();
    }
    String output = grouperGroovyResult.fullOutput();
    return output;
  }

  /**
   * run a GSH script
   * @param script
   * @param lightWeight will use an abbreviated groovysh.profile for faster speed.  built in commands
   * arent there and imports largely arent there
   * @param inputMap puts variables in a context to be retrieved with GrouperUtil.gshRetrieveInputValueObject(),
   * GrouperUtil.gshRetrieveInputValueString(), GrouperUtil.gshRetrieveInputValueInteger(), GrouperUtil.gshRetrieveInputValueBoolean()
   * @return the full output
   */
  public static GrouperGroovysh.GrouperGroovyResult gshRunScriptReturnResult(String script, boolean lightWeight) {
    GrouperGroovysh.GrouperGroovyResult grouperGroovyResult = GrouperGroovysh.runScript(script, lightWeight);
    if (grouperGroovyResult.getException() != null) {
      throw grouperGroovyResult.getException();
    }
    return grouperGroovyResult;
  }

  public static void setClear(Collection<?> set) {
    if (set != null) {
      set.clear();
    }
  }
  
  /**
   * in a finally block, take an exception and inject and throw the existing exception, or just throw the finally exception
   * @param tryException
   * @param finallyException
   */
  public static void exceptionFinallyInjectOrThrow(Exception tryException,
      Exception finallyException) {
    if (tryException != null) {
      GrouperUtil.injectInException(tryException, "\n\n####FINALLY EXCEPTION START####\n\n" + GrouperUtil.getFullStackTrace(finallyException) + "\n\n####FINALLY EXCEPTION END####\n\n");
    } else {
      tryException = finallyException;
    }
    if (tryException instanceof RuntimeException) {
      throw (RuntimeException)tryException;
    }
    throw new RuntimeException(tryException);
  }

  /**
   * get the source IP address or null if cant
   * @return IP address
   */
  public static String j2eeRetrieveSourceIpAddress() {
    
    //  HttpServletRequest httpServletRequest = GrouperUiFilter.retrieveHttpServletRequest();
    //  return httpServletRequest == null ? null : httpServletRequest.getRemoteAddr();
    try {
      Class<?> grouperUiFilterClass = forName("edu.internet2.middleware.grouper.ui.GrouperUiFilter");
      Object httpServletRequest = callMethod(grouperUiFilterClass, "retrieveHttpServletRequest");
      return (String)callMethod(httpServletRequest, "getRemoteAddr");
    } catch (Exception e) {
      return null;
    }

  }

  /**
   * 
   * take out accented chars with
   * grouperUtil.normalize("NFD", groupAttribute).replaceAll("\\p{M}", "")
   * @param form
   * @param text
   * @return the normalized string
   * @deprecated use this instead org.apache.commons.lang3.StringUtils.stripAccents((String)currentValue); 
   */
  @Deprecated
  public static String normalize(String form, String text) {
    if (text == null) {
      return text;
    }
    Normalizer.Form formEnum = Normalizer.Form.valueOf(form);
    return Normalizer.normalize(text, formEnum);

  }


  /**
   * create one set of jexlEngine instances (one per type of setting) so we can cache expressions
   */
  private final static Map<MultiKey, JexlEngine> jexlEngines = new HashMap<MultiKey, JexlEngine>();
  
  /**
   * if the jexl engine instances are all initialized completely
   */
  private static boolean jexlEnginesInitialized = false;
  
  /**
   * initialize the instances
   */
  static {
    {
      Boolean silent = true;
      Boolean lenient = true;
      final JexlEngine jexlEngine = new JexlEngine();
      jexlEngine.setSilent(silent);
      jexlEngine.setLenient(lenient);
      jexlEngines.put(new MultiKey(silent, lenient), jexlEngine);
    }
    {
      Boolean silent = false;
      Boolean lenient = true;
      final JexlEngine jexlEngine = new JexlEngine();
      jexlEngine.setSilent(silent);
      jexlEngine.setLenient(lenient);
      jexlEngines.put(new MultiKey(silent, lenient), jexlEngine);
    }
    {
      Boolean silent = true;
      Boolean lenient = false;
      final JexlEngine jexlEngine = new JexlEngine();
      jexlEngine.setSilent(silent);
      jexlEngine.setLenient(lenient);
      jexlEngines.put(new MultiKey(silent, lenient), jexlEngine);
    }
    {
      Boolean silent = false;
      Boolean lenient = false;
      final JexlEngine jexlEngine = new JexlEngine();
      jexlEngine.setSilent(silent);
      jexlEngine.setLenient(lenient);
      jexlEngines.put(new MultiKey(silent, lenient), jexlEngine);
    }
  }
  
  /** override map for properties in thread local to be used in a web server or the like */
  private static ThreadLocal<Map<String, Map<String, String>>> propertiesThreadLocalOverrideMap = new ThreadLocal<Map<String, Map<String, String>>>();

  
  /** used to indicate if we're in code that would be retried if there's a failure */
  private static ThreadLocal<Boolean> inRetriableCode = new InheritableThreadLocal<Boolean>();
  
  /**
   * @return true if we're in code that would be retried if there's a failure
   */
  public static boolean isInRetriableCode() {
    Boolean threadlocalBoolean = inRetriableCode.get();
    return threadlocalBoolean != null && threadlocalBoolean;
  }
  
  /**
   * used to indicate if we're in code that would be retried if there's a failure
   */
  public static void threadLocalInRetriableCodeAssign() {
    inRetriableCode.set(true);
  }

  /**
   * used to indicate if we're in code that would be retried if there's a failure
   * call within a finally block to remove
   */
  public static void threadLocalInRetriableCodeClear() {
    inRetriableCode.remove();
  }
  
  /**
   * take email addresses from a textarea and turn them into semi separated
   * @param emailAddresses
   * @return string of email addresses
   */
  public static String splitTrimEmailAddresses(String emailAddresses) {
    //this is renamed since the normalize method is difficult to find
    return normalizeEmailAddresses(emailAddresses);
  }
  
  /**
   * take email addresses from a textarea and turn them into semi separated
   * @param emailAddresses can be whitespace, comma, or semi separated
   * @return the email addresses semi separated
   */
  public static String normalizeEmailAddresses(String emailAddresses) {
    if (emailAddresses == null) {
      return null;
    }
    emailAddresses = StringUtils.replace(emailAddresses, ",", " ");
    emailAddresses = StringUtils.replace(emailAddresses, ";", " ");
    emailAddresses = StringUtils.replace(emailAddresses, "\n", " ");
    emailAddresses = StringUtils.replace(emailAddresses, "\t", " ");
    emailAddresses = StringUtils.replace(emailAddresses, "\r", " ");
    emailAddresses = join(splitTrim(emailAddresses, " "), ";");
    return emailAddresses;
  }

  /**
   *
   * @param email
   * @return true if valid, false if not
   */
  public static boolean validEmail(String email) {
    return EmailValidator.getInstance(false, true).isValid(email);
  }

  /**
   * see if a subject has an attribute
   * @param subject
   * @param attributeName
   * @return true if the subject has an attribute
   */
  public static boolean subjectHasAttribute(Subject subject, String attributeName) {
    if (subject == null) {
      return false;
    }
    String attributeValue = subject.getAttributeValue(attributeName);
    return !isBlank(attributeValue);
  }

  /**
   * match sqlLike string
   * see if a sql like string matches a real string.
   * e.g. if the input is a:b:%, and the input is: a:b:test:that, then it returns true
   * @param sqlMatcher
   * @param testText
   * @return true if matches, false if not
   */
  public static boolean matchSqlString(String sqlMatcher, String testText) {

    //first do slashes
    String regexString = StringUtils.replace(sqlMatcher, "\\", "\\\\");

    //then do everything else
    regexString = replace(regexString,
        new String[]{"$",   "^",   "*",   "(",   ")",   "+",   "[",   "{",   "]",   "}",   "|",   "\"", ".",   "?"},
        new String[]{"\\$", "\\^", "\\*", "\\(", "\\)", "\\+", "\\[", "\\{", "\\]", "\\}", "\\|", "\"", "\\.", "\\?", });

    //then do the underscores and percents
    regexString = StringUtils.replace(regexString, "_", ".");
    regexString = "^" + StringUtils.replace(regexString, "%", ".*") + "$";

    Pattern pattern = Pattern.compile(regexString, Pattern.DOTALL);
    Matcher matcher = pattern.matcher(testText);
    return matcher.matches();
  }

  /**
   * shorten a set if it is too long
   * @param <T>
   * @param theSet
   * @param maxSize
   * @return the new set
   */
  public static <T> Set<T> setShorten(Set<T> theSet, int maxSize) {

    if (length(theSet) < maxSize) {
      return theSet;
    }

    //truncate the list
    Set<T> newList = new LinkedHashSet<T>();
    int i=0;

    //TODO test this logic
    for (T t : theSet) {

      if (i>=maxSize) {
        break;
      }

      newList.add(t);
      i++;
    }
    return newList;
  }

  /**
   *
   * @param number e.g. 12345678
   * @return the string, e.g. 12,345,678
   */
  public static String formatNumberWithCommas(Long number) {
    if (number == null) {
      return "null";
    }
    DecimalFormat df = new DecimalFormat();
    return df.format(number);
  }

  /**
   * compare null safe
   * @param first
   * @param second
   * @return 0 for equal, 1 for greater, -1 for less
   */
  public static int compare(Comparable first, Comparable second) {
    if (first == second) {
      return 0;
    }
    if (first == null) {
      return -1;
    }
    if (second == null) {
      return 1;
    }
    return first.compareTo(second);
  }

  /**
   * e.g. ('g:gsa', 'jdbc')
   * @param sources is comma separated source id's
   * @return the set of sources
   */
  public static Set<Source> convertSources(String sources) {
    if (StringUtils.isBlank(sources)) {
      return null;
    }
    String[] sourceStrings = splitTrim(sources, ",");

    Set<Source> sourceSet = new HashSet<Source>();
    for (String source : sourceStrings) {
      sourceSet.add(SourceManager.getInstance().getSource(source));
    }

    return sourceSet;
  }


  /**
   * e.g. ['g:gsa', 'jdbc']
   * @param sourceIds is an array of source ids
   * @return the set of sources
   */
  public static Set<Source> convertSources(String[] sourceIds) {
    if (length(sourceIds) == 0) {
      return null;
    }
    Set<Source> sourceSet = new HashSet<Source>();
    for (String source : sourceIds) {
      if (!StringUtils.isBlank(source)) {
        sourceSet.add(SourceManager.getInstance().getSource(source));
      }
    }

    return sourceSet;
  }

  /**
   * escape single quotes in javascript
   * @param string
   * @return the escaped string
   */
  public static String escapeSingleQuotes(String string) {
    if (string == null) {
      return string;
    }
    return string.replace("'", "\'");
  }
  
  /**
   * escape double quotes in javascript
   * @param string
   * @return the escaped string
   */
  public static String escapeDoubleQuotes(String string) {
    if (string == null) {
      return string;
    }
    return string.replace("\"", "&quot;");
  }
  
  /**
   * escape double quotes in javascript
   * @param string
   * @return the escaped string
   */
  public static String escapeDoubleQuotesForString(String string) {
    if (string == null) {
      return string;
    }
    return string.replace("\"", "\\\"");
  }

  /**
   * escape double quotes in javascript
   * @param string
   * @return the escaped string
   */
  public static String escapeDoubleQuotesSlashesAndNewlinesForString(String string) {
    //do slashes first... so they dont get done twice
    string = escapeSlashesForString(string);
    string = escapeNewlinesForString(string);
    string = escapeDoubleQuotesForString(string);
    return string;
    
//    if (string == null) {
//      return string;
//    }
//    StringBuilder result = new StringBuilder();
//    char[] stringCharArray = string.toCharArray();
//    for (int i=0; i<string.length(); i++) {
//      char curChar = stringCharArray[i];
//      if (curChar == '\\') {
//        result.append("\\\\");
//      } else if (curChar == '"') {
//        result.append("\\\"");
//      } else if (curChar == '\n') {
//        result.append("\\n");
//      }
//    }
//    return string.replace("\n", "\\n");
//    return string;
  }

  /**
   * escape double quotes in javascript
   * @param string
   * @return the escaped string
   */
  public static String escapeNewlinesForString(String string) {
    if (string == null) {
      return string;
    }
    return string.replace("\n", "\\n");
  }
  
  /**
   * escape slashes
   * @param string
   * @return the escaped string
   */
  public static String escapeSlashesForString(String string) {
    if (string == null) {
      return string;
    }
    return string.replace("\\", "\\\\");
  }
  
  /**
   * e.g. ('g:gsa', 'jdbc')
   * @param sources
   * @return the in string, of sources sorted alphabetically
   * @deprecated moved to @See HibUtils
   */
  @Deprecated
  public static String convertSourcesToSqlInString(Set<Source> sources) {
    return HibUtils.convertSourcesToSqlInString(sources);
  }

  /**
   * turn some strings into a map
   * @param strings
   * @return the map (never null)
   */
  public static Map<String, String> toMap(String... strings) {
    Map<String, String> map = new LinkedHashMap<String, String>();
    if (strings != null) {
      if (strings.length % 2 != 0) {
        throw new RuntimeException("Must pass in an even number of strings: " + strings.length);
      }
      for (int i=0;i<strings.length;i+=2) {
        map.put(strings[i], strings[i+1]);
      }
    }
    return map;
  }

  /**
   * turn some strings into a map
   * @param stringObjects is an array of String,Object,String,Object etc where the
   * Strings are the key, and the Object is the value
   * @return the map (never null)
   */
  public static Map<String, Object> toStringObjectMap(Object... stringObjects) {
    Map<String, Object> map = new LinkedHashMap<String, Object>();
    if (stringObjects != null) {
      if (stringObjects.length % 2 != 0) {
        throw new RuntimeException("Must pass in an even number of strings: " + stringObjects.length);
      }
      for (int i=0;i<stringObjects.length;i+=2) {
        String key = (String)stringObjects[i];
        map.put(key, stringObjects[i+1]);
      }
    }
    return map;
  }

  /**
   * convert millis to friendly string
   * @param duration
   * @return the friendly string
   */
  public static String convertMillisToFriendlyString(Integer duration) {
    if (duration == null) {
      return convertMillisToFriendlyString((Long)null);
    }
    return convertMillisToFriendlyString(new Long(duration.intValue()));
  }

  /**
   * convert millis to friendly string
   * @param duration
   * @return the friendly string
   */
  public static String convertMillisToFriendlyString(Long duration) {

    if (duration == null) {
      return "";
    }

    if (duration < 1000) {
      return duration + "ms";
    }

    long ms = duration % 1000;
    duration = duration / 1000;
    long s = duration % 60;
    duration = duration / 60;

    if (duration == 0) {
      return s + "s, " + ms + "ms";
    }

    long m = duration % 60;
    duration = duration / 60;

    if (duration == 0) {
      return m + "m, " + s + "s, " + ms + "ms";
    }

    long h = duration % 24;
    duration = duration / 24;

    if (duration == 0) {
      return h + "h, " + m + "m, " + s + "s, " + ms + "ms";
    }

    long d = duration;

    return d + "d, " + h + "h, " + m + "m, " + s + "s, " + ms + "ms";
  }

  /**
   * Delete a file, throw exception if cannot
   * @param file
   */
  public static void deleteFile(File file) {
    //delete and create
    if (file.exists()) {
      if (!file.delete()) {
        throw new RuntimeException("Couldnt delete file: " + file.toString());
      }
    }
  }


  /**
   * return the arg after the argBefore, or null if not there, or exception
   * if argBefore is not found
   * @param args
   * @param argBefore
   * @return the arg
   */
  public static String argAfter(String[] args, String argBefore) {
    if (length(args) <= 1) {
      return null;
    }
    int argBeforeIndex = -1;
    for (int i=0;i<args.length;i++) {
      if (equals(args[i], argBefore)) {
        argBeforeIndex = i;
        break;
      }
    }
    if (argBeforeIndex == -1) {
      throw new RuntimeException("Cant find arg before");
    }
    if (argBeforeIndex < args.length - 1) {
      return args[argBeforeIndex + 1];
    }
    return null;
  }

  /**
   * append and maybe put a separator in there
   * @param result
   * @param separatorIfResultNotEmpty
   * @param stringToAppend
   */
  public static void append(StringBuilder result,
      String separatorIfResultNotEmpty, String stringToAppend) {
    if (result.length() != 0) {
      result.append(separatorIfResultNotEmpty);
    }
    result.append(stringToAppend);
  }

  /**
   *
   */
  public static final String LOG_ERROR = "Error trying to make parent dirs for logger or logging first statement, check to make " +
                "sure you have proper file permissions, and that your servlet container is giving " +
                "your app rights to access the log directory (e.g. for tomcat set TOMCAT5_SECURITY=no), g" +
                "oogle it for more info";

  /**
   * The number of bytes in a kilobyte.
   */
  public static final long ONE_KB = 1024;

  /**
   * The number of bytes in a megabyte.
   */
  public static final long ONE_MB = ONE_KB * ONE_KB;

  /**
   * The number of bytes in a gigabyte.
   */
  public static final long ONE_GB = ONE_KB * ONE_MB;

  /**
   * Grouper home dir
   */
  static String grouperHome;

  static {

    String theGrouperHome = System.getProperty("grouper.home");
    if (isBlank(theGrouperHome)) {
      grouperHome = new File("").getAbsolutePath();
    } else {
      grouperHome = theGrouperHome;
    }
  }


  /**
   * Returns a human-readable version of the file size (original is in
   * bytes).
   *
   * @param size The number of bytes.
   * @return     A human-readable display value (includes units).
   * @todo need for I18N?
   */
  public static String byteCountToDisplaySize(long size) {
    String displaySize;

    if (size / ONE_GB > 0) {
      displaySize = String.valueOf(size / ONE_GB) + " GB";
    } else if (size / ONE_MB > 0) {
      displaySize = String.valueOf(size / ONE_MB) + " MB";
    } else if (size / ONE_KB > 0) {
      displaySize = String.valueOf(size / ONE_KB) + " KB";
    } else {
      displaySize = String.valueOf(size) + " bytes";
    }

    return displaySize;
  }
  /**
   * get a logger, and auto-create log dirs if havent done yet
   * @param theClass
   * @return the logger
   */
  public static Log getLog(Class<?> theClass) {
    logDirsCreateIfNotDone();
    return new GrouperLogger(LogFactory.getLog(theClass), theClass.getName());
  }

  /**
   * see if created log dirs
   */
  private static boolean logDirsCreated = false;


  public static void fileCopy(File src, File dest) {
    try {
      FileUtils.copyFile(src, dest);
    } catch (IOException ioe) {
      throw new RuntimeException("Problem copying: " + (src == null ? null : src.getAbsolutePath()) + " to: " + (dest == null ? null : dest.getAbsolutePath()));
    }
  }
  
  /**
   * 
   * @param exampleResource
   * @param resource
   */
  public static void fileCopyExampleResourceIfNotExist(String exampleResource, String resource) {
    try {
      // this could be in a jar
      if (GrouperUtil.computeUrl(resource, true) != null) {
        return;
      }
      File fileResource = GrouperUtil.fileFromResourceName(resource);
      if (fileResource == null || !fileResource.exists()) {
        throw new RuntimeException("File doesnt exist: " + resource);
      }
      // works, we good
    } catch (RuntimeException re) {
      try {
        // copy example?
        File exampleFile = GrouperUtil.fileFromResourceName(exampleResource);
        
        fileCopy(exampleFile, new File(exampleFile.getParentFile() + File.separator + resource));
      } catch (RuntimeException re2) {
        //ignore and rethrow
        throw re;
      }
    }

  }
  
  /**
   * auto-create log dirs if not done yet
   */
  public static void logDirsCreateIfNotDone() {
    if (logDirsCreated) {
      return;
    }
    logDirsCreated = true;

    String location = "log4j2.xml";
    
    fileCopyExampleResourceIfNotExist("log4j2.example.xml", location);
    
//    URL url = computeUrl(location, false);
//    
//    // Instantiate the Factory
//    DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
//
//    try {
//
//        // parse XML file
//        DocumentBuilder db = dbf.newDocumentBuilder();
//
//        Document doc = db.parse(url.openStream());
//    
//    Properties properties = propertiesFromResourceName(location);
//    Set<String> keySet = (Set<String>)(Object)properties.keySet();
//    for (String key : keySet) {
//      //if its a file property
//      if (key.endsWith(".File")) {
//        try {
//          String fileName = properties.getProperty(key);
//          if(fileName.startsWith("${grouper.home}")) {
//            if(grouperHome==null) {
//            throw new IllegalStateException("The System property grouper.home is referenced in log4j configuration " +
//                "however, it is not set.");
//            }
//            if (!grouperHome.endsWith("/") && !grouperHome.endsWith("\\")) {
//              fileName = grouperHome + File.separator + fileName.substring(15);
//            } else {
//              fileName = grouperHome + fileName.substring(15);
//            }
//          }
//          File file = new File(fileName);
//          File parent = file.getParentFile();
//
//          if (parent != null && !parent.exists()) {
//            //dont have a logger yet, so just print to stdout
//            System.out.println("Grouper warning: parent dir of log file doesnt exist: " + fileCanonicalPath(parent));
//            //create the parent
//            mkdirs(parent);
//            System.out.println("Grouper note: auto-created parent dir of log file: " + fileCanonicalPath(parent));
//
//          }
//
//        } catch (RuntimeException re) {
//          //this is bad, print to stderr rightaway (though might dupe)
//          System.err.println(LOG_ERROR);
//          re.printStackTrace();
//          throw new RuntimeException(LOG_ERROR, re);
//        }
//      }
//    }
  }

  /**
   * find a next exception in the stack and log it
   * @param log logger
   * @param throwable exception to look for next exceptions in
   * @param timeToLive so we dont loop forever
   */
  public static void logErrorNextException(Log log, Throwable throwable, int timeToLive) {
    if (throwable == null) {
      return;
    }
    if (timeToLive < 0) {
      throw new RuntimeException("TimeToLive less than 0", throwable);
    }
    //this is only applicable to sql exceptions
    if (throwable instanceof SQLException) {
      SQLException sqlException = (SQLException)throwable;
      SQLException nextException = sqlException.getNextException();
      if (nextException != null) {
        if (isInRetriableCode()) {
          log.info("Next exception (note, this will be retried so it might not be an issue)", nextException);
        } else {
          log.error("Next exception", nextException);
        }
        //maybe there are nested next exceptions....
        logErrorNextException(log, nextException, timeToLive-1);
      }
    }
    //recurse to find the next exception
    Throwable cause = throwable.getCause();
    if (cause != null) {
      logErrorNextException(log, cause, timeToLive-1);
    }

  }

  /**
   * see if options have a specific option by int bits
   * @param options
   * @param option
   * @return if the option is there
   */
  public static boolean hasOption(int options, int option) {
    return (options & option) > 0;
  }

  /** keep a cache of db change whitelists */
  private static Set<MultiKey> dbChangeWhitelist = new HashSet<MultiKey>();

  /**
   * store if we are writing default logs to console
   */
  private static Boolean printGrouperLogsToConsole = null;

  /**
   * if the grouper logs go to the console or not
   * @return if
   */
  public static boolean isPrintGrouperLogsToConsole() {
    if (printGrouperLogsToConsole == null) {
      logDirPrint();
    }
    return printGrouperLogsToConsole;
  }

  /**
   * get canonical path of file
   * @param file
   * @return the path
   */
  public static String fileCanonicalPath(File file) {
    try {
      return file.getCanonicalPath();
    } catch (IOException ioe) {
      throw new RuntimeException("Problem with file: " + file.getAbsolutePath(), ioe);
    }
  }

  /**
   * log dir message
   */
  private static String logDirMessage = null;

  /**
   * print the log dir to the console so the logs are easy to find
   * @return the log dir message
   */
  public static String logDirPrint() {
    logDirsCreateIfNotDone();
    //only do this once
    if (printGrouperLogsToConsole != null) {
      return logDirMessage;
    }
    StringBuilder resultMessage = new StringBuilder();
    printGrouperLogsToConsole = false;

    Logger rootLogger = LogManager.getLogger("edu.internet2.middleware.grouper");
    StringBuilder rootLoggerAppender = new StringBuilder();
    boolean writesLogs = false;
    String logLevel = null;
    String log4jPropertiesFrom;
    boolean isErrorEnabled = false;
    boolean isWarnEnabled = false;

    try {
      log4jPropertiesFrom =
              ((org.apache.logging.log4j.core.Logger) rootLogger).getContext().getConfiguration().getConfigurationSource().getLocation();
    } catch (Exception e) {
      log4jPropertiesFrom = "log4j2.xml (failed to to determine exact location)";
    }

    while (rootLogger != null && !writesLogs) {

      if (logLevel == null) {
        if (rootLogger.isTraceEnabled()) {
          logLevel = "TRACE";
        } else if (rootLogger.isDebugEnabled()) {
          logLevel = "DEBUG";
        } else if (rootLogger.isInfoEnabled()) {
          logLevel = "INFO";
        } else if (rootLogger.isWarnEnabled()) {
          logLevel = "WARN";
        } else if (rootLogger.isErrorEnabled()) {
          logLevel = "ERROR";
        } else if (rootLogger.isFatalEnabled()) {
          logLevel = "FATAL";
        }

        if (!isErrorEnabled) {
          isErrorEnabled = rootLogger.isErrorEnabled();
        }
        if (!isWarnEnabled) {
          isWarnEnabled = rootLogger.isWarnEnabled();
        }

      }

      Map<String, Appender> appenderMap = ((org.apache.logging.log4j.core.Logger) rootLogger).getAppenders();
      for (Appender appender : appenderMap.values()) {
        writesLogs = true;
        if (appender instanceof ConsoleAppender) {
          printGrouperLogsToConsole = true;
          rootLoggerAppender.append("console, ");
        } else if (appender instanceof FileAppender || appender instanceof RollingFileAppender) {
          String path = (appender instanceof FileAppender)
                  ? ((FileAppender) appender).getFileName()
                  : ((RollingFileAppender) appender).getFileName();
          if (isBlank(path)) {
            resultMessage.append("Grouper error, file appender path is empty, maybe dir doesn't exist\n");
          } else {
            File logFile = new File(path);
            if (logFile.getParentFile() != null && !logFile.getParentFile().exists()) {
              resultMessage.append("Grouper warning: parent dir of log file doesn't exist: " + logFile.getAbsolutePath() + "\n");
              mkdirs(logFile.getParentFile());
              resultMessage.append("Grouper note: auto-created parent dir of log file: " + logFile.getAbsolutePath() + "\n");
            }
            rootLoggerAppender.append(logFile.getAbsolutePath()).append(", ");
          }
        } else {
          rootLoggerAppender.append("appender type: " + appender.getClass().getSimpleName()).append(", ");
        }

      }

      rootLogger = ((org.apache.logging.log4j.core.Logger) rootLogger).getParent();

    }

    if (!writesLogs || !isErrorEnabled) {
      resultMessage.append("Grouper warning, it is detected that you are not logging errors for " +
              "package edu.internet2.middleware.grouper, you should enable logging at " +
              "least at the WARN level in log4j.properties\n");
    } else if (isErrorEnabled && !isWarnEnabled) {
        resultMessage.append("Grouper warning, it is detected that you are logging " +
                "edu.internet2.middleware.grouper as ERROR and not WARN level.  It is " +
                "recommended to log at at least WARN level in log4j.properties\n");
    }

    resultMessage.append("Grouper is logging to file:   " + rootLoggerAppender + "at min level "
          + logLevel + " for package: edu.internet2.middleware.grouper, based on logging properties from " + log4jPropertiesFrom + "\n");

    if (!writesLogs) {
      resultMessage.append("Grouper logs are not using log4j: " + (rootLogger == null ? null : rootLogger.getClass()) + "\n");
    }

   logDirMessage = resultMessage.toString();
    return logDirMessage;
  }

  /**
   * return the suffix after a char.  If the char doesnt exist, just return the string
   * @param input string
   * @param theChar char
   * @return new string
   */
  public static String suffixAfterChar(String input, char theChar) {
    if (input == null) {
      return null;
    }
    //get the real type off the end
    int lastIndex = input.lastIndexOf(theChar);
    if (lastIndex > -1) {
      input = input.substring(lastIndex + 1, input.length());
    }
    return input;
  }

  /**
   * get the oracle underscore name e.g. javaNameHere -> JAVA_NAME_HERE
   *
   * @param javaName
   *          the java convention name
   *
   * @return the oracle underscore name based on the java name
   */
  public static String oracleStandardNameFromJava(String javaName) {

    StringBuilder result = new StringBuilder();

    if ((javaName == null) || (0 == "".compareTo(javaName))) {
      return javaName;
    }

    //if package is specified, only look at class name
    javaName = suffixAfterChar(javaName, '.');

    //dont check the first char
    result.append(javaName.charAt(0));

    char currChar;

    boolean previousCap = false;

    //loop through the string, looking for uppercase
    for (int i = 1; i < javaName.length(); i++) {
      currChar = javaName.charAt(i);

      //if uppcase append an underscore
      if (!previousCap && (currChar >= 'A') && (currChar <= 'Z')) {
        result.append("_");
      }

      result.append(currChar);
      if ((currChar >= 'A') && (currChar <= 'Z')) {
        previousCap = true;
      } else {
        previousCap = false;
      }
    }

    //this is in upper-case
    return result.toString().toUpperCase();
  }


  /**
   * see if two maps are the equivalent (based on number of entries,
   * and the equals() method of the keys and values)
   * @param <K>
   * @param <V>
   * @param first
   * @param second
   * @return true if equal
   */
  public static <K,V> boolean mapEquals(Map<K,V> first, Map<K,V> second) {
    Set<K> keysMismatch = new HashSet<K>();
    mapDifferences(first, second, keysMismatch, null);
    //if any keys mismatch, then not equal
    return keysMismatch.size() == 0;

  }

  /**
   * empty map
   */
  private static final Map EMPTY_MAP = Collections.unmodifiableMap(new HashMap());

  /**
   * see if two maps are the equivalent (based on number of entries,
   * and the equals() method of the keys and values)
   * @param <K>
   * @param <V>
   * @param first map to check diffs
   * @param second map to check diffs
   * @param differences set of keys (with prefix) of the diffs
   * @param prefix for the entries in the diffs (e.g. "attribute__"
   */
  public static <K,V> void mapDifferences(Map<K,V> first, Map<K,V> second, Set<K> differences, String prefix) {
    if (first == second) {
      return;
    }
    //put the collections in new collections so we can remove and keep track
    if (first == null) {
      first = EMPTY_MAP;
    }
    if (second == null) {
      second = EMPTY_MAP;
    } else {
      //make linked so the results are ordered
      second = new LinkedHashMap<K,V>(second);
    }
    int firstSize = first == null ? 0 : first.size();
    int secondSize = second == null ? 0 : second.size();
    //if both empty then all good
    if (firstSize == 0 && secondSize == 0) {
      return;
    }

    for (K key : first.keySet()) {

      if (second.containsKey(key)) {
        V firstValue = first.get(key);
        V secondValue = second.get(key);
        //keep track by removing from second
        second.remove(key);
        if (equals(firstValue, secondValue)) {
          continue;
        }
      }
      differences.add(isNotBlank(prefix) ? (K)(prefix + key) : key);
    }
    //add the ones left over in the second map which are not in the first map
    for (K key : second.keySet()) {
      differences.add(isNotBlank(prefix) ? (K)(prefix + key) : key);
    }
  }

  /**
   * sleep, if interrupted, throw runtime
   * @param millis
   */
  public static void sleep(long millis) {
    if (millis == 0) {
      return;
    }
    try {
      Thread.sleep(millis);
    } catch (InterruptedException ie) {
      throw new RuntimeException(ie);
    }
  }

  /**
   *
   * @param seconds
   */
  public static void sleepWithStdoutCountdown(int seconds) {
    for (int i=seconds;i>0;i--) {
      System.out.println("Sleeping: " + i);
      sleep(1000);
    }
  }

  /**
   * encrypt a message to SHA
   * @param plaintext
   * @return the hash
   */
  public synchronized static String encryptSha(String plaintext) {
    MessageDigest md = null;
    try {
      md = MessageDigest.getInstance("SHA"); //step 2
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException(e);
    }
    try {
      md.update(plaintext.getBytes("UTF-8")); //step 3
    } catch (UnsupportedEncodingException e) {
      throw new RuntimeException(e);
  }
    byte raw[] = md.digest(); //step 4
    byte[] encoded = Base64.encodeBase64(raw); //step 5
    String hash = new String(encoded);
    //String hash = (new BASE64Encoder()).encode(raw); //step 5
    return hash; //step 6
  }

  /**
   * encrypt a message to SHA
   * @param plaintext
   * @return the hash
   */
  public synchronized static String encryptShaHex(String plaintext) {
    MessageDigest md = null;
    try {
      md = MessageDigest.getInstance("SHA"); //step 2
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException(e);
    }
    try {
      md.update(plaintext.getBytes("UTF-8")); //step 3
    } catch (UnsupportedEncodingException e) {
      throw new RuntimeException(e);
  }
    byte raw[] = md.digest(); //step 4
    String hex = HexFormat.of().formatHex(raw);
    return hex; //step 6
  }

  /**
   * If we can, inject this into the exception, else return false
   * @param t
   * @param message
   * @return true if success, false if not
   */
  public static boolean injectInException(Throwable t, String message) {

    String throwableFieldName = GrouperConfig.retrieveConfig().propertyValueString("throwable.data.field.name");

    if (isBlank(throwableFieldName)) {
      //this is the field for sun java 1.5
      throwableFieldName = "detailMessage";
    }
    try {
      String currentValue = t.getMessage();
      if (!isBlank(currentValue)) {
        currentValue += ",\n" + message;
      } else {
        currentValue = message;
      }
      assignField(t, throwableFieldName, currentValue);
      return true;
    } catch (Throwable t2) {
      //dont worry about what the problem is, return false so the caller can log
      return false;
    }

  }

  /**
   * see if there is a grouper properties db match
   * @param whitelist true if whitelist, false if blacklist
   * @param user is the db user
   * @param url is the db url
   * @return true if found match, false if not
   */
  public static boolean findGrouperPropertiesDbMatch(boolean whitelist, String user, String url) {

    //lets check the whitelist and blacklist first
    Properties grouperProperties = GrouperConfig.retrieveConfig().properties();

    //check blacklist
    //db.change.deny.user.0=
    //db.change.deny.url.0=
    //db.change.allow.user.0=grouper
    //db.change.allow.url.0=jdbc:mysql://localhost:3306/grouper

    int index = 0;
    String typeString = whitelist ? "allow" : "deny";
    while (true) {
      String currentUser = trim(grouperProperties.getProperty(
          "db.change." + typeString + ".user." + index));
      String currentUrl = trim(grouperProperties.getProperty(
          "db.change." + typeString + ".url." + index));

      //if we are done checking
      if (isBlank(currentUser) || isBlank(currentUrl)) {
        break;
      }
      if (equals(currentUser, user) && equals(currentUrl, url)) {
        return true;
      }
      index++;
    }
    return false;
  }

  /** prompt key for schema export */
  public static String PROMPT_KEY_SCHEMA_EXPORT_ALL_TABLES = "schemaexport all tables";

  /** prompt key for reset data */
  public static String PROMPT_KEY_RESET_DATA = "delete all grouper data";

  /** dont prompt while testing etc, but make sure there has been at least one prompt */
  public static boolean stopPromptingUser = false;

  /** if string is not in here, echo to screen */
  private static Set<String> stopPromptingUserPrintlns = new HashSet<String>();

  /**
   * prompt the user about db changes
   * @param reason e.g. delete all tables
   * @param checkResponse true if the response from the user should be checked, or just display the prompt
   */
  public static void promptUserAboutDbChanges(String reason, boolean checkResponse) {

    Properties grouperHibernateProperties = GrouperHibernateConfig.retrieveConfig().properties();

    String url = trim(grouperHibernateProperties.getProperty("hibernate.connection.url"));
    String user = trim(grouperHibernateProperties.getProperty("hibernate.connection.username"));

    promptUserAboutChanges(reason, checkResponse, "db", url, user);
  }

  /**
   * convert from uid=someapp,ou=people,dc=myschool,dc=edu
   * baseDn is edu
   * searchDn is myschool
   * to people:someapp
   * i.e. take apart a bushy dns
   * @param dn
   * @param baseDn if there is one, take it off
   * @param searchDn if there is one after the baseDn is off, take it off
   * @return the subpath
   */
  public static String ldapConvertDnToSubPath(String dn, String baseDn, String searchDn) {

    // not sure why this would happen...
    if (StringUtils.isBlank(dn)) {
      return dn;
    }

    if (!StringUtils.isBlank(baseDn)) {
      if (dn.endsWith(baseDn)) {
        dn = dn.substring(0, dn.length() - (baseDn.length()+1));
      }
    }
    if (!StringUtils.isBlank(searchDn)) {
      if (dn.endsWith(searchDn)) {
        dn = dn.substring(0, dn.length() - (searchDn.length()+1));
      }
    }
    // not sure why this would happen...
    if (StringUtils.isBlank(dn)) {
      return dn;
    }
    
    Dn theDn = new Dn(dn);
    List<String> values = new ArrayList<>();
    for (RDn rdn : theDn.getRDns()) {
      values.add(rdn.getNameValue().getStringValue());
    }
    Collections.reverse(values);
    return String.join(":", values);
  }

  /**
   * convert from uid=someapp,ou=people,dc=myschool,dc=edu
   * to someapp
   * @param dn
   * @return
   */
  public static String ldapConvertDnToSpecificValue(String dn) {

    // not sure why this would happen...
    if (StringUtils.isBlank(dn)) {
      return dn;
    }
    Dn theDn = new Dn(dn);
    return theDn.getRDn().getNameValue().getStringValue();
  }

  /**
   * This takes a string of attribute=value and makes sure that special, dn-relevant characters
   * are escaped, particularly commas, pluses, etc
   * @param rdnString An RDN: attribute=value
   * @return
   */
  public static String ldapEscapeRdn(String rdnString) {

    String rdnAttribute = StringUtils.substringBefore(rdnString, "=");
    String rdnValue     = StringUtils.substringAfter(rdnString, "=");

    if ( StringUtils.isEmpty(rdnAttribute) || StringUtils.isEmpty(rdnValue) ) {
      throw new RuntimeException("Unable to parse and escape rdn: '" + rdnString + "'");
    }

    // This is wrapping the Value in quotes so the RDN class will consider
    // all the dn-relevant characters (eg: ,+;) as escaped
    return new RDn(rdnString).format(new DefaultRDnNormalizer(new MinimalAttributeValueEscaper(), s -> s, s -> s));
  }

  /**
   * This takes a string of value and makes sure that special, dn-relevant characters
   * are escaped, particularly commas, pluses, etc
   * @param rdnValue An RDN value: value
   * @return the escaped value
   */
  public static String ldapEscapeRdnValue(String rdnValue) {
    // This is wrapping the Value in quotes so the RDN class will consider
    // all the dn-relevant characters (eg: ,+;) as escaped
    //add a sample prefix, and then strip it off
    DefaultAttributeValueEscaper escaper = new DefaultAttributeValueEscaper();
    return escaper.escape(rdnValue);
  }

  /**
   * active directory date from millis 1970 date
  * @return the AD date
   */
  public static long ldapAdDateCurrent() {
    return ldapAdDateFromMillis1970(System.currentTimeMillis());
  }

  /**
   * active directory date from millis 1970 date
   * @param millisSince1970
   * @return the AD date
   */
  public static long ldapAdDateFromMillis1970(long millisSince1970) {
    
    //  Calendar calendar = java.util.Calendar.getInstance();
    //
    //  calendar.setTime(new Date("1/1/1601"));
    //  long base_1601_time = calendar.getTimeInMillis();
    //
    //  calendar.setTime(new Date("1/1/1970"));
    //  long base_1970_time = calendar.getTimeInMillis();
    //
    //  // 11644473600000
    //  long ms_offset = base_1970_time - base_1601_time;

    return (millisSince1970 + 11644473600000L) * 10000;
  }
  
  /**
   * 
   * @param groupName
   * @param rdnAttributeName
   * @param ouAttributeName
   * @param performRdnEscaping
   * @param performFilterEscaping
   * @return
   */
  public static String ldapBushyDn(String groupName, String rdnAttributeName,
      String ouAttributeName,
      boolean performRdnEscaping, boolean performFilterEscaping) {
    return ldapBushyDn(groupName, rdnAttributeName, null, ouAttributeName, performRdnEscaping, performFilterEscaping);
  }

  /**
   * 
   * @param groupName
   * @param rdnAttributeName
   * @param rdnAttributeValue
   * @param ouAttributeName
   * @param performRdnEscaping
   * @param performFilterEscaping
   * @return
   */
  public static String ldapBushyDn(String groupName, String rdnAttributeName,
      String rdnAttributeValue, String ouAttributeName,
      boolean performRdnEscaping, boolean performFilterEscaping) {

    StringBuilder result = new StringBuilder();
    
    List<String> namePieces=Arrays.asList(groupName.split(":"));
    Collections.reverse(namePieces);

    /// Work through the pieces backwards. The first is rdn=X and the others are ou=X
    for (int i=0; i<namePieces.size(); i++) {
      if ( result.length() != 0 ) {
        result.append(',');
      }
      
      RDn rdn;
      String piece;
      
      if (i==0 && rdnAttributeValue != null) {
        piece = rdnAttributeValue;
      } else {
        piece = namePieces.get(i);        
      }

      // Look for filter-relevant characters if this will be used in a filter
      if ( performFilterEscaping ) {
        piece = ldapFilterEscape(piece);
      }

      if (i==0) {
        rdn = new RDn(rdnAttributeName, piece);
      } else {
        rdn = new RDn(ouAttributeName, piece);
      }

      if ( performRdnEscaping ) {
        result.append(rdn.format(new DefaultRDnNormalizer(new MinimalAttributeValueEscaper(), s -> s, s -> s)));
      } else {
        result.append(rdn.format());
      }
    }

    return result.toString();

  }
  
  public static String ldapFilterEscape(String s) {
    return FilterUtils.escape(s);
  }
  
  
  /**
   * @see #ldapConvertDnToSpecificValue(String)
   * @deprecated use GrouperUtil.ldapConvertDnToSpecificValue(String)
   */
  @Deprecated
  public static String convertDnToSpecificValue(String dn) {
    return GrouperUtil.ldapConvertDnToSpecificValue(dn);
  }
  
  /**
   * @see #ldapConvertDnToSpecificValueOrGroup(String, String, String, boolean, boolean)
   * @deprecated use GrouperUtil.ldapConvertDnToSpecificValueOrGroup(String, String, String, boolean, boolean)
   */
  @Deprecated
  public static String convertDnToSpecificValueOrGroup(String dn, String groupPrefix, 
      String groupSuffix, boolean createGroupIfNotThere, boolean idOrIdentifier) {
    return ldapConvertDnToSpecificValueOrGroup(dn, groupPrefix, 
        groupSuffix, createGroupIfNotThere, idOrIdentifier);
  }
  
  /**
   * convert from uid=someapp,ou=people,dc=myschool,dc=edu to someapp and allow groups
   * @param dn full dn
   * @param groupSuffix group suffix e.g. ,OU=Groups,DC=dev,DC=umontreal,DC=ca
   * @param groupPrefix group prefix e.g. umontreal:adgroups: 
   * if null then no prefix
   * @param createGroupIfNotThere if we should see if group exists and if not, create
   * @param idOrIdentifier true for Id (uuid), false for Identifier of group (name)
   * @return the subjectId or Identifier
   */
  public static String ldapConvertDnToSpecificValueOrGroup(String dn, String groupPrefix, 
      String groupSuffix, boolean createGroupIfNotThere, boolean idOrIdentifier) {

    //not sure why this would happen 
    if (dn == null) {
      return dn;
    }

    boolean isGroup = dn.toLowerCase().endsWith(groupSuffix.toLowerCase());
    
    if (isGroup) {
      String cn = dn.substring(0, dn.length() - groupSuffix.length());

      if (StringUtils.countMatches(cn, "=") != 1) {
        throw new RuntimeException("Why is there not 1 equals in this CN??? '" + cn + "'");
      }

      //this should be CN=groupName, convert to groupName 
      cn = GrouperUtil.prefixOrSuffix(cn, "=", false);

      String groupName = StringUtils.isBlank(groupPrefix) ? cn : (groupPrefix + cn);
      
      Group group = GrouperDAOFactory.getFactory().getGroup().findByName(groupName,
          false, null);

      if (createGroupIfNotThere) {
        if (group == null) {

          group = new GroupSave(GrouperSession.staticGrouperSession())
              .assignName(groupName).assignCreateParentStemsIfNotExist(true).save();
        }        
      }

      if (group == null) {
        
        LOG.error("Why is group null??? " + groupName);
        return null;
      }
      
      return idOrIdentifier ? group.getId() : group.getName();

    }
    //not a group 
    return convertDnToSpecificValue(dn);
  }
  
  /**
   * @see #ldapConvertDnToSubPath(String, String, String)
   * @deprecated use GrouperUtil.ldapConvertDnToSubPath(String, String, String)
   */
  @Deprecated
  public static String convertDnToSubPath(String dn, String baseDn, String searchDn) {
    return GrouperUtil.ldapConvertDnToSubPath(dn, baseDn, searchDn);
  }

  /**
   * cache for if cn is person or group
   * cn -> is Person; true = person, false = group, store in memory for 3 hours
   */
  private static GrouperCache<String, Boolean> ldapCacheIsPerson;

  /**
   * cache for DN to group name
   * dn -> group ID store for 3 hours
   */
  private static GrouperCache<String, String> ldapCacheDnToGroupName;

  /**
   * @see #ldapConvertAdMemberDnToSpecificValue(String, String, String, String, boolean)
   * @deprecated use ldapConvertAdMemberDnToSpecificValue
   */
  @Deprecated
  public static String convertAdMemberDnToSpecificValue(String ldapConfigId, String dn, String baseDn, String grouperBaseStem, boolean idOrIdentifier) {
    return ldapConvertAdMemberDnToSpecificValue(ldapConfigId, dn, baseDn, grouperBaseStem, idOrIdentifier);
  }

  /**
   * convert a user dn to a user CN, and a group dn to a group ID or Uuid
   * @param baseDn e.g. OU=People,DC=devsim,DC=umontreal,DC=ca
   * @param dn of group member
   * @param grouperBaseStem is the base stem where the groups go.  e.g. my:groups:
   * @param idOrIdentifier true for id (group id), false for identifier (group name)
   * @return CN for person, Uuid or Group name for a group
   */
  public static String ldapConvertAdMemberDnToSpecificValue(String ldapConfigId, String dn, String baseDn, String grouperBaseStem, boolean idOrIdentifier) {
    if (LOG.isDebugEnabled()) {
      LOG.debug("Start conversion of DN '" + dn + "'");
    }
    
    if (StringUtils.isBlank(dn)) {
      return dn;
    }
    
    // see if the dn is in the space that is managed by grouper
    if (dn.indexOf(baseDn) < 0) {
      LOG.error("Group member isn't managed in Grouper : " + dn);
      return dn;  // this will cause an error since the subject cant be found...
    }
      
    // Get the CN/sAMAccountName from the DN
    String cn = convertDnToSpecificValue(dn);

    // see if it is a person or group
    Boolean isPerson = ldapCacheIsPerson.get(cn);

    // ID is not cached, get the value from LDAP
    if (isPerson == null) {

      // Send a request to LDAP.  Note, in the future we can make this part of the original filter maybe
      List<String> results = LdapSessionUtils.ldapSession().list(String.class, ldapConfigId,
          "", null, "(&(sAMAccountName=" + cn +")(objectClass=person))","sAMAccountName");
      
      // If no results were found, it means it didn't pass through the (objectClass=person) filter
      isPerson = new Boolean(results.size() > 0);
      
      // Put the result in the cache
      ldapCacheIsPerson.put(cn, isPerson);
      
      if (LOG.isDebugEnabled()) {
        LOG.debug("Object not found in cache, result : " + cn + " = " + (isPerson ? "user" : "group"));
      }
      
    } else {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Object was found in cache, result : " + cn + " = " + (isPerson ? "user" : "group"));
      }
    }

    // if its a person return the cn (samaccountname)
    if (isPerson) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("DN: '" + dn + "' converted to CN '" + cn + "'");
      }      
      return cn;
    }
    
    // convert the DN to a grouper group
    String groupName = convertDnToGroupName(dn, baseDn, grouperBaseStem); 
    
    // see if the group exists
    Group group = GrouperDAOFactory.getFactory().getGroup().findByName(groupName, false, null) ;
    if (group == null) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Group doesnt exist, creating: '" + groupName +"'");
      }

      // If the group which is a member doesnt exist, create it
      //
      group = new GroupSave(GrouperSession.staticGrouperSession())
              .assignName(groupName)
              .assignCreateParentStemsIfNotExist(true)
              .save();
    }

  
    // return the ID of the group
    if (LOG.isDebugEnabled()) {
      LOG.debug("DN: '" + dn + "' converted to group: '" + group.getName() + "' and id: '" + group.getId() + "'");
    }
    
    return idOrIdentifier ? group.getId() : group.getName();
  }

  /**
   * @see #ldapConvertDnToGroupName(String, String, String)
   * @deprecated use ldapConvertDnToGroupName
   */
  @Deprecated
  public static String convertDnToGroupName(String dn, String baseDn, String grouperBaseStem) {
    return ldapConvertDnToGroupName(dn, baseDn, grouperBaseStem);
  }

  /**
   * convert a DN to a group name
   * @param dn 
   * @param baseDn e.g. OU=People,DC=devsim,DC=umontreal,DC=ca
   * @param grouperBaseStem is the base stem where the groups go.  e.g. my:groups:
   * @return the subject identifier (group name)
   */
  public static String ldapConvertDnToGroupName(String dn, String baseDn, String grouperBaseStem) {
    // see it is already in the cache
    String cachedGroupID = ldapCacheDnToGroupName.get(dn);
    if (cachedGroupID != null) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("DN of groupe as in the cache cache, DN='" + dn + "' --> GroupID='" + cachedGroupID + "'");
      }
      return cachedGroupID;
    }
    
    // convert the dn of the grouper group to group name in grouper :
    // from : CN=dgtic-dev-deleg,OU=Groupes,OU=dgtic,OU=People,DC=devsim,DC=umontreal,DC=ca
    // to   : udem:dgtic:Groupes:dgtic-dev-deleg
    
    // take out the part of the name which is the baseDn and not part of grouper
    String partDn = dn.substring(0, dn.indexOf(baseDn));
    String[] splitDn = GrouperUtil.splitTrim(partDn, ",");

    // convert the rest of the bushy group part of dn to the group name
    StringBuilder groupName = new StringBuilder();
    for (String element : splitDn) {
      if (element.indexOf('=') >= 0) {  // Avoid empty elements (e.g. if you have a ',' at the end)
        groupName.insert(0, element.substring(element.indexOf('=') + 1)).insert(0,':');
      }
    }
    
    // add the base stem if it is there
    if (!StringUtils.isBlank(grouperBaseStem)) {
      groupName.insert(0, grouperBaseStem);
    } else {
      //if it starts with a colon, delete it
      if (groupName.charAt(0) == ':') {
        groupName.deleteCharAt(0);
      }
    }
    
    ldapCacheDnToGroupName.put(dn, groupName.toString());
    return groupName.toString();
  }

  /**
   * @see #ldapConvertLDAPMemberDnToSubjectIdOrGroup(String, String, String, String, String, boolean)
   * @deprecated use ldapConvertLDAPMemberDnToSubjectIdOrGroup
   */
  @Deprecated
  public static String convertLDAPMemberDnToSubjectIdOrGroup(String dn, String baseOu, String grouperBaseStem, String serverId, String uniqueAttribute, boolean idOrIdentifier) {
    return ldapConvertLDAPMemberDnToSubjectIdOrGroup(dn, baseOu, grouperBaseStem, serverId, uniqueAttribute, idOrIdentifier);
  }
  
  /**
   * convert a subject dn to a user RDN value, and a group dn to a group ID or Uuid
   * @param dn of group member . Normally this will be as subjectId
   * @param baseOu This is the full DN of the OU to load from LDAP e.g. OU=Some Example,DC=test,DC=school,DC=edu 
   * @param grouperBaseStem is the base stem where the groups are loaded into.  e.g. my:groups:Loaded_from_LDAP
   * @param serverId is the connection or server ID specified in grouper-loader.properties file. e.g: personLdap
   * @param uniqueAttribute attribute value to return from LDAP query, preferably the one storing the subjectId
   * @param idOrIdentifier true for id (group id), false for identifier (group name)
   * @return RDN value for subject (user object), Uuid or Group name for a group
   */
  public static String ldapConvertLDAPMemberDnToSubjectIdOrGroup(String dn, String baseOu, String grouperBaseStem, String serverId, String uniqueAttribute, boolean idOrIdentifier) {
    
    // Not really needed as dn shouldn't be blank, but it is here
    // to avoid having to go through the rest of the code in case blank
    // is ever provided as an argument
    if (StringUtils.isBlank(dn)) {
      return dn;
    }
  
    if (LOG.isDebugEnabled()) {
      LOG.debug("Start conversion of DN '" + dn + "'");
    }
  
    // get the RDN attribute and RDN value from the DN
    String rdnAttribute = StringUtils.substringBefore(dn,"=");
    String rdnValue = FilterUtils.escape(ldapConvertDnToSpecificValue(dn));
    
    // searchBase is member DN 
    String searchBase = dn;
    
    // Forward slash is a special character in JNDI. In case the dn contains one, this addresses it.
    // This may no longer be needed with patched versions of grouper. 
    if (dn.indexOf('/') > 0 ) {
      searchBase = "" ;
    }

    // check if it is a person
    Boolean isPerson = ldapCacheIsPerson.get(rdnValue);

    // ID is not cached, get the value from LDAP
    if (isPerson == null) {

      // Send a request to LDAP.  Note, in the future we can make this part of the original filter maybe
      List<String> results = LdapSessionUtils.ldapSession().list(String.class,serverId,searchBase, null,"(&(objectClass=person)(" + uniqueAttribute + "=*)(" + rdnAttribute + "=" + rdnValue + "))",uniqueAttribute);

      // Put it in cache if there is a result
      isPerson = Boolean.valueOf(results.size() > 0);
      ldapCacheIsPerson.put(rdnValue, isPerson);
      
      if (LOG.isDebugEnabled()) {
        LOG.debug("Object not found in cache, result : " + rdnValue + " = " + (isPerson ? "user" : "group"));
      }
      
    } else {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Object was found in cache, result : " + rdnValue + " = " + (isPerson ? "user" : "group"));
      }
    }

    // if it is a person AND has uniqueAttribute, return the rdn
    if (isPerson) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("DN: '" + dn + "' converted to RDN '" + rdnValue + "'");
      }      
      return rdnValue;
    }
    // dn is not a person or is a person object that does not have a uniqueAttribute value (e.g: computer, etc..)
    else {
      // perform another LDAP query to make sure it is actually a group. Return the RDN in query
      // "(|(objectClass=group)(objectclass=*group*))" filter should match grouperOfNames, grouperOfUniqueNames objectclasses
      // (objectclass=*group*) alone did not work with AD, thus the redundancy of the filter
      List<String> groupresults = LdapSessionUtils.ldapSession().list(String.class,serverId,searchBase, null,"(&(|(objectClass=group)(objectclass=*group*))(" + rdnAttribute + "=" + rdnValue + "))",rdnAttribute);
      Boolean isGroup = new Boolean(groupresults.size() > 0);
    
      if (isGroup) {
      // Check that the member object is within the baseOu space
      if ( dn.toLowerCase().indexOf(baseOu.toLowerCase()) > 0 ) {
        // convert the DN to a grouper group
        String groupName = ldapConvertDnToGroupName(dn, baseOu, grouperBaseStem);
      
        // see if the group exists
        Group group = GrouperDAOFactory.getFactory().getGroup().findByName(groupName, false, null) ;
        if (group == null) {
          if (LOG.isDebugEnabled()) {
            LOG.debug("Group doesnt exist, creating: '" + groupName +"'");
          }
  
        // If the group which is a member doesnt exist, create it
        group = new GroupSave(GrouperSession.staticGrouperSession())
                .assignName(groupName)
                .assignCreateParentStemsIfNotExist(true)
                .save();
        }
  
        // return the ID of the group
        if (LOG.isDebugEnabled()) {
          LOG.debug("DN: '" + dn + "' converted to group: '" + group.getName() + "' and id: '" + group.getId() + "'");
        }
      
        return idOrIdentifier ? group.getId() : group.getName();
        
      } 
      else {
        // member object is not within the baseOu space.
        // Future code should perhaps address this but for now, return dn.
        return dn;
      }
      }
      // object is NOT a group OR is person object that does not have a uniqueAttribute value (e.g: computer). Return dn
      else {
        return dn;
      }
    }
  }

  
  /**
   * prompt the user about db changes
   * @param reason e.g. delete all tables
   * @param checkResponse true if the response from the user should be checked, or just display the prompt
   * @param dbType should be db or ldap
   * @param url to check for
   * @param user user for db
   */
  public static void promptUserAboutChanges(String reason, boolean checkResponse, String dbType, String url, String user) {

    MultiKey cacheKey = stopPromptingUser ? new MultiKey(url, user) : new MultiKey(reason, url, user);

    //if already ok'ed this question in the jre instance, then we are all set
    if (dbChangeWhitelist.contains(cacheKey)) {
      //maybe stop due to testing and at least one
      if (stopPromptingUser) {
        String message = dbType + " prompting has been disabled (e.g. due to testing), so this user '"
            + user + "' and url '" + url + "' are allowed for: " + reason;
        if (!stopPromptingUserPrintlns.contains(message)) {
          System.out.println(message);
        }
        stopPromptingUserPrintlns.add(message);
        return;
      }
      return;
    }

    //this might be set from junit ant task
    String allow = System.getProperty("grouper.allow.db.changes");
    if (equals("true", allow)) {
      System.out.println("System property grouper.allow.db.changes is true which allows " + dbType + " changes to user '"
          + user + "' and url '" + url + "'");
      //all good, add to cache so we dont have to repeatedly tell user
      dbChangeWhitelist.add(cacheKey);
      return;
    }

    //check blacklist
    if (findGrouperPropertiesDbMatch(false, user, url)) {
      System.out.println("This " + dbType + " user '" + user + "' and url '" + url + "' are denied to be " +
          "changed in the grouper.properties");
      System.exit(1);

    }

    //check whitelist
    if (findGrouperPropertiesDbMatch(true, user, url)) {
      System.out.println("This " + dbType + " user '" + user + "' and url '" + url + "' are allowed to be " +
          "changed in the grouper.properties");
      if (!checkResponse) {
        System.out.println("Unfortunately this is checked from ant so you have to type 'y' anyways...");
      }
    } else {

      BufferedReader stdin = null;
      String message = null; // Creates a variable called message for input

      try {
        stdin = new BufferedReader(new InputStreamReader(System.in));

        //CH 20080506: THIS DOESNT WORK!
        //make sure there is nothing already on stdin
        //int available = System.in.available();
        //System.out.println("Available: " + available);
        //
        ////read these on stdin
        //if (available > 0) {
        //  stdin.read(new char[available]);
        //}

        //ask user if ok
        System.out.println("(note, might need to type in your response multiple times (Java stdin is flaky))");
        System.out.println("(note, you can whitelist or blacklist " + dbType + " urls and users in the grouper.properties)");
        //note the following must be println and not just print so it will show up in ant
        String prompt = "Are you sure you want to " + reason + " in " + dbType + " user '" + user + "', " + dbType + " url '" + url + "'? (y|n): ";
        System.out.println(prompt);
        System.out.flush(); // empties buffer, before you input text
        if (!checkResponse) {
          return;
        }
        //we want to read until we dont get empty, and until we get a y or an n
        for (int i=0;i<10;i++) {
          message = stdin.readLine();
          message = trimToEmpty(message);
          if (!isEmpty(message)) {
            if (equalsIgnoreCase(message, "y") || equalsIgnoreCase(message, "n")) {
              break;
            }
            System.out.println("Didn't receive 'y' or 'n', received '" + message + "'...");
            System.out.println(prompt);
            System.out.flush(); // empties buffer, before you input text
          }
        }
        if (!equalsIgnoreCase(message, "y") && !equalsIgnoreCase(message, "n")) {
          System.out.println("Sorry you are having trouble, try the whitelist in grouper.properties");
          System.exit(1);
        }
      } catch (Exception e) {
        throw new RuntimeException(e);
      //CH: 20080506: Maybe we shouldnt close stdin... wont be able to use again?
      //} finally {
      //  closeQuietly(stdin);
      }
      if (!equalsIgnoreCase(message, "y")) {
        System.out.println("Didn't receive 'y', received '" + message + "', OK, exiting");
        System.exit(1);
      }
    }
    //all good, add to cache so we dont have to repeatedly ask user
    dbChangeWhitelist.add(cacheKey);
    System.out.println("Continuing...");
  }

  /**
   * get a unique string identifier based on the current time,
   * this is not globally unique, just unique for as long as this
   * server is running...
   *
   * @return String
   */
  public static String uniqueId() {
    //this needs to be threadsafe since we are using a static field
    synchronized (GrouperUtil.class) {
      lastId = incrementStringInt(lastId);
    }

    return String.valueOf(lastId);
  }

  /**
   * get a file name from a resource name
   *
   * @param resourceName
   *          is the classpath location
   *
   * @return the file path on the system
   */
  public static File fileFromResourceName(String resourceName) {

    URL url = computeUrl(resourceName, true);

    if (url == null) {
      return null;
    }
    try {
      String fileName = URLDecoder.decode(url.getFile(), "UTF-8");

      File configFile = new File(fileName);

    return configFile;
    } catch (UnsupportedEncodingException uee) {
      throw new RuntimeException(uee);
    }
  }

  /**
   * get a full path from a resource name
   *
   * @param resourceName
   *          is the classpath location
   *
   * @return Full path to the resource. For files, the file path on the system; otherwise, the resource URL
   */
  public static String getLocationFromResourceName(String resourceName) {

    URL url = computeUrl(resourceName, true);

    if (url == null) {
      return null;
    }

    if (url.getProtocol() == "file") {
      try {
        String urlFile = URLDecoder.decode(url.getFile(), "UTF-8");
        return fileCanonicalPath(new File(urlFile));
      } catch (UnsupportedEncodingException uee) {
        throw new RuntimeException(uee);
      }
    }

    try {
      String urlPath = URLDecoder.decode(url.toString(), "UTF-8");
      return urlPath;
    } catch (UnsupportedEncodingException uee) {
      throw new RuntimeException(uee);
    }
  }

  /**
   * compute a url of a resource
   * @param resourceName
   * @param canBeNull if cant be null, throw runtime
   * @return the URL
   */
  public static URL computeUrl(String resourceName, boolean canBeNull) {
    //get the url of the navigation file
    ClassLoader cl = classLoader();

    URL url = null;

    try {
      //CH 20081012: sometimes it starts with slash and it shouldnt...
      String newResourceName = resourceName.startsWith("/")
        ? resourceName.substring(1) : resourceName;
      url = cl.getResource(newResourceName);
    } catch (NullPointerException npe) {
      String error = "computeUrl() Could not find resource file: " + resourceName;
      throw new RuntimeException(error, npe);
    }

    if (!canBeNull && url == null) {
      throw new RuntimeException("Cant find resource: " + resourceName);
    }

    return url;
  }


  /**
   * fast class loader
   * @return the class loader
   */
  public static ClassLoader classLoader() {
    return GrouperUtil.class.getClassLoader();
  }

  /**
   * make sure a array is non null.  If null, then return an empty array.
   * @param <T>
   * @param array
   * @param theClass to make array from
   * @return the list or empty list if null
   */
  @SuppressWarnings({ "unchecked", "cast" })
  public static <T> T[] nonNull(T[] array, Class<?> theClass) {
    if (int.class.equals(theClass)) {
      return (T[])(Object)new int[0];
    }
    if (float.class.equals(theClass)) {
      return (T[])(Object)new float[0];
    }
    if (double.class.equals(theClass)) {
      return (T[])(Object)new double[0];
    }
    if (short.class.equals(theClass)) {
      return (T[])(Object)new short[0];
    }
    if (long.class.equals(theClass)) {
      return (T[])(Object)new long[0];
    }
    if (byte.class.equals(theClass)) {
      return (T[])(Object)new byte[0];
    }
    if (boolean.class.equals(theClass)) {
      return (T[])(Object)new boolean[0];
    }
    if (char.class.equals(theClass)) {
      return (T[])(Object)new char[0];
    }
    return array == null ? ((T[])Array.newInstance(theClass, 0)) : array;
  }

  /**
   * strip the suffix off
   * @param string
   * @param suffix
   * @return the string without the suffix
   */
  public static String stripSuffix(String string, String suffix) {
    if (string == null || suffix == null) {
      return string;
    }
    if (string.endsWith(suffix)) {
      return string.substring(0, string.length() - suffix.length());
    }
    return string;
  }

  /**
   * strip the prefix off
   * @param string
   * @param prefix
   * @return the string without the suffix
   */
  public static String stripPrefix(String string, String prefix) {
    if (string == null || prefix == null) {
      return string;
    }
    if (string.startsWith(prefix)) {
      return string.substring(prefix.length(), string.length());
    }
    return string;
  }

  /**
   * get the prefix or suffix of a string based on a separator
   *
   * @param startString
   *          is the string to start with
   * @param separator
   *          is the separator to split on
   * @param isPrefix
   *          if thre prefix or suffix should be returned
   *
   * @return the prefix or suffix, if the separator isnt there, return the
   *         original string
   */
  public static String prefixOrSuffix(String startString, String separator,
      boolean isPrefix) {
    String prefixOrSuffix = null;

    //no nulls
    if (startString == null) {
      return startString;
    }

    //where is the separator
    int separatorIndex = isPrefix ? startString.indexOf(separator) : startString.lastIndexOf(separator);

    //if none exists, dont proceed
    if (separatorIndex == -1) {
      return startString;
    }

    //maybe the separator isnt on character
    int separatorLength = separator.length();

    if (isPrefix) {
      prefixOrSuffix = startString.substring(0, separatorIndex);
    } else {
      prefixOrSuffix = startString.substring(separatorIndex + separatorLength,
          startString.length());
    }

    return prefixOrSuffix;
  }

  /**
   * <pre>
   * this method will indent xml or json.
   * this is for logging or documentations purposes only and should
   * not be used for a production use (since it is not 100% tested
   * or compliant with all constructs like xml CDATA
   *
   * For xml, assumes elements either have text or sub elements, not both.
   * No cdata, nothing fancy.
   *
   * If the input is &lt;a&gt;&lt;b&gt;&lt;c&gt;hey&lt;/c&gt;&lt;d&gt;&lt;e&gt;there&lt;/e&gt;&lt;/d&gt;&lt;/b&gt;&lt;/a&gt;
   * It would output:
   * &lt;a&gt;
   *   &lt;b&gt;
   *     &lt;c&gt;hey&lt;/c&gt;
   *     &lt;d&gt;
   *       &lt;e&gt;there&lt;/e&gt;
   *     &lt;/d&gt;
   *   &lt;/b&gt;
   * &lt;/a&gt;
   *
   * For , if the input is: {"a":{"b\"b":{"c\\":"d"},"e":"f","g":["h":"i"]}}
   * It would output:
   * {
   *   "a":{
   *     "b\"b":{
   *       "c\\":"d"
   *     },
   *     "e":"f",
   *     "g":[
   *       "h":"i"
   *     ]
   *   }
   * }
   *
   *
   * <pre>
   * @param string
   * @param failIfTypeNotFound
   * @return the indented string, 2 spaces per line
   */
  public static String indent(String string, boolean failIfTypeNotFound) {
    if (string == null) {
      return null;
    }
    string = trim(string);
    if (string.startsWith("<")) {
      //this is xml
      return new XmlIndenter(string).result();
    }
    if (string.startsWith("{")) {
      return new JsonIndenter(string).result();
    }
    if (!failIfTypeNotFound) {
      //just return if cant indent
      return string;
    }
    throw new RuntimeException("Cant find type of string: " + string);
  }

  /**
   * convert an object to json.
   * @param object
   * @return the string of json
   */
  public static String jsonConvertTo(Object object) {
    return jsonConvertTo(object, !(object instanceof Map));
  }

  /**
   * convert an object to json.
   * @param object
   * @return the string of json
   */
  public static String jsonConvertTo(Object object, boolean includeObjectNameWrapper) {

    if (object == null) {
      throw new NullPointerException();
    }
//    Gson gson = new GsonBuilder().create();
//    String json = gson.toJson(object);

//    JSONObject jsonObject = net.sf.json.JSONObject.fromObject( object );
//    String json = jsonObject.toString();
    
//    boolean useLegacy = GrouperConfig.retrieveConfig().propertyValueBoolean("grouper.json.serialize.deserialize.useLegacy", false);
    String json;
//    if (useLegacy) {
//      JsonConfig jsonConfig = new JsonConfig();
//      jsonConfig.setJsonPropertyFilter( new PropertyFilter(){
//         public boolean apply( Object source, String name, Object value ) {
//           //json-lib cannot handle maps where the key is not a string
//           if( value != null && value instanceof Map ){
//             Map map = (Map)value;
//             if (map.size() > 0 && !(map.keySet().iterator().next() instanceof String)) {
//               return true;
//             }
//           }
//           return value == null;
//         }
//      });
//      JSONObject jsonObject = JSONObject.fromObject( object, jsonConfig );
//      json = jsonObject.toString();
//    } else {
      try {
        json = objectMapper.writeValueAsString(object);
      } catch (JsonProcessingException e) {
        throw new RuntimeException(e);
      }
//    }
    
    if (!includeObjectNameWrapper) {
      return json;
    }
    return "{\"" + object.getClass().getSimpleName() + "\":" + json + "}";
  }

  /**
   * get field names from json node, assume field names are unique
   * @param jsonNode
   * @return
   */
  public static Set<String> jsonJacksonFieldNames(JsonNode jsonNode) {
    Set<String> fieldNames = new LinkedHashSet<String>();
    if (jsonNode != null) {
      Iterator<String> iterator = jsonNode.fieldNames();
      while (iterator.hasNext()) {
        fieldNames.add(iterator.next());
      }
    }
    return fieldNames;
  }

  /**
   * get a field as string and handle null
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static String jsonJacksonGetString(JsonNode jsonNode, String fieldName) {
    return jsonJacksonGetString(jsonNode, fieldName, null);
  }
  
  /**
   * assign a jackson field
   * @param objectNode
   * @param jsonPointer e.g. /a/b/c/d
   * @param value
   */
  public static void jsonJacksonAssignJsonPointerString(JsonNode jsonNode, String jsonPointer, Object value) {

    JsonPointer jsonPointerFull = JsonPointer.compile(jsonPointer);
    JsonPointer currentPointer = jsonPointerFull;
    int ttl = 100;

    List<JsonPointer> jsonPointers = new ArrayList<JsonPointer>();

    while(true) {

      // e.g. a/b/c
      JsonPointer headPointer = currentPointer.head();
      
      if (headPointer.length() == 0) {
        jsonPointers.add(0, currentPointer);
        break;
      }
      
      // e.g. b/c/d
      JsonPointer tailPointer = currentPointer.tail();
      
      if (tailPointer.length() > 0) {
        int ttl2 = 100;
        while (true) {
          
          JsonPointer nextTailPointer = tailPointer.tail();
          
          if (nextTailPointer.length() == 0) {
            jsonPointers.add(0, tailPointer);
            break;
          }

          tailPointer = nextTailPointer;
          if (ttl2-- < 0) {
            throw new RuntimeException("Endless loop");
          }
        }
      }
      
      currentPointer = headPointer;
      
      if (ttl-- < 0) {
        throw new RuntimeException("Endless loop");
      }
    }
    
    //  JsonPointer jsonPointerProductLicense = jsonPointerLucidChartLicense.head();
    //  JsonPointer jsonPointerExtension = jsonPointerProductLicense.head();
    //  JsonPointer jsonPointerRoot = jsonPointerExtension.head();
    //  jsonPointerRoot.length() == 0 when at root

    JsonNode currentNode = jsonNode;
    
    for (int i=0;i<jsonPointers.size();i++) {
      
      JsonPointer currentJsonPointer = jsonPointers.get(i);

      if (i == jsonPointers.size()-1) {
        if (currentNode instanceof ObjectNode) {
          ObjectNode currentObjectNode = (ObjectNode)currentNode;
          if (value == null) {
            currentObjectNode.putNull(currentJsonPointer.getMatchingProperty());
          } else if (value instanceof String) {
            currentObjectNode.put(currentJsonPointer.getMatchingProperty(), (String)value);
          } else if (value instanceof Integer || value instanceof Long) {
            currentObjectNode.put(currentJsonPointer.getMatchingProperty(), GrouperUtil.longValue(value));
          } else if (value instanceof Boolean) {
            currentObjectNode.put(currentJsonPointer.getMatchingProperty(), GrouperUtil.booleanValue(value));
          } else {
            throw new RuntimeException("Not expecting type: " + value.getClass().getName());
          }
        } else if (currentNode instanceof ArrayNode) {
          ArrayNode currentArrayNode = (ArrayNode)currentNode;
          int index = GrouperUtil.intValue(currentJsonPointer.getMatchingProperty());
          if (value == null) {
            currentArrayNode.setNull(index);
          } else if (value instanceof String) {
            currentArrayNode.set(index, (String)value);
          } else if (value instanceof Integer || value instanceof Long) {
            currentArrayNode.set(index, GrouperUtil.longValue(value));
          } else if (value instanceof Boolean) {
            currentArrayNode.set(index, GrouperUtil.booleanValue(value));
          } else {
            throw new RuntimeException("Not expecting type: " + value.getClass().getName());
          }
        } else {
          throw new RuntimeException("Not expecting node type: " + (currentNode == null ? "null" : currentNode.getClass().getName()));
        }
        return;
      }

      JsonPointer nextJsonPointer = jsonPointers.get(i+1);
      String nextPointerProperty = nextJsonPointer.getMatchingProperty();
      
      boolean nextIsArray = false;
      try {
        GrouperUtil.intValue(nextPointerProperty);
        nextIsArray = true;
      } catch (Exception e) {
        
      }

      boolean thisIsArray = currentNode instanceof ArrayNode;
      int arrayIndex = currentJsonPointer.getMatchingIndex();
      
      JsonNode nextNode = thisIsArray ? ((ArrayNode)currentNode).get(arrayIndex) : currentNode.get(currentJsonPointer.getMatchingProperty());

      if (nextNode == null || nextNode.isEmpty()) {
        if (thisIsArray) {
          JsonNode theNextNode = GrouperUtil.jsonJacksonNode();
          ArrayNode currentArrayNode = (ArrayNode)currentNode;
          if (currentArrayNode.size() > arrayIndex) {
            currentArrayNode.set(arrayIndex, theNextNode);
          } else {
            currentArrayNode.add(theNextNode);
          }
          currentNode = theNextNode;
      
        } else if (nextIsArray) {
          ((ObjectNode)currentNode).set(currentJsonPointer.getMatchingProperty(), GrouperUtil.jsonJacksonArrayNode());
          currentNode = currentNode.get(currentJsonPointer.getMatchingProperty());
      
        } else {
      
          ((ObjectNode)currentNode).set(currentJsonPointer.getMatchingProperty(), GrouperUtil.jsonJacksonNode());
          currentNode = currentNode.get(currentJsonPointer.getMatchingProperty());
        }
      } else {
        currentNode = nextNode;
      }
        
    }
    
  }

  /**
   * assign a jackson field
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static void jsonJacksonAssignString(ObjectNode objectNode, String fieldName, String value) {
    if (!StringUtils.isBlank(value)) {
      objectNode.put(fieldName, value);
    }
  }
  
  /**
   * assign a jackson field
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static void jsonJacksonAssignBoolean(ObjectNode objectNode, String fieldName, Boolean value) {
    if (value != null) {
      objectNode.put(fieldName, value);
    }
  }
  
  /**
   * assign a jackson field
   * @param jsonNode
   * @param fieldName
   */
  public static void jsonJacksonAssignLong(ObjectNode objectNode, String fieldName, Long value) {
    if (value != null) {
      objectNode.put(fieldName, value);
    }
  }
  
  /**
   * assign a jackson field
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static void jsonJacksonAssignStringArray(ObjectNode objectNode, String fieldName, Collection<String> values) {
    if (values != null) {
      ArrayNode valuesJson = objectMapper.createArrayNode();
      for (String value : values) {
        valuesJson.add(value);
      }
      objectNode.set(fieldName, valuesJson);
    }
  }
  
  /**
   * assign a jackson array
   * @param objectNode
   * @param fieldName
   * @param values 
   */
  public static void jsonJacksonAssignObjectNodeArray(ObjectNode objectNode, String fieldName, Collection<ObjectNode> values) {
    if (values != null) {
      ArrayNode valuesJson = objectMapper.createArrayNode();
      for (ObjectNode value : values) {
        valuesJson.add(value);
      }
      objectNode.set(fieldName, valuesJson);
    }
  }
  
  
  /**
   * get a field as string and handle null
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static String jsonJacksonGetString(JsonNode jsonNode, String fieldName, String defaultString) {
    if (jsonNode != null) {
      JsonNode fieldNode = jsonNode.get(fieldName);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          if (defaultString != null) {
            return fieldNode.asText(defaultString);
          }
          return fieldNode.asText();
        }
      }
    }
    return defaultString;
  }

  /**
   * get a field as string and handle null
   * @param arrayNode
   * @param index
   * @return the string
   */
  public static String jsonJacksonGetString(ArrayNode arrayNode, int index) {
    if (arrayNode != null) {
      JsonNode fieldNode = arrayNode.get(index);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          return fieldNode.asText();
        }
      }
    }
    return null;
  }

  /**
   * get a field as node or array.  could return null if not there
   * @param jsonNode
   * @param fieldName
   * @return the node or array
   */
  public static ArrayNode jsonJacksonGetArrayNode(JsonNode jsonNode, String fieldName) {
    
    if (jsonNode == null || !jsonNode.has(fieldName)) {
      return null;
    }
    
    JsonNode fieldNode = jsonNode.get(fieldName);
    if (fieldNode == null || fieldNode instanceof NullNode) {
      return null;
    }
    return (ArrayNode)fieldNode;
    
  }
  
  /**
   * get a field as node or array.  could return null if not there
   * @param jsonNode
   * @param fieldName
   * @return the node or array
   */
  public static JsonNode jsonJacksonGetNode(JsonNode jsonNode, String fieldName) {
    
    if (jsonNode == null) {
      return null;
    }
    
    JsonNode fieldNode = jsonNode.get(fieldName);
    if (fieldNode == null || fieldNode instanceof NullNode) {
      return null;
    }
    return fieldNode;
    
  }
  
  /**
   * get a field as string set.  could return null if not there
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static Set<String> jsonJacksonGetStringSet(JsonNode jsonNode, String fieldName) {
    Set<String> result = null;
    if (jsonNode != null) {
      ArrayNode fieldNode = (ArrayNode)jsonNode.get(fieldName);
      if (fieldNode != null) {
        result = new LinkedHashSet<String>();
        for (int i=0;i<fieldNode.size();i++) {
          JsonNode textNode = fieldNode.get(i);
          String textValue = textNode.asText();
          result.add(textValue);
        }
      }
    }
    return result;
  }

  /**
   * get a field as boolean and handle null
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static Boolean jsonJacksonGetBoolean(JsonNode jsonNode, String fieldName) {
    return jsonJacksonGetBoolean(jsonNode, fieldName, null);
  }
  
  /**
   * get a field as boolean and handle null
   * @param jsonNode
   * @param fieldName
   * @param defaultBoolean if null use this value
   * @return the string
   */
  public static Boolean jsonJacksonGetBoolean(JsonNode jsonNode, String fieldName, Boolean defaultBoolean) {
    if (jsonNode != null) {
      JsonNode fieldNode = jsonNode.get(fieldName);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          if (defaultBoolean != null) {
            return fieldNode.asBoolean(defaultBoolean);
          }
          return fieldNode.asBoolean();
        }
      }
    }
    return defaultBoolean;
  }

  /**
   * get a field as boolean and handle null
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @param defaultBoolean if null use this value
   * @return the string
   */
  public static Boolean jsonJacksonGetBooleanFromJsonPointer(JsonNode jsonNode, String jsonPointer, Boolean defaultBoolean) {
    if (jsonNode != null) {
      JsonNode fieldNode = jsonNode.at(jsonPointer);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          if (defaultBoolean != null) {
            return fieldNode.asBoolean(defaultBoolean);
          }
          return fieldNode.asBoolean();
        }
      }
    }
    return defaultBoolean;
  }

  /**
   * get a field as long and handle null
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static Long jsonJacksonGetLong(JsonNode jsonNode, String fieldName) {
    return jsonJacksonGetLong(jsonNode, fieldName, null);
  }

  /**
   * get a field as long and handle null
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static Long jsonJacksonGetLong(JsonNode jsonNode, String fieldName, Long defaultLong) {
    if (jsonNode != null) {
      JsonNode fieldNode = jsonNode.get(fieldName);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          if (defaultLong != null) {
            return fieldNode.asLong(defaultLong);
          }
          return fieldNode.asLong();
        }
      }
    }
    return defaultLong;
  }

  /**
   * get a field as integer and handle null
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static Integer jsonJacksonGetInteger(JsonNode jsonNode, String fieldName) {
    return jsonJacksonGetInteger(jsonNode, fieldName, null);
  }

  /**
   * get a field as integer and handle null
   * @param jsonNode
   * @param fieldName
   * @return the string
   */
  public static Integer jsonJacksonGetInteger(JsonNode jsonNode, String fieldName, Integer defaultInteger) {
    if (jsonNode != null) {
      JsonNode fieldNode = jsonNode.get(fieldName);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          if (defaultInteger != null) {
            return fieldNode.asInt(defaultInteger);
          }
          return fieldNode.asInt();
        }
      }
    }
    return defaultInteger;
  }


  public static ObjectNode jsonJacksonNode() {
    ObjectNode objectNode = objectMapper.createObjectNode();
    return objectNode;
  }

  public static ArrayNode jsonJacksonArrayNode() {
    ArrayNode arrayNode = objectMapper.createArrayNode();
    return arrayNode;
  }
  
 
  
  public static JsonNode jsonJacksonNode(String json) {
    try {
      
      //read JSON like DOM Parser
      JsonNode rootNode = objectMapper.readTree(json);
      return rootNode;
    } catch (Exception e) {
      injectInException(e, "Error in json '" + abbreviate(json, 4000) + "'");
      if (e instanceof RuntimeException) {
        throw (RuntimeException)e;
      }
      throw new RuntimeException(e);
    }
  }

  /**
   * convert a json node to actual json
   * @param jsonNode
   * @return
   */
  public static String jsonJacksonToString(JsonNode jsonNode) {
    try {
      // mapper.writerWithDefaultPrettyPrinter().writeValueAsString(json);
      String json = objectMapper.writeValueAsString(jsonNode);
      return json;
    } catch (Exception e) {
      if (e instanceof RuntimeException) {
        throw (RuntimeException)e;
      }
      throw new RuntimeException(e);
    }
  }

  
  
  /**
   * convert an object to json without wrapping it with the simple class name.
   * @param object
   * @return the string of json
   */
  public static String jsonConvertToNoWrap(Object object) {
    //TODO call the other jsonConvertTo() method
      if (object == null) {
        throw new NullPointerException();
      }
      
//      boolean useLegacy = GrouperConfig.retrieveConfig().propertyValueBoolean("grouper.json.serialize.deserialize.useLegacy", false);
//      String json;
//      if (useLegacy) {
//        JsonConfig jsonConfig = new JsonConfig();
//        jsonConfig.setJsonPropertyFilter( new PropertyFilter(){
//           public boolean apply( Object source, String name, Object value ) {
//             //json-lib cannot handle maps where the key is not a string
//             if( value != null && value instanceof Map ){
//               Map map = (Map)value;
//               if (map.size() > 0 && !(map.keySet().iterator().next() instanceof String)) {
//                 return true;
//               }
//             }
//             if ("source".equals(name) && source instanceof Subject) {
//               return true;
//             }
//             if ("subject".equals(name) && source != null && source.getClass().getName().equals("edu.internet2.middleware.grouper.grouperUi.beans.api.GuiSubject")) {
//               return true;
//             }
//             if ("member".equals(name) && source != null && source.getClass().getName().equals("edu.internet2.middleware.grouper.grouperUi.beans.api.GuiSubject")) {
//               return true;
//             }
//             return value == null;
//           }
//        });
//        JSONObject jsonObject = JSONObject.fromObject( object, jsonConfig );
//        json = jsonObject.toString();
//        return json;
//      }
      
      try {
        return objectMapper.writeValueAsString(object);
      } catch (JsonProcessingException e) {
        throw new RuntimeException(e);
      }
    }

  /**
   * convert an object to json.  note this wraps the gson with the object simple name so it can be revived
   * @param object
   * @param writer
   */
  public static void jsonConvertTo(Object object, Writer writer) {
    String json = jsonConvertTo(object);
    try {
      writer.write(json);
    } catch (IOException ioe) {
      throw new RuntimeException(ioe);
    }
  }

  /**
   * <pre>
   * detects the front of a json string, pops off the first field, and gives the body as the matcher
   * ^\s*\{\s*\"([^"]+)\"\s*:\s*\{(.*)}$
   * Example matching text:
   * {
   *  "XstreamPocGroup":{
   *    "somethingNotMarshaled":"whatever",
   *    "name":"myGroup",
   *    "someInt":5,
   *    "someBool":true,
   *    "members":[
   *      {
   *        "name":"John",
   *        "description":"John Smith - Employee"
   *      },
   *      {
   *        "name":"Mary",
   *        "description":"Mary Johnson - Student"
   *      }
   *    ]
   *  }
   * }
   *
   * ^\s*          front of string and optional space
   * \{\s*         open bracket and optional space
   * \"([^"]+)\"   quote, simple name of class, quote
   * \s*:\s*       optional space, colon, optional space
   * \{(.*)}\s*$      open bracket, the class info, close bracket, optional space, end of string
   *
   *
   * </pre>
   */
  private static Pattern jsonPattern = Pattern.compile("^\\s*\\{\\s*\\\"([^\"]+)\\\"\\s*:\\s*(.*)}\\s*$", Pattern.DOTALL);

  /**
   * convert an object from json.  note this works well if there are no collections, just real types, arrays, etc.
   * @param conversionMap is the class simple name to class of objects which are allowed to be brought back.
   * Note: only the top level object needs to be registered
   * @param json
   * @return the object
   */
  public static Object jsonConvertFrom(Map<String, Class<?>> conversionMap, String json) {

    //gson does not put the type of the object in the json, but we need that.  so when we convert,
    //put the type in there.  So we need to extract the type out when unmarshaling
    Matcher matcher = jsonPattern.matcher(json);

    if (!matcher.matches()) {
      throw new RuntimeException("Cant match this json, should start with simple class name: " + json);
    }

    String simpleClassName = matcher.group(1);
    String jsonBody = matcher.group(2);

    Class<?> theClass = conversionMap.get(simpleClassName);
    if (theClass == null) {
      throw new RuntimeException("Not allowed to unmarshal json: " + simpleClassName + ", " + json);
    }
    
    return jsonConvertFrom(jsonBody, theClass);
  }

  
  /**
   * convert an object from Map.
   * @param jsonMap is the json map
   * @param theClass is the class that the object should be coverted into.
   * Note: only the top level object needs to be registered
   * @return the object
   * 
   */
  public static <T> T jsonConvertFromMap(Map<String, Object> jsonMap, Class<T> theClass) {

    if (jsonMap == null) {
      return null;
    }
    T val = objectMapper.convertValue(jsonMap, theClass);
    return val;
  }

//  /**
//   * convert an object from json using legacy converter.  dont call this.  note this works well if there are no collections, just real types, arrays, etc.
//   * @param json is the json string, not wrapped with a simple class name
//   * @param theClass is the class that the object should be coverted into.
//   * Note: only the top level object needs to be registered
//   * @return the object
//   * @deprecated
//   * 
//   */
//  @Deprecated
//  private static <T> T jsonConvertFromLegacy(String json, Class<T> theClass) {
//
//    JSONObject jsonObject = JSONObject.fromObject( json );
//    Object object = JSONObject.toBean( jsonObject, theClass );
//    return (T)object;
//  }

  /**
   * dont log more than once per hour
   */
  private static long jsonLastLogParseErrorMillis = -1;
  
  /**
   * convert an object from json.  note this works well if there are no collections, just real types, arrays, etc.
   * @param json is the json string, not wrapped with a simple class name
   * @param theClass is the class that the object should be coverted into.
   * Note: only the top level object needs to be registered
   * @return the object
   * 
   */
  public static <T> T jsonConvertFrom(String json, Class<T> theClass) {

    if (StringUtils.isBlank(json)) {
      return null;
    }

//    boolean useLegacy = GrouperConfig.retrieveConfig().propertyValueBoolean("grouper.json.serialize.deserialize.useLegacy", false);
//    
//    if (useLegacy) {
//      return jsonConvertFromLegacy(json,  theClass);
//    }
    T val = null;
    try {
      val = objectMapper.readValue(json, theClass);
    } catch (Exception e) {
//      if (GrouperConfig.retrieveConfig().propertyValueBoolean("grouper.json.serialize.deserialize.useLegacyOnError", true)) {
//        int logAfterMillis = GrouperConfig.retrieveConfig().propertyValueInt("grouper.json.serialize.deserialize.parseErrorLogEveryMillis", 3600000);
//        if (System.currentTimeMillis() - jsonLastLogParseErrorMillis > logAfterMillis) {
//          jsonLastLogParseErrorMillis = System.currentTimeMillis();
//          LOG.error("Error parsing JSON new way perhaps since more strict than legacy", e);
//        }
//        return jsonConvertFromLegacy(json,  theClass);
//      }
      throw GrouperUtil.exceptionConvertToRuntime(e, "Error parsing JSON new way perhaps since more strict than legacy");
    }
    return val;
  }
  
  /**
   * convert a jsonNode into POJO.
   * @param jsonNode 
   * @param theClass is the class that the object should be coverted into.
   * Note: only the top level object needs to be registered
   * @return the object
   * 
   */
  public static <T> T jsonConvertFrom(JsonNode jsonNode, Class<T> theClass) {
    T convertValue = objectMapper.convertValue(jsonNode, theClass);
    return convertValue;
  }
  
  
  /**
   * convert a POJO into ObjectNode
   * @param object 
   * Note: only the top level object needs to be registered
   * @return ObjectNode
   * 
   */
  public static ObjectNode jsonConvertFromObjectToObjectNode(Object object) {
    ObjectNode valueToTree = objectMapper.valueToTree(object);
    return valueToTree;
  }
  
  
  /**
   * get the extension from name.  if name is a:b:c, name is c
   * @param name
   * @return the name
   */
  public static String extensionFromName(String name) {
    if (isBlank(name)) {
      return name;
    }
    int lastColonIndex = name.lastIndexOf(':');
    if (lastColonIndex == -1) {
      return name;
    }
    String extension = name.substring(lastColonIndex+1);
    return extension;
  }

  /**
   * <pre>
   * see if a name is in a folder (not subfolder).  if name is a:b:c, and folder is a:b, then yes
   * if a:b:c and a:c, then no
   * if a:b:c and a, then no
   * </pre>
   * @param name
   * @param folder 
   * @return the name
   */
  public static boolean nameInFolderDirect(String name, String folder) {

    String parentStem = parentStemNameFromName(name);

    return equals(parentStem, folder);
  }

  /**
   * <pre>Returns the class object.</pre>
   * @param origClassName is fully qualified
   * @return the class
   */
  public static Class forName(String origClassName) {

    try {
      return Class.forName(origClassName);
    } catch (Throwable t) {
      throw new RuntimeException("Problem loading class: " + origClassName, t);
    }

  }

  /**
   * Construct a class
   * @param <T> template type
   * @param theClass
   * @return the instance
   */
  public static <T> T newInstance(Class<T> theClass) {
    try {
      return theClass.newInstance();
    } catch (Throwable e) {
      if (theClass != null && Modifier.isAbstract(theClass.getModifiers())) {
        throw new RuntimeException("Problem with class: " + theClass + ", maybe because it is abstract!", e);
      }
      throw new RuntimeException("Problem with class: " + theClass, e);
    }
  }

  /**
   * get the parent stem name from name.  if already a root stem
   * then just return null.  e.g. if the name is a:b:c then
   * the return value is a:b
   * @param name
   * @return the parent stem name or null if none
   * @deprecated dont use this!  call the overload and specify if you want root stem or not
   */
  public static String parentStemNameFromName(String name) {
    return parentStemNameFromName(name, true);
  }
  /**
   * get the parent stem name from name.  if already a root stem
   * then just return null.  e.g. if the name is a:b:c then
   * the return value is a:b
   * @param name
   * @param nullForRoot null for root, otherwise colon
   * @return the parent stem name or null if none
   */
  public static String parentStemNameFromName(String name, boolean nullForRoot) {

    //null safe
    if (isBlank(name)) {
      return null;
    }
    if (equals(name, ":")) {
      return null;
    }

    int lastColonIndex = name.lastIndexOf(':');
    if (lastColonIndex == -1) {

      if (nullForRoot) {
        return null;
      }
      return ":";
    }
    String parentStemName = name.substring(0,lastColonIndex);
    return parentStemName;

  }

  /**
   * return the string or the other if the first is blank
   * @param string
   * @param defaultStringIfBlank
   * @return the string or the default one
   */
  public static String defaultIfBlank(String string, String defaultStringIfBlank) {
    return isBlank(string) ? defaultStringIfBlank : string;
  }

  /**
   * genericized method to see if first is null, if so then return second, else first.
   * @param <T>
   * @param theValue first input
   * @param defaultIfTheValueIsNull second input
   * @return the first if not null, second if no
   */
  public static <T> T defaultIfNull(T theValue, T defaultIfTheValueIsNull) {
    return theValue != null ? theValue : defaultIfTheValueIsNull;
  }

  /**
   * add each element of listToAdd if it is not already in list
   * @param <T>
   * @param list to add to
   * @param listToAdd each element will be added to list, or null if none
   */
  public static <T> void addIfNotThere(Collection<T> list, Collection<T> listToAdd) {
    //maybe nothing to do
    if (listToAdd == null) {
      return;
    }
    for (T t : listToAdd) {
      if (!list.contains(t)) {
        list.add(t);
      }
    }
  }


  /**
   * print out various types of objects
   *
   * @param object
   * @param maxChars is where it should stop when figuring out object.  note, result might be longer than max...
   * need to abbreviate when back
   * @param result is where to append to
   */
  private static void toStringForLogHelper(Object object, int maxChars, StringBuilder result, boolean newLines) {

    try {
      if (object == null) {
        result.append("null");
      } else if (object.getClass().isArray()) {
        // handle arrays
        int length = Array.getLength(object);
        if (length == 0) {
          result.append("Empty array");
        } else {
          result.append("Array size: ").append(length).append(": ");
          for (int i = 0; i < length; i++) {
            result.append("[").append(i).append("]: ").append(
                toStringForLog(Array.get(object, i), maxChars)).append(newLines ? "\n" : ", ");
            if (maxChars != -1 && result.length() > maxChars) {
              return;
            }
          }
        }
      } else if (object instanceof Collection) {
        //give size and type if collection
        Collection<Object> collection = (Collection<Object>) object;
        int collectionSize = collection.size();
        if (collectionSize == 0) {
          result.append("Empty ").append(object.getClass().getSimpleName());
        } else {
          result.append(object.getClass().getSimpleName()).append(" size: ").append(collectionSize).append(": ");
          int i=0;
          for (Object collectionObject : collection) {
            result.append("[").append(i).append("]: ").append(
                toStringForLog(collectionObject, maxChars)).append(newLines ? "\n" : ", ");
            if (maxChars != -1 && result.length() > maxChars) {
              return;
            }
            i++;
          }
        }
      } else if (object instanceof Subject) {
        result.append(subjectToString((Subject)object));
      } else {
        result.append(object.toString());
      }
    } catch (Exception e) {
      result.append("<<exception>> ").append(object.getClass()).append(":\n")
        .append(getFullStackTrace(e)).append("\n");
    }
  }

  /**
   * print out an object by fields
   * @param object
   * @param fieldNames
   * @return the string representation or null if null
   */
  public static String toStringFields(Object object, Set<String> fieldNames) {

    if (object == null) {
      return null;
    }

    StringBuilder result = new StringBuilder(object.getClass().getSimpleName() + ": ");

    //loop through fields
    for (String fieldName : nonNull(fieldNames)) {

      Object value = fieldValue(object, fieldName);
      if (value != null) {
        result.append(fieldName).append(": '").append(value).append("', ");
      }

    }

    //take off last comma (assume there was at least one field)
    result.delete(result.length()-2, result.length());
    return result.toString();

  }

  /**
   * 
   * @param collection
   * @param object
   * @return true if the collection contains this object
   */
  public static boolean collectionContains(Collection<Object> collection, Object object) {
    return collection != null && object != null && collection.contains(object);
  }

  /**
   * convert a set to a string (comma separate)
   * @param collection
   * @return the String
   */
  public static String collectionToString(Collection collection) {
    if (collection == null) {
      return "null";
    }
    if (collection.size() == 0) {
      return "empty";
    }
    StringBuilder result = new StringBuilder();
    boolean first = true;
    for (Object object : collection) {
      if (!first) {
        result.append(", ");
      }
      first = false;
      
      String objectString = GrouperUtil.stringValue(object);
      objectString = StringUtils.replace(objectString, ",", "U+002C");
      
      result.append(objectString);
    }
    return result.toString();

  }
  /**
   * convert a set to a string (comma separate)
   * @param set
   * @return the String
   */
  public static String setToString(Set set) {
    return collectionToString(set);
  }

  /**
   * convert a set to a string (comma separate)
   * @param map
   * @return the String
   * @deprecated use mapToString(map)
   */
  @Deprecated
  public static String MapToString(Map map) {
    return mapToString(map);
  }

  /**
   * convert a set to a string (comma separate)
   * @param map
   * @return the String
   */
  public static String mapToString(Map map) {
    if (map == null) {
      return "null";
    }
    if (map.size() == 0) {
      return "empty";
    }
    StringBuilder result = new StringBuilder();
    boolean first = true;
    for (Object object : map.keySet()) {
      if (!first) {
        result.append(", ");
      }
      first = false;
      result.append(object).append(": ").append(map.get(object));
    }
    return result.toString();
  }

  /**
   * print out various types of objects
   *
   * @param object
   * @return the string value
   */
  public static String toStringForLog(Object object) {
    StringBuilder result = new StringBuilder();
    toStringForLogHelper(object, -1, result, true);
    return result.toString();
  }

  /**
   * print out various types of objects
   *
   * @param object
   * @return the string value
   */
  public static String toStringForLogHtml(Object object) {
    String result = toStringForLog(object);
    result = escapeHtml(result, true);
    result = replace(result, "\n", "<br />\n");
    return result;
  }

  /**
   * print out various types of objects
   *
   * @param object
   * @return the string value
   */
  public static String toStringForLog(Object object, boolean newLines) {
    StringBuilder result = new StringBuilder();
    toStringForLogHelper(object, -1, result, newLines);
    return result.toString();
  }

  /**
   * print out various types of objects
   *
   * @param object
   * @param maxChars is the max chars that should be returned (abbreviate if longer), or -1 for any amount
   * @return the string value
   */
  public static String toStringForLog(Object object, int maxChars) {
    StringBuilder result = new StringBuilder();
    toStringForLogHelper(object, -1, result, true);
    String resultString = result.toString();
    if (maxChars != -1) {
      return abbreviate(resultString, maxChars);
    }
    return resultString;
  }

  /**
   * If batching this is the number of batches
   * @param count is size of set
   * @param batchSize
   * @return the number of batches
   * @param haveAtLeastOne is true if there should be at least one run even if the collection is empty (e.g. for queries based on other things)
   */
  public static int batchNumberOfBatches(int count, int batchSize, boolean haveAtLeastOne) {
    if (!haveAtLeastOne && count == 0) {
      return 0;
    }

    //not sure why this would be 0...
    if (batchSize == 0) {
      return 0;
    }
    int batches = 1 + ((count - 1) / batchSize);
    return batches;

  }

  /**
   * If batching this is the number of batches.  Will return at least 1
   * @param count is size of set
   * @param batchSize
   * @return the number of batches
   * @deprecated use batchNumberOfBatches(Collection<?> collection, int batchSize, boolean haveAtLeastOne)
   */
  @Deprecated
  public static int batchNumberOfBatches(int count, int batchSize) {
    return batchNumberOfBatches(count, batchSize, true);
  }

  /**
   * If batching this is the number of batches, will return at least 1
   * @param collection
   * @param batchSize
   * @return the number of batches
   * @deprecated use batchNumberOfBatches(Collection<?> collection, int batchSize, boolean haveAtLeastOne)
   */
  @Deprecated
  public static int batchNumberOfBatches(Collection<?> collection, int batchSize) {
    return batchNumberOfBatches(collection, batchSize, true);
  }

  /**
   * If batching this is the number of batches, will return at least 1
   * @param collection
   * @param batchSize
   * @param haveAtLeastOne is true if there should be at least one run even if the collection is empty (e.g. for queries based on other things)
   * @return the number of batches
   */
  public static int batchNumberOfBatches(Collection<?> collection, int batchSize, boolean haveAtLeastOne) {
    int arrraySize = length(collection);
    return batchNumberOfBatches(arrraySize, batchSize, haveAtLeastOne);

  }

  /**
   * if the groups are: a:b:c:d and a:d:r, then return the strings:
   * :, a, a:b, a:b:c, a:d
   *
   * @param groups
   * @return the set of stem names
   */
  public static Set<String> findParentStemNames(Collection<Group> groups) {
    Set<String> result = new LinkedHashSet<String>();
    if (groups == null || groups.size() == 0) {
      return result;
    }
    for (Group group : groups) {
      String name = group.getName();
      result.addAll(findParentStemNames(name));
    }
    return result;
  }

  /**
   * if the groups are: a:b:c:d, then return the strings:
   * :, a, a:b, a:b:c
   *
   * @param objectName
   * @return the set of stem names
   */
  public static Set<String> findParentStemNames(String objectName) {
    List<String> result = new ArrayList<String>();
    String currentName = objectName;
    while(true) {
      currentName = parentStemNameFromName(currentName);
      if (isEmpty(currentName)) {
        //add root
        result.add(":");
        break;
      }
      result.add(currentName);
    }
    Collections.reverse(result);
    return new LinkedHashSet(result);
  }

  /**
   * retrieve a batch by 0 index. Will return an array of size batchSize or
   * the remainder. the array will be full of elements. Note, this requires an
   * ordered input (so use linkedhashset not hashset if doing sets)
   * @param <T> template type
   * @param collection
   * @param batchSize
   * @param batchIndex
   * @return the list
   *         This never returns null, only empty list
   */
  @SuppressWarnings("unchecked")
  public static <T> List<T> batchList(List<T> collection, int batchSize,
      int batchIndex) {

    int numberOfBatches = batchNumberOfBatches(collection, batchSize);
    int arraySize = length(collection);

    // short circuit
    if (arraySize == 0) {
      return new ArrayList<T>();
    }

    List<T> theBatchObjects = new ArrayList<T>();

    // lets get the type of the first element if possible
//    Object first = get(arrayOrCollection, 0);
//
//    Class theType = first == null ? Object.class : first.getClass();

    // if last batch
    if (batchIndex == numberOfBatches - 1) {

      // needs to work to 1-n
      //int thisBatchSize = 1 + ((arraySize - 1) % batchSize);

      int collectionIndex = 0;
      for (T t : collection) {
        if (collectionIndex++ < batchIndex * batchSize) {
          continue;
        }
        //just copy the rest
        //if (collectionIndex >= (batchIndex * batchSize) + arraySize) {
        //  break;
        //}
        //we are in the copy mode
        theBatchObjects.add(t);
      }

    } else {
      // if non-last batch
      //int newIndex = 0;
      int collectionIndex = 0;
      for (T t : collection) {
        if (collectionIndex < batchIndex * batchSize) {
          collectionIndex++;
          continue;
        }
        //done with batch
        if (collectionIndex >= (batchIndex + 1) * batchSize) {
          break;
        }
        theBatchObjects.add(t);
        collectionIndex++;
      }
    }
    return theBatchObjects;
  }
  /**
   * split a string based on a separator into an array, and trim each entry (see
   * the Commons Util trim() for more details)
   *
   * @param input
   *          is the delimited input to split and trim
   * @param separator
   *          is what to split on
   *
   * @return the array of items after split and trimmed, or null if input is null.  will be trimmed to empty
   */
  public static String[] splitTrim(String input, String separator) {
    return splitTrim(input, separator, true);
  }

  /**
   * split a string based on a separator into an array, and trim each entry (see
   * the Commons Util trim() for more details)
   *
   * @param input
   *          is the delimited input to split and trim
   * @param separator
   *          is what to split on
   *
   * @return the list of items after split and trimmed, or null if input is null.  will be trimmed to empty
   */
  public static List<String> splitTrimToList(String input, String separator) {
    if (isBlank(input)) {
      return null;
    }
    String[] array =  splitTrim(input, separator);
    return toList(array);
  }

  /**
   * split a string based on a separator into an array, and trim each entry (see
   * the Commons Util trim() for more details)
   *
   * @param input
   *          is the delimited input to split and trim
   * @param separator
   *          is what to split on
   *
   * @return the set of items after split and trimmed, or null if input is null.  will be trimmed to empty
   */
  public static Set<String> splitTrimToSet(String input, String separator) {
    if (isBlank(input)) {
      return null;
    }
    String[] array =  splitTrim(input, separator);
    return toSet(array);
  }

  /**
   * split a string based on a separator into an array, and trim each entry (see
   * the Commons Util trim() for more details)
   *
   * @param input
   *          is the delimited input to split and trim
   * @param separator
   *          is what to split on
   * @param treatAdjacentSeparatorsAsOne
   * @return the array of items after split and trimmed, or null if input is null.  will be trimmed to empty
   */
  public static String[] splitTrim(String input, String separator, boolean treatAdjacentSeparatorsAsOne) {
    if (isBlank(input)) {
      return null;
    }

    //first split
    String[] items = treatAdjacentSeparatorsAsOne ? splitByWholeSeparator(input, separator) :
      split(input, separator);

    //then trim
    for (int i = 0; (items != null) && (i < items.length); i++) {
      items[i] = trim(items[i]);
    }

    //return the array
    return items;
  }

  /**
   * escape url chars (e.g. a # is %23)
   * @param string input
   * @return the encoded string
   */
  public static String escapeUrlEncode(String string) {
    String result = null;
    try {
      result = URLEncoder.encode(string, "UTF-8");
    } catch (UnsupportedEncodingException ex) {
      throw new RuntimeException("UTF-8 not supported", ex);
    }
    //i dont think colon is needed to url escape, and it makes urls
    //better looking when stem name is in it...
    result = replace(result, "%3A", ":");
    return result;
  }

  /**
   * unescape url chars (e.g. a space is %20)
   * @param string input
   * @return the encoded string
   */
  public static String escapeUrlDecode(String string) {
    String result = null;
    try {
      result = URLDecoder.decode(string, "UTF-8");
    } catch (UnsupportedEncodingException ex) {
      throw new RuntimeException("UTF-8 not supported", ex);
    }
    return result;
  }

  /**
   * make sure a list is non null.  If null, then return an empty list
   * @param <T>
   * @param list
   * @return the list or empty list if null
   */
  public static <T> List<T> nonNull(List<T> list) {
    return list == null ? new ArrayList<T>() : list;
  }

  /**
   * make sure a collection is non null.  If null, then return an empty list
   * @param <T>
   * @param list
   * @return the list or empty list if null
   */
  public static <T> Collection<T> nonNull(Collection<T> list) {
    return list == null ? new ArrayList<T>() : list;
  }

  /**
   * make sure a list is non null.  If null, then return an empty set
   * @param <T>
   * @param set
   * @return the set or empty set if null
   */
  public static <T> Set<T> nonNull(Set<T> set) {
    return set == null ? new HashSet<T>() : set;
  }

  /**
   * make sure it is non null, if null, then give new map
   *
   * @param <K> key of map
   * @param <V> value of map
   * @param map is map
   * @return set non null
   */
  public static <K,V> Map<K,V> nonNull(Map<K,V> map) {
    return map == null ? new HashMap<K,V>() : map;
  }

  /**
   * return a list of objects from varargs.  Though if there is one
   * object, and it is a list, return it.
   *
   * @param <T>
   *            template type of the objects
   * @param objects
   * @return the list or null if objects is null
   */
  public static <T> List<T> toList(T... objects) {
    if (objects == null) {
      return null;
    }
    if (objects.length == 1 && objects[0] instanceof List) {
      return (List<T>)objects[0];
    }

    List<T> result = new ArrayList<T>();
    for (T object : objects) {
      result.add(object);
    }
    return result;
  }

  /**
   * return an array of objects from varargs for JEXL
   *
   * @param objects
   * @return the array or null if objects is null
   */
  public static Object[] toArrayObject(Object... objects) {
    if (objects == null || objects.length == 0) {
      return null;
    }
    return objects;
  }

  /**
   * return a list of objects from varargs.  Though if there is one
   * object, and it is a list, return it.
   *
   *            template type of the objects
   * @param objects
   * @return the list or null if objects is null
   */
  public static List<Object> toListObject(Object... objects) {
    if (objects == null) {
      return null;
    }
    List<Object> result = new ArrayList<Object>();
    for (Object object : objects) {
      result.add(object);
    }
    return result;
  }


  /**
   * convert classes to a list
   * @param classes
   * @return list of classes
   */
  public static List<Class<?>> toListClasses(Class<?>... classes) {
    return toList(classes);
  }

  /**
   * return a set of objects from varargs.
   *
   * @param <T> template type of the objects
   * @param objects
   * @return the set
   */
  public static <T> Set<T> toSet(T... objects) {
    if (objects == null || objects.length == 0 || (objects.length == 1 && objects[0] == null )) {
      return null;
    }
    Set<T> result = new LinkedHashSet<T>();
    for (T object : objects) {
      result.add(object);
    }
    return result;
  }

  /**
   * return a set of objects from varargs.
   *
   * @param <T> template type of the objects
   * @param objects
   * @return the set
   */
  public static <T> Set<Object> toSetObjectType(T... objects) {
    if (objects == null || objects.length == 0 || (objects.length == 1 && objects[0] == null )) {
      return null;
    }
    Set<Object> result = new LinkedHashSet<Object>();
    for (T object : objects) {
      result.add(object);
    }
    return result;
  }


  /**
   * return a set of string
   *
   * @param <T> template type of the objects
   * @param object
   * @return the set
   */
  public static <T> Set<T> toSetObject(T object) {
    if (object == null) {
      return null;
    }
    Set<T> result = new LinkedHashSet<T>();
    result.add(object);
    return result;
  }

  private static String friendlyTimezoneStringForInputDescription;
  
  /**
   * Return a string that combines the standard and daylight timezones of the server
   * into one string separated by a slash that can be used in an input description
   * to inform the user of the server timezone.  For the main US timezones, the following
   * is returned instead:  ET, CT, MT, PT. 
   * @return string
   * 
   */
  public static String getFriendlyTimezoneStringForInputDescription() {
    if (friendlyTimezoneStringForInputDescription == null) {
      synchronized(GrouperUtil.class) {
        Calendar now = Calendar.getInstance();
        TimeZone timeZone = now.getTimeZone();
        
        String tzWithoutDaylight = timeZone.getDisplayName(false, TimeZone.SHORT);
        String tzWithDaylight = timeZone.observesDaylightTime() ? timeZone.getDisplayName(true, TimeZone.SHORT) : null;
        
        if (isBlank(tzWithoutDaylight) && isBlank(tzWithDaylight)) {
          friendlyTimezoneStringForInputDescription = "Unknown";
        } else if (isBlank(tzWithoutDaylight)) {
          friendlyTimezoneStringForInputDescription = tzWithDaylight;
        } else if (isBlank(tzWithDaylight)) {
          friendlyTimezoneStringForInputDescription = tzWithoutDaylight;
        } else {
          String temp;
          
          if (equals(tzWithoutDaylight, tzWithDaylight)) {
            temp = tzWithoutDaylight;
          } else {
            temp = tzWithoutDaylight + "/" + tzWithDaylight;
          }
          
          if (temp.equals("EST/EDT")) {
            friendlyTimezoneStringForInputDescription = "ET";
          } else if (temp.equals("CST/CDT")) {
            friendlyTimezoneStringForInputDescription = "CT";
          } else if (temp.equals("MST/MDT")) {
            friendlyTimezoneStringForInputDescription = "MT";
          } else if (temp.equals("PST/PDT")) {
            friendlyTimezoneStringForInputDescription = "PT";
          } else {
            friendlyTimezoneStringForInputDescription = temp;
          }          
        }
      }
    }
    
    return friendlyTimezoneStringForInputDescription;
  }

  
  /**
   * cache separator
   */
  private static final String CACHE_SEPARATOR = "__";

  /**
   * 
   * @param timestamp
   * @return timestamp string
   */
  public static String timestampIsoUtcSecondsConvertToString(Timestamp timestamp) {
    
    if (timestamp == null) {
      return null;
    }
    
    String my8601formattedDate = timestampIsoUtcSeconds.format(timestamp);
    return my8601formattedDate;
  }

  /**
   * 2024-06-24T08:00:53.123456Z
   * @param timestamp
   * @return timestamp string
   */
  public static String timestampIsoUtcMicrosConvertToString(Timestamp timestamp) {
    
    if (timestamp == null) {
      return null;
    }
    
    String my8601formattedDate = timestampIsoUtcMicrosWithoutZtoString.format(timestamp);
    
    // 123456789
    int nanos = timestamp.getNanos();

    // 456789
    int microsAndNanos = nanos % 1000000;

    // 456
    int microsOnly = microsAndNanos / 1000;
    String microsOnlyString = StringUtils.leftPad("" + microsOnly, 3, "0");

    my8601formattedDate +=  microsOnlyString + "Z";
    
    return my8601formattedDate;
  }

  public static final DateFormat timestampIsoUtcMicrosWithoutZtoString = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS");

  static {
    timestampIsoUtcMicrosWithoutZtoString.setTimeZone(TimeZone.getTimeZone("UTC"));
  }

  /**
   * take a timestamp: 2023-06-29T18:27:01.227972Z
   * and get the part of to micros: 2023-06-29T18:27:01.227
   * and the micros: 972 (toss the Z)
   */
  private static final Pattern timestampIsoUtcMicrosPattern = Pattern.compile("^(.*)([0-9]{3})[zZ]$");

  /**
   * 2023-06-29T18:27:01.227972Z
   * @param utcStringWithMicros
   * @return timestamp which is only specific to millis
   */
  public static Timestamp timestampIsoUtcMicrosConvertFromString(String utcStringWithMicros) {
    
    if (StringUtils.isBlank(utcStringWithMicros)) {
      return null;
    }
    
    Matcher matcher = timestampIsoUtcMicrosPattern.matcher(utcStringWithMicros);
    if (!matcher.matches()) {
      throw new RuntimeException("Cant parse string: '" + utcStringWithMicros + "' in format: 2023-06-29T18:27:01.227972Z");
    }
    // 2023-06-29T18:27:01.227
    String firstPart = matcher.group(1);
    
    // 972
    String microsString = matcher.group(2);
    
    try {
      
      Date date = timestampIsoUtcMicrosWithoutZtoString.parse(firstPart);
      Timestamp timestamp = new Timestamp(date.getTime());
      int nanos = timestamp.getNanos();
      
      // 227
      int millis = nanos / 1000000;
      
      // 227972
      int micros = (1000 * millis) + intValue(microsString);

      // 227972000
      int newNanos = micros * 1000;

      timestamp.setNanos(newNanos);
      return timestamp;
    } catch (Exception e) {
      
      throw new RuntimeException("Cant parse string: '" + utcStringWithMicros + "' in format: 2023-06-29T18:27:01.227972Z");
    }
  }
  /**
   * allow: 2023-06-29T18:27:01Z
   * allow: 2023-06-29T18:27:01.227972Z
   * @param timestamp
   * @return timestamp string
   */
  public static Timestamp timestampIsoUtcSecondsConvertFromString(String string) {
    
    if (StringUtils.isBlank(string)) {
      return null;
    }

    try {
      Date date = timestampIsoUtcSeconds.parse(string);
      return new Timestamp(date.getTime());
    } catch (Exception e) {
      
      try {
        Instant instant = Instant.parse(string);
        return new Timestamp(instant.toEpochMilli());
      } catch (Exception e2) {
      
        throw new RuntimeException("Cant parse string: '" + string + "' in format: 2023-06-29T18:27:01Z or 2023-06-29T18:27:01.227972Z");
      }
    }
  }



  /**
   * 
   */
  public static final DateFormat timestampIsoUtcSeconds = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
  
  static {
    timestampIsoUtcSeconds.setTimeZone(TimeZone.getTimeZone("UTC"));
  }

  /**
   * 
   */
  public static final DateFormat timestampIsoHoursMinutesTZ = new SimpleDateFormat("yyyy-MM-dd'T'HH:mmXXX");
  
  /**
   * 
   */
  public static final DateFormat timestampHoursMinutesLocalDateTime = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm");

  /**
   * 
   */
  public static final DateFormat timestampHoursMinutesSecondsLocalDateTime = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss");

  /**
   * 
   */
  public static final DateFormat timestampHoursMinutes = new SimpleDateFormat("yyyy/MM/dd HH:mm");

  /**
   * 
   */
  public static final DateFormat timestampHoursMinutesAMPM = new SimpleDateFormat("yyyy/MM/dd h:mm a");

  static {
    // prevent 2011/07/18 13:24 PM
    timestampHoursMinutesAMPM.setLenient(false);
  }

  /**
   * string format of dates
   */
  public static final String DATE_FORMAT = "yyyyMMdd";

  /**
   * string format of dates for file names
   */
  public static final String TIMESTAMP_FILE_FORMAT = "yyyy_MM_dd__HH_mm_ss_SSS";

  /**
   * timestamp format, make sure to synchronize
   */
  final static SimpleDateFormat timestampFileFormat = new SimpleDateFormat(TIMESTAMP_FILE_FORMAT);

  /**
   * string format of dates
   */
  public static final String DATE_FORMAT2 = "yyyy/MM/dd";
  
  public static final String DATE_FORMAT3 = "yyyy-MM-dd";

  /**
   * format including minutes and seconds: yyyy/MM/dd HH:mm:ss
   */
  public static final String DATE_MINUTES_SECONDS_FORMAT = "yyyy/MM/dd HH:mm:ss";

  /**
   * format including minutes and seconds: yyyyMMdd HH:mm:ss
   */
  public static final String DATE_MINUTES_SECONDS_NO_SLASH_FORMAT = "yyyyMMdd HH:mm:ss";

  /**
   * format on screen of config for milestone: yyyy/MM/dd HH:mm:ss.SSS
   */
  public static final String TIMESTAMP_FORMAT = "yyyy/MM/dd HH:mm:ss.SSS";

  /**
   * format on screen of config for milestone: yyyyMMdd HH:mm:ss.SSS
   */
  public static final String TIMESTAMP_NO_SLASH_FORMAT = "yyyyMMdd HH:mm:ss.SSS";

  /**
   * date format, make sure to synchronize
   */
  final static SimpleDateFormat dateFormat = new SimpleDateFormat(DATE_FORMAT);

  /**
   * date format, make sure to synchronize
   */
  final static SimpleDateFormat dateFormat2 = new SimpleDateFormat(DATE_FORMAT2);

  /**
   * date format, make sure to synchronize
   */
  final static SimpleDateFormat dateFormat3 = new SimpleDateFormat(DATE_FORMAT3);

  /**
   * synchronize code that uses this standard formatter for dates with minutes and seconds
   */
  final static SimpleDateFormat dateMinutesSecondsFormat = new SimpleDateFormat(
      DATE_MINUTES_SECONDS_FORMAT);

  /**
   * synchronize code that uses this standard formatter for dates with minutes and seconds
   */
  final static SimpleDateFormat dateMinutesSecondsNoSlashFormat = new SimpleDateFormat(
      DATE_MINUTES_SECONDS_NO_SLASH_FORMAT);

  /**
   * <pre> format: yyyy/MM/dd HH:mm:ss.SSS synchronize code that uses this standard formatter for timestamps </pre>
   */
  final static SimpleDateFormat timestampFormat = new SimpleDateFormat(TIMESTAMP_FORMAT);

  /**
   * synchronize code that uses this standard formatter for timestamps
   */
  final static SimpleDateFormat timestampNoSlashFormat = new SimpleDateFormat(
      TIMESTAMP_NO_SLASH_FORMAT);

  /**
   * If false, throw an assertException, and give a reason
   *
   * @param isTrue
   * @param reason
   */
  public static void assertion(boolean isTrue, String reason) {
    if (!isTrue) {
      throw new RuntimeException(reason);
    }

  }

  /**
   * use the field cache, expire every day (just to be sure no leaks)
   */
  private static GrouperCache<String, Set<Field>> fieldSetCache = null;

  /**
   * synchronize on this object
   */
  private static Object fieldSetCacheSemaphore = new Object();

  /**
   * lazy load
   * @return field set cache
   */
  private static GrouperCache<String, Set<Field>> fieldSetCache() {
    if (fieldSetCache == null) {
      synchronized(fieldSetCacheSemaphore) {
        if (fieldSetCache == null) {
          fieldSetCache = new GrouperCache<String, Set<Field>>("edu.internet2.middleware.grouper.util.GrouperUtil.fieldSetCache",
              2000, false, 60*60*24, 60*60*24, false);
        }
      }
    }
    return fieldSetCache;
  }


  /**
   * make a cache with max size to cache declared methods
   */
  private static GrouperCache<Class, Method[]> declaredMethodsCache = null;

  /**
   * synchronize on this object
   */
  private static Object declaredMethodsCacheSemaphore = new Object();

  /**
   * lazy load
   * @return declared method cache
   */
  private static GrouperCache<Class, Method[]> declaredMethodsCache() {
    if (declaredMethodsCache == null) {
      synchronized(declaredMethodsCacheSemaphore) {
        if (declaredMethodsCache == null) {
          declaredMethodsCache = new GrouperCache<Class, Method[]>("edu.internet2.middleware.grouper.util.GrouperUtil.declaredMethodsCache",
              2000, false, 60*60*24, 60*60*24, false);
        }
      }
    }
    return declaredMethodsCache;
  }



  /**
   * use the field cache, expire every day (just to be sure no leaks)
   */
  private static GrouperCache<String, Set<Method>> getterSetCache = null;

  /**
   * synchronize on this object
   */
  private static Object getterSetCacheSemaphore = new Object();

  /**
   * lazy load
   * @return getter cache
   */
  private static GrouperCache<String, Set<Method>> getterSetCache() {
    if (getterSetCache == null) {
      synchronized(getterSetCacheSemaphore) {
        if (getterSetCache == null) {
          getterSetCache = new GrouperCache<String, Set<Method>>("edu.internet2.middleware.grouper.util.getterSetCache",
              2000, false, 0, 60*60*24, false);
        }
      }
    }
    return getterSetCache;
  }



  /**
   * use the field cache, expire every day (just to be sure no leaks)
   */
  private static GrouperCache<String, Set<Method>> setterSetCache = null;

  /**
   * synchronize on this object
   */
  private static Object setterSetCacheSemaphore = new Object();

  /**
   * lazy load
   * @return setter cache
   */
  private static GrouperCache<String, Set<Method>> setterSetCache() {
    if (setterSetCache == null) {
      synchronized(setterSetCacheSemaphore) {
        if (setterSetCache == null) {
          setterSetCache = new GrouperCache<String, Set<Method>>("edu.internet2.middleware.grouper.util.setterSetCache",
              2000, false, 0, 60*60*24, false);
        }
      }
    }
    return setterSetCache;
  }


  /**
   * Field lastId.
   */
  private static char[] lastId = convertLongToStringSmall(new Date().getTime())
      .toCharArray();

  /**
   * cache the properties read from resource
   */
  private static ExpirableCache<String, Properties> resourcePropertiesCache = null;

  /**
   * synchronize on this object
   */
  private static Object resourcePropertiesCacheSemaphore = new Object();

  /**
   * lazy load this since it prevents the class from loading
   * @return the cache
   */
  private static ExpirableCache<String, Properties> resourcePropertiesCache() {
    if (resourcePropertiesCache == null) {
      synchronized(resourcePropertiesCacheSemaphore) {
        if (resourcePropertiesCache == null) {
          //note, if this relies on the config file to configure, and the config file uses this, then we need a simpler cache here than an ehcache...
          //resourcePropertiesCache = new GrouperCache<String, Properties>(
          //  class.getName() + ".resourcePropertiesCache", 200, false, 300, 300, false);
          resourcePropertiesCache = new ExpirableCache<String, Properties>(5);

        }
      }
    }
    return resourcePropertiesCache;
  }

  /**
   * assign data to a field
   *
   * @param theClass
   *            the class which has the method
   * @param invokeOn
   *            to call on or null for static
   * @param fieldName
   *            method name to call
   * @param dataToAssign
   *            data
   * @param callOnSupers
   *            if static and method not exists, try on supers
   * @param overrideSecurity
   *            true to call on protected or private etc methods
   * @param typeCast
   *            true if we should typecast
   * @param annotationWithValueOverride
   *            annotation with value of override
   */
  public static void assignField(Class theClass, Object invokeOn,
      String fieldName, Object dataToAssign, boolean callOnSupers,
      boolean overrideSecurity, boolean typeCast,
      Class<? extends Annotation> annotationWithValueOverride) {
    if (theClass == null && invokeOn != null) {
      theClass = invokeOn.getClass();
    }
    Field field = field(theClass, fieldName, callOnSupers, true);
    assignField(field, invokeOn, dataToAssign, overrideSecurity, typeCast,
        annotationWithValueOverride);
  }

  /**
   * assign data to a field. Will find the field in superclasses, will
   * typecast, and will override security (private, protected, etc)
   *
   * @param theClass
   *            the class which has the method
   * @param invokeOn
   *            to call on or null for static
   * @param fieldName
   *            method name to call
   * @param dataToAssign
   *            data
   * @param annotationWithValueOverride
   *            annotation with value of override
   */
  public static void assignField(Class theClass, Object invokeOn,
      String fieldName, Object dataToAssign,
      Class<? extends Annotation> annotationWithValueOverride) {
    assignField(theClass, invokeOn, fieldName, dataToAssign, true, true,
        true, annotationWithValueOverride);
  }

  /**
   * assign data to a field
   *
   * @param field
   *            is the field to assign to
   * @param invokeOn
   *            to call on or null for static
   * @param dataToAssign
   *            data
   * @param overrideSecurity
   *            true to call on protected or private etc methods
   * @param typeCast
   *            true if we should typecast
   */
  public static void assignField(Field field, Object invokeOn,
      Object dataToAssign, boolean overrideSecurity, boolean typeCast) {

    try {
      Class fieldType = field.getType();
      // typecast
      if (typeCast) {
        dataToAssign =
                 typeCast(dataToAssign, fieldType,
                 true, true);
      }
      if (overrideSecurity) {
        field.setAccessible(true);
      }
      field.set(invokeOn, dataToAssign);
    } catch (Exception e) {
      throw new RuntimeException("Cant assign reflection field: "
          + (field == null ? null : field.getName()) + ", on: "
          + className(invokeOn) + ", with args: "
          + classNameCollection(dataToAssign), e);
    }
  }

  /**
   * null safe iterator getter if the type if collection
   *
   * @param collection
   * @return the iterator
   */
  public static Iterator iterator(Object collection) {
    if (collection == null) {
      return null;
    }
    // array list doesnt need an iterator
    if (collection instanceof Collection
        && !(collection instanceof ArrayList)) {
      return ((Collection) collection).iterator();
    }
    return null;
  }

  /**
   * Null safe array length or map
   *
   * @param arrayOrCollection
   * @return the length of the array (0 for null)
   */
  public static int length(Object arrayOrCollection) {
    if (arrayOrCollection == null) {
      return 0;
    }
    if (arrayOrCollection.getClass().isArray()) {
      return Array.getLength(arrayOrCollection);
    }
    if (arrayOrCollection instanceof Collection) {
      return ((Collection) arrayOrCollection).size();
    }
    if (arrayOrCollection instanceof Map) {
      return ((Map) arrayOrCollection).size();
    }
    // simple non array non collection object
    return 1;
  }

  /**
   * is array or collection
   *
   * @param arrayOrCollection
   * @return true or false
   */
  public static boolean isArrayOrCollection(Object arrayOrCollection) {
    if (arrayOrCollection == null) {
      return false;
    }
    return (arrayOrCollection.getClass().isArray() || arrayOrCollection instanceof Collection);
  }

  /**
   * If array, get the element based on index, if Collection, get it based on
   * iterator.
   *
   * @param arrayOrCollection
   * @param iterator
   * @param index
   * @return the object
   */
  public static Object next(Object arrayOrCollection, Iterator iterator,
      int index) {
    if (arrayOrCollection.getClass().isArray()) {
      return Array.get(arrayOrCollection, index);
    }
    if (arrayOrCollection instanceof ArrayList) {
      return ((ArrayList) arrayOrCollection).get(index);
    }
    if (arrayOrCollection instanceof Collection) {
      return iterator.next();
    }
    // simple object
    if (0 == index) {
      return arrayOrCollection;
    }
    throw new RuntimeException("Invalid class type: "
        + arrayOrCollection.getClass().getName());
  }

  /**
   * Remove the iterator or index
   *
   * @param arrayOrCollection
   * @param index
   * @return the object list or new array
   */
  public static Object remove(Object arrayOrCollection,
      int index) {
    return remove(arrayOrCollection, null, index);
  }

  /**
   * Remove the iterator or index
   *
   * @param arrayOrCollection
   * @param iterator
   * @param index
   * @return the object list or new array
   */
  public static Object remove(Object arrayOrCollection, Iterator iterator,
      int index) {

    //if theres an iterator, just use that
    if (iterator != null) {
      iterator.remove();
      return arrayOrCollection;
    }
    if (arrayOrCollection.getClass().isArray()) {
      int newLength = Array.getLength(arrayOrCollection) - 1;
      Object newArray = Array.newInstance(arrayOrCollection.getClass().getComponentType(), newLength);
      if (newLength == 0) {
        return newArray;
      }
      if (index > 0) {
        System.arraycopy(arrayOrCollection, 0, newArray, 0, index);
      }
      if (index < newLength) {
        System.arraycopy(arrayOrCollection, index+1, newArray, index, newLength - index);
      }
      return newArray;
    }
    if (arrayOrCollection instanceof List) {
      ((List)arrayOrCollection).remove(index);
      return arrayOrCollection;
    } else if (arrayOrCollection instanceof Collection) {
      //this should work unless there are duplicates or something weird
      ((Collection)arrayOrCollection).remove(get(arrayOrCollection, index));
      return arrayOrCollection;
    }
    throw new RuntimeException("Invalid class type: "
        + arrayOrCollection.getClass().getName());
  }

  /**
   * print the simple names of a list of classes
   * @param object
   * @return the simple names
   */
  public static String classesString(Object object) {
    StringBuilder result = new StringBuilder();
    if (object.getClass().isArray()) {
      int length = Array.getLength(object);
      for (int i=0;i<length;i++) {
        result.append(((Class)Array.get(object, i)).getSimpleName());
        if (i < length-1) {
          result.append(", ");
        }
      }
      return result.toString();
    }

    throw new RuntimeException("Not implemented: " + className(object));
  }

  /**
   * null safe classname method, max out at 20
   *
   * @param object
   * @return the classname
   */
  public static String classNameCollection(Object object) {
    if (object == null) {
      return null;
    }
    StringBuffer result = new StringBuffer();

    Iterator iterator = iterator(object);
    int length = length(object);
    for (int i = 0; i < length && i < 20; i++) {
      result.append(className(next(object, iterator, i)));
      if (i != length - 1) {
        result.append(", ");
      }
    }
    return result.toString();
  }

  /**
   * null safe classname method, gets the unenhanced name
   *
   * @param object
   * @return the classname
   */
  public static String className(Object object) {
    return object == null ? null : unenhanceClass(object.getClass())
        .getName();
  }

  /**
   * if a class is enhanced, get the unenhanced version
   *
   * @param theClass
   * @return the unenhanced version
   */
  public static Class unenhanceClass(Class theClass) {
    try {
//this was cglib
//      while (Enhancer.isEnhanced(theClass)) {
//        theClass = theClass.getSuperclass();
//      }

      while (ProxyObject.class.isAssignableFrom(theClass)) {
        theClass = theClass.getSuperclass();
      }

      return theClass;
    } catch (Exception e) {
      throw new RuntimeException("Problem unenhancing " + theClass, e);
    }
  }

  /**
   * assign data to a field
   *
   * @param field
   *            is the field to assign to
   * @param invokeOn
   *            to call on or null for static
   * @param dataToAssign
   *            data
   * @param overrideSecurity
   *            true to call on protected or private etc methods
   * @param typeCast
   *            true if we should typecast
   * @param annotationWithValueOverride
   *            annotation with value of override, or null if none
   */
  @SuppressWarnings("unchecked")
  public static void assignField(Field field, Object invokeOn,
      Object dataToAssign, boolean overrideSecurity, boolean typeCast,
      Class<? extends Annotation> annotationWithValueOverride) {

    if (annotationWithValueOverride != null) {
      // see if in annotation
      Annotation annotation = field
          .getAnnotation(annotationWithValueOverride);
      if (annotation != null) {

         // type of the value, or String if not specific Class
          // typeOfAnnotationValue = typeCast ? field.getType() :
          // String.class; dataToAssign =
          // AnnotationUtils.retrieveAnnotationValue(
          // typeOfAnnotationValue, annotation, "value");

        throw new RuntimeException("Not supported");
      }
    }
    assignField(field, invokeOn, dataToAssign, overrideSecurity, typeCast);
  }

  /**
   * assign data to a field. Will find the field in superclasses, will
   * typecast, and will override security (private, protected, etc)
   *
   * @param invokeOn
   *            to call on or null for static
   * @param fieldName
   *            method name to call
   * @param dataToAssign
   *            data
   */
  public static void assignField(Object invokeOn, String fieldName,
      Object dataToAssign) {
    assignField(null, invokeOn, fieldName, dataToAssign, true, true, true,
        null);
  }

  /**
   * get a field object for a class, potentially in superclasses
   *
   * @param theClass
   * @param fieldName
   * @param callOnSupers
   *            true if superclasses should be looked in for the field
   * @param throwExceptionIfNotFound
   *            will throw runtime exception if not found
   * @return the field object or null if not found (or exception if param is
   *         set)
   */
  public static Field field(Class theClass, String fieldName,
      boolean callOnSupers, boolean throwExceptionIfNotFound) {
    try {
      Field field = theClass.getDeclaredField(fieldName);
      // found it
      return field;
    } catch (NoSuchFieldException e) {
      // if method not found
      // if traversing up, and not Object, and not instance method
      if (callOnSupers && !theClass.equals(Object.class)) {
        return field(theClass.getSuperclass(), fieldName, callOnSupers,
            throwExceptionIfNotFound);
      }
    }
    // maybe throw an exception
    if (throwExceptionIfNotFound) {
      throw new RuntimeException("Cant find field: " + fieldName
          + ", in: " + theClass + ", callOnSupers: " + callOnSupers);
    }
    return null;
  }

  /**
   * return a set of Strings for a class and type. This is not for any
   * supertypes, only for the type at hand. includes final fields
   *
   * @param theClass
   * @param fieldType
   *            or null for all
   * @param includeStaticFields
   * @return the set of strings, or the empty Set if none
   */
  @SuppressWarnings("unchecked")
  public static Set<String> fieldNames(Class theClass, Class fieldType,
      boolean includeStaticFields) {
    return fieldNamesHelper(theClass, theClass, fieldType, true, true,
        includeStaticFields, null, true);
  }

  /**
   * put in english how an object changed
   * @param theOld
   * @param theNew
   * @param differentFieldNames
   * @return the differences
   */
  public static String dbVersionDescribeDifferences(Object theOld, Object theNew, Set<String> differentFieldNames) {

    StringBuilder result = new StringBuilder(theOld == null ? "Old state unknown, new state is: " : "Fields changed: ");

    int length = length(differentFieldNames);

    if (length == 0) {
      result.append("none");
      return result.toString();
    }
    int i=0;
    for (String fieldName : nonNull(differentFieldNames)) {
      result.append(fieldName);
      if (i < length-1) {
        result.append(", ");
      } else {
        result.append(".\n");
      }
      i++;
    }
    //do each field
    i=0;
    for (String fieldName : nonNull(differentFieldNames)) {
      String oldString = theOld == null ? "?" : stringValue(fieldValue(theOld, fieldName));
      oldString = StringUtils.abbreviate(oldString, 200);
      String newString = stringValue(fieldValue(theNew, fieldName));
      newString = StringUtils.abbreviate(newString, 200);
      result.append(fieldName).append(": FROM: '").append(oldString).append("', TO: '").append(newString).append("'");
      if (i < length-1) {
        result.append("\n");
      }
      i++;
    }
    return result.toString();
  }

  /**
   * get all field names from a class, including superclasses (if specified)
   *
   * @param theClass
   *            to look for fields in
   * @param superclassToStopAt
   *            to go up to or null to go up to Object
   * @param fieldType
   *            is the type of the field to get
   * @param includeSuperclassToStopAt
   *            if we should include the superclass
   * @param includeStaticFields
   *            if include static fields
   * @param includeFinalFields
   *            if final fields should be included
   * @return the set of field names or empty set if none
   */
  public static Set<String> fieldNames(Class theClass,
      Class superclassToStopAt, Class<?> fieldType,
      boolean includeSuperclassToStopAt, boolean includeStaticFields,
      boolean includeFinalFields) {
    return fieldNamesHelper(theClass, superclassToStopAt, fieldType,
        includeSuperclassToStopAt, includeStaticFields,
        includeFinalFields, null, true);

  }

  /**
   * get all field names from a class, including superclasses (if specified).
   * ignore a certain marker annotation
   *
   * @param theClass
   *            to look for fields in
   * @param superclassToStopAt
   *            to go up to or null to go up to Object
   * @param fieldType
   *            is the type of the field to get
   * @param includeSuperclassToStopAt
   *            if we should include the superclass
   * @param includeStaticFields
   *            if include static fields
   * @param includeFinalFields
   *            if final fields should be included
   * @param markerAnnotationToIngore
   *            if this is not null, then if the field has this annotation,
   *            then do not include in list
   * @return the set of field names
   */
  public static Set<String> fieldNames(Class theClass,
      Class superclassToStopAt, Class<?> fieldType,
      boolean includeSuperclassToStopAt, boolean includeStaticFields,
      boolean includeFinalFields,
      Class<? extends Annotation> markerAnnotationToIngore) {
    return fieldNamesHelper(theClass, superclassToStopAt, fieldType,
        includeSuperclassToStopAt, includeStaticFields,
        includeFinalFields, markerAnnotationToIngore, false);

  }

  /**
   * get all field names from a class, including superclasses (if specified)
   * (up to and including the specified superclass). ignore a certain marker
   * annotation. Dont get static or final field, and get fields of all types
   *
   * @param theClass
   *            to look for fields in
   * @param superclassToStopAt
   *            to go up to or null to go up to Object
   * @param markerAnnotationToIngore
   *            if this is not null, then if the field has this annotation,
   *            then do not include in list
   * @return the set of field names or empty set if none
   */
  public static Set<String> fieldNames(Class theClass,
      Class superclassToStopAt,
      Class<? extends Annotation> markerAnnotationToIngore) {
    return fieldNamesHelper(theClass, superclassToStopAt, null, true,
        false, false, markerAnnotationToIngore, false);
  }

  /**
   * get all field names from a class, including superclasses (if specified)
   *
   * @param theClass
   *            to look for fields in
   * @param superclassToStopAt
   *            to go up to or null to go up to Object
   * @param fieldType
   *            is the type of the field to get
   * @param includeSuperclassToStopAt
   *            if we should include the superclass
   * @param includeStaticFields
   *            if include static fields
   * @param includeFinalFields
   *            true to include finals
   * @param markerAnnotation
   *            if this is not null, then if the field has this annotation,
   *            then do not include in list (if includeAnnotation is false)
   * @param includeAnnotation
   *            true if the attribute should be included if annotation is
   *            present, false if exclude
   * @return the set of field names or empty set if none
   */
  @SuppressWarnings("unchecked")
  static Set<String> fieldNamesHelper(Class theClass,
      Class superclassToStopAt, Class<?> fieldType,
      boolean includeSuperclassToStopAt, boolean includeStaticFields,
      boolean includeFinalFields,
      Class<? extends Annotation> markerAnnotation,
      boolean includeAnnotation) {
    Set<Field> fieldSet = fieldsHelper(theClass, superclassToStopAt,
        fieldType, includeSuperclassToStopAt, includeStaticFields,
        includeFinalFields, markerAnnotation, includeAnnotation);
    Set<String> fieldNameSet = new LinkedHashSet<String>();
    for (Field field : fieldSet) {
      fieldNameSet.add(field.getName());
    }
    return fieldNameSet;

  }

  /**
   * get all fields from a class, including superclasses (if specified)
   *
   * @param theClass
   *            to look for fields in
   * @param superclassToStopAt
   *            to go up to or null to go up to Object
   * @param fieldType
   *            is the type of the field to get
   * @param includeSuperclassToStopAt
   *            if we should include the superclass
   * @param includeStaticFields
   *            if include static fields
   * @param includeFinalFields
   *            if final fields should be included
   * @param markerAnnotation
   *            if this is not null, then if the field has this annotation,
   *            then do not include in list (if includeAnnotation is false)
   * @param includeAnnotation
   *            true if the attribute should be included if annotation is
   *            present, false if exclude
   * @return the set of fields (wont return null)
   */
  @SuppressWarnings("unchecked")
  public static Set<Field> fields(Class theClass, Class superclassToStopAt,
      Class fieldType, boolean includeSuperclassToStopAt,
      boolean includeStaticFields, boolean includeFinalFields,
      Class<? extends Annotation> markerAnnotation,
      boolean includeAnnotation) {
    return fieldsHelper(theClass, superclassToStopAt, fieldType,
        includeSuperclassToStopAt, includeStaticFields,
        includeFinalFields, markerAnnotation, includeAnnotation);
  }

  /**
   * get all fields from a class, including superclasses (if specified) (up to
   * and including the specified superclass). ignore a certain marker
   * annotation, or only include it. Dont get static or final field, and get
   * fields of all types
   *
   * @param theClass
   *            to look for fields in
   * @param superclassToStopAt
   *            to go up to or null to go up to Object
   * @param markerAnnotation
   *            if this is not null, then if the field has this annotation,
   *            then do not include in list (if includeAnnotation is false)
   * @param includeAnnotation
   *            true if the attribute should be included if annotation is
   *            present, false if exclude
   * @return the set of field names or empty set if none
   */
  @SuppressWarnings("unchecked")
  public static Set<Field> fields(Class theClass, Class superclassToStopAt,
      Class<? extends Annotation> markerAnnotation,
      boolean includeAnnotation) {
    return fieldsHelper(theClass, superclassToStopAt, null, true, false,
        false, markerAnnotation, includeAnnotation);
  }

  /**
   * get all fields from a class, including superclasses (if specified)
   *
   * @param theClass
   *            to look for fields in
   * @param superclassToStopAt
   *            to go up to or null to go up to Object
   * @param fieldType
   *            is the type of the field to get
   * @param includeSuperclassToStopAt
   *            if we should include the superclass
   * @param includeStaticFields
   *            if include static fields
   * @param includeFinalFields
   *            if final fields should be included
   * @param markerAnnotation
   *            if this is not null, then if the field has this annotation,
   *            then do not include in list (if includeAnnotation is false)
   * @param includeAnnotation
   *            true if the attribute should be included if annotation is
   *            present, false if exclude
   * @return the set of fields (wont return null)
   */
  @SuppressWarnings("unchecked")
  static Set<Field> fieldsHelper(Class theClass, Class superclassToStopAt,
      Class<?> fieldType, boolean includeSuperclassToStopAt,
      boolean includeStaticFields, boolean includeFinalFields,
      Class<? extends Annotation> markerAnnotation,
      boolean includeAnnotation) {
    // MAKE SURE IF ANY MORE PARAMS ARE ADDED, THE CACHE KEY IS CHANGED!

    Set<Field> fieldNameSet = null;
    String cacheKey = theClass + CACHE_SEPARATOR + superclassToStopAt
        + CACHE_SEPARATOR + fieldType + CACHE_SEPARATOR
        + includeSuperclassToStopAt + CACHE_SEPARATOR
        + includeStaticFields + CACHE_SEPARATOR + includeFinalFields
        + CACHE_SEPARATOR + markerAnnotation + CACHE_SEPARATOR
        + includeAnnotation;
    fieldNameSet = fieldSetCache().get(cacheKey);
    if (fieldNameSet != null) {
      return fieldNameSet;
    }

    fieldNameSet = new LinkedHashSet<Field>();
    fieldsHelper(theClass, superclassToStopAt, fieldType,
        includeSuperclassToStopAt, includeStaticFields,
        includeFinalFields, markerAnnotation, fieldNameSet,
        includeAnnotation);

    // add to cache
    fieldSetCache().put(cacheKey, fieldNameSet);

    return fieldNameSet;

  }

  /**
   * compare two objects, compare primitives, Strings, maps of string attributes.
   * if both objects equal each others references, then return empty set.
   * then, if not, then if either is null, return all fields
   * @param first
   * @param second
   * @param fieldsToCompare
   * @param mapPrefix is the prefix for maps which are compared (e.g. attribute__)
   * @return the set of fields which are different.  never returns null
   */
  public static Set<String> compareObjectFields(Object first, Object second,
      Set<String> fieldsToCompare, String mapPrefix) {

    Set<String> differentFields = new LinkedHashSet<String>();

    if (first == second) {
      return differentFields;
    }

    //if either null, then all fields are different
    if (first == null || second == null) {
      differentFields.addAll(fieldsToCompare);
    }

    for (String fieldName : fieldsToCompare) {
      try {
        Object firstValue = fieldValue(first, fieldName);
        Object secondValue = fieldValue(second, fieldName);

        if (firstValue == secondValue) {
          continue;
        }
        if (firstValue instanceof Map || secondValue instanceof Map) {
          mapDifferences((Map)firstValue, (Map)secondValue, differentFields, mapPrefix);
          continue;
        }
        //compare things...
        //for strings, null is equal to empty
        if (firstValue instanceof String || secondValue instanceof String) {
          if (!equals(defaultString((String)firstValue),
              defaultString((String)secondValue))) {
            differentFields.add(fieldName);
          }
          continue;
        }
        //if one is null, that is not good
        if (firstValue == null || secondValue == null) {
          differentFields.add(fieldName);
          continue;
        }
        //everything (numbers, dates, etc) should work with equals method...
        if (!firstValue.equals(secondValue)) {
          differentFields.add(fieldName);
          continue;
        }

      } catch (RuntimeException re) {
        throw new RuntimeException("Problem comparing field " + fieldName
            + " on objects: " + className(first) + ", " + className(second));
      }


    }
    return differentFields;
  }

  /**
   * clone an object, assign primitives, Strings, maps of string attributes.  Clone GrouperCloneable fields.
   * @param <T> template
   * @param object
   * @param fieldsToClone
   * @return the cloned object or null if input is null
   */
  public static <T> T clone(T object, Set<String> fieldsToClone) {

    //make a return object
    T result = (T)newInstance(object.getClass());

    cloneFields(object, result, fieldsToClone);

    return result;
  }

  /**
   * clone an object, assign primitives, Strings, maps of string attributes.  Clone GrouperCloneable fields.
   * @param <T> template
   * @param object
   * @param result
   * @param fieldsToClone
   */
  public static <T> void cloneFields(T object, T result,
      Set<String> fieldsToClone) {

    if (object == result) {
      return;
    }

    //if either null, then all fields are different
    if (object == null || result == null) {
      throw new RuntimeException("Cant copy from or to null: " + className(object) + ", " + className(result));
    }

    Class<?> fieldValueClass = null;

    for (String fieldName : nonNull(fieldsToClone)) {
      try {

        Object fieldValue = fieldValue(object, fieldName);
        fieldValueClass = fieldValue == null ? null : fieldValue.getClass();

        Object fieldValueToAssign = cloneValue(fieldValue);

        //assign the field to the clone
        assignField(result, fieldName, fieldValueToAssign);

      } catch (RuntimeException re) {
        throw new RuntimeException("Problem cloning field: " + object.getClass()
              + ", " + fieldName + ", " + fieldValueClass, re);
      }
    }
  }

  /**
   * helper method to clone the value of a field.  just returns the same
   * reference for primitives and immutables.  Will subclone GrouperCloneables,
   * and will throw exception if not expecting the type.  Will clone sets, lists, maps.
   * @param <T> template
   *
   * @param value
   * @return the cloned value
   */
  public static <T> T cloneValue(T value) {

    Object clonedValue = value;

    if (value == null || value instanceof String || value instanceof Class<?>
        || value instanceof Enum<?>
        || value.getClass().isPrimitive() || value instanceof Number
        || value instanceof Boolean
        || value instanceof Date || value instanceof Configuration
        || value instanceof Subject || value.getClass().isEnum()) {
      //clone things
      //for strings, and immutable classes, just assign
      //nothing to do, just assign the value
    } else if (value instanceof GrouperCloneable) {

      //lets clone the object
      clonedValue = ((GrouperCloneable)value).clone();

    } else if (value instanceof Map) {
      clonedValue = new LinkedHashMap();
      Map mapValue = (Map)value;
      Map clonedMapValue = (Map)clonedValue;
      for (Object key : mapValue.keySet()) {
        clonedMapValue.put(cloneValue(key), cloneValue(mapValue.get(key)));
      }
    } else if (value instanceof Set) {
        clonedValue = new LinkedHashSet();
        Set setValue = (Set)value;
        Set clonedSetValue = (Set)clonedValue;
        for (Object each : setValue) {
          clonedSetValue.add(cloneValue(each));
        }
    } else if (value instanceof List) {
      clonedValue = new ArrayList();
      List listValue = (List)value;
      List clonedListValue = (List)clonedValue;
      for (Object each : listValue) {
        clonedListValue.add(cloneValue(each));
      }
    } else if (value.getClass().isArray()) {
      clonedValue = Array.newInstance(value.getClass().getComponentType(), Array.getLength(value));
      for (int i=0;i<Array.getLength(value);i++) {
        Array.set(clonedValue, i, cloneValue(Array.get(value, i)));
      }

    } else {

      //this means lets add support for a new type of object
      throw new RuntimeException("Unexpected class in clone method: " + value.getClass());

    }
    return (T)clonedValue;
  }

  /**
   * simple method to get method names
   * @param theClass
   * @param superclassToStopAt
   * @param includeSuperclassToStopAt
   * @param includeStaticMethods
   * @return the set of method names
   */
  public static Set<String> methodNames(Class<?> theClass, Class<?> superclassToStopAt,
      boolean includeSuperclassToStopAt, boolean includeStaticMethods) {

    Set<Method> methods = new LinkedHashSet<Method>();
    methodsHelper(theClass, superclassToStopAt, includeSuperclassToStopAt, includeStaticMethods,
        null, false, methods);
    Set<String> methodNames = new HashSet<String>();
    for (Method method : methods) {
      methodNames.add(method.getName());
    }
    return methodNames;
  }

  /**
   * simple method to get method names
   * @param theClass
   * @param methodName
   * @param superclassToStopAt
   * @param includeSuperclassToStopAt
   * @param includeStaticMethods
   * @param exceptionIfNotFound
   * @return the set of method names
   */
  public static Method methodByName(Class<?> theClass, String methodName, Class<?> superclassToStopAt,
      boolean includeSuperclassToStopAt, boolean includeStaticMethods, boolean exceptionIfNotFound) {

    Set<Method> methods = new LinkedHashSet<Method>();
    methodsByNameHelper(theClass, methodName, superclassToStopAt,
        includeSuperclassToStopAt, includeStaticMethods,
        null, false, methods);
    if (methods.size() > 1) {
      throw new RuntimeException("There are more than one method with name " + methodName + " in class: " + theClass);
    }

    if (methods.size() == 1) {
      return methods.iterator().next();
    }

    if (exceptionIfNotFound) {
      throw new RuntimeException("Could not find method " + methodName + " in class: " + theClass);
    }

    return null;
  }

  /**
   * get the set of methods
   * @param theClass
   * @param superclassToStopAt
   * @param includeSuperclassToStopAt
   * @param includeStaticMethods
   * @param markerAnnotation
   * @param includeAnnotation
   * @param methodSet
   */
  public static void methodsHelper(Class<?> theClass, Class<?> superclassToStopAt,
      boolean includeSuperclassToStopAt,
      boolean includeStaticMethods, Class<? extends Annotation> markerAnnotation,
      boolean includeAnnotation, Set<Method> methodSet) {
    theClass = unenhanceClass(theClass);
    Method[] methods = theClass.getDeclaredMethods();
    if (length(methods) != 0) {
      for (Method method : methods) {
        // if not static, then continue
        if (!includeStaticMethods
            && Modifier.isStatic(method.getModifiers())) {
          continue;
        }
        // if checking for annotation
        if (markerAnnotation != null
            && (includeAnnotation != method
                .isAnnotationPresent(markerAnnotation))) {
          continue;
        }
        // go for it
        methodSet.add(method);
      }
    }
    // see if done recursing (if superclassToStopAt is null, then stop at
    // Object
    if (theClass.equals(superclassToStopAt)
        || theClass.equals(Object.class)) {
      return;
    }
    Class superclass = theClass.getSuperclass();
    if (!includeSuperclassToStopAt && superclass.equals(superclassToStopAt)) {
      return;
    }
    // recurse
    methodsHelper(superclass, superclassToStopAt,
        includeSuperclassToStopAt, includeStaticMethods,
        markerAnnotation, includeAnnotation, methodSet);

  }

  /**
   * get the set of methods
   * @param theClass
   * @param methodName
   * @param paramTypesOrArrayOrList
   *            types of the params
   * @param superclassToStopAt
   * @param includeSuperclassToStopAt
   * @param isStaticOrInstance true if static
   * @param markerAnnotation
   * @param includeAnnotation
   * @return the method or null if not found
   *
   */
  public static Method method(Class<?> theClass,
      String methodName, Object paramTypesOrArrayOrList,
      Class<?> superclassToStopAt,
      boolean includeSuperclassToStopAt,
      boolean isStaticOrInstance, Class<? extends Annotation> markerAnnotation,
      boolean includeAnnotation) {
    theClass = unenhanceClass(theClass);

    Class[] paramTypesArray = (Class[]) toArray(paramTypesOrArrayOrList);

    Method method = null;

    try {
      method = theClass.getDeclaredMethod(methodName, paramTypesArray);
    } catch (NoSuchMethodException nsme) {
      //this is ok
    } catch (Exception e) {
      throw new RuntimeException("Problem retrieving method: " + theClass.getSimpleName() + ", " + methodName, e);
    }

    if (method != null) {
      //we found a method, make sure it is valid
      // if not static, then return null (dont worry about superclass)
      if (!isStaticOrInstance
          && Modifier.isStatic(method.getModifiers())) {
        return null;
      }
      // if checking for annotation, if not there, then recurse
      if (markerAnnotation == null
          || (includeAnnotation == method
              .isAnnotationPresent(markerAnnotation))) {
        return method;
      }
    }
    // see if done recursing (if superclassToStopAt is null, then stop at
    // Object
    if (theClass.equals(superclassToStopAt)
        || theClass.equals(Object.class)) {
      return null;
    }
    Class superclass = theClass.getSuperclass();
    if (!includeSuperclassToStopAt && superclass.equals(superclassToStopAt)) {
      return null;
    }
    // recurse
    return method(superclass, methodName, paramTypesArray, superclassToStopAt,
        includeSuperclassToStopAt, isStaticOrInstance, markerAnnotation, includeAnnotation);
  }

  /**
   * get all field names from a class, including superclasses (if specified)
   *
   * @param theClass
   *            to look for fields in
   * @param superclassToStopAt
   *            to go up to or null to go up to Object
   * @param fieldType
   *            is the type of the field to get
   * @param includeSuperclassToStopAt
   *            if we should include the superclass
   * @param includeStaticFields
   *            if include static fields
   * @param includeFinalFields
   *            if final fields should be included
   * @param markerAnnotation
   *            if this is not null, then if the field has this annotation,
   *            then do not include in list
   * @param fieldSet
   *            set to add fields to
   * @param includeAnnotation
   *            if include or exclude
   */
  @SuppressWarnings("unchecked")
  private static void fieldsHelper(Class theClass, Class superclassToStopAt,
      Class<?> fieldType, boolean includeSuperclassToStopAt,
      boolean includeStaticFields, boolean includeFinalFields,
      Class<? extends Annotation> markerAnnotation, Set<Field> fieldSet,
      boolean includeAnnotation) {
    theClass = unenhanceClass(theClass);
    Field[] fields = theClass.getDeclaredFields();
    if (length(fields) != 0) {
      for (Field field : fields) {
        // if checking for type, and not right type, continue
        if (fieldType != null
            && !fieldType.isAssignableFrom(field.getType())) {
          continue;
        }
        // if not static, then continue
        if (!includeStaticFields
            && Modifier.isStatic(field.getModifiers())) {
          continue;
        }
        // if not final constinue
        if (!includeFinalFields
            && Modifier.isFinal(field.getModifiers())) {
          continue;
        }
        // if checking for annotation
        if (markerAnnotation != null
            && (includeAnnotation != field
                .isAnnotationPresent(markerAnnotation))) {
          continue;
        }
        // go for it
        fieldSet.add(field);
      }
    }
    // see if done recursing (if superclassToStopAt is null, then stop at
    // Object
    if (theClass.equals(superclassToStopAt)
        || theClass.equals(Object.class)) {
      return;
    }
    Class superclass = theClass.getSuperclass();
    if (!includeSuperclassToStopAt && superclass.equals(superclassToStopAt)) {
      return;
    }
    // recurse
    fieldsHelper(superclass, superclassToStopAt, fieldType,
        includeSuperclassToStopAt, includeStaticFields,
        includeFinalFields, markerAnnotation, fieldSet,
        includeAnnotation);
  }

  /**
   * find out a field value
   *
   * @param theClass
   *            the class which has the method
   * @param invokeOn
   *            to call on or null for static
   * @param fieldName
   *            method name to call
   * @param callOnSupers
   *            if static and method not exists, try on supers
   * @param overrideSecurity
   *            true to call on protected or private etc methods
   * @param considerFieldValuable if the FieldValueable interface should be considered
   * @return the current value
   */
  public static Object fieldValue(Class theClass, Object invokeOn,
      String fieldName, boolean callOnSupers, boolean overrideSecurity, boolean considerFieldValuable) {

    //if it has the interface to customize
    if (considerFieldValuable && (invokeOn instanceof FieldValuable)) {
      return ((FieldValuable)invokeOn).fieldValue(fieldName);
    }

    Field field = null;

    // only if the method exists, try to execute
    try {
      // ok if null
      if (theClass == null) {
        theClass = invokeOn.getClass();
      }
      field = field(theClass, fieldName, callOnSupers, true);
      return fieldValue(field, invokeOn, overrideSecurity);
    } catch (Exception e) {
      throw new RuntimeException("Cant execute reflection field: "
          + fieldName + ", on: " + className(invokeOn), e);
    }
  }

  /**
   * has fieldValue method
   */
  public static interface FieldValuable {
    /**
     * call this method to get the field value (e.g. from dbVersionDifferentFields).
     * some objects have different interpretations (e.g. Group will process attribute__whatever)
     * @param fieldName
     * @return the value
     */
    public Object fieldValue(String fieldName);

  }

  /**
   * get the value of a field, override security if needbe
   *
   * @param field
   * @param invokeOn
   * @return the value of the field
   */
  public static Object fieldValue(Field field, Object invokeOn) {
    return fieldValue(field, invokeOn, true);
  }

  /**
   * get the value of a field
   *
   * @param field
   * @param invokeOn
   * @param overrideSecurity
   * @return the value of the field
   */
  public static Object fieldValue(Field field, Object invokeOn,
      boolean overrideSecurity) {

    if (overrideSecurity) {
      field.setAccessible(true);
    }
    try {
      return field.get(invokeOn);
    } catch (Exception e) {
      throw new RuntimeException("Cant execute reflection field: "
          + field.getName() + ", on: " + className(invokeOn), e);

    }

  }

  /**
   * find out a field value (invoke on supers, override security)
   *
   * @param invokeOn
   *            to call on or null for static
   * @param fieldName
   *            method name to call
   * @return the current value
   */
  public static Object fieldValue(Object invokeOn, String fieldName) {
    return fieldValue(null, invokeOn, fieldName, true, true, true);
  }

  /**
   * get the decalred methods for a class, perhaps from cache
   *
   * @param theClass
   * @return the declared methods
   */
  private static Method[] retrieveDeclaredMethods(Class theClass) {
    Method[] methods = declaredMethodsCache().get(theClass);
    // get from cache if we can
    if (methods == null) {
      methods = theClass.getDeclaredMethods();
      declaredMethodsCache().put(theClass, methods);
    }
    return methods;
  }

  /**
   * helper method for calling a method with no params (could be in
   * superclass)
   *
   * @param theClass
   *            the class which has the method
   * @param invokeOn
   *            to call on or null for static
   * @param methodName
   *            method name to call
   * @return the data
   */
  public static Object callMethod(Class theClass, Object invokeOn,
      String methodName) {
    return callMethod(theClass, invokeOn, methodName, null, null);
  }

  /**
   * helper method for calling a method (could be in superclass)
   *
   * @param theClass
   *            the class which has the method
   * @param invokeOn
   *            to call on or null for static
   * @param methodName
   *            method name to call
   * @param paramTypesOrArrayOrList
   *            types of the params
   * @param paramsOrListOrArray
   *            data
   * @return the data
   */
  public static Object callMethod(Class theClass, Object invokeOn,
      String methodName, Object paramTypesOrArrayOrList,
      Object paramsOrListOrArray) {
    return callMethod(theClass, invokeOn, methodName,
        paramTypesOrArrayOrList, paramsOrListOrArray, true);
  }

  /**
   * helper method for calling a method
   *
   * @param theClass
   *            the class which has the method
   * @param invokeOn
   *            to call on or null for static
   * @param methodName
   *            method name to call
   * @param paramTypesOrArrayOrList
   *            types of the params
   * @param paramsOrListOrArray
   *            data
   * @param callOnSupers
   *            if static and method not exists, try on supers
   * @return the data
   */
  public static Object callMethod(Class theClass, Object invokeOn,
      String methodName, Object paramTypesOrArrayOrList,
      Object paramsOrListOrArray, boolean callOnSupers) {
    return callMethod(theClass, invokeOn, methodName,
        paramTypesOrArrayOrList, paramsOrListOrArray, callOnSupers,
        false);
  }

  /**
   * construct an instance by reflection
   * @param <T>
   * @param theClass
   * @param args
   * @param types
   * @return the instance
   */
  public static <T> T construct(Class<T> theClass, Class[] types, Object[] args) {
    try {
      Constructor<T> constructor = theClass.getConstructor(types);

      return constructor.newInstance(args);

    } catch (Exception e) {
      throw new RuntimeException("Having trouble with constructor for class: " + theClass.getSimpleName()
          + " and args: " + classesString(types), e);
     }
  }

  /**
   * <pre>
   * turn a list into map
   * </pre>
   * @param list is the list to convert
   * @param valueClass type of the result (can typecast)
   * @param keyClass is the type of the key of the map
   * @param <K> is the template of the key of the map
   * @param <V> is the template of the value of the map
   * @param keyPropertyName name of the javabeans property for the key in the map
   * @return the ordered set or the empty set if not found (never null)
   */
  public static <K, V> Map<K, V> listToMap(List<V> list, @SuppressWarnings("unused") final Class<K> keyClass,
      @SuppressWarnings("unused") final Class<V> valueClass, String keyPropertyName)  {
    Map<K,V> result = new LinkedHashMap<K, V>();
    for (V value : nonNull(list)) {
      K key = (K)propertyValue(value, keyPropertyName);
      result.put(key, value);
    }
    return result;
  }

  /**
   * helper method for calling a method
   *
   * @param theClass
   *            the class which has the method
   * @param invokeOn
   *            to call on or null for static
   * @param methodName
   *            method name to call
   * @param paramTypesOrArrayOrList
   *            types of the params
   * @param paramsOrListOrArray
   *            data
   * @param callOnSupers
   *            if static and method not exists, try on supers
   * @param overrideSecurity
   *            true to call on protected or private etc methods
   * @return the data
   */
  public static Object callMethod(Class theClass, Object invokeOn,
      String methodName, Object paramTypesOrArrayOrList,
      Object paramsOrListOrArray, boolean callOnSupers,
      boolean overrideSecurity) {
    try {
      Method method = null;

      Class[] paramTypesArray = (Class[]) toArray(paramTypesOrArrayOrList);

      try {
        method = theClass.getDeclaredMethod(methodName, paramTypesArray);
        if (overrideSecurity) {
          method.setAccessible(true);
        }
      } catch (Exception e) {
        // if method not found
        if (e instanceof NoSuchMethodException) {
          // if traversing up, and not Object, and not instance method
          // CH 070425 not sure why invokeOn needs to be null, removing
          // this
          if (callOnSupers /* && invokeOn == null */
              && !theClass.equals(Object.class)) {
            return callMethod(theClass.getSuperclass(), invokeOn,
                methodName, paramTypesOrArrayOrList,
                paramsOrListOrArray, callOnSupers, overrideSecurity);
          }
        }
        throw new RuntimeException("Problem calling method " + methodName
            + " on " + theClass.getName(), e);
      }

      return invokeMethod(method, invokeOn, paramsOrListOrArray);
    } catch (RuntimeException re) {
      String message = "Problem calling method " + methodName
            + " on " + (theClass == null ? null : theClass.getName());
      if (injectInException(re, message)) {
        throw re;
      }
      throw new RuntimeException(message, re);
    }
  }

  /** pass this in the invokeOn to signify no params */
  private static final Object NO_PARAMS = new Object();

  /**
   * Safely invoke a reflection method that takes no args
   *
   * @param method
   *            to invoke
   * @param invokeOn
   * if NO_PARAMS then will not pass in params.
   * @return the result
   */
  public static Object invokeMethod(Method method, Object invokeOn) {
    return invokeMethod(method, invokeOn, NO_PARAMS);
  }

  /**
   * Safely invoke a reflection method
   *
   * @param method
   *            to invoke
   * @param invokeOn
   * @param paramsOrListOrArray must be an arg.  If null, will pass null.
   * if NO_PARAMS then will not pass in params.
   * @return the result
   */
  public static Object invokeMethod(Method method, Object invokeOn,
      Object paramsOrListOrArray) {

    Object[] args = paramsOrListOrArray == NO_PARAMS ? null : (Object[]) toArray(paramsOrListOrArray);

    //we want to make sure things are accessible
    method.setAccessible(true);

    //only if the method exists, try to execute
    Object result = null;
    Exception e = null;
    try {
      result = method.invoke(invokeOn, args);
    } catch (IllegalAccessException iae) {
      e = iae;
    } catch (IllegalArgumentException iae) {
      e = iae;
    } catch (InvocationTargetException ite) {
      //this means the underlying call caused exception... its ok if runtime
      if (ite.getCause() instanceof RuntimeException) {
        throw (RuntimeException)ite.getCause();
      }
      //else throw as invocation target...
      e = ite;
    }
    if (e != null) {
      throw new RuntimeException("Cant execute reflection method: "
          + method.getName() + ", on: " + className(invokeOn)
          + ", with args: " + classNameCollection(args), e);
    }
    return result;
  }

  /**
   * Convert a list to an array with the type of the first element e.g. if it
   * is a list of Person objects, then the array is Person[]
   *
   * @param objectOrArrayOrCollection
   *            is a list
   * @return the array of objects with type of the first element in the list
   */
  public static Object toArray(Object objectOrArrayOrCollection) {
    // do this before length since if array with null in it, we want ti get
    // it back
    if (objectOrArrayOrCollection != null
        && objectOrArrayOrCollection.getClass().isArray()) {
      return objectOrArrayOrCollection;
    }
    int length = length(objectOrArrayOrCollection);
    if (length == 0) {
      return null;
    }

    if (objectOrArrayOrCollection instanceof Collection) {
      Collection<Object> collection = (Collection<Object>) objectOrArrayOrCollection;
      Object first = collection.iterator().next();
      Class<Object> theClass = first == null ? (Class)Object.class : (Class)first
          .getClass();
      return toArray(collection, theClass);
    }
    // make an array of the type of object passed in, size one
    Object array = Array.newInstance(objectOrArrayOrCollection.getClass(),
        1);
    Array.set(array, 0, objectOrArrayOrCollection);
    return array;
  }

  /**
   * convert a list into an array of type of theClass
   * @param <T> is the type of the array
   * @param collection list to convert
   * @param theClass type of array to return
   * @return array of type theClass[] filled with the objects from list
   */
  @SuppressWarnings("unchecked")
  public static <T> T[] toArray(Collection collection, Class<T> theClass) {
    if (collection == null || collection.size() == 0) {
      return null;
    }

    return (T[])collection.toArray((Object[]) Array.newInstance(theClass,
        collection.size()));

  }

  /**
   * helper method for calling a static method up the stack. method takes no
   * args (could be in superclass)
   *
   * @param theClass
   *            the class which has the method
   * @param methodName
   *            method name to call
   * @return the data
   */
  public static Object callMethod(Class theClass, String methodName) {
    return callMethod(theClass, null, methodName, null, null);
  }

  /**
   * helper method for calling a static method with no params
   *
   * @param theClass
   *            the class which has the method
   * @param methodName
   *            method name to call
   * @param callOnSupers
   *            if we should try the super classes if not exists in this class
   * @return the data
   */
  public static Object callMethod(Class theClass, String methodName,
      boolean callOnSupers) {
    return callMethod(theClass, null, methodName, null, null, callOnSupers);
  }

  /**
   * helper method for calling a static method up the stack
   *
   * @param theClass
   *            the class which has the method
   * @param methodName
   *            method name to call
   * @param paramTypesOrArrayOrList
   *            types of the params
   * @param paramsOrListOrArray
   *            data
   * @return the data
   */
  public static Object callMethod(Class theClass, String methodName,
      Object paramTypesOrArrayOrList, Object paramsOrListOrArray) {
    return callMethod(theClass, null, methodName, paramTypesOrArrayOrList,
        paramsOrListOrArray);
  }

  /**
   * helper method for calling a method with no params (could be in
   * superclass), will override security
   *
   * @param invokeOn
   *            instance to invoke on
   * @param methodName
   *            method name to call not exists in this class
   * @return the data
   */
  public static Object callMethod(Object invokeOn, String methodName) {
    if (invokeOn == null) {
      throw new NullPointerException("invokeOn is null: " + methodName);
    }
    return callMethod(invokeOn.getClass(), invokeOn, methodName, null,
        null, true, true);
  }

  /**
   * replace a string or strings from a string, and put the output in a string
   * buffer. This does not recurse
   *
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for
   * @param replaceWith
   *            string array to replace with
   * @return the string
   */
  public static String replace(String text, Object searchFor,
      Object replaceWith) {
    return replace(null, null, text, searchFor, replaceWith, false, 0,
        false);
  }

  /**
   * replace a string or strings from a string, and put the output in a string
   * buffer
   *
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for
   * @param replaceWith
   *            string array to replace with
   * @param recurse
   *            if true then do multiple replaces (on the replacements)
   * @return the string
   */
  public static String replace(String text, Object searchFor,
      Object replaceWith, boolean recurse) {
    return replace(null, null, text, searchFor, replaceWith, recurse,
        recurse ? length(searchFor) : 0, false);
  }

  /**
   * replace a string or strings from a string, and put the output in a string
   * buffer
   *
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for
   * @param replaceWith
   *            string array to replace with
   * @param recurse
   *            if true then do multiple replaces (on the replacements)
   * @param removeIfFound
   *            true if removing from searchFor and replaceWith if found
   * @return the string
   */
  public static String replace(String text, Object searchFor,
      Object replaceWith, boolean recurse, boolean removeIfFound) {
    return replace(null, null, text, searchFor, replaceWith, recurse,
        recurse ? length(searchFor) : 0, removeIfFound);
  }

  /**
   * <p>
   * Replaces all occurrences of a String within another String.
   * </p>
   *
   * <p>
   * A <code>null</code> reference passed to this method is a no-op.
   * </p>
   *
   * <pre>
   * replace(null, *, *)        = null
   * replace(&quot;&quot;, *, *)          = &quot;&quot;
   * replace(&quot;any&quot;, null, *)    = &quot;any&quot;
   * replace(&quot;any&quot;, *, null)    = &quot;any&quot;
   * replace(&quot;any&quot;, &quot;&quot;, *)      = &quot;any&quot;
   * replace(&quot;aba&quot;, &quot;a&quot;, null)  = &quot;aba&quot;
   * replace(&quot;aba&quot;, &quot;a&quot;, &quot;&quot;)    = &quot;b&quot;
   * replace(&quot;aba&quot;, &quot;a&quot;, &quot;z&quot;)   = &quot;zbz&quot;
   * </pre>
   *
   * @see #replace(String text, String repl, String with, int max)
   * @param text
   *            text to search and replace in, may be null
   * @param repl
   *            the String to search for, may be null
   * @param with
   *            the String to replace with, may be null
   * @return the text with any replacements processed, <code>null</code> if
   *         null String input
   */
  public static String replace(String text, String repl, String with) {
    return replace(text, repl, with, -1);
  }

  /**
   * <p>
   * Replaces a String with another String inside a larger String, for the
   * first <code>max</code> values of the search String.
   * </p>
   *
   * <p>
   * A <code>null</code> reference passed to this method is a no-op.
   * </p>
   *
   * <pre>
   * replace(null, *, *, *)         = null
   * replace(&quot;&quot;, *, *, *)           = &quot;&quot;
   * replace(&quot;any&quot;, null, *, *)     = &quot;any&quot;
   * replace(&quot;any&quot;, *, null, *)     = &quot;any&quot;
   * replace(&quot;any&quot;, &quot;&quot;, *, *)       = &quot;any&quot;
   * replace(&quot;any&quot;, *, *, 0)        = &quot;any&quot;
   * replace(&quot;abaa&quot;, &quot;a&quot;, null, -1) = &quot;abaa&quot;
   * replace(&quot;abaa&quot;, &quot;a&quot;, &quot;&quot;, -1)   = &quot;b&quot;
   * replace(&quot;abaa&quot;, &quot;a&quot;, &quot;z&quot;, 0)   = &quot;abaa&quot;
   * replace(&quot;abaa&quot;, &quot;a&quot;, &quot;z&quot;, 1)   = &quot;zbaa&quot;
   * replace(&quot;abaa&quot;, &quot;a&quot;, &quot;z&quot;, 2)   = &quot;zbza&quot;
   * replace(&quot;abaa&quot;, &quot;a&quot;, &quot;z&quot;, -1)  = &quot;zbzz&quot;
   * </pre>
   *
   * @param text
   *            text to search and replace in, may be null
   * @param repl
   *            the String to search for, may be null
   * @param with
   *            the String to replace with, may be null
   * @param max
   *            maximum number of values to replace, or <code>-1</code> if
   *            no maximum
   * @return the text with any replacements processed, <code>null</code> if
   *         null String input
   */
  public static String replace(String text, String repl, String with, int max) {
    if (text == null || isEmpty(repl) || with == null || max == 0) {
      return text;
    }

    StringBuffer buf = new StringBuffer(text.length());
    int start = 0, end = 0;
    while ((end = text.indexOf(repl, start)) != -1) {
      buf.append(text.substring(start, end)).append(with);
      start = end + repl.length();

      if (--max == 0) {
        break;
      }
    }
    buf.append(text.substring(start));
    return buf.toString();
  }

  /**
   * <p>
   * Checks if a String is empty ("") or null.
   * </p>
   *
   * <pre>
   * isEmpty(null)      = true
   * isEmpty(&quot;&quot;)        = true
   * isEmpty(&quot; &quot;)       = false
   * isEmpty(&quot;bob&quot;)     = false
   * isEmpty(&quot;  bob  &quot;) = false
   * </pre>
   *
   * <p>
   * NOTE: This method changed in Lang version 2.0. It no longer trims the
   * String. That functionality is available in isBlank().
   * </p>
   *
   * @param str
   *            the String to check, may be null
   * @return <code>true</code> if the String is empty or null
   */
  public static boolean isEmpty(String str) {
    return str == null || str.length() == 0;
  }

  /**
   * replace a string or strings from a string, and put the output in a string
   * buffer. This does not recurse
   *
   * @param outBuffer
   *            stringbuffer to write to
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for
   * @param replaceWith
   *            string array to replace with
   */
  public static void replace(StringBuffer outBuffer, String text,
      Object searchFor, Object replaceWith) {
    replace(outBuffer, null, text, searchFor, replaceWith, false, 0, false);
  }

  /**
   * replace a string or strings from a string, and put the output in a string
   * buffer
   *
   * @param outBuffer
   *            stringbuffer to write to
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for
   * @param replaceWith
   *            string array to replace with
   * @param recurse
   *            if true then do multiple replaces (on the replacements)
   */
  public static void replace(StringBuffer outBuffer, String text,
      Object searchFor, Object replaceWith, boolean recurse) {
    replace(outBuffer, null, text, searchFor, replaceWith, recurse,
        recurse ? length(searchFor) : 0, false);
  }

  /**
   * replace a string with other strings, and either write to outWriter, or
   * StringBuffer, and if StringBuffer potentially return a string. If
   * outBuffer and outWriter are null, then return the String
   *
   * @param outBuffer
   *            stringbuffer to write to, or null to not
   * @param outWriter
   *            Writer to write to, or null to not.
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for, or string, or list
   * @param replaceWith
   *            string array to replace with, or string, or list
   * @param recurse
   *            if true then do multiple replaces (on the replacements)
   * @param timeToLive
   *            if recursing, prevent endless loops
   * @param removeIfFound
   *            true if removing from searchFor and replaceWith if found
   * @return the String if outBuffer and outWriter are null
   * @throws IndexOutOfBoundsException
   *             if the lengths of the arrays are not the same (null is ok,
   *             and/or size 0)
   * @throws IllegalArgumentException
   *             if the search is recursive and there is an endless loop due
   *             to outputs of one being inputs to another
   */
  private static String replace(StringBuffer outBuffer, Writer outWriter,
      String text, Object searchFor, Object replaceWith, boolean recurse,
      int timeToLive, boolean removeIfFound) {

    // if recursing, we need to get the string, then print to buffer (since
    // we need multiple passes)
    if (!recurse) {
      return replaceHelper(outBuffer, outWriter, text, searchFor,
          replaceWith, recurse, timeToLive, removeIfFound);
    }
    // get the string
    String result = replaceHelper(null, null, text, searchFor, replaceWith,
        recurse, timeToLive, removeIfFound);
    if (outBuffer != null) {
      outBuffer.append(result);
      return null;
    }

    if (outWriter != null) {
      try {
        outWriter.write(result);
      } catch (IOException ioe) {
        throw new RuntimeException(ioe);
      }
      return null;
    }

    return result;

  }

  /**
   * replace a string or strings from a string, and put the output in a string
   * buffer. This does not recurse
   *
   * @param outWriter
   *            writer to write to
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for
   * @param replaceWith
   *            string array to replace with
   */
  public static void replace(Writer outWriter, String text, Object searchFor,
      Object replaceWith) {
    replace(null, outWriter, text, searchFor, replaceWith, false, 0, false);
  }

  /**
   * replace a string or strings from a string, and put the output in a string
   * buffer
   *
   * @param outWriter
   *            writer to write to
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for
   * @param replaceWith
   *            string array to replace with
   * @param recurse
   *            if true then do multiple replaces (on the replacements)
   */
  public static void replace(Writer outWriter, String text, Object searchFor,
      Object replaceWith, boolean recurse) {
    replace(null, outWriter, text, searchFor, replaceWith, recurse,
        recurse ? length(searchFor) : 0, false);
  }

  /**
   * replace a string with other strings, and either write to outWriter, or
   * StringBuffer, and if StringBuffer potentially return a string. If
   * outBuffer and outWriter are null, then return the String
   *
   * @param outBuffer
   *            stringbuffer to write to, or null to not
   * @param outWriter
   *            Writer to write to, or null to not.
   * @param text
   *            string to look in
   * @param searchFor
   *            string array to search for, or string, or list
   * @param replaceWith
   *            string array to replace with, or string, or list
   * @param recurse
   *            if true then do multiple replaces (on the replacements)
   * @param timeToLive
   *            if recursing, prevent endless loops
   * @param removeIfFound
   *            true if removing from searchFor and replaceWith if found
   * @return the String if outBuffer and outWriter are null
   * @throws IllegalArgumentException
   *             if the search is recursive and there is an endless loop due
   *             to outputs of one being inputs to another
   * @throws IndexOutOfBoundsException
   *             if the lengths of the arrays are not the same (null is ok,
   *             and/or size 0)
   */
  private static String replaceHelper(StringBuffer outBuffer,
      Writer outWriter, String text, Object searchFor,
      Object replaceWith, boolean recurse, int timeToLive,
      boolean removeIfFound) {

    try {
      // if recursing, this shouldnt be less than 0
      if (timeToLive < 0) {
        throw new IllegalArgumentException("TimeToLive under 0: "
            + timeToLive + ", " + text);
      }

      int searchForLength = length(searchFor);
      boolean done = false;
      // no need to do anything
      if (isEmpty(text)) {
        return text;
      }
      // need to write the input to output, later
      if (searchForLength == 0) {
        done = true;
      }

      boolean[] noMoreMatchesForReplIndex = null;
      int inputIndex = -1;
      int replaceIndex = -1;
      long resultPacked = -1;

      if (!done) {
        // make sure lengths are ok, these need to be equal
        if (searchForLength != length(replaceWith)) {
          throw new IndexOutOfBoundsException("Lengths dont match: "
              + searchForLength + ", " + length(replaceWith));
        }

        // keep track of which still have matches
        noMoreMatchesForReplIndex = new boolean[searchForLength];

        // index of replace array that will replace the search string
        // found


        resultPacked = findNextIndexHelper(searchForLength, searchFor,
            replaceWith,
            noMoreMatchesForReplIndex, text, 0);

        inputIndex = unpackInt(resultPacked, true);
        replaceIndex = unpackInt(resultPacked, false);
      }

      // get a good guess on the size of the result buffer so it doesnt
      // have to double if it
      // goes over a bit
      boolean writeToWriter = outWriter != null;

      // no search strings found, we are done
      if (done || inputIndex == -1) {
        if (writeToWriter) {
          outWriter.write(text, 0, text.length());
          return null;
        }
        if (outBuffer != null) {
          appendSubstring(outBuffer, text, 0, text.length());
          return null;
        }
        return text;
      }

      // no buffer if writing to writer
      StringBuffer bufferToWriteTo = outBuffer != null ? outBuffer
          : (writeToWriter ? null : new StringBuffer(text.length()
              + replaceStringsBufferIncrease(text, searchFor,
                  replaceWith)));

      String searchString = null;
      String replaceString = null;

      int start = 0;

      while (inputIndex != -1) {

        searchString = (String) get(searchFor, replaceIndex);
        replaceString = (String) get(replaceWith, replaceIndex);
        if (writeToWriter) {
          outWriter.write(text, start, inputIndex - start);
          outWriter.write(replaceString);
        } else {
          appendSubstring(bufferToWriteTo, text, start, inputIndex)
              .append(replaceString);
        }

        if (removeIfFound) {
          // better be an iterator based find replace
          searchFor = remove(searchFor, replaceIndex);
          replaceWith = remove(replaceWith, replaceIndex);
          noMoreMatchesForReplIndex = (boolean[])remove(noMoreMatchesForReplIndex, replaceIndex);
          // we now have a lesser size if we removed one
          searchForLength--;
        }

        start = inputIndex + searchString.length();

        resultPacked = findNextIndexHelper(searchForLength, searchFor,
            replaceWith,
            noMoreMatchesForReplIndex, text, start);
        inputIndex = unpackInt(resultPacked, true);
        replaceIndex = unpackInt(resultPacked, false);
      }
      if (writeToWriter) {
        outWriter.write(text, start, text.length() - start);

      } else {
        appendSubstring(bufferToWriteTo, text, start, text.length());
      }

      // no need to convert to string if incoming buffer or writer
      if (writeToWriter || outBuffer != null) {
        if (recurse) {
          throw new IllegalArgumentException(
              "Cannot recurse and write to existing buffer or writer!");
        }
        return null;
      }
      String resultString = bufferToWriteTo.toString();

      if (recurse) {
        return replaceHelper(outBuffer, outWriter, resultString,
            searchFor, replaceWith, recurse, timeToLive - 1, false);
      }
      // this might be null for writer
      return resultString;
    } catch (IOException ioe) {
      throw new RuntimeException(ioe);
    }
  }

  /**
   * give a best guess on buffer increase for String[] replace get a good
   * guess on the size of the result buffer so it doesnt have to double if it
   * goes over a bit
   *
   * @param text
   * @param repl
   * @param with
   * @return the increase, with 20% cap
   */
  static int replaceStringsBufferIncrease(String text, Object repl,
      Object with) {
    // count the greaters
    int increase = 0;
    Iterator iteratorReplace = iterator(repl);
    Iterator iteratorWith = iterator(with);
    int replLength = length(repl);
    String currentRepl = null;
    String currentWith = null;
    for (int i = 0; i < replLength; i++) {
      currentRepl = (String) next(repl, iteratorReplace, i);
      currentWith = (String) next(with, iteratorWith, i);
      if (currentRepl == null || currentWith == null) {
        throw new NullPointerException("Replace string is null: "
            + text + ", " + currentRepl + ", " + currentWith);
      }
      int greater = currentWith.length() - currentRepl.length();
      increase += greater > 0 ? 3 * greater : 0; // assume 3 matches
    }
    // have upper-bound at 20% increase, then let Java take over
    increase = Math.min(increase, text.length() / 5);
    return increase;
  }

  /**
   * Helper method to find the next match in an array of strings replace
   *
   * @param searchForLength
   * @param searchFor
   * @param replaceWith
   * @param noMoreMatchesForReplIndex
   * @param input
   * @param start
   *            is where to start looking
   * @return result packed into a long, inputIndex first, then replaceIndex
   */
  private static long findNextIndexHelper(int searchForLength,
      Object searchFor, Object replaceWith, boolean[] noMoreMatchesForReplIndex,
      String input, int start) {

    int inputIndex = -1;
    int replaceIndex = -1;

    Iterator iteratorSearchFor = iterator(searchFor);
    Iterator iteratorReplaceWith = iterator(replaceWith);

    String currentSearchFor = null;
    String currentReplaceWith = null;
    int tempIndex = -1;
    for (int i = 0; i < searchForLength; i++) {
      currentSearchFor = (String) next(searchFor, iteratorSearchFor, i);
      currentReplaceWith = (String) next(replaceWith,
          iteratorReplaceWith, i);
      if (noMoreMatchesForReplIndex[i] || isEmpty(currentSearchFor)
          || currentReplaceWith == null) {
        continue;
      }
      tempIndex = input.indexOf(currentSearchFor, start);

      // see if we need to keep searching for this
      noMoreMatchesForReplIndex[i] = tempIndex == -1;

      if (tempIndex != -1 && (inputIndex == -1 || tempIndex < inputIndex)) {
        inputIndex = tempIndex;
        replaceIndex = i;
      }

    }
    // dont create an array, no more objects
    long resultPacked = packInts(inputIndex, replaceIndex);
    return resultPacked;
  }

  /**
   * pack two ints into a long. Note: the first is held in the left bits, the
   * second is held in the right bits
   *
   * @param first
   *            is first int
   * @param second
   *            is second int
   * @return the long which has two ints in there
   */
  public static long packInts(int first, int second) {
    long result = first;
    result <<= 32;
    result |= second;
    return result;
  }

  /**
   * take a long
   *
   * @param theLong
   *            to unpack
   * @param isFirst
   *            true for first, false for second
   * @return one of the packed ints, first or second
   */
  public static int unpackInt(long theLong, boolean isFirst) {

    int result = 0;
    // put this in the position of the second one
    if (isFirst) {
      theLong >>= 32;
    }
    // only look at right part
    result = (int) (theLong & 0xffffffff);
    return result;
  }

  /**
   * append a substring to a stringbuffer. removes dependency on substring
   * which creates objects
   *
   * @param buf
   *            stringbuffer
   * @param string
   *            source string
   * @param start
   *            start index of source string
   * @param end
   *            end index of source string
   * @return the string buffer for chaining
   */
  private static StringBuffer appendSubstring(StringBuffer buf,
      String string, int start, int end) {
    for (int i = start; i < end; i++) {
      buf.append(string.charAt(i));
    }
    return buf;
  }

  /**
   * Get a specific index of an array or collection (note for collections and
   * iterating, it is more efficient to get an iterator and iterate
   *
   * @param arrayOrCollection
   * @param index
   * @return the object at that index
   */
  public static Object get(Object arrayOrCollection, int index) {

    if (arrayOrCollection == null) {
      if (index == 0) {
        return null;
      }
      throw new RuntimeException("Trying to access index " + index
          + " of null");
    }

    // no need to iterator on list (e.g. FastProxyList has no iterator
    if (arrayOrCollection instanceof List) {
      return ((List) arrayOrCollection).get(index);
    }
    if (arrayOrCollection instanceof Collection) {
      Iterator iterator = iterator(arrayOrCollection);
      for (int i = 0; i < index; i++) {
        next(arrayOrCollection, iterator, i);
      }
      return next(arrayOrCollection, iterator, index);
    }

    if (arrayOrCollection.getClass().isArray()) {
      return Array.get(arrayOrCollection, index);
    }

    if (index == 0) {
      return arrayOrCollection;
    }

    throw new RuntimeException("Trying to access index " + index
        + " of and object: " + arrayOrCollection);
  }

  /**
   * convert a collection of sources to a string
   * @param sources
   * @return the string
   */
  public static String toString(Collection<Source> sources) {
    if (length(sources) == 0) {
      return null;
    }
    StringBuilder result = new StringBuilder();
    for (Source source : sources) {
      result.append(source.getId()).append(", ");
    }
    result.delete(result.length()-2, result.length());
    return result.toString();
  }

  /**
   * fail safe toString for Exception blocks, and include the stack
   * if there is a problem with toString()
   * @param object
   * @return the toStringSafe string
   */
  public static String toStringSafe(Object object) {
    if (object == null) {
      return null;
    }

    try {
      //give size and type if collection
      if (object instanceof Collection) {
        Collection<Object> collection = (Collection<Object>) object;
        int collectionSize = collection.size();
        if (collectionSize == 0) {
          return "Empty " + object.getClass().getSimpleName();
        }
        Object first = collection.iterator().next();
        return object.getClass().getSimpleName() + " of size "
          + collectionSize + " with first type: " +
          (first == null ? null : first.getClass());
      }

      return object.toString();
    } catch (Exception e) {
      return "<<exception>> " + object.getClass() + ":\n" + getFullStackTrace(e) + "\n";
    }
  }

  /**
   * get the boolean value for an object, cant be null or blank
   *
   * @param object
   * @return the boolean
   */
  public static boolean booleanValue(Object object) {
    // first handle blanks
    if (nullOrBlank(object)) {
      throw new RuntimeException(
          "Expecting something which can be converted to boolean, but is null or blank: '"
              + object + "'");
    }
    // its not blank, just convert
    if (object instanceof Boolean) {
      return (Boolean) object;
    }
    if (object instanceof TextNode) {
      TextNode textNode = (TextNode) object;
      object = textNode.asText();
    }
    

    if (object instanceof String) {
      String string = (String) object;
      if (equalsIgnoreCase(string, "true")
          || equalsIgnoreCase(string, "t")
          || equalsIgnoreCase(string, "yes")
          || equalsIgnoreCase(string, "on")
          || equalsIgnoreCase(string, "y")) {
        return true;
      }
      if (equalsIgnoreCase(string, "false")
          || equalsIgnoreCase(string, "f")
          || equalsIgnoreCase(string, "no")
          || equalsIgnoreCase(string, "off")
          || equalsIgnoreCase(string, "n")) {
        return false;
      }
      throw new RuntimeException(
          "Invalid string to boolean conversion: '" + string
              + "' expecting true|false or t|f or yes|no or y|n case insensitive");

    }
    if (object instanceof BooleanNode) {
      BooleanNode booleanNode = (BooleanNode) object;
      return booleanNode.asBoolean();
    }
    throw new RuntimeException("Cant convert object to boolean: "
        + object.getClass());

  }

  /**
   * get the boolean value for an object
   *
   * @param object
   * @param defaultBoolean
   *            if object is null or empty
   * @return the boolean
   */
  public static boolean booleanValue(Object object, boolean defaultBoolean) {
    if (nullOrBlank(object)) {
      return defaultBoolean;
    }
    return booleanValue(object);
  }

  /**
   * get the Boolean value for an object
   *
   * @param object
   * @return the Boolean or null if null or empty
   */
  public static Boolean booleanObjectValue(Object object) {
    if (nullOrBlank(object)) {
      return null;
    }
    return booleanValue(object);
  }

  /**
   * is an object null or blank
   *
   * @param object
   * @return true if null or blank
   */
  public static boolean nullOrBlank(Object object) {
    // first handle blanks and nulls
    if (object == null) {
      return true;
    }
    if (object instanceof String && isBlank(((String) object))) {
      return true;
    }
    return false;

  }

  /**
   * get a getter method object for a class, potentially in superclasses
   * @param theClass
   * @param fieldName
   * @param callOnSupers true if superclasses should be looked in for the getter
   * @param throwExceptionIfNotFound will throw runtime exception if not found
   * @return the getter object or null if not found (or exception if param is set)
   */
  public static Method getter(Class theClass, String fieldName, boolean callOnSupers,
      boolean throwExceptionIfNotFound) {
    String getterName = getterNameFromPropertyName(theClass, fieldName);
    return getterHelper(theClass, fieldName, getterName, callOnSupers, throwExceptionIfNotFound);
  }

  /**
   * get a setter method object for a class, potentially in superclasses
   * @param theClass
   * @param fieldName
   * @param getterName name of setter
   * @param callOnSupers true if superclasses should be looked in for the setter
   * @param throwExceptionIfNotFound will throw runtime exception if not found
   * @return the setter object or null if not found (or exception if param is set)
   */
  public static Method getterHelper(Class theClass, String fieldName, String getterName,
      boolean callOnSupers, boolean throwExceptionIfNotFound) {
    Method[] methods = retrieveDeclaredMethods(theClass);
    if (methods != null) {
      for (Method method : methods) {
        if (equals(getterName, method.getName()) && isGetter(method)) {
          return method;
        }
      }
    }
    //if method not found
    //if traversing up, and not Object, and not instance method
    if (callOnSupers && !theClass.equals(Object.class)) {
      return getterHelper(theClass.getSuperclass(), fieldName, getterName,
          callOnSupers, throwExceptionIfNotFound);
    }
    //maybe throw an exception
    if (throwExceptionIfNotFound) {
      throw new PropertyDoesNotExistUnchecked("Cant find getter: "
          + getterName + ", in: " + theClass
          + ", callOnSupers: " + callOnSupers);
    }
    return null;
  }

  /**
   * generate getBb from bb
   * @param propertyName
   * @return the getter
   */
  public static String getterNameFromPropertyName(Class theClass, String propertyName) {
    
    Set<Field> fields = fields(theClass, null, null, false);
    for (Field field : nonNull(fields)) {
      if (propertyName.equals(field.getName())) {
        if (boolean.class.equals(field.getType())) {
          return "is" + capitalize(propertyName);
        }
        break;
      }
    }
    String getterName = "get" + capitalize(propertyName);
    String iserName = "is" + capitalize(propertyName);
    Set<String> methodNames = methodNames(theClass, null, false, false);
    if (methodNames.contains(iserName)) {
      return iserName;
    }
    return getterName;
  }

  /**
   * get all getters from a class, including superclasses (if specified) (up to and including the specified superclass).
   * ignore a certain marker annotation, or only include it.
   * Dont get static or final getters, and get getters of all types
   * @param theClass to look for fields in
   * @param superclassToStopAt to go up to or null to go up to Object
   * @param markerAnnotation if this is not null, then if the field has this annotation, then do not
   * include in list (if includeAnnotation is false)
   * @param includeAnnotation true if the attribute should be included if annotation is present, false if exclude
   * @return the set of field names or empty set if none
   */
  @SuppressWarnings("unchecked")
  public static Set<Method> getters(Class theClass, Class superclassToStopAt,
      Class<? extends Annotation> markerAnnotation, Boolean includeAnnotation) {
    return gettersHelper(theClass, superclassToStopAt, null, true,
        markerAnnotation, includeAnnotation);
  }

  /**
   * get all getters from a class, including superclasses (if specified)
   * @param theClass to look for fields in
   * @param superclassToStopAt to go up to or null to go up to Object
   * @param fieldType is the type of the field to get
   * @param includeSuperclassToStopAt if we should include the superclass
   * @param markerAnnotation if this is not null, then if the field has this annotation, then do not
   * include in list (if includeAnnotation is false)
   * @param includeAnnotation true if the attribute should be included if annotation is present, false if exclude
   * @return the set of fields (wont return null)
   */
  @SuppressWarnings("unchecked")
  static Set<Method> gettersHelper(Class theClass, Class superclassToStopAt, Class<?> fieldType,
      boolean includeSuperclassToStopAt,
      Class<? extends Annotation> markerAnnotation, Boolean includeAnnotation) {
    //MAKE SURE IF ANY MORE PARAMS ARE ADDED, THE CACHE KEY IS CHANGED!

    Set<Method> getterSet = null;
    String cacheKey = theClass + CACHE_SEPARATOR + superclassToStopAt + CACHE_SEPARATOR + fieldType + CACHE_SEPARATOR
      + includeSuperclassToStopAt + CACHE_SEPARATOR + markerAnnotation + CACHE_SEPARATOR + includeAnnotation;
    getterSet = getterSetCache().get(cacheKey);
    if (getterSet != null) {
      return getterSet;
    }

    getterSet = new LinkedHashSet<Method>();
    gettersHelper(theClass, superclassToStopAt, fieldType, includeSuperclassToStopAt,
        markerAnnotation, getterSet, includeAnnotation);

    //add to cache
    getterSetCache().put(cacheKey, getterSet);

    return getterSet;

  }

  /**
   * get all getters from a class, including superclasses (if specified)
   * @param theClass to look for fields in
   * @param superclassToStopAt to go up to or null to go up to Object
   * @param propertyType is the type of the field to get
   * @param includeSuperclassToStopAt if we should include the superclass
   * @param markerAnnotation if this is not null, then if the field has this annotation, then do not
   * include in list
   * @param getterSet set to add fields to
   * @param includeAnnotation if include or exclude
   */
  @SuppressWarnings("unchecked")
  private static void gettersHelper(Class theClass, Class superclassToStopAt, Class<?> propertyType,
      boolean includeSuperclassToStopAt,
      Class<? extends Annotation> markerAnnotation, Set<Method> getterSet, Boolean includeAnnotation) {
    theClass = unenhanceClass(theClass);
    Method[] methods = retrieveDeclaredMethods(theClass);
    if (length(methods) != 0) {
      
      //sort to put in right order... java7 doesnt do this
      List<Method> methodsList = new ArrayList<Method>();
      
      for (Method method: methods) {
        methodsList.add(method);
      }
      
      Collections.sort(methodsList, new Comparator<Method>() {

        @Override
        public int compare(Method o1, Method o2) {
          return o1.getName().compareTo(o2.getName());
        }
      });
      
      for (Method method: methodsList) {
        //must be a getter
        if (!isGetter(method)) {
          continue;
        }
        //if checking for annotation
        if (markerAnnotation != null
            && (includeAnnotation != method.isAnnotationPresent(markerAnnotation))) {
          continue;
        }
        //if checking for type, and not right type, continue
        if (propertyType != null && !propertyType.isAssignableFrom(method.getReturnType())) {
          continue;
        }

        //go for it
        getterSet.add(method);
      }
    }
    //see if done recursing (if superclassToStopAt is null, then stop at Object
    if (theClass.equals(superclassToStopAt) || theClass.equals(Object.class)) {
      return;
    }
    Class superclass = theClass.getSuperclass();
    if (!includeSuperclassToStopAt && superclass.equals(superclassToStopAt)) {
      return;
    }
    //recurse
    gettersHelper(superclass, superclassToStopAt, propertyType,
        includeSuperclassToStopAt, markerAnnotation, getterSet,
        includeAnnotation);
  }

  /**
   * if the method name starts with get, and takes no args, and returns something,
   * then getter
   * @param method
   * @return true if getter
   */
  public static boolean isGetter(Method method) {

    //must start with get
    String methodName = method.getName();
    if (!methodName.startsWith("get") && !methodName.startsWith("is")) {
      return false;
    }

    //must not be void
    if (method.getReturnType() == Void.TYPE) {
      return false;
    }

    //must not take args
    if (length(method.getParameterTypes()) != 0) {
      return false;
    }

    //must not be static
    if (Modifier.isStatic(method.getModifiers())) {
      return false;
    }

    return true;
  }

  /**
   * assign data to a setter.  Will find the field in superclasses, will typecast,
   * and will override security (private, protected, etc)
   * @param invokeOn to call on or null for static
   * @param fieldName method name to call
   * @param dataToAssign data
   * @param typeCast will typecast if true
   * @throws PropertyDoesNotExistUnchecked if not there
   */
  public static void assignSetter(Object invokeOn,
      String fieldName, Object dataToAssign, boolean typeCast) {
    Class invokeOnClass = invokeOn.getClass();
    try {
      Method setter = setter(invokeOnClass, fieldName, true, true);
      setter.setAccessible(true);
      if (typeCast) {
        dataToAssign = typeCast(dataToAssign, setter.getParameterTypes()[0]);
      }
      setter.invoke(invokeOn, new Object[]{dataToAssign});
    } catch (Exception e) {
      throw new RuntimeException("Problem assigning setter: " + fieldName
          + " on class: " + invokeOnClass + ", type of data is: " + className(dataToAssign), e);
    }
  }

  /**
   * if the method name starts with get, and takes no args, and returns something,
   * then getter
   * @param method
   * @return true if getter
   */
  public static boolean isSetter(Method method) {

    //must start with get
    if (!method.getName().startsWith("set")) {
      return false;
    }

    //must be void
    if (method.getReturnType() != Void.TYPE) {
      return false;
    }

    //must take one arg
    if (length(method.getParameterTypes()) != 1) {
      return false;
    }

    //must not be static
    if (Modifier.isStatic(method.getModifiers())) {
      return false;
    }

    return true;
  }

  /**
   * get a setter method object for a class, potentially in superclasses
   * @param theClass
   * @param fieldName
   * @param callOnSupers true if superclasses should be looked in for the setter
   * @param throwExceptionIfNotFound will throw runtime exception if not found
   * @return the setter object or null if not found (or exception if param is set)
   */
  public static Method setter(Class theClass, String fieldName, boolean callOnSupers,
      boolean throwExceptionIfNotFound) {
    String setterName = setterNameFromPropertyName(fieldName);
    return setterHelper(theClass, fieldName, setterName, callOnSupers, throwExceptionIfNotFound);
  }

  /**
   * get a setter method object for a class, potentially in superclasses
   * @param theClass
   * @param fieldName
   * @param setterName name of setter
   * @param callOnSupers true if superclasses should be looked in for the setter
   * @param throwExceptionIfNotFound will throw runtime exception if not found
   * @return the setter object or null if not found (or exception if param is set)
   */
  public static Method setterHelper(Class theClass, String fieldName, String setterName,
      boolean callOnSupers, boolean throwExceptionIfNotFound) {
    Method[] methods = retrieveDeclaredMethods(theClass);
    if (methods != null) {
      for (Method method : methods) {
        if (equals(setterName, method.getName()) && isSetter(method)) {
          return method;
        }
      }
    }
    //if method not found
    //if traversing up, and not Object, and not instance method
    if (callOnSupers && !theClass.equals(Object.class)) {
      return setterHelper(theClass.getSuperclass(), fieldName, setterName,
          callOnSupers, throwExceptionIfNotFound);
    }
    //maybe throw an exception
    if (throwExceptionIfNotFound) {
      throw new PropertyDoesNotExistUnchecked("Cant find setter: "
          + setterName + ", in: " + theClass
          + ", callOnSupers: " + callOnSupers);
    }
    return null;
  }

  /**
   * generate setBb from bb
   * @param propertyName
   * @return the setter
   */
  public static String setterNameFromPropertyName(String propertyName) {
    return "set" + capitalize(propertyName);
  }

  /**
   * get all setters from a class, including superclasses (if specified)
   * @param theClass to look for fields in
   * @param superclassToStopAt to go up to or null to go up to Object
   * @param fieldType is the type of the field to get
   * @param includeSuperclassToStopAt if we should include the superclass
   * @param markerAnnotation if this is not null, then if the field has this annotation, then do not
   * include in list (if includeAnnotation is false)
   * @param includeAnnotation true if the attribute should be included if annotation is present, false if exclude
   * @return the set of fields (wont return null)
   */
  @SuppressWarnings("unchecked")
  public static Set<Method> setters(Class theClass, Class superclassToStopAt, Class<?> fieldType,
      boolean includeSuperclassToStopAt,
      Class<? extends Annotation> markerAnnotation, boolean includeAnnotation) {
    return settersHelper(theClass, superclassToStopAt, fieldType,
        includeSuperclassToStopAt, markerAnnotation, includeAnnotation);
  }

  /**
   * get all setters from a class, including superclasses (if specified)
   * @param theClass to look for fields in
   * @param superclassToStopAt to go up to or null to go up to Object
   * @param fieldType is the type of the field to get
   * @param includeSuperclassToStopAt if we should include the superclass
   * @param markerAnnotation if this is not null, then if the field has this annotation, then do not
   * include in list (if includeAnnotation is false)
   * @param includeAnnotation true if the attribute should be included if annotation is present, false if exclude
   * @return the set of fields (wont return null)
   */
  @SuppressWarnings("unchecked")
  static Set<Method> settersHelper(Class theClass, Class superclassToStopAt, Class<?> fieldType,
      boolean includeSuperclassToStopAt,
      Class<? extends Annotation> markerAnnotation, boolean includeAnnotation) {
    //MAKE SURE IF ANY MORE PARAMS ARE ADDED, THE CACHE KEY IS CHANGED!

    Set<Method> setterSet = null;
    String cacheKey = theClass + CACHE_SEPARATOR + superclassToStopAt + CACHE_SEPARATOR + fieldType + CACHE_SEPARATOR
      + includeSuperclassToStopAt + CACHE_SEPARATOR + markerAnnotation + CACHE_SEPARATOR + includeAnnotation;
    setterSet = setterSetCache().get(cacheKey);
    if (setterSet != null) {
      return setterSet;
    }

    setterSet = new LinkedHashSet<Method>();
    settersHelper(theClass, superclassToStopAt, fieldType, includeSuperclassToStopAt,
        markerAnnotation, setterSet, includeAnnotation);

    //add to cache
    setterSetCache().put(cacheKey, setterSet);

    return setterSet;

  }

  /**
   * get all setters from a class, including superclasses (if specified)
   * @param theClass to look for fields in
   * @param superclassToStopAt to go up to or null to go up to Object
   * @param propertyType is the type of the field to get
   * @param includeSuperclassToStopAt if we should include the superclass
   * @param markerAnnotation if this is not null, then if the field has this annotation, then do not
   * include in list
   * @param setterSet set to add fields to
   * @param includeAnnotation if include or exclude (or null if not looking for annotations)
   */
  @SuppressWarnings("unchecked")
  private static void settersHelper(Class theClass, Class superclassToStopAt, Class<?> propertyType,
      boolean includeSuperclassToStopAt,
      Class<? extends Annotation> markerAnnotation, Set<Method> setterSet, Boolean includeAnnotation) {
    theClass = unenhanceClass(theClass);
    Method[] methods = retrieveDeclaredMethods(theClass);
    if (length(methods) != 0) {
      for (Method method: methods) {
        //must be a getter
        if (!isSetter(method)) {
          continue;
        }
        //if checking for annotation
        if (markerAnnotation != null
            && (includeAnnotation != method.isAnnotationPresent(markerAnnotation))) {
          continue;
        }
        //if checking for type, and not right type, continue
        if (propertyType != null && !propertyType.isAssignableFrom(method.getParameterTypes()[0])) {
          continue;
        }

        //go for it
        setterSet.add(method);
      }
    }
    //see if done recursing (if superclassToStopAt is null, then stop at Object
    if (theClass.equals(superclassToStopAt) || theClass.equals(Object.class)) {
      return;
    }
    Class superclass = theClass.getSuperclass();
    if (!includeSuperclassToStopAt && superclass.equals(superclassToStopAt)) {
      return;
    }
    //recurse
    settersHelper(superclass, superclassToStopAt, propertyType,
        includeSuperclassToStopAt, markerAnnotation, setterSet,
        includeAnnotation);
  }

  /**
   * If this is a getter or setter, then get the property name
   * @param method
   * @return the property name
   */
  public static String propertyName(Method method) {
    String methodName = method.getName();
    boolean isGetter = methodName.startsWith("get");
    boolean isSetter = methodName.startsWith("set");
    boolean isIsser = methodName.startsWith("is");
    int expectedLength = isIsser ? 2 : 3;
    int length = methodName.length();
    if ((!(isGetter || isSetter || isIsser)) || (length <= expectedLength)) {
      throw new RuntimeException("Not a getter or setter: " + methodName);
    }
    char fourthCharLower = Character.toLowerCase(methodName.charAt(expectedLength));
    //if size 4, then return the string
    if (length == expectedLength +1) {
      return Character.toString(fourthCharLower);
    }
    //return the lower appended with the rest
    return fourthCharLower + methodName.substring(expectedLength+1, length);
  }

  /**
   * take a collection of beans, and go through and get all the values
   * of one of the javabean properties, and make a list of those values.
   * @param <T>
   * @param collection
   * @param propertyName
   * @param fieldType
   * @return the list
   */
  public static <T> List<T> propertyList(Collection<?> collection,
      String propertyName, @SuppressWarnings("unused") Class<T> fieldType) {

    if (collection == null) {
      return null;
    }

    List<T> list = new ArrayList<T>();

    for (Object object : collection) {
      T value = (T)propertyValue(object, propertyName);
      list.add(value);
    }

    return list;

  }


  /**
   * use reflection to get a property type based on getter or setter or field
   * @param theClass
   * @param propertyName
   * @return the property type
   */
  public static Class propertyType(Class theClass, String propertyName) {
    theClass = unenhanceClass(theClass);
    Method method = getter(theClass, propertyName, true, false);
    if (method != null) {
      return method.getReturnType();
    }
    //use setter
    method = setter(theClass, propertyName, true, false);
    if (method != null) {
      return method.getParameterTypes()[0];
    }
    //no setter or getter, use field
    Field field = field(theClass, propertyName, true, true);
    return field.getType();
  }

  /**
   * If necessary, convert an object to another type.  if type is Object.class, just return the input.
   * Do not convert null to an empty primitive
   * @param <T> is template type
   * @param value
   * @param theClass
   * @return the object of that instance converted into something else
   */
  public static <T> T typeCast(Object value, Class<T> theClass) {
    //default behavior is not to convert null to empty primitive
    return typeCast(value, theClass, false, false);
  }

  /**
   * <pre>
   * make a new file in the name prefix dir.  If parent dir name is c:\temp
   * and namePrefix is grouperDdl and nameSuffix is sql, then the file will be:
   *
   * c:\temp\grouperDdl_20080721_13_45_43_123.sql
   *
   * If the file exists, it will make a new filename, and create the empty file, and return it
   * </pre>
   *
   * @param parentDirName can be blank for current dir
   * @param namePrefix the part before the date part
   * @param nameSuffix the last part of file name (can contain dot or will be the extension
   * @param createFile true to create the file
   * @return the created file
   */
  public static File newFileUniqueName(String parentDirName, String namePrefix, String nameSuffix, boolean createFile) {
    
    String errorMessage = "\n\nError: grouper needs to be able to write files in this directory.  Configure a directory which the user running Grouper "
        + "can write to, e.g. a directory in the temp directory.  Do not make the Grouper webapp directory writable.\n\n";
    
    DateFormat fileNameFormat = new SimpleDateFormat("yyyyMMdd_HH_mm_ss_SSS");
    if (!isBlank(parentDirName)) {
      parentDirName=fixRelativePath(parentDirName);
      if (!parentDirName.endsWith("/") && !parentDirName.endsWith("\\")) {
        parentDirName += File.separator;
      }

      //make sure it exists and is a dir
      File parentDir = new File(parentDirName);
      if (!parentDir.exists()) {
        if (!parentDir.mkdirs()) {
          throw new RuntimeException("Cant make dir: " + parentDir.getAbsolutePath() + errorMessage);
        }
      } else {
        if (!parentDir.isDirectory()) {
          throw new RuntimeException("Parent dir is not a directory: " + parentDir.getAbsolutePath());
        }
      }

    } else {
      //make it empty string so it will concatenate well
      parentDirName = "";
    }
    //make sure suffix has a dot in it
    if (!nameSuffix.contains(".")) {
      nameSuffix = "." + nameSuffix;
    }

    String fileName = parentDirName + namePrefix + "_" + fileNameFormat.format(new Date()) + nameSuffix;
    int dotLocation = fileName.lastIndexOf('.');
    String fileNamePre = fileName.substring(0,dotLocation);
    String fileNamePost = fileName.substring(dotLocation);
    File theFile = new File(fileName);

    int i;

    for (i=0;i<1000;i++) {

      if (!theFile.exists()) {
        break;
      }

      fileName = fileNamePre + "_" + i + fileNamePost;
      theFile = new File(fileName);

    }

    if (i>=1000) {
      throw new RuntimeException("Cant find filename to create: " + fileName);
    }

    if (createFile) {
      try {
        if (!theFile.createNewFile()) {
          throw new RuntimeException("Cant create file, it returned false.  ");
        }
      } catch (Exception e) {
        throw new RuntimeException("Cant create file: " + fileName + ", make sure " +
            "permissions and such are ok, or change file location in grouper.properties if applicable.  " + errorMessage, e);
      }
    }
    return theFile;
  }

  /**
   * convert a string date into a long date (e.g. for xml export)
   * @param date
   * @return the long or null if the date was null or blank
   */
  public static Long dateLongValue(String date) {
    if (isBlank(date)) {
      return null;
    }
    Date dateObject = dateValue(date);
    return dateObject.getTime();
  }

  /**
   * web service format string
   */
  private static final String TIMESTAMP_XML_FORMAT = "yyyy/MM/dd HH:mm:ss.SSS";

  /**
   * date object to a string:
   * @param date
   * @return the long or null if the date was null or blank
   */
  public static String dateStringValue(Date date) {
    if (date == null) {
      return null;
    }
    SimpleDateFormat simpleDateFormat = new SimpleDateFormat(TIMESTAMP_XML_FORMAT);
    return simpleDateFormat.format(date);
  }

  /**
   * date object to a string:
   * @param theDate
   * @return the long or null if the date was null or blank
   */
  public static String dateStringValue(Long theDate) {
    if (theDate == null) {
      return null;
    }
    return dateStringValue(new Date(theDate));
  }

  /**
   * <pre>
   * Convert an object to a java.util.Date.  allows, dates, null, blank,
   * yyyymmdd or yyyymmdd hh24:mm:ss
   * or yyyy/MM/dd HH:mm:ss.SSS
   * </pre>
   * @param inputObject
   *          is the String or Date to convert
   *
   * @return the Date
   */
  public static Date dateValue(Object inputObject) {
    if (inputObject == null) {
      return null;
    }

    if (inputObject instanceof java.util.Date) {
      return (Date)inputObject;
    }

    if (inputObject instanceof String) {
      String input = (String)inputObject;
      //trim and handle null and empty
      if (isBlank(input)) {
        return null;
      }

      try {
        if (input.length() == 8) {

          return dateFormat().parse(input);
        }
        if (!contains(input, '.')) {
          if (contains(input, '/')) {
            return dateMinutesSecondsFormat.parse(input);
          }
          //else no slash
          return dateMinutesSecondsNoSlashFormat.parse(input);
        }
        if (contains(input, '/')) {
          //see if the period is 6 back
          int lastDotIndex = input.lastIndexOf('.');
          if (lastDotIndex == input.length() - 7) {
            String nonNanoInput = input.substring(0,input.length()-3);
            Date date = timestampFormat.parse(nonNanoInput);
            //get the last 3
            String lastThree = input.substring(input.length()-3,input.length());
            int lastThreeInt = Integer.parseInt(lastThree);
            Timestamp timestamp = new Timestamp(date.getTime());
            timestamp.setNanos(timestamp.getNanos() + (lastThreeInt * 1000));
            return timestamp;
          }
          return timestampFormat.parse(input);
        }
        //else no slash
        return timestampNoSlashFormat.parse(input);
      } catch (ParseException pe) {
        throw new RuntimeException(errorStart + toStringForLog(input));
      }
    }

    throw new RuntimeException("Cannot convert Object to date : " + toStringForLog(inputObject));
  }

  /**
   * match regex pattern yyyy-mm-dd or yyyy/mm/dd
   */
  private static Pattern datePattern_yyyy_mm_dd = Pattern.compile("^(\\d{4})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})$");

  /**
   * match regex pattern dd-mon-yyyy or dd/mon/yyyy
   */
  private static Pattern datePattern_dd_mon_yyyy = Pattern.compile("^(\\d{1,2})[^\\d]+([a-zA-Z]{3,15})[^\\d]+(\\d{4})$");

  /**
   * match regex pattern yyyy-mm-dd hh:mm:ss or yyyy/mm/dd hh:mm:ss
   */
  private static Pattern datePattern_yyyy_mm_dd_hhmmss = Pattern.compile("^(\\d{4})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})$");

  /**
   * match regex pattern dd-mon-yyyy hh:mm:ss or dd/mon/yyyy hh:mm:ss
   */
  private static Pattern datePattern_dd_mon_yyyy_hhmmss = Pattern.compile("^(\\d{1,2})[^\\d]+([a-zA-Z]{3,15})[^\\d]+(\\d{4})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})$");

  /**
   * match regex pattern yyyy-mm-dd hh:mm:ss.SSS or yyyy/mm/dd hh:mm:ss.SSS
   */
  private static Pattern datePattern_yyyy_mm_dd_hhmmss_SSS = Pattern.compile("^(\\d{4})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,3})$");

  /**
   * match regex pattern dd-mon-yyyy hh:mm:ss.SSS or dd/mon/yyyy hh:mm:ss.SSS
   */
  private static Pattern datePattern_dd_mon_yyyy_hhmmss_SSS = Pattern.compile("^(\\d{1,2})[^\\d]+([a-zA-Z]{3,15})[^\\d]+(\\d{4})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,2})[^\\d]+(\\d{1,3})$");

  /**
   * take as input:
   * yyyy/mm/dd
   * yyyy-mm-dd
   * dd-mon-yyyy
   * yyyy/mm/dd hh:mm:ss
   * dd-mon-yyyy hh:mm:ss
   * yyyy/mm/dd hh:mm:ss.SSS
   * dd-mon-yyyy hh:mm:ss.SSS
   * @param input
   * @return the date
   */
  public static Date stringToDate2(String input) {

    if (isBlank(input)) {
      return null;
    }
    input = input.trim();
    Matcher matcher = null;

    int month = 0;
    int day = 0;
    int year = 0;
    int hour = 0;
    int minute = 0;
    int second = 0;
    int milli = 0;

    boolean foundMatch = false;

    //yyyy/mm/dd
    if (!foundMatch) {
      matcher = datePattern_yyyy_mm_dd.matcher(input);
      if (matcher.matches()) {
        year = intValue(matcher.group(1));
        month =  intValue(matcher.group(2));
        day = intValue(matcher.group(3));
        foundMatch = true;
      }
    }

    //dd-mon-yyyy
    if (!foundMatch) {
      matcher = datePattern_dd_mon_yyyy.matcher(input);
      if (matcher.matches()) {
        day = intValue(matcher.group(1));
        month =  monthInt(matcher.group(2));
        year = intValue(matcher.group(3));
        foundMatch = true;
      }
    }

    //yyyy/mm/dd hh:mm:ss
    if (!foundMatch) {
      matcher = datePattern_yyyy_mm_dd_hhmmss.matcher(input);
      if (matcher.matches()) {
        year = intValue(matcher.group(1));
        month =  intValue(matcher.group(2));
        day = intValue(matcher.group(3));
        hour = intValue(matcher.group(4));
        minute = intValue(matcher.group(5));
        second = intValue(matcher.group(6));
        foundMatch = true;
      }
    }

    //dd-mon-yyyy hh:mm:ss
    if (!foundMatch) {
      matcher = datePattern_dd_mon_yyyy_hhmmss.matcher(input);
      if (matcher.matches()) {
        day = intValue(matcher.group(1));
        month =  monthInt(matcher.group(2));
        year = intValue(matcher.group(3));
        hour = intValue(matcher.group(4));
        minute = intValue(matcher.group(5));
        second = intValue(matcher.group(6));
        foundMatch = true;
      }
    }

    //yyyy/mm/dd hh:mm:ss.SSS
    if (!foundMatch) {
      matcher = datePattern_yyyy_mm_dd_hhmmss_SSS.matcher(input);
      if (matcher.matches()) {
        year = intValue(matcher.group(1));
        month =  intValue(matcher.group(2));
        day = intValue(matcher.group(3));
        hour = intValue(matcher.group(4));
        minute = intValue(matcher.group(5));
        second = intValue(matcher.group(6));
        milli = intValue(matcher.group(7));
        foundMatch = true;
      }
    }

    //dd-mon-yyyy hh:mm:ss.SSS
    if (!foundMatch) {
      matcher = datePattern_dd_mon_yyyy_hhmmss_SSS.matcher(input);
      if (matcher.matches()) {
        day = intValue(matcher.group(1));
        month =  monthInt(matcher.group(2));
        year = intValue(matcher.group(3));
        hour = intValue(matcher.group(4));
        minute = intValue(matcher.group(5));
        second = intValue(matcher.group(6));
        milli = intValue(matcher.group(7));
        foundMatch = true;
      }
    }

    Calendar calendar = Calendar.getInstance();
    calendar.set(Calendar.YEAR, year);
    calendar.set(Calendar.MONTH, month-1);
    calendar.set(Calendar.DAY_OF_MONTH, day);
    calendar.set(Calendar.HOUR_OF_DAY, hour);
    calendar.set(Calendar.MINUTE, minute);
    calendar.set(Calendar.SECOND, second);
    calendar.set(Calendar.MILLISECOND, milli);
    return calendar.getTime();
  }
  
  /**
   * Parse a date string from the UI.
   * <p>
   * Accepts either:
   * <ul>
   *   <li>The configured UI format (e.g. MM/dd/yyyy)</li>
   *   <li>ISO local date from native browser date inputs (yyyy-MM-dd)</li>
   * </ul>
   * 
   * @param dateString date string from request
   * @param configuredDateFormat configured format from properties / i18n
   * @return parsed date, or null if input is blank
   * @throws ParseException if it can't be parsed as either supported format
   */
  public static Date stringToDate3(String dateString, String configuredDateFormat) throws ParseException {

    String trimmed = StringUtils.trimToEmpty(dateString);
    if (StringUtils.isBlank(trimmed)) {
      return null;
    }

    // First try the configured format (historical behavior)
    try {
      SimpleDateFormat configured = new SimpleDateFormat(configuredDateFormat);
      configured.setLenient(false);
      return configured.parse(trimmed);
    } catch (ParseException e) {
      // fall through
    }

    // Then try ISO local date (native <input type="date">)
    SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd");
    iso.setLenient(false);
    return iso.parse(trimmed);
  }

  /**
   * convert a month string to an int (1 indexed).
   * e.g. if input is feb or Feb or february or February return 2
   * @param mon
   * @return the month
   */
  public static int monthInt(String mon) {

    if (!isBlank(mon)) {
      mon = mon.toLowerCase();

      if (equals(mon, "jan") || equals(mon, "january")) {
        return 1;
      }

      if (equals(mon, "feb") || equals(mon, "february")) {
        return 2;
      }

      if (equals(mon, "mar") || equals(mon, "march")) {
        return 3;
      }

      if (equals(mon, "apr") || equals(mon, "april")) {
        return 4;
      }

      if (equals(mon, "may")) {
        return 5;
      }

      if (equals(mon, "jun") || equals(mon, "june")) {
        return 6;
      }

      if (equals(mon, "jul") || equals(mon, "july")) {
        return 7;
      }

      if (equals(mon, "aug") || equals(mon, "august")) {
        return 8;
      }

      if (equals(mon, "sep") || equals(mon, "september")) {
        return 9;
      }

      if (equals(mon, "oct") || equals(mon, "october")) {
        return 10;
      }

      if (equals(mon, "nov") || equals(mon, "november")) {
        return 11;
      }

      if (equals(mon, "dec") || equals(mon, "december")) {
        return 12;
      }

    }

    throw new RuntimeException("Invalid month: " + mon);
  }

  /**
   * See if the input is null or if string, if it is empty or blank (whitespace)
   * @param input
   * @return true if blank
   */
  public static boolean isBlank(Object input) {
    if (null == input) {
      return true;
    }
    return (input instanceof String && isBlank((String)input));
  }
  
  /**
   * See if the input is null or if string, if it is empty (whitespace)
   * @param input
   * @return true if empty
   */
  public static boolean isEmpty(Object input) {
    if (null == input) {
      return true;
    }
    return (input instanceof String && isEmpty((String)input));
  }

  /**
   * If necessary, convert an object to another type.  if type is Object.class, just return the input
   * @param <T> is the type to return
   * @param value
   * @param theClass
   * @param convertNullToDefaultPrimitive if the value is null, and theClass is primitive, should we
   * convert the null to a primitive default value
   * @param useNewInstanceHooks if theClass is not recognized, then honor the string "null", "newInstance",
   * or get a constructor with one param, and call it
   * @return the object of that instance converted into something else
   */
  @SuppressWarnings("unchecked")
  public static <T> T typeCast(Object value, Class<T> theClass,
      boolean convertNullToDefaultPrimitive, boolean useNewInstanceHooks) {

    if (Object.class.equals(theClass)) {
      return (T)value;
    }

    if (value==null) {
      if (convertNullToDefaultPrimitive && theClass.isPrimitive()) {
        if ( theClass == boolean.class ) {
          return (T)Boolean.FALSE;
        }
        if ( theClass == char.class ) {
          return (T)(Object)0;
        }
        //convert 0 to the type
        return typeCast(0, theClass, false, false);
      }
      return null;
    }

    if (theClass.isInstance(value)) {
      return (T)value;
    }

    //if array, get the base class
    if (theClass.isArray() && theClass.getComponentType() != null) {
      theClass = (Class<T>)theClass.getComponentType();
    }
    Object resultValue = null;
    //loop through and see the primitive types etc
    if (theClass.equals(Date.class)) {
      resultValue = dateValue(value);
    } else if (theClass.equals(String.class)) {
      resultValue = stringValue(value);
    } else if (theClass.equals(Timestamp.class)) {
      resultValue = toTimestamp(value);
    } else if (theClass.equals(Boolean.class) || theClass.equals(boolean.class)) {
      resultValue = booleanObjectValue(value);
    } else if (theClass.equals(Integer.class) || theClass.equals(int.class)) {
      resultValue = intObjectValue(value, true);
    } else if (theClass.equals(Double.class) || theClass.equals(double.class)) {
      resultValue = doubleObjectValue(value, true);
    } else if (theClass.equals(Float.class) || theClass.equals(float.class)) {
      resultValue = floatObjectValue(value, true);
    } else if (theClass.equals(Long.class) || theClass.equals(long.class)) {
      resultValue = longObjectValue(value, true);
    } else if (theClass.equals(Byte.class) || theClass.equals(byte.class)) {
      resultValue = byteObjectValue(value);
    } else if (theClass.equals(Character.class) || theClass.equals(char.class)) {
      resultValue = charObjectValue(value);
    } else if (theClass.equals(Short.class) || theClass.equals(short.class)) {
      resultValue = shortObjectValue(value);
    } else if ( theClass.isEnum() && (value instanceof String) ) {
      resultValue = Enum.valueOf((Class)theClass, (String) value);
    } else if ( theClass.equals(Class.class) && (value instanceof String) ) {
      resultValue = forName((String)value);
    } else if (useNewInstanceHooks && value instanceof String) {
      String stringValue = (String)value;
      if ( equals("null", stringValue)) {
        resultValue = null;
      } else if (equals("newInstance", stringValue)) {
        resultValue = newInstance(theClass);
      } else { // instantiate using string
        //note, we could typecast this to fit whatever is there... right now this is used for annotation
        try {
          Constructor constructor = theClass.getConstructor(new Class[] {String.class} );
          resultValue = constructor.newInstance(new Object[] {stringValue} );
        } catch (Exception e) {
          throw new RuntimeException("Cant find constructor with string for class: " + theClass);
        }
      }
    } else {
      throw new RuntimeException("Cannot convert from type: " + value.getClass() + " to type: " + theClass);
    }

    return (T)resultValue;
  }

  /**
   * see if a class is a scalar (not bean, not array or list, etc)
   * @param type
   * @return true if scalar
   */
  public static boolean isScalar(Class<?> type) {

    if (type.isArray()) {
      return false;
    }

    //definitely all primitives
    if (type.isPrimitive()) {
      return true;
    }
    //Integer, Float, etc
    if (Number.class.isAssignableFrom(type)) {
      return true;
    }
    //Date, Timestamp
    if (Date.class.isAssignableFrom(type)) {
      return true;
    }
    if (Character.class.equals(type)) {
      return true;
    }
    //handles strings and string builders
    if (CharSequence.class.equals(type) || CharSequence.class.isAssignableFrom(type)) {
      return true;
    }
    if (Class.class == type || Boolean.class == type || type.isEnum()) {
      return true;
    }
    //appears not to be a scalar
    return false;
  }


  /**
   * <pre>
   * Convert a string or object to a timestamp (could be string, date, timestamp, etc)
   * yyyymmdd
   * or
   * yyyy/MM/dd
   * or
   * yyyy-MM-dd
   *  or 
   * yyyy/MM/dd HH:mm:ss
   * or
   * yyyy/MM/dd HH:mm:ss.SSS
   * or
   * yyyy/MM/dd HH:mm:ss.SSSSSS
   *
   * </pre>
   *
   * @param input
   * @return the timestamp
   * @throws RuntimeException if invalid format
   */
  public static Timestamp toTimestamp(Object input) {

    if (input instanceof TextNode) {
      TextNode textNode = (TextNode) input;
      input = textNode.asText();
    }

    if (null == input) {
      return null;
    } else if (input instanceof java.sql.Timestamp) {
      return (Timestamp) input;
    } else if (input instanceof Long) {
      return new Timestamp((Long)input);
    } else if (input instanceof String) {
      return stringToTimestamp((String) input);
    } else if (input instanceof Date) {
      return new Timestamp(((Date)input).getTime());
    } else if (input instanceof java.sql.Date) {
      return new Timestamp(((java.sql.Date)input).getTime());
    } else {
      throw new RuntimeException("Cannot convert Object to timestamp : " + input);
    }

  }

  /**
   * convert an object to a string
   *
   * @param input
   *          is the object to convert
   *
   * @return the String conversion of the object
   */
  public static String stringValue(Object input) {
    //this isnt needed
    if (input == null || input instanceof String) {
      return (String) input;
    }

    if (input instanceof Timestamp) {
      //convert to yyyy/MM/dd HH:mm:ss.SSS
      return timestampToString((Timestamp) input);
    }

    if (input instanceof Date) {
      //convert to yyyymmdd
      return stringValue((Date) input);
    }

    if (input instanceof Integer || input instanceof Long) {
      return input.toString();
    }
    if (input instanceof Number) {
      DecimalFormat decimalFormat = new DecimalFormat(
          "###################.###############");
      return decimalFormat.format(((Number) input).doubleValue());

    }
    if (input instanceof byte[]) {
      return new String((byte[])input, StandardCharsets.UTF_8);
    }
    if (input instanceof TextNode) {
      TextNode textNode = (TextNode) input;
      return textNode.asText();
    }

    return input.toString();
  }

  /**
   * Convert a timestamp into a string: yyyy/MM/dd HH:mm:ss.SSS
   * @param timestamp
   * @return the string representation
   */
  public synchronized static String timestampToString(Date timestamp) {
    if (timestamp == null) {
      return null;
    }
    return timestampFormat.format(timestamp);
  }

  /**
   * Convert a timestamp into a string: yyyy_MM_dd__HH_mm_ss_SSS
   * @param timestamp
   * @return the string representation
   */
  public synchronized static String timestampToFileString(Date timestamp) {
    if (timestamp == null) {
      return null;
    }
    return timestampFileFormat.format(timestamp);
  }

  /**
   * get the timestamp format for this thread
   * if you call this make sure to synchronize on FastDateUtils.class
   * @return the timestamp format
   */
  synchronized static SimpleDateFormat dateFormat() {
    return dateFormat;
  }

  /**
   * get the timestamp format for this thread
   * if you call this make sure to synchronize on FastDateUtils.class
   * @return the timestamp format
   */
  synchronized static SimpleDateFormat dateFormat2() {
    return dateFormat2;
  }
  
  /**
   * get the timestamp format for this thread
   * if you call this make sure to synchronize on FastDateUtils.class
   * @return the timestamp format
   */
  synchronized static SimpleDateFormat dateFormat3() {
    return dateFormat3;
  }

  /**
   * convert a date to the standard string yyyymmdd
   * @param date
   * @return the string value
   */
  public static String stringValue(java.util.Date date) {
    synchronized (GrouperUtil.class) {
      if (date == null) {
        return null;
      }

      String theString = dateFormat().format(date);

      return theString;
    }
  }

  /**
   * <pre>convert a string to timestamp based on the following formats:
   * yyyyMMdd
   * yyyy/MM/dd
   * yyyy/MM/dd HH:mm:ss
   * yyyy/MM/dd HH:mm:ss.SSS
   * yyyy/MM/dd HH:mm:ss.SSSSSS
   * </pre>
   * @param input
   * @return the timestamp object
   */
  public static Timestamp stringToTimestamp(String input) {
    Date date = stringToTimestampHelper(input);
    if (date == null) {
      return null;
    }
    //maybe already a timestamp
    if (date instanceof Timestamp) {
      return (Timestamp)date;
    }
    return new Timestamp(date.getTime());
  }

  /**
   * return a date based on input, null safe.  Allow any of the three
   * formats:
   * yyyyMMdd
   * yyyy/MM/dd
   * yyyy/MM/dd HH:mm:ss
   * yyyy/MM/dd HH:mm:ss.SSS
   * yyyy/MM/dd HH:mm:ss.SSSSSS
   *
   * @param input
   * @return the millis, -1 for null
   */
  synchronized static Date stringToTimestampHelper(String input) {
    //trim and handle null and empty
    if (isBlank(input)) {
      return null;
    }
    input = input.trim();
    try {
      //convert mainframe
      if (equals("99999999", input)
          || equals("999999", input)) {
        input = "20991231";
      }
      if (input.length() == 8) {

        return dateFormat().parse(input);
      }
      if (input.length() == 10) {
    	  
    	if (input.contains("-")) {
    		return dateFormat3().parse(input);
    	}

        return dateFormat2().parse(input);
      }
      if (!contains(input, '.')) {
        if (contains(input, '/')) {
          return dateMinutesSecondsFormat.parse(input);
        }
        //else no slash
        return dateMinutesSecondsNoSlashFormat.parse(input);
      }
      if (contains(input, '/')) {
        //see if the period is 6 back
        int lastDotIndex = input.lastIndexOf('.');
        if (lastDotIndex == input.length() - 7) {
          String nonNanoInput = input.substring(0,input.length()-3);
          Date date = timestampFormat.parse(nonNanoInput);
          //get the last 3
          String lastThree = input.substring(input.length()-3,input.length());
          int lastThreeInt = Integer.parseInt(lastThree);
          Timestamp timestamp = new Timestamp(date.getTime());
          timestamp.setNanos(timestamp.getNanos() + (lastThreeInt * 1000));
          return timestamp;
        }
        return timestampFormat.parse(input);
      }
      //else no slash
      return timestampNoSlashFormat.parse(input);
    } catch (ParseException pe) {
      throw new RuntimeException(errorStart + input);
    }
  }

  /**
   * <pre>convert a string to timestamp based on the following formats:
   * 2011-07-18T15:24+02:00
   * 2011/07/18 15:24
   * 2011/07/18 3:24 PM
   * </pre>
   * @param input
   * @return the timestamp object
   */
  public static Timestamp stringToTimestampTimeRequiredWithoutSeconds(String input) {
    assertNotIncompleteDateTime(input);
    Date date = stringToTimestampTimeRequiredWithoutSecondsHelper(input);
    if (date == null) {
      return null;
    }
    //maybe already a timestamp
    if (date instanceof Timestamp) {
      return (Timestamp)date;
    }
    return new Timestamp(date.getTime());
  }
  
  /**
   * format a date for an html datetime-local input with seconds, e.g. 2022-02-15T15:27:42
   * @param date
   * @return the formatted date or null if null
   */
  public static String formatLocalDateTime(Date date) {
    if (date == null) {
      return null;
    }
    synchronized (timestampHoursMinutesSecondsLocalDateTime) {
      return timestampHoursMinutesSecondsLocalDateTime.format(date);
    }
  }

  /**
   * value the UI sends for a datetime-local input that has a date but no time (the browser reports an empty value)
   */
  public static final String INCOMPLETE_DATE_TIME = "__incompleteDateTime__";

  /**
   * throw if the input is the marker for an incomplete datetime-local input from the UI
   * @param input
   */
  public static void assertNotIncompleteDateTime(String input) {
    if (INCOMPLETE_DATE_TIME.equals(trim(input))) {
      LOG.warn("Incomplete date/time submitted (date without time)");
      throw new RuntimeException("Incomplete date/time, date and time are both required");
    }
  }

  /**
   * <pre>convert a string to timestamp based on the following formats:
   * 2022-02-15T15:27:42
   * 2022-02-15T15:27
   * </pre>
   * @param input
   * @return the timestamp object
   */
  public static Timestamp stringToTimestampTimeRequiredLocalDateTime(String input) {

    assertNotIncompleteDateTime(input);

    //trim and handle null and empty
    if (isBlank(input)) {
      return null;
    }
    input = input.trim();
    try {
      Date date = null;
      // try seconds first: parse() ignores trailing text, so the minutes format would drop the seconds
      try {
        synchronized (timestampHoursMinutesSecondsLocalDateTime) {
          date = timestampHoursMinutesSecondsLocalDateTime.parse(input);
        }
      } catch (ParseException pe) {
        synchronized (timestampHoursMinutesLocalDateTime) {
          date = timestampHoursMinutesLocalDateTime.parse(input);
        }
      }
      if (date == null) {
        return null;
      }
      //maybe already a timestamp
      if (date instanceof Timestamp) {
        return (Timestamp)date;
      }
      return new Timestamp(date.getTime());
    } catch (ParseException pe) {
      throw new RuntimeException("Invalid timestamp: " + input);
    }
  }

  /**
   * <pre>convert a string to timestamp based on the following formats:
   * 2011-07-18T15:24+02:00
   * 2011/07/18 15:24
   * 2011/07/18 3:24 PM
   * </pre>
   * @param input
   * @return the date object
   */
  synchronized static Date stringToTimestampTimeRequiredWithoutSecondsHelper(String input) {
    //trim and handle null and empty
    if (isBlank(input)) {
      return null;
    }
    input = input.trim();
    try {
      if (input.toUpperCase().endsWith("AM") || input.toUpperCase().endsWith("PM")) {
        return timestampHoursMinutesAMPM.parse(input);
      }
      if (contains(input, 'T')) {
        return timestampIsoHoursMinutesTZ.parse(input);
      }

      return timestampHoursMinutes.parse(input);
    } catch (ParseException pe) {
      throw new RuntimeException("Invalid timestamp, please use any of the formats: 2011-07-18T15:24+02:00, 2011/07/18 15:24, 2011/07/18 3:24 PM" + input);
    }
  }

  /**
   * start of error parsing messages
   */
  private static final String errorStart = "Invalid timestamp, please use any of the formats: "
    + DATE_FORMAT + ", " + TIMESTAMP_FORMAT
    + ", " + DATE_MINUTES_SECONDS_FORMAT + ": ";

  /**
   * Convert an object to a byte, allow nulls
   * @param input
   * @return the boolean object value
   */
  public static BigDecimal bigDecimalObjectValue(Object input) {
    if (input instanceof BigDecimal) {
      return (BigDecimal)input;
    }
    if (isBlank(input)) {
      return null;
    }
    return BigDecimal.valueOf(doubleValue(input));
  }

  /**
   * Convert an object to a byte, allow nulls
   * @param input
   * @return the boolean object value
   */
  public static Byte byteObjectValue(Object input) {
    if (input instanceof Byte) {
      return (Byte)input;
    }
    if (isBlank(input)) {
      return null;
    }
    return Byte.valueOf(byteValue(input));
  }

  /**
   * convert an object to a byte
   * @param input
   * @return the byte
   */
  public static byte byteValue(Object input) {
    if (input instanceof String) {
      String string = (String)input;
      return Byte.parseByte(string);
    }
    if (input instanceof Number) {
      return ((Number)input).byteValue();
    }
    throw new RuntimeException("Cannot convert to byte: " + className(input));
  }

  /**
   * get the Double value of an object
   *
   * @param input
   *          is a number or String
   * @param allowNullBlank used to default to false, if true, return null if nul inputted
   *
   * @return the Double equivalent
   */
  public static Double doubleObjectValue(Object input, boolean allowNullBlank) {

    if (input instanceof Double) {
      return (Double) input;
    }

    if (allowNullBlank && isBlank(input)) {
      return null;
    }

    return Double.valueOf(doubleValue(input));
  }

  /**
   * get the double value of an object
   *
   * @param input
   *          is a number or String
   *
   * @return the double equivalent
   */
  public static double doubleValue(Object input) {
    if (input instanceof TextNode) {
      TextNode textNode = (TextNode) input;
      input = textNode.asText();
    }
    if (input instanceof String) {
      String string = (String)input;
      return Double.parseDouble(string);
    }
    if (input instanceof Number) {
      return ((Number)input).doubleValue();
    }
    if (input instanceof NumericNode) {
      NumericNode numericNode = (NumericNode) input;
      return numericNode.asDouble();
    }
    throw new RuntimeException("Cannot convert to double: "  + className(input));
  }

  /**
   * get the double value of an object, do not throw an
   * exception if there is an
   * error
   *
   * @param input
   *          is a number or String
   *
   * @return the double equivalent
   */
  public static double doubleValueNoError(Object input) {
    if (input == null || (input instanceof String
        && isBlank((String)input))) {
      return NOT_FOUND;
    }

    try {
      return doubleValue(input);
    } catch (Exception e) {
      //no need to log here
    }

    return NOT_FOUND;
  }

  /**
   * get the Float value of an object
   *
   * @param input
   *          is a number or String
   * @param allowNullBlank true if allow null or blank
   *
   * @return the Float equivalent
   */
  public static Float floatObjectValue(Object input, boolean allowNullBlank) {

    if (input instanceof Float) {
      return (Float) input;
    }

    if (allowNullBlank && isBlank(input)) {
      return null;
    }
    return Float.valueOf(floatValue(input));
  }

  /**
   * get the float value of an object
   *
   * @param input
   *          is a number or String
   *
   * @return the float equivalent
   */
  public static float floatValue(Object input) {
    if (input instanceof TextNode) {
      TextNode textNode = (TextNode) input;
      input = textNode.asText();
    }
    if (input instanceof String) {
      String string = (String)input;
      return Float.parseFloat(string);
    }
    if (input instanceof Number) {
      return ((Number)input).floatValue();
    }
    if (input instanceof NumericNode) {
      NumericNode numericNode = (NumericNode) input;
      return Double.valueOf(numericNode.asDouble()).floatValue();
    }
    throw new RuntimeException("Cannot convert to float: " + className(input));
  }

  /**
   * get the float value of an object
   *
   * @param input
   *          is a number or String
   *
   * @return the float equivalent
   */
  public static float floatValue(Object input, float defaultValue) {
    if (isEmpty(input)) {
      return defaultValue;
    }
    return floatValue(input);
  }

  /**
   * get the float value of an object, do not throw an exception if there is an
   * error
   *
   * @param input
   *          is a number or String
   *
   * @return the float equivalent
   */
  public static float floatValueNoError(Object input) {
    if (input == null || (input instanceof String
        && isBlank((String)input))) {
      return NOT_FOUND;
    }
    try {
      return floatValue(input);
    } catch (Exception e) {
      LOG.error(e);
    }

    return NOT_FOUND;
  }

  /**
   * get the Integer value of an object
   *
   * @param input
   *          is a number or String
   * @param allowNullBlank true if convert null or blank to null
   *
   * @return the Integer equivalent
   */
  public static Integer intObjectValue(Object input, boolean allowNullBlank) {

    if (input instanceof Integer) {
      return (Integer) input;
    }

    if (allowNullBlank && isBlank(input)) {
      return null;
    }

    return Integer.valueOf(intValue(input));
  }

  /**
   * convert an object to a int
   * @param input
   * @return the number
   */
  public static int intValue(Object input) {
    if (input instanceof TextNode) {
      TextNode textNode = (TextNode) input;
      input = textNode.asText();
    }
    if (input instanceof String) {
      String string = (String)input;
      return Integer.parseInt(string);
    }
    if (input instanceof Number) {
      return ((Number)input).intValue();
    }
    if (input instanceof NumericNode) {
      NumericNode numericNode = (NumericNode) input;
      return numericNode.asInt();
    }
    throw new RuntimeException("Cannot convert to int: " + className(input));
  }

  /**
   * convert an object to a int
   * @param input
   * @param valueIfNull is if the input is null or empty, return this value
   * @return the number
   */
  public static int intValue(Object input, int valueIfNull) {
    if (input == null || "".equals(input)) {
      return valueIfNull;
    }
    return intObjectValue(input, false);
  }

  /**
   * if these are the stems to sync: a:b:c, a:b, a:d, a:b:d, then the top level are: a:b, a:d
   * @return
   */
  public static Set<String> stemCalculateTopLevelStems(Set<String> stems) {

    Set<String> topLevelStems = new TreeSet<String>();
    
    if (GrouperUtil.isBlank(stems)) {
      return topLevelStems;
    }
    
    //lets see if any are root
    if (stems.contains(":")) {
      topLevelStems.add(":");
      return topLevelStems;
    }
    
    
    // none of these are root stems
    SYNC_STEMS: 
    for (String stem : stems) {
      
      // loop through the current top level and two do things, remove ones that are covered here, and if this is covered, remove it
      CURRENT_STEM_PARENT_STEM: 
      for (String parentStem : GrouperUtil.findParentStemNames(stem)) {
        if (StringUtils.equals(":", parentStem) || StringUtils.isBlank(parentStem)) {
          continue CURRENT_STEM_PARENT_STEM;
        }
        
        if (topLevelStems.contains(parentStem)) {
          continue SYNC_STEMS;
        }
        
      }
    
      // remove any in the list which are covered by this one
      Iterator<String> iterator = topLevelStems.iterator();
      
      String syncFolderToAddWithColon = stem + ":";
      
      while (iterator.hasNext()) {
        String currentTopLevelStemToSync = iterator.next();
        if (currentTopLevelStemToSync.startsWith(syncFolderToAddWithColon)) {
          iterator.remove();
        }
      }
      
      //add it
      topLevelStems.add(stem);
      
    }
    return topLevelStems;
  }
  
  /**
   * remove stems that are children of the top level stem
   * @param stems
   */
  public static void stemRemoveChildStemsOfTopStem(List<Stem> stems) {
    
    if (stems == null) {
      return;
    }
    
    int stemSize = stems.size();

    //go through from smallest to largest

    // root is 0, first level is 1, second level is 2
    int numberOfStems = -1;
    int indexOfHighestStem = -1;
    
    for (int i=0;i<stemSize;i++) {
      
      Stem currentStem = stems.get(i);
      
      int currentNumberOfStems = currentStem.isRootStem() ? 0 : (StringUtils.countMatches(currentStem.getName(), ":") + 1);
      
      if (numberOfStems == -1 || currentNumberOfStems < numberOfStems) {
        numberOfStems = currentNumberOfStems;
        indexOfHighestStem = i;
      }
    }
    
    Stem highestStem = stems.get(indexOfHighestStem);

    String highestStemPrefix = highestStem.isRootStem() ? ":" : (highestStem.getName() + ":");
    
    Iterator<Stem> iterator = stems.iterator();
    while (iterator.hasNext()) {
      Stem currentStem = iterator.next();
      
      if (currentStem.equals(highestStem)) {
        continue;
      }
      
      if (highestStem.isRootStem() || currentStem.getName().startsWith(highestStemPrefix)) {
        iterator.remove();
      }
    }
  }
  
  /**
   * remove stems that are ancestor of the child stem
   * @param stems
   */
  public static void stemRemoveAncestorStemsOfChildStem(Collection<String> stemNames) {
    
    if (stemNames == null) {
      return;
    }
    
    Iterator<String> iterator = stemNames.iterator();
    while (iterator.hasNext()) {
      String currentStemName = iterator.next();
      
      if (currentStemName.equals(":") && stemNames.size() > 1) {
        iterator.remove();
      } else {
        String stemSub = currentStemName + ":";
        for (String stemName: stemNames) {
          
          if (stemName.startsWith(stemSub)) {
            iterator.remove();
            break;
          }
          
        }
      }
    }
  }
  
  /**
   * remove stems that are children of the top level stem
   * @param stems
   */
  public static void stemRemoveChildStemsOfTopStemName(Collection<String> stemNames) {
    
    if (stemNames == null) {
      return;
    }
    
    Iterator<String> iterator = stemNames.iterator();
    while (iterator.hasNext()) {
      String currentStemName = iterator.next();
      
      if (currentStemName.equals(":") && stemNames.size() > 1) {
       continue;
      } else {
        for (String stemName: stemNames) {
          if (stemName.equals(":")) {
            iterator.remove();
            break;
          } else {
            String stemSub = stemName + ":";
            if (currentStemName.startsWith(stemSub)) {
              iterator.remove();
              break;
            }
          } 
            
        }
      }
    }
  }
  
  /**
   * get the int value of an object, do not throw an exception if there is an
   * error
   *
   * @param input
   *          is a number or String
   *
   * @return the int equivalent
   */
  public static int intValueNoError(Object input) {
    if (input == null || (input instanceof String
        && isBlank((String)input))) {
      return NOT_FOUND;
    }
    try {
      return intValue(input);
    } catch (Exception e) {
      //no need to log here
    }

    return NOT_FOUND;
  }

  /** special number when a number is not found */
  public static final int NOT_FOUND = -999999999;

  /**
   * logger
   */
  private static final Log LOG;

  /**
   * The tmpdir, log, and EHCache objects need to be defined in specific order to prevent nulls
   */
  static {
    JAVA_IO_TMPDIR = "java.io.tmpdir";
    ORIGINAL_TMP_DIR = System.getProperty("java.io.tmpdir");
    LOG = getLog(GrouperUtil.class);

    ldapCacheIsPerson = new GrouperCache<String, Boolean>("loaderLdapElUtilsCacheIsPerson",
            10000, false, 60 * 3 * 60, 60 * 3 * 60, false);

    ldapCacheDnToGroupName = new GrouperCache<String, String>("loaderLdapElUtilsCacheDnToGroupName",
            10000, false, 60 * 3 * 60, 60 * 3 * 60, false);
  }
  /**
   * The name says it all.
   */
  public static final int DEFAULT_BUFFER_SIZE = 1024 * 4;

  /**
   * get the Long value of an object
   *
   * @param input
   *          is a number or String
   * @param allowNullBlank true if null or blank converts to null
   *
   * @return the Long equivalent
   */
  public static Long longObjectValue(Object input, boolean allowNullBlank) {

    if (input instanceof Long) {
      return (Long) input;
    }

    if (allowNullBlank && isBlank(input)) {
      return null;
    }

    return Long.valueOf(longValue(input));
  }

  /**
   * get the Timestamp value of an object
   *
   * @param input
   *          is a timestamp or long
   * @param allowNullBlank true if null or blank converts to null
   *
   * @return the Long equivalent
   */
  public static Timestamp timestampObjectValue(Object input, boolean allowNullBlank) {

    if (input instanceof Timestamp) {
      return (Timestamp) input;
    }

    if (input instanceof Long) {
      return new Timestamp((Long)input);
    }

    if (input instanceof Date) {
      return new Timestamp(((Date)input).getTime());
    }

    if (input instanceof String) {
      try {
        Date date = timestampFormat.parse((String)input);
        return new Timestamp(date.getTime());
      } catch (Exception e) {
        throw new RuntimeException("Invalid timestamp '" + input + "', expecting: " + TIMESTAMP_FORMAT);
      }
    }

    if (allowNullBlank && isBlank(input)) {
      return null;
    }

    throw new RuntimeException("Invalid timestamp: '" + input + "'");
  }

  /**
   * convert an object to a long
   * @param input
   * @return the number
   */
  public static long longValue(Object input) {
    if (input instanceof TextNode) {
      TextNode textNode = (TextNode) input;
      input = textNode.asText();
    }
    if (input instanceof String) {
      String string = (String)input;
      return Long.parseLong(string);
    }
    if (input instanceof Number) {
      return ((Number)input).longValue();
    }
    if (input instanceof Timestamp) {
      return ((Timestamp)input).getTime();
    }
    if (input instanceof NumericNode) {
      NumericNode numericNode = (NumericNode) input;
      return numericNode.longValue();
    }

    throw new RuntimeException("Cannot convert to long: " + className(input));
  }

  /**
   * log first few items, separate with semicolons and spaces
   * @param collection
   * @param numberToLog
   * @return the string to log
   */
  public static String logFirstMax(Collection<?> collection, int numberToLog) {
    if (length(collection) == 0) {
      return null;
    }
    StringBuilder result = new StringBuilder();
    int count = 0;
    for (Object object : collection) {
      if (count >= numberToLog) {
        break;
      }
      
      if (count > 0) {
        result.append("; ");
      }
      result.append(toStringForLog(object));
      
      count++;
    }
    return result.toString();
  }
  
  /**
   * take a collection of Objectp[
   * @param collection
   * @return the set of multikeys
   */
  public static Set<MultiKey> multiKeySet(Collection<Object[]> collection) {
    if (collection == null) {
      return null;
    }
    Set<MultiKey> result = new LinkedHashSet<MultiKey>();
    for (Object[] row : collection) {
      result.add(new MultiKey(row));
    }
    return result;
  }
  
  /**
   * convert an object to a long
   * @param input
   * @param valueIfNull is if the input is null or empty, return this value
   * @return the number
   */
  public static long longValue(Object input, long valueIfNull) {
    if (input == null || "".equals(input)) {
      return valueIfNull;
    }
    return longObjectValue(input, false);
  }

  /**
   * get the long value of an object, do not throw an exception if there is an
   * error
   *
   * @param input
   *          is a number or String
   *
   * @return the long equivalent
   */
  public static long longValueNoError(Object input) {
    if (input == null || (input instanceof String
        && isBlank((String)input))) {
      return NOT_FOUND;
    }
    try {
      return longValue(input);
    } catch (Exception e) {
      //no need to log here
    }

    return NOT_FOUND;
  }

  /**
   * get the Short value of an object.  converts null or blank to null
   *
   * @param input
   *          is a number or String
   *
   * @return the Long equivalent
   */
  public static Short shortObjectValue(Object input) {

    if (input instanceof Short) {
      return (Short) input;
    }

    if (isBlank(input)) {
      return null;
    }

    return Short.valueOf(shortValue(input));
  }

  /**
   * convert an object to a short
   * @param input
   * @return the number
   */
  public static short shortValue(Object input) {
    if (input instanceof String) {
      String string = (String)input;
      return Short.parseShort(string);
    }
    if (input instanceof Number) {
      return ((Number)input).shortValue();
    }
    throw new RuntimeException("Cannot convert to short: " + className(input));
  }

  /**
   * get the Character wrapper value for the input
   * @param input allow null, return null
   * @return the Character object wrapper
   */
  public static Character charObjectValue(Object input) {
    if (input instanceof Character) {
      return (Character) input;
    }
    if (isBlank(input)) {
      return null;
    }
    return new Character(charValue(input));
  }

  /**
   * see if a regex matches a char, cache it
   */
  private static Map<MultiKey, Boolean> characterMatchesRegexCache = new HashMap<MultiKey, Boolean>();
  
  /**
   * 
   * @param character
   * @param regex
   * @return if regex
   */
  public static boolean characterMatchesRegex(Character character, String regex) {
    
    MultiKey key = new MultiKey(regex, character);
    
    Boolean result = characterMatchesRegexCache.get(key);
    
    if (result == null) {
    
      Pattern pattern = Pattern.compile(regex);
      
      if (pattern.matcher(character.toString()).matches()) {
        
        result = true;
        
      } else {
        
        result = false;
        
      }
      
      characterMatchesRegexCache.put(key, result);
      
    }
    
    return result;
  }

  /**
   * convert an object to a char
   * @param input
   * @return the number
   */
  public static char charValue(Object input) {
    if (input instanceof Character) {
      return ((Character) input).charValue();
    }
    //if string length 1, thats ok
    if (input instanceof String) {
      String inputString = (String) input;
      if (inputString.length() == 1) {
        return inputString.charAt(0);
      }
    }
    throw new RuntimeException("Cannot convert to char: "
        + (input == null ? null : (input.getClass() + ", " + input)));
  }

  /**
   * Create the parent directories for a file if they do not already exist
   * @param file
   */
  public static void createParentDirectories(File file) {
    if (!file.getParentFile().exists()) {
      if (!file.getParentFile().mkdirs()) {
        throw new RuntimeException("Could not create directory : " + file.getParentFile());
      }
    }
  }

  /**
   * save a string into a file, file does not have to exist
   *
   * @param file
   *          is the file to save to
   * @param contents
   *          is the contents of the file
   */
  public static void saveStringIntoFile(File file, String contents) {
    try {
      String encoding = GrouperConfig.retrieveConfig().propertyValueString("grouper.default.fileEncoding", "UTF-8");

      writeStringToFile(file, contents, encoding);
    } catch (IOException ioe) {
      throw new RuntimeException(ioe);
    }
  }

  /**
   * remove whitespace from string
   * @return new string
   */
  public static String whitespaceRemove(String input) {
    if (input == null) {
      return input;
    }
    return input.replaceAll("\\s","");
  }
  
  /**
   * normalize new lines to unix
   * @param input
   * @return new string
   */
  public static String whitespaceNormalizeNewLines(String input) {
    if (StringUtils.isBlank(input)) {
      return input;
    }
    String modifiedInput = input.replaceAll("\r\n", "\n");
    modifiedInput = modifiedInput.replaceAll("\r", "\n");
    return modifiedInput;
  }
  
  /**
   * normalize newlines then count newlines
   * @param input
   * @return new string
   */
  public static int whitespaceCountNewLines(String input) {
    
    input = whitespaceNormalizeNewLines(input);
    return StringUtils.countMatches(input, '\n');
  }
  
  /**
   * save a string into a file, file does not have to exist
   *
   * @param file
   *          is the file to save to
   * @param contents
   *          is the contents of the file
   * @param onlyIfDifferentContents true if only saving due to different contents
   * @param ignoreWhitespace true to ignore whitespace
   * @return true if contents were saved (thus different if param set)
   */
  public static boolean saveStringIntoFile(File file, String contents,
      boolean onlyIfDifferentContents, boolean ignoreWhitespace) {
    if (onlyIfDifferentContents && file.exists()) {
      String fileContents = readFileIntoString(file);
      String compressedContents = contents;
      if (ignoreWhitespace) {
        compressedContents = replaceWhitespaceWithSpace(compressedContents);
        fileContents = replaceWhitespaceWithSpace(fileContents);
      }

      //they are the same, dont worry about it
      if (equals(fileContents, compressedContents)) {
        return false;
      }

    }
    saveStringIntoFile(file, contents);
    return true;
  }

  /**
   * <p>
   * Writes data to a file. The file will be created if it does not exist.
   * </p>
   * <p>
   * There is no readFileToString method without encoding parameter because
   * the default encoding can differ between platforms and therefore results
   * in inconsistent results.
   * </p>
   *
   * @param file the file to write.
   * @param data The content to write to the file.
   * @param encoding encoding to use
   * @throws IOException in case of an I/O error
   * @throws UnsupportedEncodingException if the encoding is not supported
   *   by the VM
   */
  public static void writeStringToFile(File file, String data, String encoding)
      throws IOException {
    OutputStream out = new java.io.FileOutputStream(file);
    try {
      out.write(data.getBytes(encoding));
    } finally {
      closeQuietly(out);
    }
  }

  /**
   * @param file
   *          is the file to read into a string
   *
   * @return String
   */
  public static String readFileIntoString(File file) {

    if (file == null) {
      return null;
    }
    try {
      return readFileToString(file, "UTF-8");
    } catch (IOException ioe) {
      throw new RuntimeException(ioe);
    }
  }

  /**
   * @param resourceName is the string resource from classpath to read (e.g. grouper.properties)
   * @param allowNull is true if its ok if the resource is null or if it is not found or blank or whatever.
   *
   * @return String or null if allowed or RuntimeException if not allowed
   */
  public static String readResourceIntoString(String resourceName, boolean allowNull) {
    if (isBlank(resourceName)) {
      if (allowNull) {
        return null;
      }
      throw new RuntimeException("Resource name is blank");
    }
    URL url = computeUrl(resourceName, allowNull);

    //this is ok
    if (url == null && allowNull) {
      return null;
    }

    InputStream inputStream = null;
    StringWriter stringWriter = new StringWriter();
    try {
      inputStream = url.openStream();
      String encoding = GrouperConfig.retrieveConfig().propertyValueString("grouper.default.fileEncoding", "UTF-8");
      copy(inputStream, stringWriter, encoding);
    } catch (IOException ioe) {
      throw new RuntimeException("Error reading resource: '" + resourceName + "'", ioe);
    } finally {
      closeQuietly(inputStream);
      closeQuietly(stringWriter);
    }
    return stringWriter.toString();
  }

  /**
   * <p>
   * Reads the contents of a file into a String.
   * </p>
   * <p>
   * There is no readFileToString method without encoding parameter because
   * the default encoding can differ between platforms and therefore results
   * in inconsistent results.
   * </p>
   *
   * @param file the file to read.
   * @param encoding the encoding to use
   * @return The file contents or null if read failed.
   * @throws IOException in case of an I/O error
   */
  public static String readFileToString(File file, String encoding) throws IOException {
    InputStream in = new java.io.FileInputStream(file);
    try {
      return toString(in, encoding);
    } finally {
      closeQuietly(in);
    }
  }

  /**
   * replace all whitespace with space
   * @param input
   * @return the string
   */
  public static String replaceWhitespaceWithSpace(String input) {
    if (input == null) {
      return input;
    }
    return input.replaceAll("\\s+", " ");
  }

  /**
   * Unconditionally close an <code>InputStream</code>.
   * Equivalent to {@link InputStream#close()}, except any exceptions will be ignored.
   * @param input A (possibly null) InputStream
   */
  public static void closeQuietly(InputStream input) {
    if (input == null) {
      return;
    }

    try {
      input.close();
    } catch (IOException ioe) {
    }
  }

  /**
   * Unconditionally close an <code>OutputStream</code>.
   * Equivalent to {@link OutputStream#close()}, except any exceptions will be ignored.
   * @param output A (possibly null) OutputStream
   */
  public static void closeQuietly(OutputStream output) {
    if (output == null) {
      return;
    }

    try {
      output.close();
    } catch (IOException ioe) {
    }
  }

  /**
   * Unconditionally close an <code>Reader</code>.
   * Equivalent to {@link Reader#close()}, except any exceptions will be ignored.
   *
   * @param input A (possibly null) Reader
   */
  public static void closeQuietly(Reader input) {
    if (input == null) {
      return;
    }

    try {
      input.close();
    } catch (IOException ioe) {
    }
  }

  /**
   * close a writer quietly
   * @param writer
   */
  public static void closeQuietly(Writer writer) {
    if (writer != null) {
      try {
        writer.close();
      } catch (IOException e) {
        //swallow, its ok
      }
    }
  }

  /**
   * close a writer quietly
   * @param writer
   */
  public static void closeQuietly(XMLStreamWriter writer) {
    if (writer != null) {
      try {
        writer.close();
      } catch (XMLStreamException e) {
        //swallow, its ok
      }
    }
  }

  /**
   * Get the contents of an <code>InputStream</code> as a String.
   * @param input the <code>InputStream</code> to read from
   * @param encoding The name of a supported character encoding. See the
   *   <a href="http://www.iana.org/assignments/character-sets">IANA
   *   Charset Registry</a> for a list of valid encoding types.
   * @return the requested <code>String</code>
   * @throws IOException In case of an I/O problem
   */
  public static String toString(InputStream input, String encoding) throws IOException {
    StringWriter sw = new StringWriter();
    copy(input, sw, encoding);
    return sw.toString();
  }

  /**
   * Copy and convert bytes from an <code>InputStream</code> to chars on a
   * <code>Writer</code>, using the specified encoding.
   * @param input the <code>InputStream</code> to read from
   * @param output the <code>Writer</code> to write to
   * @param encoding The name of a supported character encoding. See the
   * <a href="http://www.iana.org/assignments/character-sets">IANA
   * Charset Registry</a> for a list of valid encoding types.
   * @throws IOException In case of an I/O problem
   */
  public static void copy(InputStream input, Writer output, String encoding)
      throws IOException {
    InputStreamReader in = new InputStreamReader(input, encoding);
    copy(in, output);
  }

  /**
   * Copy chars from a <code>Reader</code> to a <code>Writer</code>.
   * @param input the <code>Reader</code> to read from
   * @param output the <code>Writer</code> to write to
   * @return the number of characters copied
   * @throws IOException In case of an I/O problem
   */
  public static int copy(Reader input, Writer output) throws IOException {
    char[] buffer = new char[DEFAULT_BUFFER_SIZE];
    int count = 0;
    int n = 0;
    while (-1 != (n = input.read(buffer))) {
      output.write(buffer, 0, n);
      count += n;
    }
    return count;
  }

  /**
   * join a thread
   * @param thread
   */
  public static void threadJoin(Thread thread) {
    if (thread == null) {
      return;
    }
    try {
      thread.join();
    } catch (InterruptedException ie) {
      throw new RuntimeException("Thread interrupted: " + thread.getName(), ie);
    }
  }
  
  /**
   * join a thread
   * @param thread
   * @param millis
   */
  public static void threadJoin(Thread thread, long millis) {
    try {
      thread.join(millis);
    } catch (InterruptedException ie) {
      throw new RuntimeException("Thread interrupted: " + thread.getName(), ie);
    }
  }
  
  /**
   * this method takes a long (less than 62) and converts it to a 1 character
   * string (a-z, A-Z, 0-9)
   *
   * @param theLong
   *          is the long (less than 62) to convert to a 1 character string
   *
   * @return a one character string
   */
  public static String convertLongToChar(long theLong) {
    if ((theLong < 0) || (theLong >= 62)) {
      throw new RuntimeException("convertLongToChar() "
          + " invalid input (not >=0 && <62: " + theLong);
    } else if (theLong < 26) {
      return "" + (char) ('a' + theLong);
    } else if (theLong < 52) {
      return "" + (char) ('A' + (theLong - 26));
    } else {
      return "" + (char) ('0' + (theLong - 52));
    }
  }

  /**
   * this method takes a long (less than 36) and converts it to a 1 character
   * string (A-Z, 0-9)
   *
   * @param theLong
   *          is the long (less than 36) to convert to a 1 character string
   *
   * @return a one character string
   */
  public static String convertLongToCharSmall(long theLong) {
    if ((theLong < 0) || (theLong >= 36)) {
      throw new RuntimeException("convertLongToCharSmall() "
          + " invalid input (not >=0 && <36: " + theLong);
    } else if (theLong < 26) {
      return "" + (char) ('A' + theLong);
    } else {
      return "" + (char) ('0' + (theLong - 26));
    }
  }

  /**
   * convert a long to a string by converting it to base 62 (26 lower, 26 upper,
   * 10 digits)
   *
   * @param theLong
   *          is the long to convert
   *
   * @return the String conversion of this
   */
  public static String convertLongToString(long theLong) {
    long quotient = theLong / 62;
    long remainder = theLong % 62;

    if (quotient == 0) {
      return convertLongToChar(remainder);
    }
    StringBuffer result = new StringBuffer();
    result.append(convertLongToString(quotient));
    result.append(convertLongToChar(remainder));

    return result.toString();
  }

  /**
   * convert a long to a string by converting it to base 36 (26 upper, 10
   * digits)
   *
   * @param theLong
   *          is the long to convert
   *
   * @return the String conversion of this
   */
  public static String convertLongToStringSmall(long theLong) {
    long quotient = theLong / 36;
    long remainder = theLong % 36;

    if (quotient == 0) {
      return convertLongToCharSmall(remainder);
    }
    StringBuffer result = new StringBuffer();
    result.append(convertLongToStringSmall(quotient));
    result.append(convertLongToCharSmall(remainder));

    return result.toString();
  }

  /**
   * increment a character (A-Z then 0-9)
   *
   * @param theChar
   *
   * @return the value
   */
  public static char incrementChar(char theChar) {
    if (theChar == 'Z') {
      return '0';
    }

    if (theChar == '9') {
      return 'A';
    }

    return ++theChar;
  }

  /**
   * Increment a string with A-Z and 0-9 (no lower case so case insensitive apps
   * like windows IE will still work)
   *
   * @param string
   *
   * @return the value
   */
  public static char[] incrementStringInt(char[] string) {
    if (string == null) {
      return string;
    }

    //loop through the string backwards
    int i = 0;

    for (i = string.length - 1; i >= 0; i--) {
      char inc = string[i];
      inc = incrementChar(inc);
      string[i] = inc;

      if (inc != 'A') {
        break;
      }
    }

    //if we are at 0, then it means we hit AAAAAAA (or more)
    if (i < 0) {
      return ("A" + new String(string)).toCharArray();
    }

    return string;
  }

  /**
   * read properties from a resource, dont modify the properties returned since they are cached
   * @param resourceName
   * @return the properties
   */
  public synchronized static Properties propertiesFromResourceName(String resourceName) {
    return propertiesFromResourceName(resourceName, true, true);
  }

  /**
   * cache properties
   */
  private static GrouperCache<File, Properties> propertiesFromFileCache = null;

  /**
   * synchronize on this object
   */
  private static Object propertiesFromFileCacheSemaphore = new Object();

  /**
   * properties from File cache
   * @return cache
   */
  private static GrouperCache<File, Properties> propertiesFromFileCache() {
    if (propertiesFromFileCache == null) {
      synchronized(propertiesFromFileCacheSemaphore) {
        if (propertiesFromFileCache == null) {
      propertiesFromFileCache = new GrouperCache<File,Properties>(
          GrouperUtil.class.getName() + ".propertiesFromFileCache", 200, false, 300, 300, false);
    }
      }
    }
    return propertiesFromFileCache;
  }

  /**
   * cache properties
   */
  static GrouperCache<String, Properties> propertiesFromUrlCache = null;

  /**
   * synchronize on this object
   */
  private static Object propertiesFromUrlCacheSemaphore = new Object();

  /**
   * properties from url cache
   * @return cache
   */
  private static GrouperCache<String, Properties> propertiesFromUrlCache() {
    if (propertiesFromUrlCache == null) {
      synchronized(propertiesFromUrlCacheSemaphore) {
        if (propertiesFromUrlCache == null) {
          propertiesFromUrlCache = new GrouperCache<String,Properties>(
              GrouperUtil.class.getName() + ".propertiesFromUrlCache", 200, false, 300, 300, false);
        }
      }
    }
    return propertiesFromUrlCache;
  }

  /**
   * cache properties
   */
  private static GrouperCache<String, Properties> propertiesFromUrlFailsafeCache = null;

  /**
   * synchronize on this object
   */
  private static Object propertiesFromUrlFailsafeCacheSemaphore = new Object();

  /**
   * properties from url failsafe cache
   * @return cache
   */
  private static GrouperCache<String, Properties> propertiesFromUrlFailsafeCache() {
    if (propertiesFromUrlFailsafeCache == null) {
      synchronized(propertiesFromUrlFailsafeCacheSemaphore) {
        if (propertiesFromUrlFailsafeCache == null) {
          propertiesFromUrlFailsafeCache = new GrouperCache<String,Properties>(
              GrouperUtil.class.getName() + ".propertiesFromUrlFailsafeCache", 200, false, 60*60*24, 60*60*24, false);
        }
      }
    }
    return propertiesFromUrlFailsafeCache;
  }

  /** variable for testing */
  static int propertiesFromUrlHttpCount = 0;

  /** variable for testing */
  static int propertiesFromUrlFailsafeGetCount = 0;

  /** variable for testing */
  static boolean propertiesFromUrlFailForTest = false;

  /**
   * this will get the properties from an external url.  It will cache these (failsafe),
   * and will escape them based on grouper's properties escaper (configurable)
   * @param urlString e.g. http://localhost:8090/grouper/test.properties
   * @param useCache if should cache for 2 minutes
   * @param useFailSafeCache if should use this cache for 1 day if the url cant connect
   * @param grouperHtmlFilter
   * @return the properties
   */
  public static Properties propertiesFromUrl(String urlString, boolean useCache,
      boolean useFailSafeCache, GrouperHtmlFilter grouperHtmlFilter) {

    Properties properties = null;

    if (useCache) {
      properties = propertiesFromUrlCache().get(urlString);
      if (properties != null) {
        if (useFailSafeCache) {
          //update this
          propertiesFromUrlFailsafeCache().put(urlString, properties);
        }
        return properties;
      }
    }

    InputStream inputStream = null;
    try {
      if (propertiesFromUrlFailForTest) {
        //reset
        propertiesFromUrlFailForTest=false;
        throw new RuntimeException("testing here!!!!");
      }
      URL url = new URL(urlString);
      properties = new Properties();
      inputStream = url.openConnection().getInputStream();
      properties.load(inputStream);

      //for testing
      propertiesFromUrlHttpCount++;

      if (grouperHtmlFilter != null) {
        for (Object key : properties.keySet()) {
          String value = (String)properties.get(key);
          String formattedValue = grouperHtmlFilter.filterHtml(value);
          properties.put(key, formattedValue);
        }
      }

    } catch (Exception e) {
      //failsafe means if problem, keep on keeping on
      if (useFailSafeCache) {
        properties = propertiesFromUrlFailsafeCache().get(urlString);
      }
      String error = "Problem with url: " + urlString;
      //always log since could have security problems with throwing exceptions
      LOG.error(error, e);

      error = "Problem with url: " + StringUtils.abbreviate(urlString, 19);

      if (!useFailSafeCache || properties == null) {
        throw new RuntimeException(error, e);
      }
      //just log if got from failsafe
      if (useCache) {
        propertiesFromUrlCache().put(urlString, properties);
      }
      //for testing
      propertiesFromUrlFailsafeGetCount++;
      //note: dont put in failsafe cache again...
      return properties;
    } finally {
      closeQuietly(inputStream);
    }

    //add to cache if should
    if (useCache) {
      propertiesFromUrlCache().put(urlString, properties);
    }
    if (useFailSafeCache) {
      //update this
      propertiesFromUrlFailsafeCache().put(urlString, properties);
    }
    return properties;


  }

  /**
   * properties from file
   * @param file
   * @param useCache
   * @return properties
   */
  public synchronized static Properties propertiesFromFile(File file, boolean useCache) {
    Properties properties = null;
    if (useCache) {
      properties = propertiesFromFileCache().get(file);
      if (properties != null) {
        return properties;
      }
    }

    FileInputStream fileInputStream = null;

    try {
      fileInputStream = new FileInputStream(file);
      properties = new Properties();
      properties.load(fileInputStream);
    } catch (IOException ioe) {
      throw new RuntimeException("Problem with file: " + file, ioe);
    } finally {

      closeQuietly(fileInputStream);

    }

    if (useCache) {
      propertiesFromFileCache().put(file, properties);
    }
    return properties;
  }

  /**
   * read properties from a resource, dont modify the properties returned since they are cached
   * @param resourceName
   * @param useCache
   * @param exceptionIfNotExist
   * @return the properties or null if not exist
   */
  public synchronized static Properties propertiesFromResourceName(String resourceName, boolean useCache,
      boolean exceptionIfNotExist) {

    Properties properties = resourcePropertiesCache() == null ? null : resourcePropertiesCache().get(resourceName);

    if (resourcePropertiesCache() == null || !useCache || resourcePropertiesCache().get(resourceName) == null) {

      properties = new Properties();

      URL url = computeUrl(resourceName, true);
      InputStream inputStream = null;
      try {
        inputStream = url.openStream();
        properties.load(inputStream);
      } catch (Exception e) {
        if (exceptionIfNotExist) {
          throw new RuntimeException("Problem with resource: '" + resourceName + "'", e);
        }
        properties = null;
      } finally {
        closeQuietly(inputStream);

        if (useCache && resourcePropertiesCache() != null) {
          resourcePropertiesCache().put(resourceName, properties);
        }
      }
    }
    return properties;
  }

  /**
   * do a case-insensitive matching
   * @param theEnumClass class of the enum
   * @param <E> generic type
   *
   * @param string
   * @param exceptionOnBlank true if exception should be thrown on not found
   * @return the enum or null or exception if not found
   * @throws RuntimeException if there is a problem
   */
  public static <E extends Enum<?>> E enumValueOfIgnoreCase(Class<E> theEnumClass, String string,
      boolean exceptionOnBlank) throws RuntimeException {
    return enumValueOfIgnoreCase(theEnumClass, string, exceptionOnBlank, true);
  }


  /**
   * do a case-insensitive matching
   * @param theEnumClass class of the enum
   * @param <E> generic type
   *
   * @param string
   * @param exceptionOnBlank true if exception should be thrown on not found
   * @param exceptionIfInvalid if there is a string, but it is invalid, if should throw exception
   * @return the enum or null or exception if not found
   * @throws RuntimeException if there is a problem
   */
  public static <E extends Enum<?>> E enumValueOfIgnoreCase(Class<E> theEnumClass, String string,
      boolean exceptionOnBlank, boolean exceptionIfInvalid) throws RuntimeException {

    if (!exceptionOnBlank && isBlank(string)) {
      return null;
    }
    for (E e : theEnumClass.getEnumConstants()) {
      if (equalsIgnoreCase(string, e.name())) {
        return e;
      }
    }
    if (!exceptionIfInvalid) {
      return null;
    }
    StringBuilder error = new StringBuilder(
        "Cant find " + theEnumClass.getSimpleName() + " from string: '").append(string);
    error.append("', expecting one of: ");
    for (E e : theEnumClass.getEnumConstants()) {
      error.append(e.name()).append(", ");
    }
    throw new RuntimeException(error.toString());

  }

  /**
   * if there is a valid accessible property descriptor, get it
   * @param object
   * @param property
   * @return the property descriptor
   */
  public static PropertyDescriptor retrievePropertyDescriptor(Object object, String property) {
    try {
      return PropertyUtils.getPropertyDescriptor(object, property);
    } catch (Exception e) {
    }
    return null;
  }

  /**
   * this assumes the property exists, and is a simple property
   * @param object
   * @param property
   * @return the value
   */
  public static Object propertyValue(Object object, String property)  {
    Method getter = getter(object.getClass(), property, true, true);
    Object result = invokeMethod(getter, object);
    return result;
  }

  /**
   * get a value (trimmed to e) from a property file
   * @param properties
   * @param key
   * @return the property value
   */
  public static String propertiesValue(Properties properties, String key) {
    return propertiesValue(properties, null, key);
  }

  /**
   * get a value (trimmed to e) from a property file
   * @param properties
   * @param overrideMap for testing, to override some properties values
   * @param key
   * @return the property value
   */
  public static String propertiesValue(Properties properties, Map<String, String> overrideMap, String key) {
    return propertiesValue(properties, overrideMap, null, key);
  }

  /**
   * convert properties to a string (comma separate)
   * @param properties
   * @return the String
   */
  public static String propertiesToString(Properties properties) {
    if (properties == null) {
      return "null";
    }
    if (properties.size() == 0) {
      return "empty";
    }
    StringBuilder result = new StringBuilder();
    boolean first = true;
    for (Object object : properties.keySet()) {
      if (!first) {
        result.append(", ");
      }
      first = false;
      result.append(object).append(": ").append(properties.get(object));
    }
    return result.toString();
  }


  /**
   * get a value (trimmed to e) from a property file
   * @param properties
   * @param overrideMap for testing or threadlocal, to override some properties values
   * @param overrideMap2 for testing, to provide some properties values
   * @param key
   * @return the property value
   */
  public static String propertiesValue(Properties properties, Map<String, String> overrideMap, Map<String, String> overrideMap2, String key) {
    String value = overrideMap == null ? null : overrideMap.get(key);
    if (isBlank(value)) {
      value = overrideMap2 == null ? null : overrideMap2.get(key);
    }
    if (isBlank(value)) {
      value = properties.getProperty(key);
    }
    return trim(value);
  }

  /**
   * get a boolean property, or the default if cant find
   * @param properties
   * @param propertyName
   * @param defaultValue
   * @return the boolean
   */
  public static boolean propertiesValueBoolean(Properties properties,
      String propertyName, boolean defaultValue) {
    return propertiesValueBoolean(properties, null, propertyName, defaultValue);
  }

  /**
   * get a boolean property, or the default if cant find
   * @param properties
   * @param overrideMap for testing to override properties
   * @param propertyName
   * @param defaultValue
   * @return the boolean
   */
  public static boolean propertiesValueBoolean(Properties properties,
      Map<String, String> overrideMap, String propertyName, boolean defaultValue) {
    return propertiesValueBoolean(properties, overrideMap, null, propertyName, defaultValue);
  }

  /**
   * get a boolean property, or the default if cant find
   * @param properties
   * @param overrideMap for testing or threadlocal to override properties
   * @param overrideMap2 for testing or threadlocal to override properties
   * @param propertyName
   * @param defaultValue
   * @return the boolean
   */
  public static boolean propertiesValueBoolean(Properties properties,
      Map<String, String> overrideMap, Map<String, String> overrideMap2, String propertyName, boolean defaultValue) {


    String value = propertiesValue(properties, overrideMap, overrideMap2, propertyName);
    if (isBlank(value)) {
      return defaultValue;
    }

    if ("true".equalsIgnoreCase(value)) {
      return true;
    }
    if ("false".equalsIgnoreCase(value)) {
      return false;
    }
    if ("t".equalsIgnoreCase(value)) {
      return true;
    }
    if ("f".equalsIgnoreCase(value)) {
      return false;
    }
    throw new RuntimeException("Invalid boolean value: '" + value + "' for property: " + propertyName + " in properties file");

  }

  /**
   * close a connection null safe and dont throw exception
   * @param connection
   */
  public static void closeQuietly(Connection connection) {
    if (connection != null) {
      try {
        connection.close();
      } catch (Exception e) {
        //ignore
      }
    }
  }

  /**
   * close a session null safe and dont throw exception
   * @param session
   */
  public static void closeQuietly(Session session) {
    if (session != null) {
      try {
        session.close();
      } catch (Exception e) {
        //ignore
      }
    }
  }

  /**
   * close a statement null safe and dont throw exception
   * @param statement
   */
  public static void closeQuietly(Statement statement) {
    if (statement != null) {
      try {
        statement.close();
      } catch (Exception e) {
        //ignore
      }
    }
  }

  /**
   * close a resultSet null safe and dont throw exception
   * @param resultSet
   */
  public static void closeQuietly(ResultSet resultSet) {
    if (resultSet != null) {
      try {
        resultSet.close();
      } catch (Exception e) {
        //ignore
      }
    }
  }

  /** cache the hostname, it wont change */
  private static String hostname = null;

  /**
   * get the hostname of this machine
   * @return the hostname
   */
  public static String hostname() {

    if (isBlank(hostname)) {

      //get the hostname
      hostname = "unknown";
      try {
        InetAddress addr = InetAddress.getLocalHost();

        // Get hostname
        hostname = addr.getHostName();
      } catch (Exception e) {
        LOG.error("Cant find servers hostname: ", e);
      }
    }

    return hostname;
  }

  /**
   * is ascii char
   * @param input
   * @return true if ascii
   */
  public static boolean isAscii(char input) {
    return input < 128;
  }

  /**
   * find the length of ascii chars (non ascii are counted as two)
   * @param input
   * @return the length of ascii chars
   */
  public static int lengthAscii(String input) {
    if (input == null) {
      return 0;
    }
    //see what real length is
    int utfLength = input.length();
    //count how many non asciis
    int extras = 0;
    for (int i=0;i<utfLength;i++) {
      //keep count of non ascii chars
      if (!isAscii(input.charAt(i))) {
        extras++;
      }
    }
    return utfLength + extras;
  }

  /**
   * rollback a transaction quietly
   * @param transaction
   */
  public static void rollbackQuietly(Transaction transaction) {
    if (transaction != null && transaction.getStatus().isOneOf(TransactionStatus.ACTIVE)) {
      try {
        transaction.rollback();
      } catch (Exception e) {
        //ignore
      }
    }
  }

  /**
   * rollback a connection quietly
   * @param connection
   */
  public static void rollbackQuietly(Connection connection) {
    if (connection != null) {
      try {
        connection.rollback();
      } catch (Exception e) {
        //ignore
      }
    }
  }

  /**
   * string length
   * @param string
   * @return string length
   */
  public static int stringLength(String string) {
    return string == null ? 0 : string.length();
  }

  /**
   * close a writer quietly
   * @param closeable
   */
  public static void closeQuietly(Closeable closeable) {
    if (closeable != null) {
      try {
        closeable.close();
      } catch (IOException e) {
        //swallow, its ok
      }
    }
  }

  /**
   * create a new file
   * @param file
   * @return if created
   */
  public static boolean fileCreateNewFile(File file) {
    if (file.exists() && file.isFile()) {
      return false;
    }
    
    try {
      file.createNewFile();
    } catch (IOException ioe) {
      throw new RuntimeException("Cant create file: " + file.getAbsolutePath());
    }
    
    return true;
  }

  /**
   * non ascii char length
   */
  private static int nonAsciiCharLength = -1;
  
  /**
   * non ascii char length for the database
   * @return length
   */
  private static int nonAsciiCharLength() {
    if (nonAsciiCharLength == -1) {
      nonAsciiCharLength = GrouperConfig.getPropertyInt("grouper.nonAsciiCharDbBytesLength", 3);
    }
    return nonAsciiCharLength;
  }
  
  /**
   * find the length of ascii chars (non ascii are counted as three)
   * @param input is the string to operate on
   * @param requiredLength length we need the string to be
   * @return the length of ascii chars
   */
  public static String truncateAscii(String input, int requiredLength) {
    if (input == null) {
      return input;
    }
    //see what real length is
    int utfLength = input.length();

    //see if not worth checking
    if (utfLength * 2 < requiredLength) {
      return input;
    }

    //count how many non asciis
    int asciiLength = 0;
    for (int i=0;i<utfLength;i++) {

      asciiLength++;

      //keep count of non ascii chars
      if (!isAscii(input.charAt(i))) {
        asciiLength+=(nonAsciiCharLength()-1);
      }

      //see if we are over
      if (asciiLength > requiredLength) {
        //do not include the current char
        return input.substring(0,i);
      }
    }
    //must have fit
    return input;
  }

  /**
   * convert a subject to string safely
   * @param subject
   * @return the string value of subject (might be null)
   */
  public static String subjectToString(Subject subject) {
    if (subject == null) {
      return null;
    }
    try {
      if (subject instanceof GrouperSubject) {
        return "Subject groupName: " + subject.getName() + ", sourceId: " + subject.getSource().getId();
      }
      return "Subject id: " + subject.getId() + ", sourceId: " + subject.getSource().getId();
    } catch (RuntimeException e) {
      //might be subject not found if lazy subject
      return subject.toString();
    }
  }

  /**
   * if the input is a file, read string from file.  if not, or if disabled from grouper.properties, return the input
   * @param in
   * @param disableExternalFileLookup
   * @return the result
   */
  public static String readFromFileIfFile(String in, boolean disableExternalFileLookup) {
    String theIn = in;
    //convert both slashes to file slashes
    if (File.separatorChar == '/') {
      theIn = replace(theIn, "\\", "/");
    } else {
      theIn = replace(theIn, "/", "\\");
    }

    //see if it is a file reference
    if (theIn.indexOf(File.separatorChar) != -1 && disableExternalFileLookup) {
      //read the contents of the file into a string
      theIn = readFileIntoString(new File(theIn));
      return theIn;
    }
    return in;

  }

  /**
   * Create directories, throw exception if not possible.
   * This is will be ok if the directory already exists (will not delete it)
   * @param dir
   */
  public static void mkdirs(File dir) {
    if (!dir.exists()) {
      if (!dir.mkdirs()) {
        throw new RuntimeException("Could not create directory : " + dir.getParentFile());
      }
      return;
    }
    if (!dir.isDirectory()) {
      throw new RuntimeException("Should be a directory but is not: " + dir);
    }
  }

  /**
   * see if a directory can be used to write files.  Creates the directory (and parents) if it does not exist.
   * Does not throw an exception if there is a problem, just returns false
   * @param dir is the directory to check or create
   * @return true if the directory exists (or was created) and this process can write to it
   */
  public static boolean mkdirsIfWritable(File dir) {
    // another thread or process could create it at the same time, so check for the directory after trying to create it
    if (!dir.exists()) {
      dir.mkdirs();
    }
    return dir.isDirectory() && Files.isWritable(dir.toPath());
  }

  /**
   *
   * @param inPath
   * @return string
   */
  public static String fixRelativePath(String inPath) {
    if(grouperHome==null || inPath.matches("^(/|\\\\|\\w:).*")) {
      return inPath;
    }
    String sep = "";
    if(!grouperHome.matches(".*?(\\\\|/)$")) {
      sep = File.separator;
    }

    String outPath=grouperHome + sep + inPath;

    return outPath;
  }


  /**
   * null safe string compare
   * @param first
   * @param second
   * @return true if equal
   */
  public static boolean equals(String first, String second) {
    if (first == second) {
      return true;
    }
    if (first == null || second == null) {
      return false;
    }
    return first.equals(second);
  }

  /**
   * <p>Checks if a String is whitespace, empty ("") or null.</p>
   *
   * <pre>
   * isBlank(null)      = true
   * isBlank("")        = true
   * isBlank(" ")       = true
   * isBlank("bob")     = false
   * isBlank("  bob  ") = false
   * </pre>
   *
   * @param str  the String to check, may be null
   * @return <code>true</code> if the String is null, empty or whitespace
   * @since 2.0
   */
  public static boolean isBlank(String str) {
    int strLen;
    if (str == null || (strLen = str.length()) == 0) {
      return true;
    }
    for (int i = 0; i < strLen; i++) {
      if ((Character.isWhitespace(str.charAt(i)) == false)) {
        return false;
      }
    }
    return true;
  }

  /**
   *
   * @param str
   * @return true if not blank
   */
  public static boolean isNotBlank(String str) {
    return !isBlank(str);
  }

  /**
   * trim whitespace from string
   * @param str
   * @return trimmed string
   */
  public static String trim(String str) {
    return str == null ? null : str.trim();
  }

  /**
   * equalsignorecase
   * @param str1
   * @param str2
   * @return true if the strings are equal ignore case
   */
  public static boolean equalsIgnoreCase(String str1, String str2) {
    return str1 == null ? str2 == null : str1.equalsIgnoreCase(str2);
  }

  /**
   * trim to empty, convert null to empty
   * @param str
   * @return trimmed
   */
  public static String trimToEmpty(String str) {
    return str == null ? "" : str.trim();
  }

  /**
   * <p>Abbreviates a String using ellipses. This will turn
   * "Now is the time for all good men" into "Now is the time for..."</p>
   *
   * <p>Specifically:
   * <ul>
   *   <li>If <code>str</code> is less than <code>maxWidth</code> characters
   *       long, return it.</li>
   *   <li>Else abbreviate it to <code>(substring(str, 0, max-3) + "...")</code>.</li>
   *   <li>If <code>maxWidth</code> is less than <code>4</code>, throw an
   *       <code>IllegalArgumentException</code>.</li>
   *   <li>In no case will it return a String of length greater than
   *       <code>maxWidth</code>.</li>
   * </ul>
   * </p>
   *
   * <pre>
   * StringUtils.abbreviate(null, *)      = null
   * StringUtils.abbreviate("", 4)        = ""
   * StringUtils.abbreviate("abcdefg", 6) = "abc..."
   * StringUtils.abbreviate("abcdefg", 7) = "abcdefg"
   * StringUtils.abbreviate("abcdefg", 8) = "abcdefg"
   * StringUtils.abbreviate("abcdefg", 4) = "a..."
   * StringUtils.abbreviate("abcdefg", 3) = IllegalArgumentException
   * </pre>
   *
   * @param str  the String to check, may be null
   * @param maxWidth  maximum length of result String, must be at least 4
   * @return abbreviated String, <code>null</code> if null String input
   * @throws IllegalArgumentException if the width is too small
   * @since 2.0
   */
  public static String abbreviate(String str, int maxWidth) {
    return abbreviate(str, 0, maxWidth);
  }

  public static RuntimeException exceptionConvertToRuntime(Throwable t) {
    return exceptionConvertToRuntime(t, null);
  }

  public static RuntimeException exceptionConvertToRuntime(Throwable t, String inject) {
    if (t == null && inject == null) {
      return new RuntimeException();
    }
    if (inject == null) {
      if (t instanceof RuntimeException) {
        return (RuntimeException)t;
      }
      return new RuntimeException(t);
    }
    if (t==null) {
      return new RuntimeException(inject);
    }
    injectInException(t,  inject);
    if (t instanceof RuntimeException) {
      return (RuntimeException)t;
    }
    return new RuntimeException(t);
  }
  
  /**
   * <p>Abbreviates a String using ellipses. This will turn
   * "Now is the time for all good men" into "...is the time for..."</p>
   *
   * <p>Works like <code>abbreviate(String, int)</code>, but allows you to specify
   * a "left edge" offset.  Note that this left edge is not necessarily going to
   * be the leftmost character in the result, or the first character following the
   * ellipses, but it will appear somewhere in the result.
   *
   * <p>In no case will it return a String of length greater than
   * <code>maxWidth</code>.</p>
   *
   * <pre>
   * StringUtils.abbreviate(null, *, *)                = null
   * StringUtils.abbreviate("", 0, 4)                  = ""
   * StringUtils.abbreviate("abcdefghijklmno", -1, 10) = "abcdefg..."
   * StringUtils.abbreviate("abcdefghijklmno", 0, 10)  = "abcdefg..."
   * StringUtils.abbreviate("abcdefghijklmno", 1, 10)  = "abcdefg..."
   * StringUtils.abbreviate("abcdefghijklmno", 4, 10)  = "abcdefg..."
   * StringUtils.abbreviate("abcdefghijklmno", 5, 10)  = "...fghi..."
   * StringUtils.abbreviate("abcdefghijklmno", 6, 10)  = "...ghij..."
   * StringUtils.abbreviate("abcdefghijklmno", 8, 10)  = "...ijklmno"
   * StringUtils.abbreviate("abcdefghijklmno", 10, 10) = "...ijklmno"
   * StringUtils.abbreviate("abcdefghijklmno", 12, 10) = "...ijklmno"
   * StringUtils.abbreviate("abcdefghij", 0, 3)        = IllegalArgumentException
   * StringUtils.abbreviate("abcdefghij", 5, 6)        = IllegalArgumentException
   * </pre>
   *
   * @param str  the String to check, may be null
   * @param offset  left edge of source String
   * @param maxWidth  maximum length of result String, must be at least 4
   * @return abbreviated String, <code>null</code> if null String input
   * @throws IllegalArgumentException if the width is too small
   * @since 2.0
   */
  public static String abbreviate(String str, int offset, int maxWidth) {
    if (str == null) {
      return null;
    }
    if (maxWidth < 4) {
      throw new IllegalArgumentException("Minimum abbreviation width is 4");
    }
    if (str.length() <= maxWidth) {
      return str;
    }
    if (offset > str.length()) {
      offset = str.length();
    }
    if ((str.length() - offset) < (maxWidth - 3)) {
      offset = str.length() - (maxWidth - 3);
    }
    if (offset <= 4) {
      return str.substring(0, maxWidth - 3) + "...";
    }
    if (maxWidth < 7) {
      throw new IllegalArgumentException("Minimum abbreviation width with offset is 7");
    }
    if ((offset + (maxWidth - 3)) < str.length()) {
      return "..." + abbreviate(str.substring(offset), maxWidth - 3);
    }
    return "..." + str.substring(str.length() - (maxWidth - 3));
  }

  // Splitting
  //-----------------------------------------------------------------------
  /**
   * <p>Splits the provided text into an array, using whitespace as the
   * separator.
   * Whitespace is defined by {@link Character#isWhitespace(char)}.</p>
   *
   * <p>The separator is not included in the returned String array.
   * Adjacent separators are treated as one separator.
   * For more control over the split use the StrTokenizer class.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.</p>
   *
   * <pre>
   * StringUtils.split(null)       = null
   * StringUtils.split("")         = []
   * StringUtils.split("abc def")  = ["abc", "def"]
   * StringUtils.split("abc  def") = ["abc", "def"]
   * StringUtils.split(" abc ")    = ["abc"]
   * </pre>
   *
   * @param str  the String to parse, may be null
   * @return an array of parsed Strings, <code>null</code> if null String input
   */
  public static String[] split(String str) {
    return split(str, null, -1);
  }

  /**
   * <p>Splits the provided text into an array, separator specified.
   * This is an alternative to using StringTokenizer.</p>
   *
   * <p>The separator is not included in the returned String array.
   * Adjacent separators are treated as one separator.
   * For more control over the split use the StrTokenizer class.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.</p>
   *
   * <pre>
   * StringUtils.split(null, *)         = null
   * StringUtils.split("", *)           = []
   * StringUtils.split("a.b.c", '.')    = ["a", "b", "c"]
   * StringUtils.split("a..b.c", '.')   = ["a", "b", "c"]
   * StringUtils.split("a:b:c", '.')    = ["a:b:c"]
   * StringUtils.split("a\tb\nc", null) = ["a", "b", "c"]
   * StringUtils.split("a b c", ' ')    = ["a", "b", "c"]
   * </pre>
   *
   * @param str  the String to parse, may be null
   * @param separatorChar  the character used as the delimiter,
   *  <code>null</code> splits on whitespace
   * @return an array of parsed Strings, <code>null</code> if null String input
   * @since 2.0
   */
  public static String[] split(String str, char separatorChar) {
    return splitWorker(str, separatorChar, false);
  }

  /**
   * <p>Splits the provided text into an array, separators specified.
   * This is an alternative to using StringTokenizer.</p>
   *
   * <p>The separator is not included in the returned String array.
   * Adjacent separators are treated as one separator.
   * For more control over the split use the StrTokenizer class.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * A <code>null</code> separatorChars splits on whitespace.</p>
   *
   * <pre>
   * StringUtils.split(null, *)         = null
   * StringUtils.split("", *)           = []
   * StringUtils.split("abc def", null) = ["abc", "def"]
   * StringUtils.split("abc def", " ")  = ["abc", "def"]
   * StringUtils.split("abc  def", " ") = ["abc", "def"]
   * StringUtils.split("ab:cd:ef", ":") = ["ab", "cd", "ef"]
   * </pre>
   *
   * @param str  the String to parse, may be null
   * @param separatorChars  the characters used as the delimiters,
   *  <code>null</code> splits on whitespace
   * @return an array of parsed Strings, <code>null</code> if null String input
   */
  public static String[] split(String str, String separatorChars) {
    return splitWorker(str, separatorChars, -1, false);
  }

  /**
   * <p>Splits the provided text into an array with a maximum length,
   * separators specified.</p>
   *
   * <p>The separator is not included in the returned String array.
   * Adjacent separators are treated as one separator.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * A <code>null</code> separatorChars splits on whitespace.</p>
   *
   * <p>If more than <code>max</code> delimited substrings are found, the last
   * returned string includes all characters after the first <code>max - 1</code>
   * returned strings (including separator characters).</p>
   *
   * <pre>
   * StringUtils.split(null, *, *)            = null
   * StringUtils.split("", *, *)              = []
   * StringUtils.split("ab de fg", null, 0)   = ["ab", "cd", "ef"]
   * StringUtils.split("ab   de fg", null, 0) = ["ab", "cd", "ef"]
   * StringUtils.split("ab:cd:ef", ":", 0)    = ["ab", "cd", "ef"]
   * StringUtils.split("ab:cd:ef", ":", 2)    = ["ab", "cd:ef"]
   * </pre>
   *
   * @param str  the String to parse, may be null
   * @param separatorChars  the characters used as the delimiters,
   *  <code>null</code> splits on whitespace
   * @param max  the maximum number of elements to include in the
   *  array. A zero or negative value implies no limit
   * @return an array of parsed Strings, <code>null</code> if null String input
   */
  public static String[] split(String str, String separatorChars, int max) {
    return splitWorker(str, separatorChars, max, false);
  }

  /**
   * <p>Splits the provided text into an array, separator string specified.</p>
   *
   * <p>The separator(s) will not be included in the returned String array.
   * Adjacent separators are treated as one separator.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * A <code>null</code> separator splits on whitespace.</p>
   *
   * <pre>
   * StringUtils.split(null, *)            = null
   * StringUtils.split("", *)              = []
   * StringUtils.split("ab de fg", null)   = ["ab", "de", "fg"]
   * StringUtils.split("ab   de fg", null) = ["ab", "de", "fg"]
   * StringUtils.split("ab:cd:ef", ":")    = ["ab", "cd", "ef"]
   * StringUtils.split("abstemiouslyaeiouyabstemiously", "aeiouy")  = ["bst", "m", "sl", "bst", "m", "sl"]
   * StringUtils.split("abstemiouslyaeiouyabstemiously", "aeiouy")  = ["abstemiously", "abstemiously"]
   * </pre>
   *
   * @param str  the String to parse, may be null
   * @param separator  String containing the String to be used as a delimiter,
   *  <code>null</code> splits on whitespace
   * @return an array of parsed Strings, <code>null</code> if null String was input
   */
  public static String[] splitByWholeSeparator(String str, String separator) {
    return splitByWholeSeparator(str, separator, -1);
  }

  /**
   * <p>Splits the provided text into an array, separator string specified.
   * Returns a maximum of <code>max</code> substrings.</p>
   *
   * <p>The separator(s) will not be included in the returned String array.
   * Adjacent separators are treated as one separator.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * A <code>null</code> separator splits on whitespace.</p>
   *
   * <pre>
   * StringUtils.splitByWholeSeparator(null, *, *)               = null
   * StringUtils.splitByWholeSeparator("", *, *)                 = []
   * StringUtils.splitByWholeSeparator("ab de fg", null, 0)      = ["ab", "de", "fg"]
   * StringUtils.splitByWholeSeparator("ab   de fg", null, 0)    = ["ab", "de", "fg"]
   * StringUtils.splitByWholeSeparator("ab:cd:ef", ":", 2)       = ["ab", "cd"]
   * StringUtils.splitByWholeSeparator("abstemiouslyaeiouyabstemiously", "aeiouy", 2) = ["bst", "m"]
   * StringUtils.splitByWholeSeparator("abstemiouslyaeiouyabstemiously", "aeiouy", 2)  = ["abstemiously", "abstemiously"]
   * </pre>
   *
   * @param str  the String to parse, may be null
   * @param separator  String containing the String to be used as a delimiter,
   *  <code>null</code> splits on whitespace
   * @param max  the maximum number of elements to include in the returned
   *  array. A zero or negative value implies no limit.
   * @return an array of parsed Strings, <code>null</code> if null String was input
   */
  public static String[] splitByWholeSeparator(String str, String separator, int max) {
    if (str == null) {
      return null;
    }

    int len = str.length();

    if (len == 0) {
      return EMPTY_STRING_ARRAY;
    }

    if ((separator == null) || ("".equals(separator))) {
      // Split on whitespace.
      return split(str, null, max);
    }

    int separatorLength = separator.length();

    ArrayList substrings = new ArrayList();
    int numberOfSubstrings = 0;
    int beg = 0;
    int end = 0;
    while (end < len) {
      end = str.indexOf(separator, beg);

      if (end > -1) {
        if (end > beg) {
          numberOfSubstrings += 1;

          if (numberOfSubstrings == max) {
            end = len;
            substrings.add(str.substring(beg));
          } else {
            // The following is OK, because String.substring( beg, end ) excludes
            // the character at the position 'end'.
            substrings.add(str.substring(beg, end));

            // Set the starting point for the next search.
            // The following is equivalent to beg = end + (separatorLength - 1) + 1,
            // which is the right calculation:
            beg = end + separatorLength;
          }
        } else {
          // We found a consecutive occurrence of the separator, so skip it.
          beg = end + separatorLength;
        }
      } else {
        // String.substring( beg ) goes from 'beg' to the end of the String.
        substrings.add(str.substring(beg));
        end = len;
      }
    }

    return (String[]) substrings.toArray(new String[substrings.size()]);
  }

  //-----------------------------------------------------------------------
  /**
   * <p>Splits the provided text into an array, using whitespace as the
   * separator, preserving all tokens, including empty tokens created by
   * adjacent separators. This is an alternative to using StringTokenizer.
   * Whitespace is defined by {@link Character#isWhitespace(char)}.</p>
   *
   * <p>The separator is not included in the returned String array.
   * Adjacent separators are treated as separators for empty tokens.
   * For more control over the split use the StrTokenizer class.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.</p>
   *
   * <pre>
   * StringUtils.splitPreserveAllTokens(null)       = null
   * StringUtils.splitPreserveAllTokens("")         = []
   * StringUtils.splitPreserveAllTokens("abc def")  = ["abc", "def"]
   * StringUtils.splitPreserveAllTokens("abc  def") = ["abc", "", "def"]
   * StringUtils.splitPreserveAllTokens(" abc ")    = ["", "abc", ""]
   * </pre>
   *
   * @param str  the String to parse, may be <code>null</code>
   * @return an array of parsed Strings, <code>null</code> if null String input
   * @since 2.1
   */
  public static String[] splitPreserveAllTokens(String str) {
    return splitWorker(str, null, -1, true);
  }

  /**
   * <p>Splits the provided text into an array, separator specified,
   * preserving all tokens, including empty tokens created by adjacent
   * separators. This is an alternative to using StringTokenizer.</p>
   *
   * <p>The separator is not included in the returned String array.
   * Adjacent separators are treated as separators for empty tokens.
   * For more control over the split use the StrTokenizer class.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.</p>
   *
   * <pre>
   * StringUtils.splitPreserveAllTokens(null, *)         = null
   * StringUtils.splitPreserveAllTokens("", *)           = []
   * StringUtils.splitPreserveAllTokens("a.b.c", '.')    = ["a", "b", "c"]
   * StringUtils.splitPreserveAllTokens("a..b.c", '.')   = ["a", "b", "c"]
   * StringUtils.splitPreserveAllTokens("a:b:c", '.')    = ["a:b:c"]
   * StringUtils.splitPreserveAllTokens("a\tb\nc", null) = ["a", "b", "c"]
   * StringUtils.splitPreserveAllTokens("a b c", ' ')    = ["a", "b", "c"]
   * StringUtils.splitPreserveAllTokens("a b c ", ' ')   = ["a", "b", "c", ""]
   * StringUtils.splitPreserveAllTokens("a b c ", ' ')   = ["a", "b", "c", "", ""]
   * StringUtils.splitPreserveAllTokens(" a b c", ' ')   = ["", a", "b", "c"]
   * StringUtils.splitPreserveAllTokens("  a b c", ' ')  = ["", "", a", "b", "c"]
   * StringUtils.splitPreserveAllTokens(" a b c ", ' ')  = ["", a", "b", "c", ""]
   * </pre>
   *
   * @param str  the String to parse, may be <code>null</code>
   * @param separatorChar  the character used as the delimiter,
   *  <code>null</code> splits on whitespace
   * @return an array of parsed Strings, <code>null</code> if null String input
   * @since 2.1
   */
  public static String[] splitPreserveAllTokens(String str, char separatorChar) {
    return splitWorker(str, separatorChar, true);
  }

  /**
   * Performs the logic for the <code>split</code> and
   * <code>splitPreserveAllTokens</code> methods that do not return a
   * maximum array length.
   *
   * @param str  the String to parse, may be <code>null</code>
   * @param separatorChar the separate character
   * @param preserveAllTokens if <code>true</code>, adjacent separators are
   * treated as empty token separators; if <code>false</code>, adjacent
   * separators are treated as one separator.
   * @return an array of parsed Strings, <code>null</code> if null String input
   */
  private static String[] splitWorker(String str, char separatorChar,
      boolean preserveAllTokens) {
    // Performance tuned for 2.0 (JDK1.4)

    if (str == null) {
      return null;
    }
    int len = str.length();
    if (len == 0) {
      return EMPTY_STRING_ARRAY;
    }
    List list = new ArrayList();
    int i = 0, start = 0;
    boolean match = false;
    boolean lastMatch = false;
    while (i < len) {
      if (str.charAt(i) == separatorChar) {
        if (match || preserveAllTokens) {
          list.add(str.substring(start, i));
          match = false;
          lastMatch = true;
        }
        start = ++i;
        continue;
      }
      lastMatch = false;
      match = true;
      i++;
    }
    if (match || (preserveAllTokens && lastMatch)) {
      list.add(str.substring(start, i));
    }
    return (String[]) list.toArray(new String[list.size()]);
  }

  /**
   * <p>Splits the provided text into an array, separators specified,
   * preserving all tokens, including empty tokens created by adjacent
   * separators. This is an alternative to using StringTokenizer.</p>
   *
   * <p>The separator is not included in the returned String array.
   * Adjacent separators are treated as separators for empty tokens.
   * For more control over the split use the StrTokenizer class.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * A <code>null</code> separatorChars splits on whitespace.</p>
   *
   * <pre>
   * StringUtils.splitPreserveAllTokens(null, *)           = null
   * StringUtils.splitPreserveAllTokens("", *)             = []
   * StringUtils.splitPreserveAllTokens("abc def", null)   = ["abc", "def"]
   * StringUtils.splitPreserveAllTokens("abc def", " ")    = ["abc", "def"]
   * StringUtils.splitPreserveAllTokens("abc  def", " ")   = ["abc", "", def"]
   * StringUtils.splitPreserveAllTokens("ab:cd:ef", ":")   = ["ab", "cd", "ef"]
   * StringUtils.splitPreserveAllTokens("ab:cd:ef:", ":")  = ["ab", "cd", "ef", ""]
   * StringUtils.splitPreserveAllTokens("ab:cd:ef::", ":") = ["ab", "cd", "ef", "", ""]
   * StringUtils.splitPreserveAllTokens("ab::cd:ef", ":")  = ["ab", "", cd", "ef"]
   * StringUtils.splitPreserveAllTokens(":cd:ef", ":")     = ["", cd", "ef"]
   * StringUtils.splitPreserveAllTokens("::cd:ef", ":")    = ["", "", cd", "ef"]
   * StringUtils.splitPreserveAllTokens(":cd:ef:", ":")    = ["", cd", "ef", ""]
   * </pre>
   *
   * @param str  the String to parse, may be <code>null</code>
   * @param separatorChars  the characters used as the delimiters,
   *  <code>null</code> splits on whitespace
   * @return an array of parsed Strings, <code>null</code> if null String input
   * @since 2.1
   */
  public static String[] splitPreserveAllTokens(String str, String separatorChars) {
    return splitWorker(str, separatorChars, -1, true);
  }

  /**
   * <p>Splits the provided text into an array with a maximum length,
   * separators specified, preserving all tokens, including empty tokens
   * created by adjacent separators.</p>
   *
   * <p>The separator is not included in the returned String array.
   * Adjacent separators are treated as separators for empty tokens.
   * Adjacent separators are treated as one separator.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * A <code>null</code> separatorChars splits on whitespace.</p>
   *
   * <p>If more than <code>max</code> delimited substrings are found, the last
   * returned string includes all characters after the first <code>max - 1</code>
   * returned strings (including separator characters).</p>
   *
   * <pre>
   * StringUtils.splitPreserveAllTokens(null, *, *)            = null
   * StringUtils.splitPreserveAllTokens("", *, *)              = []
   * StringUtils.splitPreserveAllTokens("ab de fg", null, 0)   = ["ab", "cd", "ef"]
   * StringUtils.splitPreserveAllTokens("ab   de fg", null, 0) = ["ab", "cd", "ef"]
   * StringUtils.splitPreserveAllTokens("ab:cd:ef", ":", 0)    = ["ab", "cd", "ef"]
   * StringUtils.splitPreserveAllTokens("ab:cd:ef", ":", 2)    = ["ab", "cd:ef"]
   * StringUtils.splitPreserveAllTokens("ab   de fg", null, 2) = ["ab", "  de fg"]
   * StringUtils.splitPreserveAllTokens("ab   de fg", null, 3) = ["ab", "", " de fg"]
   * StringUtils.splitPreserveAllTokens("ab   de fg", null, 4) = ["ab", "", "", "de fg"]
   * </pre>
   *
   * @param str  the String to parse, may be <code>null</code>
   * @param separatorChars  the characters used as the delimiters,
   *  <code>null</code> splits on whitespace
   * @param max  the maximum number of elements to include in the
   *  array. A zero or negative value implies no limit
   * @return an array of parsed Strings, <code>null</code> if null String input
   * @since 2.1
   */
  public static String[] splitPreserveAllTokens(String str, String separatorChars, int max) {
    return splitWorker(str, separatorChars, max, true);
  }

  /**
   * Performs the logic for the <code>split</code> and
   * <code>splitPreserveAllTokens</code> methods that return a maximum array
   * length.
   *
   * @param str  the String to parse, may be <code>null</code>
   * @param separatorChars the separate character
   * @param max  the maximum number of elements to include in the
   *  array. A zero or negative value implies no limit.
   * @param preserveAllTokens if <code>true</code>, adjacent separators are
   * treated as empty token separators; if <code>false</code>, adjacent
   * separators are treated as one separator.
   * @return an array of parsed Strings, <code>null</code> if null String input
   */
  private static String[] splitWorker(String str, String separatorChars, int max,
      boolean preserveAllTokens) {
    // Performance tuned for 2.0 (JDK1.4)
    // Direct code is quicker than StringTokenizer.
    // Also, StringTokenizer uses isSpace() not isWhitespace()

    if (str == null) {
      return null;
    }
    int len = str.length();
    if (len == 0) {
      return EMPTY_STRING_ARRAY;
    }
    List list = new ArrayList();
    int sizePlus1 = 1;
    int i = 0, start = 0;
    boolean match = false;
    boolean lastMatch = false;
    if (separatorChars == null) {
      // Null separator means use whitespace
      while (i < len) {
        if (Character.isWhitespace(str.charAt(i))) {
          if (match || preserveAllTokens) {
            lastMatch = true;
            if (sizePlus1++ == max) {
              i = len;
              lastMatch = false;
            }
            list.add(str.substring(start, i));
            match = false;
          }
          start = ++i;
          continue;
        }
        lastMatch = false;
        match = true;
        i++;
      }
    } else if (separatorChars.length() == 1) {
      // Optimise 1 character case
      char sep = separatorChars.charAt(0);
      while (i < len) {
        if (str.charAt(i) == sep) {
          if (match || preserveAllTokens) {
            lastMatch = true;
            if (sizePlus1++ == max) {
              i = len;
              lastMatch = false;
            }
            list.add(str.substring(start, i));
            match = false;
          }
          start = ++i;
          continue;
        }
        lastMatch = false;
        match = true;
        i++;
      }
    } else {
      // standard case
      while (i < len) {
        if (separatorChars.indexOf(str.charAt(i)) >= 0) {
          if (match || preserveAllTokens) {
            lastMatch = true;
            if (sizePlus1++ == max) {
              i = len;
              lastMatch = false;
            }
            list.add(str.substring(start, i));
            match = false;
          }
          start = ++i;
          continue;
        }
        lastMatch = false;
        match = true;
        i++;
      }
    }
    if (match || (preserveAllTokens && lastMatch)) {
      list.add(str.substring(start, i));
    }
    return (String[]) list.toArray(new String[list.size()]);
  }

  /**
   * <p>Joins the elements of the provided array into a single String
   * containing the provided list of elements.</p>
   *
   * <p>No separator is added to the joined String.
   * Null objects or empty strings within the array are represented by
   * empty strings.</p>
   *
   * <pre>
   * StringUtils.join(null)            = null
   * StringUtils.join([])              = ""
   * StringUtils.join([null])          = ""
   * StringUtils.join(["a", "b", "c"]) = "abc"
   * StringUtils.join([null, "", "a"]) = "a"
   * </pre>
   *
   * @param array  the array of values to join together, may be null
   * @return the joined String, <code>null</code> if null array input
   * @since 2.0
   */
  public static String join(Object[] array) {
    return join(array, null);
  }

  /**
   * <p>Joins the elements of the provided array into a single String
   * containing the provided list of elements.</p>
   *
   * <p>No delimiter is added before or after the list.
   * Null objects or empty strings within the array are represented by
   * empty strings.</p>
   *
   * <pre>
   * StringUtils.join(null, *)               = null
   * StringUtils.join([], *)                 = ""
   * StringUtils.join([null], *)             = ""
   * StringUtils.join(["a", "b", "c"], ';')  = "a;b;c"
   * StringUtils.join(["a", "b", "c"], null) = "abc"
   * StringUtils.join([null, "", "a"], ';')  = ";;a"
   * </pre>
   *
   * @param array  the array of values to join together, may be null
   * @param separator  the separator character to use
   * @return the joined String, <code>null</code> if null array input
   * @since 2.0
   */
  public static String join(Object[] array, char separator) {
    if (array == null) {
      return null;
    }
    int arraySize = array.length;
    int bufSize = (arraySize == 0 ? 0 : ((array[0] == null ? 16 : array[0].toString()
        .length()) + 1)
        * arraySize);
    StringBuffer buf = new StringBuffer(bufSize);

    for (int i = 0; i < arraySize; i++) {
      if (i > 0) {
        buf.append(separator);
      }
      if (array[i] != null) {
        buf.append(array[i]);
      }
    }
    return buf.toString();
  }

  /**
   * <p>Joins the elements of the provided array into a single String
   * containing the provided list of elements.</p>
   *
   * <p>No delimiter is added before or after the list.
   * A <code>null</code> separator is the same as an empty String ("").
   * Null objects or empty strings within the array are represented by
   * empty strings.</p>
   *
   * <pre>
   * StringUtils.join(null, *)                = null
   * StringUtils.join([], *)                  = ""
   * StringUtils.join([null], *)              = ""
   * StringUtils.join(["a", "b", "c"], "--")  = "a--b--c"
   * StringUtils.join(["a", "b", "c"], null)  = "abc"
   * StringUtils.join(["a", "b", "c"], "")    = "abc"
   * StringUtils.join([null, "", "a"], ',')   = ",,a"
   * </pre>
   *
   * @param array  the array of values to join together, may be null
   * @param separator  the separator character to use, null treated as ""
   * @return the joined String, <code>null</code> if null array input
   */
  public static String join(Object[] array, String separator) {
    if (array == null) {
      return null;
    }
    if (separator == null) {
      separator = "";
    }
    int arraySize = array.length;

    // ArraySize ==  0: Len = 0
    // ArraySize > 0:   Len = NofStrings *(len(firstString) + len(separator))
    //           (Assuming that all Strings are roughly equally long)
    int bufSize = ((arraySize == 0) ? 0 : arraySize
        * ((array[0] == null ? 16 : array[0].toString().length()) + separator.length()));

    StringBuffer buf = new StringBuffer(bufSize);

    for (int i = 0; i < arraySize; i++) {
      if (i > 0) {
        buf.append(separator);
      }
      if (array[i] != null) {
        buf.append(array[i]);
      }
    }
    return buf.toString();
  }

  /**
   * <p>Joins the elements of the provided <code>Iterator</code> into
   * a single String containing the provided elements.</p>
   *
   * <p>No delimiter is added before or after the list. Null objects or empty
   * strings within the iteration are represented by empty strings.</p>
   *
   * <p>See the examples here: {@link #join(Object[],char)}. </p>
   *
   * @param iterator  the <code>Iterator</code> of values to join together, may be null
   * @param separator  the separator character to use
   * @return the joined String, <code>null</code> if null iterator input
   * @since 2.0
   */
  public static String join(Iterator iterator, char separator) {
    if (iterator == null) {
      return null;
    }
    StringBuffer buf = new StringBuffer(256); // Java default is 16, probably too small
    while (iterator.hasNext()) {
      Object obj = iterator.next();
      if (obj != null) {
        buf.append(obj);
      }
      if (iterator.hasNext()) {
        buf.append(separator);
      }
    }
    return buf.toString();
  }

  /**
   * <p>Joins the elements of the provided <code>Iterator</code> into
   * a single String containing the provided elements.</p>
   *
   * <p>No delimiter is added before or after the list.
   * A <code>null</code> separator is the same as an empty String ("").</p>
   *
   * <p>See the examples here: {@link #join(Object[],String)}. </p>
   *
   * @param iterator  the <code>Iterator</code> of values to join together, may be null
   * @param separator  the separator character to use, null treated as ""
   * @return the joined String, <code>null</code> if null iterator input
   */
  public static String join(Iterator iterator, String separator) {
    if (iterator == null) {
      return null;
    }
    StringBuffer buf = new StringBuffer(256); // Java default is 16, probably too small
    while (iterator.hasNext()) {
      Object obj = iterator.next();
      if (obj != null) {
        buf.append(obj);
      }
      if ((separator != null) && iterator.hasNext()) {
        buf.append(separator);
      }
    }
    return buf.toString();
  }

  /**
   * <p>Returns either the passed in String,
   * or if the String is <code>null</code>, an empty String ("").</p>
   *
   * <pre>
   * StringUtils.defaultString(null)  = ""
   * StringUtils.defaultString("")    = ""
   * StringUtils.defaultString("bat") = "bat"
   * </pre>
   *
   * @see String#valueOf(Object)
   * @param str  the String to check, may be null
   * @return the passed in String, or the empty String if it
   *  was <code>null</code>
   */
  public static String defaultString(String str) {
    return str == null ? "" : str;
  }

  /**
   * <p>Returns either the passed in String, or if the String is
   * <code>null</code>, the value of <code>defaultStr</code>.</p>
   *
   * <pre>
   * StringUtils.defaultString(null, "NULL")  = "NULL"
   * StringUtils.defaultString("", "NULL")    = ""
   * StringUtils.defaultString("bat", "NULL") = "bat"
   * </pre>
   *
   * @see String#valueOf(Object)
   * @param str  the String to check, may be null
   * @param defaultStr  the default String to return
   *  if the input is <code>null</code>, may be null
   * @return the passed in String, or the default if it was <code>null</code>
   */
  public static String defaultString(String str, String defaultStr) {
    return str == null ? defaultStr : str;
  }

  /**
   * <p>Returns either the passed in String, or if the String is
   * empty or <code>null</code>, the value of <code>defaultStr</code>.</p>
   *
   * <pre>
   * StringUtils.defaultIfEmpty(null, "NULL")  = "NULL"
   * StringUtils.defaultIfEmpty("", "NULL")    = "NULL"
   * StringUtils.defaultIfEmpty("bat", "NULL") = "bat"
   * </pre>
   *
   * @param str  the String to check, may be null
   * @param defaultStr  the default String to return
   *  if the input is empty ("") or <code>null</code>, may be null
   * @return the passed in String, or the default
   */
  public static String defaultIfEmpty(String str, String defaultStr) {
    return isEmpty(str) ? defaultStr : str;
  }

  /**
   * <p>Capitalizes a String changing the first letter to title case as
   * per {@link Character#toTitleCase(char)}. No other letters are changed.</p>
   *
   * A <code>null</code> input String returns <code>null</code>.</p>
   *
   * <pre>
   * StringUtils.capitalize(null)  = null
   * StringUtils.capitalize("")    = ""
   * StringUtils.capitalize("cat") = "Cat"
   * StringUtils.capitalize("cAt") = "CAt"
   * </pre>
   *
   * @param str  the String to capitalize, may be null
   * @return the capitalized String, <code>null</code> if null String input
   * @since 2.0
   */
  public static String capitalize(String str) {
    int strLen;
    if (str == null || (strLen = str.length()) == 0) {
      return str;
    }
    return new StringBuffer(strLen).append(Character.toTitleCase(str.charAt(0))).append(
        str.substring(1)).toString();
  }

  /**
   * <p>Converts all the whitespace separated words in a String into capitalized words, 
   * that is each word is made up of a titlecase character and then a series of 
   * lowercase characters.  </p>
   *
   * <p>Whitespace is defined by {@link Character#isWhitespace(char)}.
   * A <code>null</code> input String returns <code>null</code>.
   * Capitalization uses the Unicode title case, normally equivalent to
   * upper case.</p>
   *
   * <pre>
   * WordUtils.capitalizeFully(null)        = null
   * WordUtils.capitalizeFully("")          = ""
   * WordUtils.capitalizeFully("i am FINE") = "I Am Fine"
   * </pre>
   * 
   * @param str  the String to capitalize, may be null
   * @return capitalized String, <code>null</code> if null String input
   */
  public static String capitalizeFully(String str) {
    return capitalizeFully(str, null);
  }

  /**
   * <p>Converts all the delimiter separated words in a String into capitalized words, 
   * that is each word is made up of a titlecase character and then a series of 
   * lowercase characters. </p>
   *
   * <p>The delimiters represent a set of characters understood to separate words.
   * The first string character and the first non-delimiter character after a
   * delimiter will be capitalized. </p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * Capitalization uses the Unicode title case, normally equivalent to
   * upper case.</p>
   *
   * <pre>
   * WordUtils.capitalizeFully(null, *)            = null
   * WordUtils.capitalizeFully("", *)              = ""
   * WordUtils.capitalizeFully(*, null)            = *
   * WordUtils.capitalizeFully(*, new char[0])     = *
   * WordUtils.capitalizeFully("i aM.fine", {'.'}) = "I am.Fine"
   * </pre>
   * 
   * @param str  the String to capitalize, may be null
   * @param delimiters  set of characters to determine capitalization, null means whitespace
   * @return capitalized String, <code>null</code> if null String input
   * @since 2.1
   */
  public static String capitalizeFully(String str, char... delimiters) {
    int delimLen = delimiters == null ? -1 : delimiters.length;
    if (StringUtils.isEmpty(str) || delimLen == 0) {
      return str;
    }
    str = str.toLowerCase();
    return capitalize(str, delimiters);
  }
  
  /**
   * <p>Capitalizes all the delimiter separated words in a String.
   * Only the first letter of each word is changed. To convert the 
   * rest of each word to lowercase at the same time, 
   * use {@link #capitalizeFully(String, char[])}.</p>
   *
   * <p>The delimiters represent a set of characters understood to separate words.
   * The first string character and the first non-delimiter character after a
   * delimiter will be capitalized. </p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * Capitalization uses the Unicode title case, normally equivalent to
   * upper case.</p>
   *
   * <pre>
   * WordUtils.capitalize(null, *)            = null
   * WordUtils.capitalize("", *)              = ""
   * WordUtils.capitalize(*, new char[0])     = *
   * WordUtils.capitalize("i am fine", null)  = "I Am Fine"
   * WordUtils.capitalize("i aM.fine", {'.'}) = "I aM.Fine"
   * </pre>
   * 
   * @param str  the String to capitalize, may be null
   * @param delimiters  set of characters to determine capitalization, null means whitespace
   * @return capitalized String, <code>null</code> if null String input
   * @see #capitalizeFully(String)
   * @since 2.1
   */
  public static String capitalize(String str, char... delimiters) {
    int delimLen = delimiters == null ? -1 : delimiters.length;
    if (StringUtils.isEmpty(str) || delimLen == 0) {
      return str;
    }
    char[] buffer = str.toCharArray();
    boolean capitalizeNext = true;
    for (int i = 0; i < buffer.length; i++) {
      char ch = buffer[i];
      if (isDelimiter(ch, delimiters)) {
        capitalizeNext = true;
      } else if (capitalizeNext) {
        buffer[i] = Character.toTitleCase(ch);
        capitalizeNext = false;
      }
    }
    return new String(buffer);
  }

  /**
   * Is the character a delimiter.
   *
   * @param ch  the character to check
   * @param delimiters  the delimiters
   * @return true if it is a delimiter
   */
  private static boolean isDelimiter(char ch, char[] delimiters) {
    if (delimiters == null) {
      return Character.isWhitespace(ch);
    }
    for (char delimiter : delimiters) {
      if (ch == delimiter) {
        return true;
      }
    }
    return false;
  }

  
  /**
   * contains newline since JSP cant have a quoted newlines
   * @param string
   * @return newline
   */
  public static boolean containsNewline(String string) {
    return string != null && string.contains("\n");
  }
  
  /**
   * <p>Checks if String contains a search character, handling <code>null</code>.
   * This method uses {@link String#indexOf(int)}.</p>
   *
   * <p>A <code>null</code> or empty ("") String will return <code>false</code>.</p>
   *
   * <pre>
   * StringUtils.contains(null, *)    = false
   * StringUtils.contains("", *)      = false
   * StringUtils.contains("abc", 'a') = true
   * StringUtils.contains("abc", 'z') = false
   * </pre>
   *
   * @param str  the String to check, may be null
   * @param searchChar  the character to find
   * @return true if the String contains the search character,
   *  false if not or <code>null</code> string input
   * @since 2.0
   */
  public static boolean contains(String str, char searchChar) {
    if (isEmpty(str)) {
      return false;
    }
    return str.indexOf(searchChar) >= 0;
  }

  /**
   * <p>Checks if String contains a search String, handling <code>null</code>.
   * This method uses {@link String#indexOf(int)}.</p>
   *
   * <p>A <code>null</code> String will return <code>false</code>.</p>
   *
   * <pre>
   * StringUtils.contains(null, *)     = false
   * StringUtils.contains(*, null)     = false
   * StringUtils.contains("", "")      = true
   * StringUtils.contains("abc", "")   = true
   * StringUtils.contains("abc", "a")  = true
   * StringUtils.contains("abc", "z")  = false
   * </pre>
   *
   * @param str  the String to check, may be null
   * @param searchStr  the String to find, may be null
   * @return true if the String contains the search String,
   *  false if not or <code>null</code> string input
   * @since 2.0
   */
  public static boolean contains(String str, String searchStr) {
    if (str == null || searchStr == null) {
      return false;
    }
    return str.indexOf(searchStr) >= 0;
  }

  /**
   * An empty immutable <code>String</code> array.
   */
  public static final String[] EMPTY_STRING_ARRAY = new String[0];

  /**
   * <p>Compares two objects for equality, where either one or both
   * objects may be <code>null</code>.</p>
   *
   * <pre>
   * ObjectUtils.equals(null, null)                  = true
   * ObjectUtils.equals(null, "")                    = false
   * ObjectUtils.equals("", null)                    = false
   * ObjectUtils.equals("", "")                      = true
   * ObjectUtils.equals(Boolean.TRUE, null)          = false
   * ObjectUtils.equals(Boolean.TRUE, "true")        = false
   * ObjectUtils.equals(Boolean.TRUE, Boolean.TRUE)  = true
   * ObjectUtils.equals(Boolean.TRUE, Boolean.FALSE) = false
   * </pre>
   *
   * @param object1  the first object, may be <code>null</code>
   * @param object2  the second object, may be <code>null</code>
   * @return <code>true</code> if the values of both objects are the same
   */
  public static boolean equalsIgnoreCaseObject(Object object1, Object object2) {
    
    if (object1 instanceof String && object2 instanceof String) {
      return equalsIgnoreCase((String)object1, (String)object2);
    }
    if (object1 instanceof String) {
      object2 = stringValue(object2);
    } if (object1 instanceof Integer) {
      object2 = intValue(object2);
    } else if (object1 instanceof Long) {
      object2 = longValue(object2);
    } else if (object1 instanceof Float) {
      object2 = floatValue(object2);
    } else if (object1 instanceof Double) {
      object2 = doubleValue(object2);
    } 

    return equals(object1, object2);
  }

  
  /**
   * <p>Compares two objects for equality, where either one or both
   * objects may be <code>null</code>.</p>
   *
   * <pre>
   * ObjectUtils.equals(null, null)                  = true
   * ObjectUtils.equals(null, "")                    = false
   * ObjectUtils.equals("", null)                    = false
   * ObjectUtils.equals("", "")                      = true
   * ObjectUtils.equals(Boolean.TRUE, null)          = false
   * ObjectUtils.equals(Boolean.TRUE, "true")        = false
   * ObjectUtils.equals(Boolean.TRUE, Boolean.TRUE)  = true
   * ObjectUtils.equals(Boolean.TRUE, Boolean.FALSE) = false
   * </pre>
   *
   * @param object1  the first object, may be <code>null</code>
   * @param object2  the second object, may be <code>null</code>
   * @return <code>true</code> if the values of both objects are the same
   */
  public static boolean equals(Object object1, Object object2) {
      if (object1 == object2) {
          return true;
      }
      if ((object1 == null) || (object2 == null)) {
          return false;
      }
      if (object1 instanceof Date && object2 instanceof Date) {
        return ((Date)object1).getTime() == ((Date)object2).getTime();
      }
      if (object1 instanceof Set && object2 instanceof Set) {
        return equalsSet((Set<?>)object1, (Set<?>)object2);
      }
      return object1.equals(object2);
  }

  /**
   * see if two sets are deep equals using the equals() method on each item
   * @param set1
   * @param set2
   * @return if lists are equal or empty
   */
  public static boolean equalsSet(Set<?> set1, Set<?> set2) {
    if (length(set1) == length(set2) && length(set1) == 0) {
      return true;
    }
    if (set1 == null || set2 == null) {
      return false;
    }
    
    if (set1.size() != set2.size()) {
      return false;
    }
    Set<?> newSet = new HashSet(set1);
    newSet.removeAll(set2);
    return newSet.size() == 0;
  }

  /**
   * see if two collections are deep equals based on strings or longs (or conversions)
   * @param collection1
   * @param collection2
   * @return if lists are equal or empty
   */
  public static boolean equalsCollectionStringLong(Collection<?> collection1, Collection<?> collection2) {
    int collection1length = length(collection1);
    int collection2length = length(collection2);
    if (collection1length == collection2length && collection1length == 0) {
      return true;
    }
    if (collection1 == null || collection2 == null) {
      return false;
    }
    
    if (collection1length != collection2length) {
      return false;
    }

    Object collection1firstValue = collection1.iterator().next();
    Object collection2firstValue = collection2.iterator().next();
    
    if (collection1firstValue instanceof Integer || collection1firstValue instanceof Long || collection2firstValue instanceof Integer || collection2firstValue instanceof Long) {
      
      // lets treat as longs
      Collection<Object> collection2longs = new HashSet<Object>();
      for (Object object : collection2) {
        try {
          collection2longs.add(GrouperUtil.longObjectValue(object, true));
        } catch (Exception e) {
          return false;
        }
      }

      for (Object object : collection1) {
        try {
          Long objectLong = GrouperUtil.longObjectValue(object, true);
          if (!collection2longs.contains(objectLong)) {
            return false;
          }
        } catch (Exception e) {
          return false;
        }
      }
      return true;
    }
    if (collection1firstValue instanceof String || collection2firstValue instanceof String) {

      // lets treat as strings
      Collection<Object> collection2strings = new HashSet<Object>();
      for (Object object : collection2) {
        try {
          collection2strings.add(GrouperUtil.stringValue(object));
        } catch (Exception e) {
          return false;
        }
      }

      for (Object object : collection1) {
        try {
          String objectString = GrouperUtil.stringValue(object);
          if (!collection2strings.contains(objectString)) {
            return false;
          }
        } catch (Exception e) {
          return false;
        }
      }
      return true;
    }

    // not sure why not one of those...
    return false;
  }

  /**
   * see if two objects long value is the same
   * @param thisValue
   * @param thatValue
   * @return if equal
   */
  public static boolean equalsLong(Object thisValue, Object thatValue) {
    
    if (thisValue == thatValue) {
      return true;
    }
    if (thisValue == null || thatValue == null) {
      return false;
    }
    try {
      thisValue = GrouperUtil.longObjectValue(thisValue, true);
    } catch (RuntimeException re) {
      
    }
    try {
      thatValue = GrouperUtil.longObjectValue(thatValue, true);
    } catch (RuntimeException re) {
      
    }
        
    if (!(thisValue instanceof Long) || !(thatValue instanceof Long)) {
      return false;
    }
    
    //they are both longs
    return ((Long)thisValue).equals(thatValue);

  }
  
  /**
   * see if two strings are equal (or the strings they convert into)
   * @param thisValue
   * @param thatValue
   * @return true if equal
   */
  public static boolean equalsString(Object thisValue, Object thatValue) {
    if (thisValue == thatValue) {
      return true;
    }
    if (thisValue == null || thatValue == null) {
      return false;
    }
    try {
      thisValue = GrouperUtil.stringValue(thisValue);
    } catch (RuntimeException re) {
      
    }
    try {
      thatValue = GrouperUtil.stringValue(thatValue);
    } catch (RuntimeException re) {
      
    }
    
    if (!(thisValue instanceof String) || !(thatValue instanceof String)) {
      return false;
    }
    
    //they are both strings
    return ((String)thisValue).equals(thatValue);

  }
  
  /**
   * see if two lists are deep equals using the equals() method on each item
   * @param list1
   * @param list2
   * @return if lists are equal
   */
  public static boolean equalsList(List<?> list1, List<?> list2) {
    if (list1 == list2) {
      return true;
    }
    if (list1 == null || list2 == null) {
      return false;
    }
    if (list1.size() != list2.size()) {
      return false;
    }
    for (int i = 0; i < list1.size(); ++i) {
      if (!equals(list1.get(i), list2.get(i))) {
        return false;
      }
    }

    return true;
  }
  
  /**
   * <p>A way to get the entire nested stack-trace of an throwable.</p>
   *
   * @param throwable  the <code>Throwable</code> to be examined
   * @return the nested stack trace, with the root cause first
   * @since 2.0
   */
  public static String getFullStackTraceHtml(Throwable throwable) {
    
    if (throwable == null) {
      return "";
    }
    
    String stackHtml = getFullStackTrace(throwable);
    stackHtml = replace(escapeHtml(stackHtml, true), "\n", "<br />");
    return stackHtml;
    
  }

  /**
   * <p>A way to get the entire nested stack-trace of an throwable.</p>
   *
   * @param throwable  the <code>Throwable</code> to be examined
   * @return the nested stack trace, with the root cause first
   * @since 2.0
   */
  public static String getFullStackTrace(Throwable throwable) {
    if (throwable == null) {
      return null;
    }

    StringBuilder builder = new StringBuilder(ExceptionUtils.getStackTrace(throwable));

    Throwable cause = throwable;
    for (int i = 10; i > 0; --i) {
      cause = cause.getCause();
      if (cause == null) {
        break;
      } else if (cause.getCause() == cause) {
        /* avoid infinite loop */
        break;
      } else {
        builder.append(ExceptionUtils.getStackTrace(cause));
      }
      if (i == 0) {
        LOG.error("Throwable " + throwable.getClass().getName() + " chain of causes too long");
      }
    }

    return builder.toString();
  }

  /** true or false for if we know if this is a class or not */
  private static Map<String, Boolean> jexlKnowsIfClass = new HashMap<String, Boolean>();

  /** class object for this string */
  private static Map<String, Class<?>> jexlClass = new HashMap<String, Class<?>>();

  /** pattern to see if class or not */
  private static Pattern jexlClassPattern = Pattern.compile("^[a-zA-Z0-9_.]*\\.[A-Z][a-zA-Z0-9_]*$");

  /**
   *
   */
  private static class GrouperMapContext extends MapContext {

    /**
     * retrieve class if class
     * @param name
     * @return class
     */
    private static Object retrieveClass(String name) {
      if (isBlank(name)) {
        return null;
      }

      //see if fully qualified class

      Boolean knowsIfClass = jexlKnowsIfClass.get(name);

      //see if knows answer
      if (knowsIfClass != null) {
        //return class or null
        return jexlClass.get(name);
      }

      //see if valid class
      if (jexlClassPattern.matcher(name).matches()) {

        jexlKnowsIfClass.put(name, true);
        //try to load
        try {
          Class<?> theClass = Class.forName(name);
          jexlClass.put(name, theClass);
          return theClass;
        } catch (Exception e) {
          LOG.info("Cant load what looks like class: " + name, e);
          //this is ok I guess, dont rethrow, not sure it is a class
        }
      }
      return null;

    }

    /**
     * @see org.apache.commons.jexl2.MapContext#get(java.lang.String)
     */
    @Override
    public Object get(String name) {

      //see if registered
      Object object = super.get(name);

      if (object != null) {
        return object;
      }
      return retrieveClass(name);
    }

    /**
     * @see org.apache.commons.jexl2.MapContext#has(java.lang.String)
     */
    @Override
    public boolean has(String name) {
      boolean superHas = super.has(name);
      if (superHas) {
        return true;
      }

      return retrieveClass(name) != null;

    }

  }

  /**
  *
  */
 private static class GrouperMapContext3 extends org.apache.commons.jexl3.MapContext {

   /**
    * retrieve class if class
    * @param name
    * @return class
    */
   private static Object retrieveClass(String name) {
     if (isBlank(name)) {
       return null;
     }

     //see if fully qualified class

     Boolean knowsIfClass = jexlKnowsIfClass.get(name);

     //see if knows answer
     if (knowsIfClass != null) {
       //return class or null
       return jexlClass.get(name);
     }

     //see if valid class
     if (jexlClassPattern.matcher(name).matches()) {

       jexlKnowsIfClass.put(name, true);
       //try to load
       try {
         Class<?> theClass = Class.forName(name);
         jexlClass.put(name, theClass);
         return theClass;
       } catch (Exception e) {
         LOG.info("Cant load what looks like class: " + name, e);
         //this is ok I guess, dont rethrow, not sure it is a class
       }
     }
     return null;

   }

   /**
    * @see org.apache.commons.jexl2.MapContext#get(java.lang.String)
    */
   @Override
   public Object get(String name) {

     //see if registered
     Object object = super.get(name);

     if (object != null) {
       return object;
     }
     return retrieveClass(name);
   }

   /**
    * @see org.apache.commons.jexl2.MapContext#has(java.lang.String)
    */
   @Override
   public boolean has(String name) {
     boolean superHas = super.has(name);
     if (superHas) {
       return true;
     }

     return retrieveClass(name) != null;

   }




 }

 /**
  * print out a variable map as java to try to debug whats going on
  * @param variableMap
  */
 public static void substituteVariableMapPrint(Map<String, Object> variableMap) {
   for (String key : variableMap.keySet()) {
     Object theValue = variableMap.get(key);
     String variableValue = null;
     if (theValue == null) {
       variableValue = "null";
     } else if (theValue instanceof String) {
       variableValue = "\"" + theValue + "\"";
     } else if (theValue instanceof Number) {
       variableValue = theValue.toString();
     } else if (theValue instanceof Boolean) {
       variableValue = ((Boolean)theValue).booleanValue() ? "true" : "false";
     } else {
       variableValue = theValue.getClass().getName();
     }
     System.out.println("    variableMap.put(\"" + key + "\", " + variableValue + ");");
   }

 }
 
  /**
   * substitute an EL for objects
   * @param stringToParse
   * @param variableMap
   * @return the string
   */
  @SuppressWarnings("unchecked")
  public static String substituteExpressionLanguage(String stringToParse, Map<String, Object> variableMap) {
    //by default dont allow static classes
    return substituteExpressionLanguage(stringToParse, variableMap, false, false);

  }

  /**
   * substitute an EL for objects
   * @param stringToParse
   * @param variableMap
   * @param allowStaticClasses if true allow static classes not registered with context
   * @return the string
   */
  @SuppressWarnings("unchecked")
  @Deprecated
  public static String substituteExpressionLanguage(String stringToParse,
      Map<String, Object> variableMap, boolean allowStaticClasses) {
    return substituteExpressionLanguage(stringToParse, variableMap, allowStaticClasses, false);
  }

  /**
   * substitute an EL for objects
   * @param stringToParse
   * @param variableMap
   * @param allowStaticClasses if true allow static classes not registered with context
   * @param silent if silent mode, swallow exceptions (warn), and dont warn when variable not found
   * @return the string
   */
  @SuppressWarnings("unchecked")
  public static String substituteExpressionLanguage(String stringToParse,
      Map<String, Object> variableMap, boolean allowStaticClasses, boolean silent) {
    return substituteExpressionLanguage(stringToParse, variableMap, allowStaticClasses, silent, false);
  }

//  /**
//   * text container pattern
//   */
//  private static Pattern textContainerPattern = Pattern.compile("^\\s*textContainer.(text[a-zA-Z]*)\\[\\s*['\"]([a-zA-Z0-9_]+)['\"]\\s*\\]\\s*$");
  
  /**
   * pattern to identify a script
   */
  private static Pattern scriptPattern = Pattern.compile("\\$\\{(.*?)\\}");
  
  /**
   * substitute an EL for objects
   * @param stringToParse
   * @param variableMap
   * @param allowStaticClasses if true allow static classes not registered with context
   * @param silent if silent mode, swallow exceptions (warn), and dont warn when variable not found
   * @param lenient false if undefined variables should throw an exception.  if lenient is true (default)
   * then undefined variables are null
   * @return the string
   */
  public static String substituteExpressionLanguage(String stringToParse,
      Map<String, Object> variableMap, boolean allowStaticClasses, boolean silent, boolean lenient) {
    return substituteExpressionLanguageInternal(stringToParse, variableMap, allowStaticClasses, silent, lenient, false);
  }

  /**
   * Template-mode substitution where each ${...} block is evaluated as a JEXL
   * <i>script</i> (multi-statement, supports `var` declarations, can return a
   * non-string value) rather than a single expression. Literal text outside
   * ${...} passes through verbatim, same as {@link #substituteExpressionLanguage}.
   *
   * Use this when a ${...} block needs more than a single expression — e.g.
   * <pre>${ var n = grouperUtil.escapeHtml(groupDisplayExtension, true); 'Job loss from ' + n }</pre>
   *
   * @param stringToParse template containing zero or more ${...} script blocks
   * @param variableMap variables available to each script
   * @param allowStaticClasses if true allow static classes not registered with context
   * @param silent if silent mode, swallow exceptions (warn), and dont warn when variable not found
   * @param lenient false if undefined variables should throw an exception
   * @return the substituted string
   */
  public static String substituteExpressionLanguageScriptsNotExpressions(String stringToParse,
      Map<String, Object> variableMap, boolean allowStaticClasses, boolean silent, boolean lenient) {
    return substituteExpressionLanguageInternal(stringToParse, variableMap, allowStaticClasses, silent, lenient, true);
  }

  @SuppressWarnings("unchecked")
  private static String substituteExpressionLanguageInternal(String stringToParse,
      Map<String, Object> variableMap, boolean allowStaticClasses, boolean silent, boolean lenient,
      boolean asScript) {
    variableMap = nonNull(variableMap);
    substituteExpressionInit();

    if (isBlank(stringToParse)) {
      return stringToParse;
    }
    String overallResult = null;
    Exception exception = null;
    try {
      JexlContext jc = allowStaticClasses ? new GrouperMapContext() : new MapContext();

      int index = 0;

      for (String key: variableMap.keySet()) {
        jc.set(key, variableMap.get(key));
      }

      //allow utility methods
      if (!variableMap.containsKey("grouperUtil")) {
        jc.set("grouperUtil", new GrouperUtil());
      }
      //if you add another one here, add it in the logs below

      // matching ${ exp }   (non-greedy)
      Matcher matcher = scriptPattern.matcher(stringToParse);

      StringBuilder result = new StringBuilder();

      //loop through and find each script
      while(matcher.find()) {
        result.append(stringToParse.substring(index, matcher.start()));

        //here is the script inside the curlies
        String script = matcher.group(1);

        index = matcher.end();

        if (script.contains("{")) {
          //we need to match up some curlies here...
          int scriptStart = matcher.start(1);
          int openCurlyCount = 0;
          for (int i=scriptStart; i<stringToParse.length();i++) {
            char curChar = stringToParse.charAt(i);
            if (curChar == '{') {
              openCurlyCount++;
            }
            if (curChar == '}') {
              openCurlyCount--;
              //negative 1 since we need to get to the close of the parent one...
              if (openCurlyCount <= -1) {
                script = stringToParse.substring(scriptStart, i);
                index = i+1;
                break;
              }
            }
          }
        }

        //this is the result of the evaluation
        Object o = null;

//        // if this is a text container, then scripts in the externalized text might not work, so substitute that out here
//        Object textContainer = variableMap.get("textContainer");
//        matcher = textContainerPattern.matcher(script);
//        if (textContainer != null && matcher.matches()) {
//
//          String mapName = matcher.group(1);
//          String key = matcher.group(2);
//
//          String methodName = "get" + Character.toUpperCase(mapName.charAt(0)) + mapName.substring(1, mapName.length());
//
//          Map<String, String> theMap = (Map<String, String>)callMethod(textContainer, methodName);
//
//          o = theMap.get(key);
//
//        } else {

        try {
          if (asScript) {
            // SECURITY: allowStaticClasses=false (rules, send-email, limits ...) runs sandboxed, see GrouperJexlSandbox
            Script e = (allowStaticClasses ? jexlEngines.get(new MultiKey(silent, lenient)) : GrouperJexlSandbox.sandboxedJexl2Engine(silent, lenient)).createScript(script);
            o = e.execute(jc);
          } else {
            // SECURITY: allowStaticClasses=false (rules, send-email, limits ...) runs sandboxed, see GrouperJexlSandbox
            Expression e = (allowStaticClasses ? jexlEngines.get(new MultiKey(silent, lenient)) : GrouperJexlSandbox.sandboxedJexl2Engine(silent, lenient)).createExpression(script);
            o = e.evaluate(jc);
          }
        } catch (JexlException je) {
          //exception-scrape to see if missing variable
          if (!lenient && StringUtils.trimToEmpty(je.getMessage()).contains("undefined variable")) {
            //clean up the message a little bit
            // e.g. edu.internet2.middleware.grouper.util.GrouperUtil.substituteExpressionLanguage@8846![0,6]: 'amount < 50000 && amount2 < 23;' undefined variable amount
            String message = je.getMessage();
            //Pattern exceptionPattern = Pattern.compile("^" + GrouperUtil.class.getName() + "\\.substituteExpressionLanguage.*?]: '(.*)");
            Pattern exceptionPattern = Pattern.compile("^.*undefined variable (.*)");
            Matcher exceptionMatcher = exceptionPattern.matcher(message);
            if (exceptionMatcher.matches()) {
              //message = "'" + exceptionMatcher.group(1);
              message = "variable '" + exceptionMatcher.group(1) + "' is not defined in script: '" + script + "'";
            }
            throw new ExpressionLanguageMissingVariableException(message, je);
          }
          throw je;
        }

//        }
        //we dont want "null" in the result I think...
        if (o == null && lenient) {
          o = "";
        }
        
        if (o == null) {
          LOG.warn("expression returned null: " + script + ", in pattern: '" + stringToParse + "', available variables are: "
              + toStringForLog(variableMap.keySet()));
        }

        if (o instanceof RuntimeException) {
          throw (RuntimeException)o;
        }

        result.append(o);

      }

      result.append(stringToParse.substring(index, stringToParse.length()));
      overallResult = result.toString();
      return overallResult;

    } catch (HookVeto hv) {
      exception = hv;
      throw hv;
    } catch (Exception e) {
      exception = e;
      if (e instanceof ExpressionLanguageMissingVariableException) {
        throw (ExpressionLanguageMissingVariableException)e;
      }
      throw new RuntimeException("Error substituting string: '" + stringToParse + "'", e);
    } finally {
      if (LOG.isDebugEnabled()) {
        Set<String> keysSet = new LinkedHashSet<String>(nonNull(variableMap).keySet());
        keysSet.add("grouperUtil");
        StringBuilder logMessage = new StringBuilder();
        logMessage.append("Subsituting EL: '").append(stringToParse).append("', and with env vars: ");
        String[] keys = keysSet.toArray(new String[]{});
        for (int i=0;i<keys.length;i++) {
          logMessage.append(keys[i]);
          if (i != keys.length-1) {
            logMessage.append(", ");
          }
        }
        logMessage.append(" with result: '" + overallResult + "'");
        if (exception != null) {
          if (exception instanceof HookVeto) {
            logMessage.append(", it was vetoed: " + exception);
          } else {
            logMessage.append(", and exception: " + exception + ", " + ExceptionUtils.getStackTrace(exception));
          }
        }
        // GRP-4622: do not log env vars in container since could be sensitive
        LOG.trace(logMessage.toString());
      }
    }
  }

  /**
   * @param times
   * @param runnable
   */
  public static void tryMultipleTimes(int times, Runnable runnable) {
    for (int i=0;i<times;i++) {
      try {
        runnable.run();
        break;
      } catch (RuntimeException re) {
        if (i==times-1) {
          injectInException(re, "Tried " + times + " times, ");
          throw re;
        }
      }
    }
  }
  
  /**
   * substitute an EL for objects
   * @param script
   * @param variableMap
   * @param allowStaticClasses if true allow static classes not registered with context
   * @param silent if silent mode, swallow exceptions (warn), and dont warn when variable not found
   * @param lenient false if undefined variables should throw an exception.  if lenient is true (default)
   * then undefined variables are null
   * @return the object
   */
  @SuppressWarnings("unchecked")
  public static Object substituteExpressionLanguageScript(String script,
      Map<String, Object> variableMap, boolean allowStaticClasses, boolean silent, boolean lenient) {
    variableMap = nonNull(variableMap);
    substituteExpressionInit();
    
    if (isBlank(script)) {
      return null;
    }
    String overallResult = null;
    Exception exception = null;
    try {
      JexlContext jc = allowStaticClasses ? new GrouperMapContext() : new MapContext();

      int index = 0;

      for (String key: variableMap.keySet()) {
        jc.set(key, variableMap.get(key));
      }

      //allow utility methods
      if (!variableMap.containsKey("grouperUtil")) {
        jc.set("grouperUtil", new GrouperUtil());
      }
      //if you add another one here, add it in the logs below

      script = script.trim();
      if (!script.startsWith("${") || !script.endsWith("}")) {
        throw new RuntimeException("Script must be ${script}: '" + script + "'");
      }
      // take out ${  and  }
      script = script.substring(2, script.length()-1);

      // SECURITY: allowStaticClasses=false (rules, send-email, limits ...) runs sandboxed, see GrouperJexlSandbox
      Script e = (allowStaticClasses ? jexlEngines.get(new MultiKey(silent, lenient)) : GrouperJexlSandbox.sandboxedJexl2Engine(silent, lenient)).createScript(script);

      //this is the result of the evaluation
      Object o = null;

      try {
        o = e.execute(jc);
      } catch (JexlException je) {
        //exception-scrape to see if missing variable
        if (!lenient && StringUtils.trimToEmpty(je.getMessage()).contains("undefined variable")) {
          //clean up the message a little bit
          // e.g. edu.internet2.middleware.grouper.util.GrouperUtil.substituteExpressionLanguage@8846![0,6]: 'amount < 50000 && amount2 < 23;' undefined variable amount
          String message = je.getMessage();
          //Pattern exceptionPattern = Pattern.compile("^" + GrouperUtil.class.getName() + "\\.substituteExpressionLanguage.*?]: '(.*)");
          Pattern exceptionPattern = Pattern.compile("^.*undefined variable (.*)");
          Matcher exceptionMatcher = exceptionPattern.matcher(message);
          if (exceptionMatcher.matches()) {
            //message = "'" + exceptionMatcher.group(1);
            message = "variable '" + exceptionMatcher.group(1) + "' is not defined in script: '" + script + "'";
          }
          throw new ExpressionLanguageMissingVariableException(message, je);
        }
        throw je;
      }

      if (o instanceof RuntimeException) {
        throw (RuntimeException)o;
      }

      return o;
    } catch (HookVeto hv) {
      exception = hv;
      throw hv;
    } catch (Exception e) {
      exception = e;
      if (e instanceof ExpressionLanguageMissingVariableException) {
        throw (ExpressionLanguageMissingVariableException)e;
      }
      throw new RuntimeException("Error substituting string: '" + script + "'", e);
    } finally {
      if (LOG.isDebugEnabled()) {
        Set<String> keysSet = new LinkedHashSet<String>(nonNull(variableMap).keySet());
        keysSet.add("grouperUtil");
        StringBuilder logMessage = new StringBuilder();
        logMessage.append("Subsituting EL: '").append(script).append("', and with env vars: ");
        String[] keys = keysSet.toArray(new String[]{});
        for (int i=0;i<keys.length;i++) {
          logMessage.append(keys[i]);
          if (i != keys.length-1) {
            logMessage.append(", ");
          }
        }
        logMessage.append(" with result: '" + overallResult + "'");
        if (exception != null) {
          if (exception instanceof HookVeto) {
            logMessage.append(", it was vetoed: " + exception);
          } else {
            logMessage.append(", and exception: " + exception + ", " + ExceptionUtils.getStackTrace(exception));
          }
        }
        // GRP-4622: do not log env vars in container since could be sensitive
        LOG.trace(logMessage.toString());
      }
    }
  }

  /**
   * An empty immutable <code>Object</code> array.
   */
  public static final Object[] EMPTY_OBJECT_ARRAY = new Object[0];

  /**
   * Copy bytes from an <code>InputStream</code> to chars on a
   * <code>Writer</code> using the default character encoding of the platform.
   * <p>
   * This method buffers the input internally, so there is no need to use a
   * <code>BufferedInputStream</code>.
   * <p>
   * This method uses {@link InputStreamReader}.
   *
   * @param input  the <code>InputStream</code> to read from
   * @param output  the <code>Writer</code> to write to
   * @throws NullPointerException if the input or output is null
   * @throws IOException if an I/O error occurs
   * @since Commons IO 1.1
   */
  public static void copy(InputStream input, Writer output)
          throws IOException {
      InputStreamReader in = new InputStreamReader(input);
      copy(in, output);
  }

  /**
   * get a jar file from a sample class
   * @param sampleClass
   * @param printError if error should be printed when there is a problem
   * @return the jar file
   */
  public static File jarFile(Class sampleClass, boolean printError) {
    try {
      CodeSource codeSource = sampleClass.getProtectionDomain().getCodeSource();
      if (codeSource != null && codeSource.getLocation() != null) {
        return new File(codeSource.getLocation().getFile());
      }
      String resourcePath = sampleClass.getName();
      resourcePath = resourcePath.replace('.', '/') + ".class";
      URL url = computeUrl(resourcePath, true);
      String urlPath = url.toString();

      if (urlPath.startsWith("jar:")) {
        urlPath = urlPath.substring(4);
      }
      if (urlPath.startsWith("file:")) {
        urlPath = urlPath.substring(5);
      }
      urlPath = prefixOrSuffix(urlPath, "!", true);

      File file = new File(urlPath);
      if (urlPath.endsWith(".jar") && file.exists() && file.isFile()) {
        return file;
      }
    } catch (Exception e) {
      if (printError) {
        e.printStackTrace();
        System.err.println("Cant find jar for class: " + sampleClass + ", " + e.getMessage());
      }
    }
    return null;
  }

  /**
   * strip the last slash (/ or \) from a string if it exists
   *
   * @param input
   *
   * @return input - the last / or \
   */
  public static String stripLastSlashIfExists(String input) {
    if ((input == null) || (input.length() == 0)) {
      return input;
    }

    char lastChar = input.charAt(input.length() - 1);

    if ((lastChar == '\\') || (lastChar == '/')) {
      return input.substring(0, input.length() - 1);
    }

    return input;
  }

  /**
   * strip the last comma or semi from a string if it exists
   *
   * @param input
   *
   * @return input - the last , or ;
   */
  public static String stripLastCommaOrSemiIfExists(String input) {
    if ((input == null) || (input.length() == 0)) {
      return input;
    }

    char lastChar = input.charAt(input.length() - 1);

    if ((lastChar == ',') || (lastChar == ';')) {
      return input.substring(0, input.length() - 1);
    }

    return input;
  }

  /**
   * strip the first slash (/ or \) from a string if it exists
   *
   * @param input
   *
   * @return input - the last / or \
   */
  public static String stripFirstSlashIfExists(String input) {
    if ((input == null) || (input.length() == 0)) {
      return input;
    }

    char firstChar = input.charAt(0);

    if ((firstChar == '\\') || (firstChar == '/')) {
      return input.substring(1, input.length());
    }

    return input;
  }

  /**
   * retrieve a password from stdin
   * @param dontMask
   * @param prompt to print to user
   * @return the password
   */
  public static String retrievePasswordFromStdin(boolean dontMask, String prompt) {
    String passwordString = null;

    if (dontMask) {

      System.out.print(prompt);
      //  open up standard input
      BufferedReader br = new BufferedReader(new InputStreamReader(System.in));

      //  read the username from the command-line; need to use try/catch with the
      //  readLine() method
      try {
         passwordString = br.readLine();
      } catch (IOException ioe) {
         System.out.println("IO error! " + getFullStackTrace(ioe));
         System.exit(1);
      }

    } else {
      char password[] = null;
      try {
        password = retrievePasswordFromStdin(System.in, prompt);
      } catch (IOException ioe) {
        ioe.printStackTrace();
      }
      passwordString = String.valueOf(password);
    }
    return passwordString;

  }

  /**
   * @param in stream to be used (e.g. System.in)
   * @param prompt The prompt to display to the user.
   * @return The password as entered by the user.
   * @throws IOException
   */
  public static final char[] retrievePasswordFromStdin(InputStream in, String prompt) throws IOException {
    MaskingThread maskingthread = new MaskingThread(prompt);

    Thread thread = new Thread(maskingthread);
    thread.start();

    char[] lineBuffer;
    char[] buf;

    buf = lineBuffer = new char[128];

    int room = buf.length;
    int offset = 0;
    int c;

    loop: while (true) {
      switch (c = in.read()) {
        case -1:
        case '\n':
          break loop;

        case '\r':
          int c2 = in.read();
          if ((c2 != '\n') && (c2 != -1)) {
            if (!(in instanceof PushbackInputStream)) {
              in = new PushbackInputStream(in);
            }
            ((PushbackInputStream) in).unread(c2);
          } else {
            break loop;
          }

        default:
          if (--room < 0) {
            buf = new char[offset + 128];
            room = buf.length - offset - 1;
            System.arraycopy(lineBuffer, 0, buf, 0, offset);
            Arrays.fill(lineBuffer, ' ');
            lineBuffer = buf;
          }
          buf[offset++] = (char) c;
          break;
      }
    }
    maskingthread.stopMasking();
    if (offset == 0) {
      return null;
    }
    char[] ret = new char[offset];
    System.arraycopy(buf, 0, ret, 0, offset);
    Arrays.fill(buf, ' ');
    return ret;
  }

  /**
   * thread to mask input
   */
  static class MaskingThread extends Thread {

    /** stop */
    private volatile boolean stop;

    /** echo char, this doesnt work correctly, so make a space so people dont notice...
     * prints out too many */
    private char echochar = ' ';

    /**
     *@param prompt The prompt displayed to the user
     */
    public MaskingThread(String prompt) {
      System.out.print(prompt);
    }

    /**
     * Begin masking until asked to stop.
     */
    @Override
    public void run() {

      int priority = Thread.currentThread().getPriority();
      Thread.currentThread().setPriority(Thread.MAX_PRIORITY);

      try {
        this.stop = true;
        while (this.stop) {
          System.out.print("\010" + this.echochar);
          try {
            // attempt masking at this rate
            Thread.sleep(1);
          } catch (InterruptedException iex) {
            Thread.currentThread().interrupt();
            return;
          }
        }
      } finally { // restore the original priority
        Thread.currentThread().setPriority(priority);
      }
    }

    /**
     * Instruct the thread to stop masking.
     */
    public void stopMasking() {
      this.stop = false;
    }
  }

  /**
   * thread factory with daemon threads so the JVM exits
   * might want to use GrouperCallable with this
   * @author mchyzer
   *
   */
  private static class DaemonThreadFactory implements ThreadFactory {

    /**
     *
     */
    private ThreadFactory threadFactory = Executors.defaultThreadFactory();

    /**
     *
     */
    @Override
    public Thread newThread(Runnable r) {
      Thread thread = threadFactory.newThread(r);
      thread.setDaemon(true);
      return thread;
    }

  }

  /**
   * <p>Strips any of a set of characters from the start of a String.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * An empty string ("") input returns the empty string.</p>
   *
   * <p>If the stripChars String is <code>null</code>, whitespace is
   * stripped as defined by {@link Character#isWhitespace(char)}.</p>
   *
   * <pre>
   * StringUtils.stripStart(null, *)          = null
   * StringUtils.stripStart("", *)            = ""
   * StringUtils.stripStart("abc", "")        = "abc"
   * StringUtils.stripStart("abc", null)      = "abc"
   * StringUtils.stripStart("  abc", null)    = "abc"
   * StringUtils.stripStart("abc  ", null)    = "abc  "
   * StringUtils.stripStart(" abc ", null)    = "abc "
   * StringUtils.stripStart("yxabc  ", "xyz") = "abc  "
   * </pre>
   *
   * @param str  the String to remove characters from, may be null
   * @param stripChars  the characters to remove, null treated as whitespace
   * @return the stripped String, <code>null</code> if null String input
   */
  public static String stripStart(String str, String stripChars) {
    int strLen;
    if (str == null || (strLen = str.length()) == 0) {
      return str;
    }
    int start = 0;
    if (stripChars == null) {
      while ((start != strLen) && Character.isWhitespace(str.charAt(start))) {
        start++;
      }
    } else if (stripChars.length() == 0) {
      return str;
    } else {
      while ((start != strLen) && (stripChars.indexOf(str.charAt(start)) != -1)) {
        start++;
      }
    }
    return str.substring(start);
  }

  /**
   * <p>Strips any of a set of characters from the end of a String.</p>
   *
   * <p>A <code>null</code> input String returns <code>null</code>.
   * An empty string ("") input returns the empty string.</p>
   *
   * <p>If the stripChars String is <code>null</code>, whitespace is
   * stripped as defined by {@link Character#isWhitespace(char)}.</p>
   *
   * <pre>
   * StringUtils.stripEnd(null, *)          = null
   * StringUtils.stripEnd("", *)            = ""
   * StringUtils.stripEnd("abc", "")        = "abc"
   * StringUtils.stripEnd("abc", null)      = "abc"
   * StringUtils.stripEnd("  abc", null)    = "  abc"
   * StringUtils.stripEnd("abc  ", null)    = "abc"
   * StringUtils.stripEnd(" abc ", null)    = " abc"
   * StringUtils.stripEnd("  abcyx", "xyz") = "  abc"
   * </pre>
   *
   * @param str  the String to remove characters from, may be null
   * @param stripChars  the characters to remove, null treated as whitespace
   * @deprecated use stripSuffix instead
   * @return the stripped String, <code>null</code> if null String input
   */
  @Deprecated
  public static String stripEnd(String str, String stripChars) {
    int end;
    if (str == null || (end = str.length()) == 0) {
      return str;
    }

    if (stripChars == null) {
      while ((end != 0) && Character.isWhitespace(str.charAt(end - 1))) {
        end--;
      }
    } else if (stripChars.length() == 0) {
      return str;
    } else {
      while ((end != 0) && (stripChars.indexOf(str.charAt(end - 1)) != -1)) {
        end--;
      }
    }
    return str.substring(0, end);
  }

  /**
   * The empty String <code>""</code>.
   * @since 2.0
   */
  public static final String EMPTY = "";

  /**
   * Represents a failed index search.
   * @since 2.1
   */
  public static final int INDEX_NOT_FOUND = -1;

  /**
   * <p>The maximum size to which the padding constant(s) can expand.</p>
   */
  private static final int PAD_LIMIT = 8192;

  /**
   * <p>An array of <code>String</code>s used for padding.</p>
   *
   * <p>Used for efficient space padding. The length of each String expands as needed.</p>
   */
  private static final String[] PADDING = new String[Character.MAX_VALUE];

  static {
    // space padding is most common, start with 64 chars
    PADDING[32] = "                                                                ";
  }

  /**
   * <p>Repeat a String <code>repeat</code> times to form a
   * new String.</p>
   *
   * <pre>
   * StringUtils.repeat(null, 2) = null
   * StringUtils.repeat("", 0)   = ""
   * StringUtils.repeat("", 2)   = ""
   * StringUtils.repeat("a", 3)  = "aaa"
   * StringUtils.repeat("ab", 2) = "abab"
   * StringUtils.repeat("a", -2) = ""
   * </pre>
   *
   * @param str  the String to repeat, may be null
   * @param repeat  number of times to repeat str, negative treated as zero
   * @return a new String consisting of the original String repeated,
   *  <code>null</code> if null String input
   */
  public static String repeat(String str, int repeat) {
    // Performance tuned for 2.0 (JDK1.4)

    if (str == null) {
      return null;
    }
    if (repeat <= 0) {
      return EMPTY;
    }
    int inputLength = str.length();
    if (repeat == 1 || inputLength == 0) {
      return str;
    }
    if (inputLength == 1 && repeat <= PAD_LIMIT) {
      return padding(repeat, str.charAt(0));
    }

    int outputLength = inputLength * repeat;
    switch (inputLength) {
      case 1:
        char ch = str.charAt(0);
        char[] output1 = new char[outputLength];
        for (int i = repeat - 1; i >= 0; i--) {
          output1[i] = ch;
        }
        return new String(output1);
      case 2:
        char ch0 = str.charAt(0);
        char ch1 = str.charAt(1);
        char[] output2 = new char[outputLength];
        for (int i = repeat * 2 - 2; i >= 0; i--, i--) {
          output2[i] = ch0;
          output2[i + 1] = ch1;
        }
        return new String(output2);
      default:
        StringBuffer buf = new StringBuffer(outputLength);
        for (int i = 0; i < repeat; i++) {
          buf.append(str);
        }
        return buf.toString();
    }
  }

  /**
   * <p>Returns padding using the specified delimiter repeated
   * to a given length.</p>
   *
   * <pre>
   * StringUtils.padding(0, 'e')  = ""
   * StringUtils.padding(3, 'e')  = "eee"
   * StringUtils.padding(-2, 'e') = IndexOutOfBoundsException
   * </pre>
   *
   * @param repeat  number of times to repeat delim
   * @param padChar  character to repeat
   * @return String with repeated character
   * @throws IndexOutOfBoundsException if <code>repeat &lt; 0</code>
   */
  private static String padding(int repeat, char padChar) {
    // be careful of synchronization in this method
    // we are assuming that get and set from an array index is atomic
    String pad = PADDING[padChar];
    if (pad == null) {
      pad = String.valueOf(padChar);
    }
    while (pad.length() < repeat) {
      pad = pad.concat(pad);
    }
    PADDING[padChar] = pad;
    return pad.substring(0, repeat);
  }

  /**
   * <p>Right pad a String with spaces (' ').</p>
   *
   * <p>The String is padded to the size of <code>size</code>.</p>
   *
   * <pre>
   * StringUtils.rightPad(null, *)   = null
   * StringUtils.rightPad("", 3)     = "   "
   * StringUtils.rightPad("bat", 3)  = "bat"
   * StringUtils.rightPad("bat", 5)  = "bat  "
   * StringUtils.rightPad("bat", 1)  = "bat"
   * StringUtils.rightPad("bat", -1) = "bat"
   * </pre>
   *
   * @param str  the String to pad out, may be null
   * @param size  the size to pad to
   * @return right padded String or original String if no padding is necessary,
   *  <code>null</code> if null String input
   */
  public static String rightPad(String str, int size) {
    return rightPad(str, size, ' ');
  }

  /**
   * <p>Right pad a String with a specified character.</p>
   *
   * <p>The String is padded to the size of <code>size</code>.</p>
   *
   * <pre>
   * StringUtils.rightPad(null, *, *)     = null
   * StringUtils.rightPad("", 3, 'z')     = "zzz"
   * StringUtils.rightPad("bat", 3, 'z')  = "bat"
   * StringUtils.rightPad("bat", 5, 'z')  = "batzz"
   * StringUtils.rightPad("bat", 1, 'z')  = "bat"
   * StringUtils.rightPad("bat", -1, 'z') = "bat"
   * </pre>
   *
   * @param str  the String to pad out, may be null
   * @param size  the size to pad to
   * @param padChar  the character to pad with
   * @return right padded String or original String if no padding is necessary,
   *  <code>null</code> if null String input
   * @since 2.0
   */
  public static String rightPad(String str, int size, char padChar) {
    if (str == null) {
      return null;
    }
    int pads = size - str.length();
    if (pads <= 0) {
      return str; // returns original String when possible
    }
    if (pads > PAD_LIMIT) {
      return rightPad(str, size, String.valueOf(padChar));
    }
    return str.concat(padding(pads, padChar));
  }

  /**
   * <p>Right pad a String with a specified String.</p>
   *
   * <p>The String is padded to the size of <code>size</code>.</p>
   *
   * <pre>
   * StringUtils.rightPad(null, *, *)      = null
   * StringUtils.rightPad("", 3, "z")      = "zzz"
   * StringUtils.rightPad("bat", 3, "yz")  = "bat"
   * StringUtils.rightPad("bat", 5, "yz")  = "batyz"
   * StringUtils.rightPad("bat", 8, "yz")  = "batyzyzy"
   * StringUtils.rightPad("bat", 1, "yz")  = "bat"
   * StringUtils.rightPad("bat", -1, "yz") = "bat"
   * StringUtils.rightPad("bat", 5, null)  = "bat  "
   * StringUtils.rightPad("bat", 5, "")    = "bat  "
   * </pre>
   *
   * @param str  the String to pad out, may be null
   * @param size  the size to pad to
   * @param padStr  the String to pad with, null or empty treated as single space
   * @return right padded String or original String if no padding is necessary,
   *  <code>null</code> if null String input
   */
  public static String rightPad(String str, int size, String padStr) {
    if (str == null) {
      return null;
    }
    if (isEmpty(padStr)) {
      padStr = " ";
    }
    int padLen = padStr.length();
    int strLen = str.length();
    int pads = size - strLen;
    if (pads <= 0) {
      return str; // returns original String when possible
    }
    if (padLen == 1 && pads <= PAD_LIMIT) {
      return rightPad(str, size, padStr.charAt(0));
    }

    if (pads == padLen) {
      return str.concat(padStr);
    } else if (pads < padLen) {
      return str.concat(padStr.substring(0, pads));
    } else {
      char[] padding = new char[pads];
      char[] padChars = padStr.toCharArray();
      for (int i = 0; i < pads; i++) {
        padding[i] = padChars[i % padLen];
      }
      return str.concat(new String(padding));
    }
  }

  /**
   * <p>Left pad a String with spaces (' ').</p>
   *
   * <p>The String is padded to the size of <code>size<code>.</p>
   *
   * <pre>
   * StringUtils.leftPad(null, *)   = null
   * StringUtils.leftPad("", 3)     = "   "
   * StringUtils.leftPad("bat", 3)  = "bat"
   * StringUtils.leftPad("bat", 5)  = "  bat"
   * StringUtils.leftPad("bat", 1)  = "bat"
   * StringUtils.leftPad("bat", -1) = "bat"
   * </pre>
   *
   * @param str  the String to pad out, may be null
   * @param size  the size to pad to
   * @return left padded String or original String if no padding is necessary,
   *  <code>null</code> if null String input
   */
  public static String leftPad(String str, int size) {
    return leftPad(str, size, ' ');
  }

  /**
   * <p>Left pad a String with a specified character.</p>
   *
   * <p>Pad to a size of <code>size</code>.</p>
   *
   * <pre>
   * StringUtils.leftPad(null, *, *)     = null
   * StringUtils.leftPad("", 3, 'z')     = "zzz"
   * StringUtils.leftPad("bat", 3, 'z')  = "bat"
   * StringUtils.leftPad("bat", 5, 'z')  = "zzbat"
   * StringUtils.leftPad("bat", 1, 'z')  = "bat"
   * StringUtils.leftPad("bat", -1, 'z') = "bat"
   * </pre>
   *
   * @param str  the String to pad out, may be null
   * @param size  the size to pad to
   * @param padChar  the character to pad with
   * @return left padded String or original String if no padding is necessary,
   *  <code>null</code> if null String input
   * @since 2.0
   */
  public static String leftPad(String str, int size, char padChar) {
    if (str == null) {
      return null;
    }
    int pads = size - str.length();
    if (pads <= 0) {
      return str; // returns original String when possible
    }
    if (pads > PAD_LIMIT) {
      return leftPad(str, size, String.valueOf(padChar));
    }
    return padding(pads, padChar).concat(str);
  }

  /**
   * <p>Left pad a String with a specified String.</p>
   *
   * <p>Pad to a size of <code>size</code>.</p>
   *
   * <pre>
   * StringUtils.leftPad(null, *, *)      = null
   * StringUtils.leftPad("", 3, "z")      = "zzz"
   * StringUtils.leftPad("bat", 3, "yz")  = "bat"
   * StringUtils.leftPad("bat", 5, "yz")  = "yzbat"
   * StringUtils.leftPad("bat", 8, "yz")  = "yzyzybat"
   * StringUtils.leftPad("bat", 1, "yz")  = "bat"
   * StringUtils.leftPad("bat", -1, "yz") = "bat"
   * StringUtils.leftPad("bat", 5, null)  = "  bat"
   * StringUtils.leftPad("bat", 5, "")    = "  bat"
   * </pre>
   *
   * @param str  the String to pad out, may be null
   * @param size  the size to pad to
   * @param padStr  the String to pad with, null or empty treated as single space
   * @return left padded String or original String if no padding is necessary,
   *  <code>null</code> if null String input
   */
  public static String leftPad(String str, int size, String padStr) {
    if (str == null) {
      return null;
    }
    if (isEmpty(padStr)) {
      padStr = " ";
    }
    int padLen = padStr.length();
    int strLen = str.length();
    int pads = size - strLen;
    if (pads <= 0) {
      return str; // returns original String when possible
    }
    if (padLen == 1 && pads <= PAD_LIMIT) {
      return leftPad(str, size, padStr.charAt(0));
    }

    if (pads == padLen) {
      return padStr.concat(str);
    } else if (pads < padLen) {
      return padStr.substring(0, pads).concat(str);
    } else {
      char[] padding = new char[pads];
      char[] padChars = padStr.toCharArray();
      for (int i = 0; i < pads; i++) {
        padding[i] = padChars[i % padLen];
      }
      return new String(padding).concat(str);
    }
  }

  /**
   * <p>Gets the substring before the first occurrence of a separator.
   * The separator is not returned.</p>
   *
   * <p>A <code>null</code> string input will return <code>null</code>.
   * An empty ("") string input will return the empty string.
   * A <code>null</code> separator will return the input string.</p>
   *
   * <pre>
   * StringUtils.substringBefore(null, *)      = null
   * StringUtils.substringBefore("", *)        = ""
   * StringUtils.substringBefore("abc", "a")   = ""
   * StringUtils.substringBefore("abcba", "b") = "a"
   * StringUtils.substringBefore("abc", "c")   = "ab"
   * StringUtils.substringBefore("abc", "d")   = "abc"
   * StringUtils.substringBefore("abc", "")    = ""
   * StringUtils.substringBefore("abc", null)  = "abc"
   * </pre>
   *
   * @param str  the String to get a substring from, may be null
   * @param separator  the String to search for, may be null
   * @return the substring before the first occurrence of the separator,
   *  <code>null</code> if null String input
   * @since 2.0
   */
  public static String substringBefore(String str, String separator) {
    if (isEmpty(str) || separator == null) {
      return str;
    }
    if (separator.length() == 0) {
      return EMPTY;
    }
    int pos = str.indexOf(separator);
    if (pos == -1) {
      return str;
    }
    return str.substring(0, pos);
  }

  /**
   * <p>Gets the substring after the first occurrence of a separator.
   * The separator is not returned.</p>
   *
   * <p>A <code>null</code> string input will return <code>null</code>.
   * An empty ("") string input will return the empty string.
   * A <code>null</code> separator will return the empty string if the
   * input string is not <code>null</code>.</p>
   *
   * <pre>
   * StringUtils.substringAfter(null, *)      = null
   * StringUtils.substringAfter("", *)        = ""
   * StringUtils.substringAfter(*, null)      = ""
   * StringUtils.substringAfter("abc", "a")   = "bc"
   * StringUtils.substringAfter("abcba", "b") = "cba"
   * StringUtils.substringAfter("abc", "c")   = ""
   * StringUtils.substringAfter("abc", "d")   = ""
   * StringUtils.substringAfter("abc", "")    = "abc"
   * </pre>
   *
   * @param str  the String to get a substring from, may be null
   * @param separator  the String to search for, may be null
   * @return the substring after the first occurrence of the separator,
   *  <code>null</code> if null String input
   * @since 2.0
   */
  public static String substringAfter(String str, String separator) {
    if (isEmpty(str)) {
      return str;
    }
    if (separator == null) {
      return EMPTY;
    }
    int pos = str.indexOf(separator);
    if (pos == -1) {
      return EMPTY;
    }
    return str.substring(pos + separator.length());
  }

  /**
   * <p>Gets the substring before the last occurrence of a separator.
   * The separator is not returned.</p>
   *
   * <p>A <code>null</code> string input will return <code>null</code>.
   * An empty ("") string input will return the empty string.
   * An empty or <code>null</code> separator will return the input string.</p>
   *
   * <pre>
   * StringUtils.substringBeforeLast(null, *)      = null
   * StringUtils.substringBeforeLast("", *)        = ""
   * StringUtils.substringBeforeLast("abcba", "b") = "abc"
   * StringUtils.substringBeforeLast("abc", "c")   = "ab"
   * StringUtils.substringBeforeLast("a", "a")     = ""
   * StringUtils.substringBeforeLast("a", "z")     = "a"
   * StringUtils.substringBeforeLast("a", null)    = "a"
   * StringUtils.substringBeforeLast("a", "")      = "a"
   * </pre>
   *
   * @param str  the String to get a substring from, may be null
   * @param separator  the String to search for, may be null
   * @return the substring before the last occurrence of the separator,
   *  <code>null</code> if null String input
   * @since 2.0
   */
  public static String substringBeforeLast(String str, String separator) {
    if (isEmpty(str) || isEmpty(separator)) {
      return str;
    }
    int pos = str.lastIndexOf(separator);
    if (pos == -1) {
      return str;
    }
    return str.substring(0, pos);
  }

  /**
   * <p>Gets the substring after the last occurrence of a separator.
   * The separator is not returned.</p>
   *
   * <p>A <code>null</code> string input will return <code>null</code>.
   * An empty ("") string input will return the empty string.
   * An empty or <code>null</code> separator will return the empty string if
   * the input string is not <code>null</code>.</p>
   *
   * <pre>
   * StringUtils.substringAfterLast(null, *)      = null
   * StringUtils.substringAfterLast("", *)        = ""
   * StringUtils.substringAfterLast(*, "")        = ""
   * StringUtils.substringAfterLast(*, null)      = ""
   * StringUtils.substringAfterLast("abc", "a")   = "bc"
   * StringUtils.substringAfterLast("abcba", "b") = "a"
   * StringUtils.substringAfterLast("abc", "c")   = ""
   * StringUtils.substringAfterLast("a", "a")     = ""
   * StringUtils.substringAfterLast("a", "z")     = ""
   * </pre>
   *
   * @param str  the String to get a substring from, may be null
   * @param separator  the String to search for, may be null
   * @return the substring after the last occurrence of the separator,
   *  <code>null</code> if null String input
   * @since 2.0
   */
  public static String substringAfterLast(String str, String separator) {
    if (isEmpty(str)) {
      return str;
    }
    if (isEmpty(separator)) {
      return EMPTY;
    }
    int pos = str.lastIndexOf(separator);
    if (pos == -1 || pos == (str.length() - separator.length())) {
      return EMPTY;
    }
    return str.substring(pos + separator.length());
  }

  /**
   * wait for input
   */
  public static void waitForInput() {
    System.out.print("Press enter to continue: ");
    BufferedReader stdin = null;

    try {
      stdin = new BufferedReader(new InputStreamReader(System.in));
      stdin.readLine();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }

  }

  /**
   * find an object (or objects) in a collection based on fields
   * @param <T>
   * @param collection
   * @param propertyNames
   * @param propertyValues
   * @return the object(s) or empty list if cant find
   */
  public static <T> T retrieveByProperties(Collection<T> collection,
      List<String> propertyNames, List<Object> propertyValues) {
    List<T> list = retrieveListByProperties(collection, propertyNames, propertyValues);
    return listPopOne(list);
  }

  /**
   * find an object (or objects) in a collection based on fields
   * @param <T>
   * @param collection
   * @param propertyName
   * @param propertyValue
   * @return the object(s) or empty list if cant find
   */
  public static <T> T retrieveByProperty(Collection<T> collection,
      String propertyName, Object propertyValue) {
    List<T> list = retrieveListByProperty(collection, propertyName, propertyValue);
    return listPopOne(list);
  }

  /**
   * Returns the first existing parent stem of a given name.
   * So if the following stems exist:
   *   i2
   *   i2:test
   *
   * And you run getFirstParentStemOfName("i2:test:mystem:mygroup"),
   * you will get back the stem for i2:test.
   *
   * If you run getFirstParentStemOfName("test1:test2"),
   * you will get back the root stem.
   *
   * @param name
   * @return Stem
   */
  public static Stem getFirstParentStemOfName(String name) {
    String parent = parentStemNameFromName(name);

    if (parent == null || parent.equals(name)) {
      return StemFinder.findRootStem(GrouperSession.staticGrouperSession()
          .internal_getRootSession());
    }

    Stem stem = StemFinder.findByName(GrouperSession.staticGrouperSession()
        .internal_getRootSession(), parent, false);
    if (stem != null) {
      return stem;
    }

    return getFirstParentStemOfName(parent);
  }

  /**
   * find an object (or objects) in a collection based on fields
   * @param <T>
   * @param collection
   * @param propertyNames
   * @param propertyValues
   * @return the object(s) or empty list if cant find
   */
  public static <T> List<T> retrieveListByProperties(Collection<T> collection,
      List<String> propertyNames, List<Object> propertyValues) {

    int fieldNameLength = propertyNames.size();

    List<T> result = new ArrayList<T>();

    assertion(fieldNameLength == propertyValues.size(), "Problem: " + fieldNameLength + " != " + propertyValues.size());

    OUTER: for (T object : collection) {
      //loop through fields and values
      for (int i=0;i<fieldNameLength;i++) {
        Object propertyValue = propertyValue(object, propertyNames.get(i));
        if (!equals(propertyValue, propertyValues.get(i))) {
          continue OUTER;
        }
      }
      //if we got this far, then its a match
      result.add(object);

    }
    //if we havent found one, we done
    return result;
  }

  /**
   * find an object (or objects) in a collection based on fields
   * @param <T>
   * @param collection
   * @param propertyName
   * @param propertyValue
   * @return the object(s) or empty list if cant find
   */
  public static <T> List<T> retrieveListByProperty(Collection<T> collection,
      String propertyName, Object propertyValue) {

    List<T> result = new ArrayList<T>();

    OUTER: for (T object : collection) {
      if (object == null) {
        continue;
      }
      Object currentPropertyValue = propertyValue(object, propertyName);
      if (!equals(currentPropertyValue, propertyValue)) {
        continue OUTER;
      }
      //if we got this far, then its a match
      result.add(object);

    }
    //if we havent found one, we done
    return result;
  }

  /**
   * Return the zero element of the list, if it exists, null if the list is empty.
   * If there is more than one element in the list, an exception is thrown.
   * @param <T>
   * @param list is the container of objects to get the first of.
   * @return the first object, null, or exception.
   */
  public static <T> T listPopOne(List<T> list) {
    int size = length(list);
    if (size == 1) {
      return list.get(0);
    } else if (size == 0) {
      return null;
    }
    throw new RuntimeException("More than one object of type " + className(list.get(0))
        + " was returned when only one was expected. (size:" + size +")" );
  }

  /**
   * Return the zero element of the set, if it exists, null if the list is empty.
   * If there is more than one element in the list, an exception is thrown.
   * @param <T>
   * @param set is the container of objects to get the first of.
   * @return the first object, null, or exception.
   */
  public static <T> T setPopOne(Set<T> set) {
    int size = length(set);
    if (size == 1) {
      return set.iterator().next();
    } else if (size == 0) {
      return null;
    }
    throw new RuntimeException("More than one object of type " + className(set.iterator().next())
        + " was returned when only one was expected. (size:" + size +")" );
  }

  /**
   * Return the zero element of the list, if it exists, null if the list is empty.
   * If there is more than one element in the list, an exception is thrown.
   * @param <T>
   * @param collection is the container of objects to get the first of.
   * @param exceptionIfMoreThanOne will throw exception if there is more than one item in list
   * @return the first object, null, or exception.
   */
  public static <T> T collectionPopOne(Collection<T> collection, boolean exceptionIfMoreThanOne) {
    int size = length(collection);
    if (size > 1 && exceptionIfMoreThanOne) {
      throw new RuntimeException("More than one object of type " + className(get(collection, 0))
          + " was returned when only one was expected. (size:" + size +")" );
    }
    if (size == 0) {
      return null;
    }
    return collection.iterator().next();
  }

  /** array for converting HTML to string */
  private static final String[] XML_SEARCH_NO_SINGLE = new String[]{"&","<",">","\""};

  /** array for converting HTML to string */
  private static final String[] XML_REPLACE_NO_SINGLE = new String[]{"&amp;","&lt;","&gt;","&quot;"};


  /**
   * Convert an XML string to HTML to display on the screen
   * 
   * @param input
   *          is the XML to convert
   * @param isEscape true to escape chars, false to unescape
   * 
   * @return the HTML converted string
   */
  public static String xmlEscape(String input) {
    return xmlEscape(input, true);
  }

  /**
   * Convert an XML string to HTML to display on the screen
   *
   * @param input
   *          is the XML to convert
   * @param isEscape true to escape chars, false to unescape
   *
   * @return the HTML converted string
   */
  public static String xmlEscape(String input, boolean isEscape) {
    if (isEscape) {
      return replace(input, XML_SEARCH_NO_SINGLE, XML_REPLACE_NO_SINGLE);
    }
    return replace(input, XML_REPLACE_NO_SINGLE, XML_SEARCH_NO_SINGLE);
  }

  /**
   *
   * @param writer
   * @param attributeName
   * @param attributeValue
   */
  public static void xmlAttribute(Writer writer, String attributeName, String attributeValue) {
    try {
      writer.write(" ");
      writer.write(attributeName);
      writer.write("=\"");
      String escapedValue = xmlEscape(attributeValue, true);
      writer.write(escapedValue);
      writer.write("\"");
    } catch (IOException ioe) {
      throw new RuntimeException(ioe);
    }
  }

  /**
   * see if the object has string fields with members in them (by memberUuid), and if so, export that member
   * @param object
   * @param stringSubstituteMap
   * @return if altered or not
   */
  public static boolean substituteStrings(Map<String, String> stringSubstituteMap,
      Object object) {

    Set<String> fieldNames = stringFieldNames(object.getClass());

    boolean altered = false;

    //go through all the fields in the object
    for (String fieldName : fieldNames) {
      String value = (String)fieldValue(object, fieldName);

      //see if the value is a member id which has not been exported
      if (!StringUtils.isBlank(value) && stringSubstituteMap.containsKey(value)) {
        //assign the substitution
        assignField(object, fieldName, stringSubstituteMap.get(value));
        altered = true;
      }
    }
    return altered;
  }

  /** map of class to the list of fields which are string type */
  public static Map<Class<?>, Set<String>> stringFieldNames = new HashMap<Class<?>, Set<String>>();


  /**
   * get the list of string field names based on class, and cache this
   * @param theClass
   * @return the set of field names
   */
  public static Set<String> stringFieldNames(Class<?> theClass) {

    if (!stringFieldNames.containsKey(theClass)) {
      stringFieldNames.put(theClass, fieldNames(theClass, String.class, false));
    }
    return stringFieldNames.get(theClass);
  }

    /**
   * if theString is not blank, apppend it to the result, and if appending,
   * @param result to append to
   * add a prefix and suffix (if not null)
   * @param theStringOrArrayOrList is a string, array, list, or set of strings
   * @return true if something appended, false if not
   */
  public static boolean appendIfNotBlank(StringBuilder result,
      Object theStringOrArrayOrList) {
    return appendIfNotBlank(result, null, theStringOrArrayOrList, null);
  }

  /**
   * <pre>
   * append a string to another string if both not blank, with separator.  trim to empty everything
   * </pre>
   * @param string
   * @param separator
   * @param suffix
   * @return the resulting string or blank if nothing
   */
  public static String appendIfNotBlankString(String string, String separator, String suffix) {

    string = StringUtils.trimToEmpty(string);
    suffix = StringUtils.trimToEmpty(suffix);

    boolean stringIsBlank = StringUtils.isBlank(string);
    boolean suffixIsBlank = StringUtils.isBlank(suffix);

    if (stringIsBlank && suffixIsBlank) {
      return "";
    }

    if (stringIsBlank) {
      return suffix;
    }

    if (suffixIsBlank) {
      return string;
    }

    return string + separator + suffix;

  }

  /**
   * <pre>
   * append a prefix to another string if both not blank.  trim to empty everything
   * i.e. appendPrefixIfStringNotBlank("[]", " - ", "a")   returns [] - a
   * i.e. appendPrefixIfStringNotBlank("", " - ", "a")   returns a
   * i.e. appendPrefixIfStringNotBlank("[]", " - ", "")   returns ""
   * i.e. appendPrefixIfStringNotBlank("", " - ", "")   returns ""
   * </pre>
   * @param prefix
   * @param separator
   * @param string
   * @return the resulting string or blank if nothing
   */
  public static String appendPrefixIfStringNotBlank(String prefix, String separator, String string) {
    
    string = StringUtils.trimToEmpty(string);
    prefix = StringUtils.trimToEmpty(prefix);
    
    boolean stringIsBlank = StringUtils.isBlank(string);
    boolean prefixIsBlank = StringUtils.isBlank(prefix);

    if (stringIsBlank) {
      return "";
    }

    if (prefixIsBlank) {
      return string;
    }
    
    return prefix + separator + string;
    
  }

  /**
   * if theString is not Blank, apppend it to the result, and if appending,
   * add a prefix (if not null)
   * @param result to append to
   * @param prefix
   * @param theStringOrArrayOrList is a string, array, list, or set of strings
   * @return true if something appended, false if not
   */
  public static boolean appendIfNotBlank(StringBuilder result,
      String prefix, Object theStringOrArrayOrList) {
    return appendIfNotBlank(result, prefix, theStringOrArrayOrList, null);
  }

  /**
   * if theString is not Blank, apppend it to the result, and if appending,
   * add a prefix and suffix (if not null)
   * @param result to append to, assumed to be not null
   * @param prefix
   * @param theStringOrArrayOrList is a string, array, list, or set of strings
   * @param suffix
   * @return true if anything appended, false if not
   */
  public static boolean appendIfNotBlank(StringBuilder result,
      String prefix, Object theStringOrArrayOrList, String suffix) {
    return appendIfNotBlank(result, prefix, null, theStringOrArrayOrList, suffix);
  }

  /**
   * if theString is not Blank, apppend it to the result, and if appending,
   * add a prefix and suffix (if not null)
   * @param result to append to, assumed to be not null
   * @param prefix prepend this prefix always (when a result not empty).  Will be after the other prefix
   * @param prefixIfNotBlank prepend this prefix if the result is not empty
   * @param theStringOrArrayOrList is a string, array, list, or set of strings
   * @param suffix
   * @return true if anything appended, false if not
   */
  public static boolean appendIfNotBlank(StringBuilder result,
      String prefix, String prefixIfNotBlank, Object theStringOrArrayOrList, String suffix) {
    int length = length(theStringOrArrayOrList);
    Iterator iterator = iterator(theStringOrArrayOrList);
    boolean appendedAnything = false;

    //these could be appending spaces, so only check to see if they are empty
    boolean hasPrefix = !StringUtils.isEmpty(prefix);
    boolean hasPrefixIfNotBlank = !StringUtils.isEmpty(prefixIfNotBlank);
    boolean hasSuffix = !StringUtils.isEmpty(suffix);
    for (int i=0;i<length;i++) {
      String  current = (String) next(theStringOrArrayOrList, iterator, i);

      //only append if not empty
      if (!StringUtils.isBlank(current)) {

        //keeping track if anything changed
        appendedAnything = true;
        if (hasPrefix) {
          result.append(prefix);
        }
        if (hasPrefixIfNotBlank && result.length() > 0) {
          result.append(prefixIfNotBlank);
        }
        result.append(current);
        if (hasSuffix) {
          result.append(suffix);
        }
      }
    }
    return appendedAnything;
  }

  /**
     * if theString is not empty, apppend it to the result, and if appending,
     * @param result to append to
     * add a prefix and suffix (if not null)
     * @param theStringOrArrayOrList is a string, array, list, or set of strings
     * @return true if something appended, false if not
     */
    public static boolean appendIfNotEmpty(StringBuilder result,
        Object theStringOrArrayOrList) {
      return appendIfNotEmpty(result, null, theStringOrArrayOrList, null);
  }

  /**
   * if theString is not empty, apppend it to the result, and if appending,
   * add a prefix (if not null)
   * @param result to append to
   * @param prefix
   * @param theStringOrArrayOrList is a string, array, list, or set of strings
   * @return true if something appended, false if not
   */
  public static boolean appendIfNotEmpty(StringBuilder result,
      String prefix, Object theStringOrArrayOrList) {
    return appendIfNotEmpty(result, prefix, theStringOrArrayOrList, null);
  }

  /**
   * if theString is not empty, apppend it to the result, and if appending,
   * add a prefix and suffix (if not null)
   * @param result to append to, assumed to be not null
   * @param prefix
   * @param theStringOrArrayOrList is a string, array, list, or set of strings
   * @param suffix
   * @return true if anything appended, false if not
   */
  public static boolean appendIfNotEmpty(StringBuilder result,
      String prefix, Object theStringOrArrayOrList, String suffix) {
    return appendIfNotEmpty(result, prefix, null, theStringOrArrayOrList, suffix);
  }

  /**
   * if theString is not empty, apppend it to the result, and if appending,
   * add a prefix and suffix (if not null)
   * @param result to append to, assumed to be not null
   * @param prefix prepend this prefix always (when a result not empty).  Will be after the other prefix
   * @param prefixIfNotEmpty prepend this prefix if the result is not empty
   * @param theStringOrArrayOrList is a string, array, list, or set of strings
   * @param suffix
   * @return true if anything appended, false if not
   */
  public static boolean appendIfNotEmpty(StringBuilder result,
      String prefix, String prefixIfNotEmpty, Object theStringOrArrayOrList, String suffix) {
    int length = length(theStringOrArrayOrList);
    Iterator iterator = iterator(theStringOrArrayOrList);
    boolean appendedAnything = false;
    boolean hasPrefix = !StringUtils.isEmpty(prefix);
    boolean hasPrefixIfNotEmpty = !StringUtils.isEmpty(prefixIfNotEmpty);
    boolean hasSuffix = !StringUtils.isEmpty(suffix);
    for (int i=0;i<length;i++) {
      String  current = (String) next(theStringOrArrayOrList, iterator, i);

      //only append if not empty
      if (!StringUtils.isEmpty(current)) {

        //keeping track if anything changed
        appendedAnything = true;
        if (hasPrefix) {
          result.append(prefix);
        }
        if (hasPrefixIfNotEmpty && result.length() > 0) {
          result.append(prefixIfNotEmpty);
        }
        result.append(current);
        if (hasSuffix) {
          result.append(suffix);
        }
      }
    }
    return appendedAnything;
  }

  /**
   * <p>Find the index of the given object in the array.</p>
   *
   * <p>This method returns <code>-1</code> if <code>null</code> array input.</p>
   *
   * @param array  the array to search through for the object, may be <code>null</code>
   * @param objectToFind  the object to find, may be <code>null</code>
   * @return the index of the object within the array,
   *  <code>-1</code> if not found or <code>null</code> array input
   */
  public static int indexOf(Object[] array, Object objectToFind) {
    return indexOf(array, objectToFind, 0);
  }

  /**
   * <p>Checks if the object is in the given array.</p>
   *
   * <p>The method returns <code>false</code> if a <code>null</code> array is passed in.</p>
   *
   * @param array  the array to search through
   * @param objectToFind  the object to find
   * @return <code>true</code> if the array contains the object
   */
  public static boolean contains(Object[] array, Object objectToFind) {
    return indexOf(array, objectToFind) != -1;
  }

  /**
   * <p>Find the index of the given object in the array starting at the given index.</p>
   *
   * <p>This method returns <code>-1</code> if <code>null</code> array input.</p>
   *
   * <p>A negative startIndex is treated as zero. A startIndex larger than the array
   * length will return <code>-1</code>.</p>
   *
   * @param array  the array to search through for the object, may be <code>null</code>
   * @param objectToFind  the object to find, may be <code>null</code>
   * @param startIndex  the index to start searching at
   * @return the index of the object within the array starting at the index,
   *  <code>-1</code> if not found or <code>null</code> array input
   */
  public static int indexOf(Object[] array, Object objectToFind, int startIndex) {
    if (array == null) {
      return -1;
    }
    if (startIndex < 0) {
      startIndex = 0;
    }
    if (objectToFind == null) {
      for (int i = startIndex; i < array.length; i++) {
        if (array[i] == null) {
          return i;
        }
      }
    } else {
      for (int i = startIndex; i < array.length; i++) {
        if (objectToFind.equals(array[i])) {
          return i;
        }
      }
    }
    return -1;
  }

  /**
   * Return the zero element of the array, if it exists, null if the array is empty.
   * If there is more than one element in the list, an exception is thrown.
   * @param <T>
   * @param array is the container of objects to get the first of.
   * @return the first object, null, or exception.
   */
  public static <T> T arrayPopOne(T[] array) {
    int size = length(array);
    if (size == 1) {
      return array[0];
    } else if (size == 0) {
      return null;
    }
    throw new RuntimeException("More than one object of type " + className(array[0])
        + " was returned when only one was expected. (size:" + size +")" );
  }

  /**
   * Note, this is
   * web service format string
   */
  private static final String WS_DATE_FORMAT = "yyyy/MM/dd HH:mm:ss.SSS";

  /**
   * Note, this is
   * web service format string
   */
  private static final String WS_DATE_FORMAT2 = "yyyy/MM/dd_HH:mm:ss.SSS";

  /**
   * convert a date to a string using the standard web service pattern
   * yyyy/MM/dd HH:mm:ss.SSS Note that HH is 0-23
   *
   * @param date
   * @return the string, or null if the date is null
   */
  public static String dateToString(Date date) {
    if (date == null) {
      return null;
    }
    SimpleDateFormat simpleDateFormat = new SimpleDateFormat(WS_DATE_FORMAT);
    return simpleDateFormat.format(date);
  }

  /**
   * convert a string to a date using the standard web service pattern Note
   * that HH is 0-23
   *
   * @param dateString
   * @return the string, or null if the date was null
   */
  public static Date stringToDate(String dateString) {
    if (isBlank(dateString)) {
      return null;
    }
    SimpleDateFormat simpleDateFormat = new SimpleDateFormat(WS_DATE_FORMAT);
    try {
      return simpleDateFormat.parse(dateString);
    } catch (ParseException e) {
      SimpleDateFormat simpleDateFormat2 = new SimpleDateFormat(WS_DATE_FORMAT2);
      try {
        return simpleDateFormat2.parse(dateString);
      } catch (ParseException e2) {
        throw new RuntimeException("Cannot convert '" + dateString
            + "' to a date based on format: " + WS_DATE_FORMAT, e);
      }
    }
  }

  /**
   * @param values
   * @return the max long in the list of args
   */
  public static Long getMaxLongValue(Long... values) {
    if (values == null || values.length == 0) {
      return null;
    }

    Long maxValue = null;
    for (int i = 0; i < values.length; i++) {
      if (values[i] != null) {
        if (maxValue == null || maxValue.compareTo(values[i]) < 0) {
          maxValue = new Long(values[i]);
        }
      }
    }

    return maxValue;
  }

  /**
   * @param values
   * @return the min long in the list of args
   */
  public static Long getMinLongValue(Long... values) {
    if (values == null || values.length == 0) {
      return null;
    }

    Long minValue = null;
    for (int i = 0; i < values.length; i++) {
      if (values[i] != null) {
        if (minValue == null || minValue.compareTo(values[i]) > 0) {
          minValue = new Long(values[i]);
        }
      }
    }

    return minValue;
  }

  /**
   * override map for properties in thread local to be used in a web server or the like, based on property file name
   * @param propertiesFileName
   * @return the override map
   */
  public static Map<String, String> propertiesThreadLocalOverrideMap(String propertiesFileName) {
    Map<String, Map<String, String>> overrideMap = propertiesThreadLocalOverrideMap.get();
    if (overrideMap == null) {
      overrideMap = new HashMap<String, Map<String, String>>();
      propertiesThreadLocalOverrideMap.set(overrideMap);
    }
    Map<String, String> propertiesOverrideMap = overrideMap.get(propertiesFileName);
    if (propertiesOverrideMap == null) {
      propertiesOverrideMap = new HashMap<String, String>();
      overrideMap.put(propertiesFileName, propertiesOverrideMap);
    }
    return propertiesOverrideMap;
  }

  /**
   * ^\s*\((.+)\)\s*([^\s]+)\s*$
   * start, optional space, open paren, stuff inside, close parent, optional space, not space, optional space
   */
  private static Pattern typeCastTypePattern = Pattern.compile("^\\s*\\((.+)\\)\\s*([^\\s]+)\\s*$");

  /**
   * process a string / string map and convert the values to a string/object map.
   * @param limitEnvVars if processing limits, pass in a map of limits.  The name is the
   * name of the variable, and the value is the value.  Note, you can typecast the
   * values by putting a valid type in parens in front of the param name.  e.g.
   * name: (integer)amount, value: 50         (will convert to long)
   * name: (decimal)amount, value: 50.3   (will convert to double)
   * name: (timestamp)amount, value: 2011/01/26 19:02:04   (will convert to date/timestamp)
   * @return the map of string to object
   */
  public static Map<String, Object> typeCastStringStringMap(Map<String, Object> limitEnvVars) {

    Map<String, Object> result = new LinkedHashMap<String, Object>();

    if (length(limitEnvVars) == 0) {
      return result;
    }

    Matcher matcher = null;

    for (String key : limitEnvVars.keySet()) {

      Object value = limitEnvVars.get(key);
      matcher = typeCastTypePattern.matcher(key);
      if (value instanceof String && matcher.matches()) {
        String type = StringUtils.trimToEmpty(matcher.group(1));
        Object valueOriginal = value;
        key = StringUtils.trimToEmpty(matcher.group(2));
        try {
          if (StringUtils.equalsIgnoreCase(type, "int") || StringUtils.equalsIgnoreCase(type, "integer")
              || StringUtils.equalsIgnoreCase(type, "long")) {
            value = longValue(value);
          } else if (StringUtils.equalsIgnoreCase(type, "double") || StringUtils.equalsIgnoreCase(type, "float")
              || StringUtils.equalsIgnoreCase(type, "decimal")) {
            value = doubleValue(value);
          } else if (StringUtils.equalsIgnoreCase(type, "date") || StringUtils.equalsIgnoreCase(type, "timestamp")) {
            value = toTimestamp(value);
          } else if (StringUtils.equalsIgnoreCase(type, "text") || StringUtils.equalsIgnoreCase(type, "string")) {
            //nothing, the value is a string
          } else if (StringUtils.equalsIgnoreCase(type, "boolean")) {
            value = booleanValue(value);
          } else if (StringUtils.equalsIgnoreCase(type, "null")) {
            value = null;
          } else if (StringUtils.equalsIgnoreCase(type, "empty") || StringUtils.equalsIgnoreCase(type, "emptyString")) {
            value = "";
          } else {
            throw new RuntimeException("Not expecting type: " + type + ", " + valueOriginal);
          }
        } catch (RuntimeException re) {
          throw new RuntimeException("Cannot convert value to " + key + ", " + type + ", " + valueOriginal, re);
        }
      }

      result.put(key, value);

    }
    return result;
  }

  /**
   * see if an ip address is on a network
   *
   * @param ipString
   *          is the ip address to check
   * @param networkIpString
   *          is the ip address of the network
   * @param mask
   *          is the length of the mask (0-32)
   * @return boolean
   */
  public static boolean ipOnNetwork(String ipString, String networkIpString, int mask) {

    //this allows all
    if (mask == 0) {
      return true;
    }
    
    if (StringUtils.equals(networkIpString, "127.0.0.1") && StringUtils.equals(ipString, "0:0:0:0:0:0:0:1")) {
      return true;
    }

    // might work for ipv6?
    if (StringUtils.equals(networkIpString, ipString)) {
      return true;
    }

    if (ipString.contains(":") || networkIpString.contains(":")) {
      return false;
    }
    
    int ip = ipInt(ipString);
    int networkIp = ipInt(networkIpString);

    ip = ipReadyForAnd(ip, mask);
    networkIp = ipReadyForAnd(networkIp, mask);

    return ip == networkIp;
  }

  /**
   * matches 123.234.12.34
   */
  private static Pattern ipv4regex = Pattern.compile("^[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}$");
  
  /**
   * see if an ip address is on a network
   *
   * @param ipString
   *          is the ip address to check
   * @param networkIpStrings
   *          are the ip addresses of the networks, e.g. 1.2.3.4/12, 2.3.4.5/24, 1.2.3.4
   * @return boolean
   */
  public static boolean ipOnNetworks(String ipString, String networkIpStrings) {

    String[] networkIpStringsArray = splitTrim(networkIpStrings, ",");

    //check each one
    for (String networkIpString : networkIpStringsArray) {
      
      if (ipv4regex.matcher(networkIpString).matches()) {
        networkIpString = networkIpString + "/32";
      } else if (InetAddressValidator.getInstance().isValidInet6Address(networkIpString)) {
        networkIpString = networkIpString + "/128";
      }
      
      try {
        final IPv6Network ipV6Network = IPv6Network.fromString(networkIpString);
        final IPv6Address iPv6Address = IPv6Address.fromString(ipString);
        if (ipV6Network != null && iPv6Address != null) {
          if (ipV6Network.contains(iPv6Address)) {
            return true;
          }
          continue;
        }
      } catch (Exception e) {
        // ignore and try ipv4
      }

      if (!contains(networkIpString, "/")) {
        throw new RuntimeException("String must contain slash and CIDR network bits, e.g. 1.2.3.4/14");
      }
      //get network part:
      String network = prefixOrSuffix(networkIpString, "/", true);
      network = trim(network);

      String mask = prefixOrSuffix(networkIpString, "/", false);
      mask = trim(mask);
      int maskInt = -1;

      maskInt = Integer.parseInt(mask);

      //if on the network, then all good
      if (ipOnNetwork(ipString, network, maskInt)) {
        return true;
      }


    }
    return false;
  }

  /**
   * get the ip address after putting 1's where the subnet mask is not
   * @param ip int
   * @param maskLength int
   * @return int
   */
  public static int ipReadyForAnd(int ip, int maskLength) {
    int mask = -1 + (int) Math.pow(2, 32 - maskLength);

    return ip | mask;
  }

  /**
   * get the ip addres integer from a string ip address
   * @param ip String
   * @return int
   */
  public static int ipInt(String ip) {
    int block1;
    int block2;
    int block3;
    int block4;

    try {
      int periodIndex = ip.indexOf('.');
      String blockString = ip.substring(0, periodIndex);
      block1 = Integer.parseInt(blockString);

      //split it up for 2^24 since it does the math wrong if you dont
      int mathPow = (int) Math.pow(2, 24);
      block1 *= mathPow;

      int oldPeriodIndex = periodIndex;

      periodIndex = ip.indexOf('.', periodIndex + 1);
      blockString = ip.substring(oldPeriodIndex + 1, periodIndex);
      block2 = Integer.parseInt(blockString);
      block2 *= Math.pow(2, 16);
      oldPeriodIndex = periodIndex;

      periodIndex = ip.indexOf('.', periodIndex + 1);
      blockString = ip.substring(oldPeriodIndex + 1, periodIndex);
      block3 = Integer.parseInt(blockString);
      block3 *= Math.pow(2, 8);

      blockString = ip.substring(periodIndex + 1, ip.length());
      block4 = Integer.parseInt(blockString);
    } catch (NumberFormatException nfe) {
      throw new RuntimeException("Could not parse the ipaddress: " + ip);
    }

    return block1 + block2 + block3 + block4;
  }

  /**
   * get the set of methods
   * @param theClass
   * @param methodName
   * @param superclassToStopAt
   * @param includeSuperclassToStopAt
   * @param includeStaticMethods
   * @param markerAnnotation
   * @param includeAnnotation
   * @param methodSet
   */
  public static void methodsByNameHelper(Class<?> theClass, String methodName, Class<?> superclassToStopAt,
      boolean includeSuperclassToStopAt,
      boolean includeStaticMethods, Class<? extends Annotation> markerAnnotation,
      boolean includeAnnotation, Set<Method> methodSet) {
    theClass = unenhanceClass(theClass);
    Method[] methods = theClass.getDeclaredMethods();
    if (length(methods) != 0) {
      for (Method method : methods) {
        // if not static, then continue
        if (!includeStaticMethods
            && Modifier.isStatic(method.getModifiers())) {
          continue;
        }
        // if checking for annotation
        if (markerAnnotation != null
            && (includeAnnotation != method
                .isAnnotationPresent(markerAnnotation))) {
          continue;
        }
        if (StringUtils.equals(methodName, method.getName())) {
          // go for it
          methodSet.add(method);
        }
      }
    }
    // see if done recursing (if superclassToStopAt is null, then stop at
    // Object
    if (theClass.equals(superclassToStopAt)
        || theClass.equals(Object.class)) {
      return;
    }
    Class superclass = theClass.getSuperclass();
    if (!includeSuperclassToStopAt && superclass.equals(superclassToStopAt)) {
      return;
    }
    // recurse
    methodsByNameHelper(superclass, methodName, superclassToStopAt,
        includeSuperclassToStopAt, includeStaticMethods,
        markerAnnotation, includeAnnotation, methodSet);

  }

  /**
   * call method with more params.  e.g. if you are only passing in the first 3 params, of a 6 param method...
   * @param instance
   * @param theType of object to call method on
   * @param methodName
   * @param params
   * @return the result of the method
   */
  public static Object callMethodWithMoreParams(Object instance, Class<?> theType, String methodName, Object[] params) {
    Method method = methodByName(theType, methodName, Object.class, false, instance == null ? true : false, true);

    int paramsSize = length(params);

    Class<?>[] methodParamTypes = method.getParameterTypes();

    int methodParamsSize = length(methodParamTypes);
    if (methodParamsSize < paramsSize) {
      throw new RuntimeException("Problem marshaling between Grouper versions... why is method params "
          + methodParamsSize + " less than args? " + paramsSize + " for method: " + method);
    }

    //lets see if the params match up, as many as there are
    for (int i=0;i<paramsSize;i++) {
      Class<?> methodParamClass = methodParamTypes[i];

      //make sure assignable
      if (methodParamTypes[i].isPrimitive() && params[i] == null) {
        throw new RuntimeException("Trying to call method: " + methodName + " on class: " + (instance == null ? null : instance.getClass())
            + " and arg index: " + i + " is null: but should be a primitive: " + methodParamTypes[i].getName());
      }

      if (params[i] != null && !(methodParamTypes[i].isAssignableFrom(params[i].getClass()))) {
        throw new RuntimeException("Trying to call method: " + methodName + " on class: " + (instance == null ? null : instance.getClass())
            + " and arg index: " + i + " is of type: " + methodParamClass + ", but trying to pass: " + params[i].getClass());
      }

    }

    Object[] methodArgs = new Object[methodParamsSize];

    //copy the args, the rest are null
    if (paramsSize > 0) {
      System.arraycopy(params, 0, methodArgs, 0, params.length);

    }

    //we are all good, just pass null for the extra methods
    try {
      return method.invoke(instance, methodArgs);
    } catch (Exception e) {
      throw new RuntimeException("Trying to call method: " + methodName + " on class: " + (instance == null ? null : instance.getClass()), e);
    }
  }

  /**
   * convert an object from one version to another
   * @param input input object
   * @param newPackage is the package where the other version of things are
   * @return the object in the new version or null if input null or new version not found
   */
  public static Object changeToVersion(Object input, String newPackage) {
    return changeToVersionHelper(input, newPackage, 100);
  }

  /**
   * convert an object from one version to another
   * @param input input object
   * @param newPackage is the package where the other version of things are
   * @param timeToLive avoid circular references
   * @return the object in the new version or null if input null or new version not found
   */
  public static Object changeToVersionHelper(Object input, String newPackage, int timeToLive) {


    if (input == null) {
      return null;
    }

    //if we are a string, or stringbuilder or whatever, just return it
    if (!input.getClass().isArray() && StringUtils.equals("java.lang", input.getClass().getPackage().getName())) {
      //lets clone, not sure why...
      if (input instanceof StringBuilder) {
        return new StringBuilder((StringBuilder)input);
      }
      return input;
    }

    //lets get the input class
    Class inputClass = input.getClass();

    int interestingLogFields = 0;

    //if we are an array of strings, clone and return it
    int inputArrayLength = inputClass.isArray() ? length(input) : -1;
    if (inputClass.isArray() && String.class.equals(inputClass.getComponentType())) {
      //lets clone
      String[] result = new String[inputArrayLength];
      System.arraycopy(input, 0, result, 0, result.length);
      return result;
    }

    //why would be have a java lang array at this point?
    if (input.getClass().getName().startsWith("java.lang") && input.getClass().isArray()) {
      throw new RuntimeException("Not expecting class: " + input.getClass());
    }

    StringBuilder logMessage = LOG.isDebugEnabled() ? new StringBuilder() : null;

    if (logMessage != null) {
      logMessage.append("class: ").append(inputClass.getSimpleName()).append(", ");
    }

    if (timeToLive-- < 0) {
      throw new RuntimeException("Circular reference!");
    }

    //new class
    try {

      Object result = null;

      Class<?> outputClass = null;
      String outputClassName = newPackage + "." + (inputClass.isArray() ?
          inputClass.getComponentType().getSimpleName() : inputClass.getSimpleName());
      try {
        outputClass = forName(outputClassName);
      } catch (RuntimeException re) {
        if (re.getCause() instanceof ClassNotFoundException) {
          if (logMessage != null) {
            logMessage.append("output classNotFound: ").append(outputClassName);
            LOG.debug(logMessage.toString());
          }
          return null;
        }
        //let this be handled below
        throw re;
      }



      //if we are an array of objects, do that
      if (inputClass.isArray()) {
        Object array = Array.newInstance(outputClass, inputArrayLength);
        for (int i=0;i<inputArrayLength;i++) {

          Object inputElement = Array.get(input, i);
          Object outputElement = changeToVersionHelper(inputElement, newPackage, timeToLive);
          Array.set(array, i, outputElement);

        }
        return array;
      }


      //get instance
      result = newInstance(outputClass);

      //get all fields in the input
      Set<Field> inputFields = fields(inputClass, Object.class, null, false, false, false, null, false);
      Set<Field> outputFields = fields(outputClass, Object.class, null, false, false, false, null, false);

      Map<String, Field> inputFieldMap = new HashMap<String, Field>();

      for (Field field : nonNull(inputFields)) {
        inputFieldMap.put(field.getName(), field);
      }

      //see which ones match
      for (Field outputField : nonNull(outputFields)) {

        Field inputField = inputFieldMap.get(outputField.getName());

        if (inputField == null) {
          if (logMessage != null) {
            interestingLogFields++;
            logMessage.append("field not found input: ").append(outputField.getName()).append(", ");
          }
          continue;
        }
        //take it out of the map so we know which ones are left
        inputFieldMap.remove(inputField.getName());

        Object inputFieldObject = fieldValue(inputField, input);

        //lets convert that field
        Object outputFieldObject = changeToVersionHelper(inputFieldObject, newPackage, timeToLive);

        //this is ok
        if (outputFieldObject == null) {
          continue;
        }

        try {
          assignField(outputField, result, outputFieldObject, true, false);
        } catch (RuntimeException re) {
          if (logMessage != null) {
            logMessage.append("problem with field: ").append(inputField.getName()).append(", ").append(ExceptionUtils.getStackTrace(re));
            interestingLogFields++;
          }
        }
      }
      
      if (result instanceof ChangeToVersionCustomizable) {
        ((ChangeToVersionCustomizable)result).customizeChangeToVersion(input);
      }
      if (input instanceof ChangeToVersionCustomizable) {
        ((ChangeToVersionCustomizable)input).customizeChangeFromVersion(result);
      }
      
      if (logMessage != null) {
        for (String inputFieldName : nonNull(inputFieldMap.keySet())) {
          logMessage.append("field not found output: ").append(inputFieldName).append(", ");
          interestingLogFields++;
        }

        if (interestingLogFields > 0) {
          LOG.debug(logMessage.toString());
        }
      }

      return result;
    } catch (RuntimeException re) {
      if (logMessage != null) {
        logMessage.append("Problem with class: ").append(re.getClass()).append(", ").append(re.getMessage());
        LOG.debug(logMessage.toString(), re);
      }
      throw re;
    }

  }

  /**
   *
   */
  public static final String JAVA_IO_TMPDIR;

  /** original tmp dir; needs to be set in an initializer to ensure logger is set first */
  private static final String ORIGINAL_TMP_DIR;

  /** log it once */
  private static boolean loggedTempDir = false;

  /**
   * return the temp dir, either what is in the java env var, or something in the grouper conf
   * @return the temp dir
   */
  public static String tmpDir() {
    return tmpDir(false);
  }

  /**
   * return the temp dir, either what is in the java env var, or something in the grouper conf
   * @param appendSlashIfNotThere add a slash to end if not there already
   * @return the temp dir
   */
  public static String tmpDir(boolean appendSlashIfNotThere) {

    String tmpDir = null;

    tmpDir = GrouperConfig.retrieveConfig().propertyValueString("grouper.tmp.dir");
    if (isBlank(tmpDir)) {
      tmpDir = ORIGINAL_TMP_DIR;
      if (isBlank(tmpDir)) {
        //logger might not be set, lets SOP this too...
        System.out.println("Error: Cant find tmpDir.  You should set grouper.tmp.dir in the grouper.properties!");
        LOG.fatal("Error: Cant find tmpDir.  You should set grouper.tmp.dir in the grouper.properties!");
      }
    }
    if (!isBlank(tmpDir)) {
      if (!loggedTempDir) {
        loggedTempDir = true;
        LOG.info("Tmp dir is set to: '" + tmpDir + "'");
      }
      if (appendSlashIfNotThere) {
        tmpDir = StringUtils.trimToEmpty(tmpDir);
        if (!tmpDir.endsWith("\\") && !tmpDir.endsWith("/")) {
          tmpDir += File.separator;
        }
      }
    }
    return tmpDir;
  }

  /**
   * null safe convert collection to list
   * @param <T>
   * @param collection
   * @return the list
   */
  public static <T> List<T> listFromCollection(Collection<T> collection) {
    return collection == null ? null : new ArrayList<T>(collection);
  }

  /**
   * threadpool
   */
  private static ExecutorService executorService = null;

  /**
   * might want to use GrouperCallable with this.
   * Lazy-initialized so that config properties are available.
   * Bounded thread pool with bounded queue and CallerRunsPolicy for backpressure.
   * Up to maxThreads run concurrently, up to queueSize tasks are queued,
   * and if the queue is full the calling thread runs the task itself.
   * Idle threads are terminated after keepAliveSeconds.
   * Configurable via grouper.properties:
   *   grouper.executorService.maxThreads (default 100)
   *   grouper.executorService.keepAliveSeconds (default 60)
   *   grouper.executorService.queueSize (default 10000)
   * @return executor service
   */
  public static ExecutorService retrieveExecutorService() {
    if (executorService == null) {
      synchronized (GrouperUtil.class) {
        if (executorService == null) {
          int maxThreads = 100;
          int keepAliveSeconds = 60;
          int queueSize = 10000;
          try {
            maxThreads = GrouperConfig.retrieveConfig().propertyValueInt("grouper.executorService.maxThreads", 100);
            keepAliveSeconds = GrouperConfig.retrieveConfig().propertyValueInt("grouper.executorService.keepAliveSeconds", 60);
            queueSize = GrouperConfig.retrieveConfig().propertyValueInt("grouper.executorService.queueSize", 10000);
          } catch (Exception e) {
            // config not available yet, use defaults
          }
          ThreadPoolExecutor threadPoolExecutor = new ThreadPoolExecutor(
              maxThreads, maxThreads, keepAliveSeconds, TimeUnit.SECONDS,
              new java.util.concurrent.LinkedBlockingQueue<Runnable>(queueSize),
              new DaemonThreadFactory(),
              new ThreadPoolExecutor.CallerRunsPolicy());
          threadPoolExecutor.allowCoreThreadTimeOut(true);
          executorService = threadPoolExecutor;
        }
      }
    }
    return executorService;
  }

  /**
   * you should probably use the GrouperCallable method, not this one
   * @param executorService
   * @param callable
   * @return the future
   */
  public static <T> GrouperFuture<T> executorServiceSubmit(ExecutorService executorService, Callable<T> callable) {
    Future future = executorService.submit(callable);
    GrouperFuture grouperFuture = new GrouperFuture(future, callable);
    return grouperFuture;
  }
  
  /**
   * 
   * @param executorService
   * @param callable
   * @param willRetry 
   * @return the future
   */
  public static GrouperFuture executorServiceSubmit(ExecutorService executorService, GrouperCallable callable, boolean willRetry) {
    callable.setWillRetry(willRetry);
    Future future = executorService.submit(callable);
    GrouperFuture grouperFuture = new GrouperFuture(future, callable);
    return grouperFuture;
  }
  
  /**
   * 
   * @param executorService if null just run it in this thread
   * @param callable
   * @param willRetry 
   * @return the future
   */
  public static void executorServiceSubmit(ExecutorService executorService, List<GrouperCallable<Void>> callables) {
    if (executorService == null || GrouperUtil.length(callables) <= 1) {
      for (GrouperCallable grouperCallable : GrouperUtil.nonNull(callables)) {
        grouperCallable.callLogic();
      }
      return;
    }
    List<GrouperFuture> grouperFutures = new ArrayList<GrouperFuture>();
    for (GrouperCallable grouperCallable : GrouperUtil.nonNull(callables)) {
      Future future = executorService.submit(grouperCallable);
      GrouperFuture grouperFuture = new GrouperFuture(future, grouperCallable);
      grouperFutures.add(grouperFuture);
    }
    GrouperFuture.waitForJob(grouperFutures, 0, null);
  }
  
  /**
   * concat two strings
   * @param a
   * @param b
   * @return the concatted string
   */
  public static String concat(String a, String b) {
    return a+b;
  }
  
  /**
   * concat strings
   * @param a
   * @param b
   * @param c
   * @return the concatted string
   */
  public static String concat(String a, String b, String c) {
    return a+b+c;
  }
  
  /**
   * concat strings
   * @param a
   * @param b
   * @param c
   * @param d
   * @return the concatted string
   */
  public static String concat(String a, String b, String c, String d) {
    return a+b+c+d;
  }
  
  /**
   * concat strings
   * @param a
   * @param b
   * @param c
   * @param d
   * @return the concatted string
   */
  public static String concat(String a, String b, String c, String d, String e) {
    return a+b+c+d+e;
  }

  /**
   * get a couple of lines of stack
   * @return the couple of lines of stack
   */
  public static String stack() {
    return stack(new Exception());
  }

  /**
   * get a short stack trace from a throwable, only edu.internet2 lines
   * @param throwable
   * @return the couple of lines of stack
   */
  public static String stack(Throwable throwable) {
    //get the stack
    String stack = getFullStackTrace(throwable);
    //split into an array of strings (on newline)
    String[] stackLines = splitTrim(stack, "\n");

    StringBuffer result = new StringBuffer();

    for (int i=0;i<stackLines.length;i++) {
      String current = stackLines[i];
      if (current.startsWith("at edu.internet2") && !current.startsWith("at edu.internet2.middleware.grouper.util.GrouperUtil.stack(")) {
        if (result.length() > 0) {
          result.append(", ");
        }
        result.append(extractFileLine(current));
      }
    }
    return result.toString();
  }
  
  
  /**
   * pattern to get the file, method, and line number:
   * ^.*    beginning
   * \\.    dot
   * (.+) method
   * \\(    open paren
   * (.+)   file name
   * :      colon
   * (\\d+) line number
   * \\)    close paren
   * .*$      end
   */
  private static Pattern extractFileLinePattern = Pattern.compile("^.*\\.(.+)\\((.+):(\\d+)\\).*$"); 
  
  /**
   * get the good part out of the full line (or just return it if the parsing doesnt work)
   * @param fullLine
   * @return the file, method, line
   */
  private static String extractFileLine(String fullLine) {
    Matcher matchResult = extractFileLinePattern.matcher(fullLine);

    if (matchResult.find()) {
      String method = matchResult.group(1);
      String file = matchResult.group(2);
      if (file.endsWith(".java")) {
        file = file.substring(0, file.length() - ".java".length());
      }
      String line = matchResult.group(3);
      return file + "." + method + "() line " + line;
    }
    return fullLine;
  }

  /**
   * based on some ids, sort a set of grouper objects by that
   * @param <T>
   * @param ids
   * @param grouperObjects
   * @return the set of grouper objects
   */
  public static <T extends GrouperId> Set<T> sortByIds(Collection<String> ids, Collection<T> grouperObjects) {

    //if null, do nothing
    if (grouperObjects == null) {
      return null;
    }
    Set<T> result = new LinkedHashSet<T>();
    
    //if empty, we done
    if (grouperObjects.size() > 0) {
      
      //make a map of objects
      Map<String, T> lookupMap = new HashMap<String, T>();
      
      for (T grouperObject : grouperObjects) {
        lookupMap.put(grouperObject.getId(), grouperObject);
      }
      
      //loop through the ids, and put the objects in the result
      //keep track of ids we have used
      Set<String> idsWeHaveUsed = new HashSet<String>();
      
      for (String id : ids) {
        T grouperObject = lookupMap.get(id);
        if (grouperObject != null) {
          result.add(grouperObject);

          idsWeHaveUsed.add(id);
          
        }
      }

      //this doesnt really make sense, but if there are any objects we havent used, put them in there
      for (T grouperObject : grouperObjects) {
        if (!idsWeHaveUsed.contains(grouperObject.getId())) {
          result.add(grouperObject);
        }
      }
      
    }
    
    return result;
  }
  
  /**
   * @return grouper home
   */
  public static String getGrouperHome() {
    return grouperHome;
  }
  
  /**
   * split a file on whitespace
   * @param fileContents
   * @return the list of file lines
   */
  public static List<String> splitFileLines(String fileContents) {
    fileContents = StringUtils.replace(fileContents, "\r\n", "\n");
    fileContents = StringUtils.replace(fileContents, "\r", "\n");
    // keep whitespace in there...
    String[] resultArray = StringUtils.splitPreserveAllTokens(fileContents, '\n');
    List<String> result = GrouperUtil.toList(resultArray);
    return result;
  }
  
  /** array for converting HTML to string */
  public static final String[] HTML_REPLACE = new String[]{"&amp;","&lt;","&gt;","&#39;","&quot;"};

  /** array for converting HTML to string */
  public static final String[] HTML_REPLACE_NO_SINGLE = new String[]{"&amp;","&lt;","&gt;","&quot;"};

  /** array for converting HTML to string */
  private static final String[] HTML_SEARCH = new String[]{"&","<",">","'","\""};

  /** array for converting HTML to string */
  public static final String[] HTML_SEARCH_NO_SINGLE = new String[]{"&","<",">","\""};

  /**
   * Convert an XML string to HTML to display on the screen
   * 
   * @param input
   *          is the XML to convert
   * @param isEscape true to escape chars, false to unescape
   * 
   * @return the HTML converted string
   */
  public static String escapeHtml(String input, boolean isEscape) {
    return escapeHtml(input, isEscape, true);
  }

  /**
   * Convert an XML string to HTML to display on the screen
   * 
   * @param input
   *          is the XML to convert
   * @param isEscape true to escape chars, false to unescape
   * @param escapeSingleQuotes true to escape single quotes too
   * 
   * @return the HTML converted string
   */
  public static String escapeHtml(String input, boolean isEscape, boolean escapeSingleQuotes) {
    if (escapeSingleQuotes) {
      if (isEscape) {
        return GrouperUtil.replace(input, HTML_SEARCH, HTML_REPLACE);
      }
      return GrouperUtil.replace(input, HTML_REPLACE, HTML_SEARCH);
    }
    if (isEscape) {
      return GrouperUtil.replace(input, HTML_SEARCH_NO_SINGLE, HTML_REPLACE_NO_SINGLE);
    }
    return GrouperUtil.replace(input, HTML_REPLACE_NO_SINGLE, HTML_SEARCH_NO_SINGLE);
    
  }

  /**
   * list files recursively from parent, dont include 
   * @param parent
   * @return set of files wont return null
   */
  public static List<File> fileListRecursive(File parent) {
    List<File> results = new ArrayList<File>();
    fileListRecursiveHelper(parent, results);
    return results;
  }
  
  /**
   * helper to add child files to a parent (
   * @param parent
   * @param fileList
   */
  private static void fileListRecursiveHelper(File parent, List<File> fileList) {
    if (parent == null || !parent.exists() || !parent.isDirectory()) {
      return;
    }
    List<File> subFiles = nonNull(toList(parent.listFiles()));
    for (File subFile : subFiles) {
      if (subFile.isFile()) {
        fileList.add(subFile);
      }
      if (subFile.isDirectory()) {
        fileListRecursiveHelper(subFile, fileList);
      }
    }
  }
  
  /**
   * list dirs recursively from parent, dont include 
   * @param parent
   * @return set of files wont return null
   */
  public static List<File> fileListRecursiveDirs(File parent) {
    List<File> results = new ArrayList<File>();
    fileListRecursiveDirsHelper(parent, results);
    return results;
  }
  
  /**
   * helper to add child dirs to a parent (
   * @param parent
   * @param fileList
   */
  private static void fileListRecursiveDirsHelper(File parent, List<File> fileList) {
    if (parent == null || !parent.exists() || !parent.isDirectory()) {
      return;
    }
    List<File> subFiles = nonNull(toList(parent.listFiles()));
    for (File subFile : subFiles) {
      if (subFile.isDirectory()) {
        fileList.add(subFile);
        fileListRecursiveDirsHelper(subFile, fileList);
      }
    }
  }
  
  /**
   * get the relative paths of descendant files
   * @param parentDir
   * @return the relative paths of files underneath, dont start with slash
   */
  public static Set<String> fileDescendantDirsRelativePaths(File parentDir) {
    Set<String> result = new LinkedHashSet<String>();
    List<File> descendants = fileListRecursiveDirs(parentDir);
    for (File file : nonNull(descendants)) {
      String descendantPath = file.getAbsolutePath();
      String parentPath = parentDir.getAbsolutePath();
      if (!descendantPath.startsWith(parentPath)) {
        throw new RuntimeException("Why doesnt descendantPath '" + descendantPath + "' start with parent path '" + parentPath + "'?");
      }
      descendantPath = descendantPath.substring(parentPath.length());
      if (descendantPath.startsWith("/") || descendantPath.startsWith("\\")) {
        descendantPath = descendantPath.substring(1);
      }
      result.add(descendantPath);
    }
    return result;
  }

  /**
   * get the relative paths of descendant files
   * @param parentDir
   * @return the relative paths of files underneath, dont start with slash
   */
  public static Set<String> fileDescendantRelativePaths(File parentDir) {
    Set<String> result = new LinkedHashSet<String>();
    List<File> descendants = fileListRecursive(parentDir);
    for (File file : nonNull(descendants)) {
      String descendantPath = file.getAbsolutePath();
      String parentPath = parentDir.getAbsolutePath();
      if (!descendantPath.startsWith(parentPath)) {
        throw new RuntimeException("Why doesnt descendantPath '" + descendantPath + "' start with parent path '" + parentPath + "'?");
      }
      descendantPath = descendantPath.substring(parentPath.length());
      if (descendantPath.startsWith("/") || descendantPath.startsWith("\\")) {
        descendantPath = descendantPath.substring(1);
      }
      result.add(descendantPath);
    }
    return result;
  }

  /**
   * in a map get a value if there and increment or set a value
   * @param map
   * @param key
   * @param numberToAdd long
   */
  public static void mapAddValue(Map<String, Object> map, String key, long numberToAdd) {
    if (map == null) {
      return;
    }
    // lock the map, not the GrouperUtil class (this used to be static synchronized).  A class lock is shared by
    // every caller in the JVM and deadlocks with a caller that already holds the map's lock, e.g. a
    // Collections.synchronizedMap, whose own methods lock the map itself.  Locking the map keeps the get and put
    // together and only ever takes that one lock
    synchronized (map) {
      Object currentValue = map.get(key);
      if (currentValue == null) {
        currentValue = 0L;
      }
      long newValue = GrouperUtil.longValue(currentValue) + numberToAdd;
      map.put(key, newValue);
    }
  }

  /**
   * in a map get a value if there and increment or set a value
   * @param map
   * @param key
   * @param numberToAdd long
   */
  public static long mapAddValueObjectKey(Map<Object, Object> map, Object key, long numberToAdd) {
    if (map == null) {
      return -1;
    }
    // lock the map, not the GrouperUtil class (this used to be static synchronized).  A class lock is shared by
    // every caller in the JVM and deadlocks with a caller that already holds the map's lock, e.g. a
    // Collections.synchronizedMap, whose own methods lock the map itself.  Locking the map keeps the get and put
    // together and only ever takes that one lock
    synchronized (map) {
      Object currentValue = map.get(key);
      if (currentValue == null) {
        currentValue = 0L;
      }
      long newValue = GrouperUtil.longValue(currentValue) + numberToAdd;
      map.put(key, newValue);
      return newValue;
    }
  }

  /**
   * in a map get a value if there and increment or set a value
   * @param map
   * @param key
   * @param numberToAdd int
   */
  public static void mapAddValue(Map<String, Object> map, String key, int numberToAdd) {
    if (map == null) {
      return;
    }
    // lock the map, not the GrouperUtil class (this used to be static synchronized).  A class lock is shared by
    // every caller in the JVM and deadlocks with a caller that already holds the map's lock, e.g. a
    // Collections.synchronizedMap, whose own methods lock the map itself.  Locking the map keeps the get and put
    // together and only ever takes that one lock
    synchronized (map) {
      Object currentValue = map.get(key);
      if (currentValue == null) {
        currentValue = 0;
      }
      int newValue = GrouperUtil.intValue(currentValue) + numberToAdd;
      map.put(key, newValue);
    }
  }

  /**
   * in a map get a value if there and increment or set a value
   * @param map
   * @param key
   * @param numberToAdd int
   * @return new count
   */
  public static int mapAddValueObjectKey(Map<Object, Object> map, Object key, int numberToAdd) {
    if (map == null) {
      return -1;
    }
    // lock the map, not the GrouperUtil class (this used to be static synchronized).  A class lock is shared by
    // every caller in the JVM and deadlocks with a caller that already holds the map's lock, e.g. a
    // Collections.synchronizedMap, whose own methods lock the map itself.  Locking the map keeps the get and put
    // together and only ever takes that one lock
    synchronized (map) {
      Object currentValue = map.get(key);
      if (currentValue == null) {
        currentValue = 0;
      }
      int newValue = GrouperUtil.intValue(currentValue) + numberToAdd;
      map.put(key, newValue);
      return newValue;
    }
  }

  /**
   * substitute an EL for objects
   * @param stringToParse
   * @param variableMap
   * @param allowStaticClasses if true allow static classes not registered with context
   * @param silent if silent mode, swallow exceptions (warn), and dont warn when variable not found
   * @param lenient false if undefined variables should throw an exception.  if lenient is true (default)
   * then undefined variables are null
   * @return the object
   */
  @SuppressWarnings("unchecked")
  public static String substituteExpressionLanguageTemplate(String script,
      Map<String, Object> variableMap, boolean allowStaticClasses, boolean silent, boolean lenient) {
    variableMap = nonNull(variableMap);
    substituteExpressionInit3();
    
    if (isBlank(script)) {
      return null;
    }

    // TODO replace when we upgrade jexl templates to allow multiple newline
    //  Caused by: java.lang.StringIndexOutOfBoundsException: String index out of range: 0
    //  at java.lang.String.charAt(String.java:658)
    //  at org.apache.commons.jexl2.UnifiedJEXL.startsWith(UnifiedJEXL.java:1350)
    //  at org.apache.commons.jexl2.UnifiedJEXL.readTemplate(UnifiedJEXL.java:1413)
    //  at org.apache.commons.jexl2.UnifiedJEXL$Template.<init>(UnifiedJEXL.java:1083)
    //  at org.apache.commons.jexl2.UnifiedJEXL.createTemplate(UnifiedJEXL.java:1462)
    //  at edu.internet2.middleware.grouper.util.GrouperUtil.substituteExpressionLanguageTemplate(GrouperUtil.java:13059)
//    while (script.contains("\n\n")) {
//      script = replace(script, "\n\n", "\n");
//    }

    String overallResult = null;
    Exception exception = null;
    try {
      org.apache.commons.jexl3.JexlContext jc = allowStaticClasses ? new GrouperMapContext3() : new org.apache.commons.jexl3.MapContext();
  
      int index = 0;
  
      for (String key: variableMap.keySet()) {
        jc.set(key, variableMap.get(key));
      }
  
      //allow utility methods
      if (!variableMap.containsKey("grouperUtil")) {
        jc.set("grouperUtil", new GrouperUtil());
      }
      //if you add another one here, add it in the logs below

      script = script.trim();

      // SECURITY: allowStaticClasses=false (rules, send-email, limits ...) runs sandboxed, see GrouperJexlSandbox
      org.apache.commons.jexl3.JexlEngine jexl = (allowStaticClasses ? jexlEngines3.get(new MultiKey(silent, lenient)) : GrouperJexlSandbox.sandboxedJexl3Engine(silent, lenient));
      JxltEngine jxlt = jexl.createJxltEngine();
      Template theTemplate = jxlt.createTemplate(script);
      
      Writer writer = new StringWriter();
  
      String result = null;

      //this is the result of the evaluation
      try {
        theTemplate.evaluate(jc, writer);
        
        result = writer.toString();
      } catch (JexlException je) {
        //exception-scrape to see if missing variable
        if (!lenient && StringUtils.trimToEmpty(je.getMessage()).contains("undefined variable")) {
          //clean up the message a little bit
          // e.g. edu.internet2.middleware.grouper.util.GrouperUtil.substituteExpressionLanguage@8846![0,6]: 'amount < 50000 && amount2 < 23;' undefined variable amount
          String message = je.getMessage();
          //Pattern exceptionPattern = Pattern.compile("^" + GrouperUtil.class.getName() + "\\.substituteExpressionLanguage.*?]: '(.*)");
          Pattern exceptionPattern = Pattern.compile("^.*undefined variable (.*)");
          Matcher exceptionMatcher = exceptionPattern.matcher(message);
          if (exceptionMatcher.matches()) {
            //message = "'" + exceptionMatcher.group(1);
            message = "variable '" + exceptionMatcher.group(1) + "' is not defined in script: '" + script + "'";
          }
          throw new ExpressionLanguageMissingVariableException(message, je);
        }
        throw je;
      }
      // for some reason this adds newlines...  trim them
      return trim(result);
    } catch (HookVeto hv) {
      exception = hv;
      throw hv;
    } catch (Exception e) {
      exception = e;
      if (e instanceof ExpressionLanguageMissingVariableException) {
        throw (ExpressionLanguageMissingVariableException)e;
      }
      throw new RuntimeException("Error substituting string: '" + script + "', substituteVarNames: " + setToString(variableMap.keySet()), e);
    } finally {
      if (LOG.isDebugEnabled()) {
        Set<String> keysSet = new LinkedHashSet<String>(nonNull(variableMap).keySet());
        keysSet.add("grouperUtil");
        StringBuilder logMessage = new StringBuilder();
        logMessage.append("Subsituting EL: '").append(script).append("', and with env vars: ");
        String[] keys = keysSet.toArray(new String[]{});
        for (int i=0;i<keys.length;i++) {
          logMessage.append(keys[i]);
          if (i != keys.length-1) {
            logMessage.append(", ");
          }
        }
        logMessage.append(" with result: '" + overallResult + "'");
        if (exception != null) {
          if (exception instanceof HookVeto) {
            logMessage.append(", it was vetoed: " + exception);
          } else {
            logMessage.append(", and exception: " + exception + ", " + ExceptionUtils.getStackTrace(exception));
          }
        }
        // GRP-4622: do not log env vars in container since could be sensitive
        LOG.trace(logMessage.toString());
      }
    }
  }

  /**
   * create one set of jexlEngine instances (one per type of setting) so we can cache expressions
   */
  private final static Map<MultiKey, org.apache.commons.jexl3.JexlEngine> jexlEngines3 = new HashMap<MultiKey, org.apache.commons.jexl3.JexlEngine>();
  
  /**
   * if the jexl engine instances are all initialized completely
   */
  private static boolean jexlEnginesInitialized3 = false;

  private static void substituteExpressionInit() {
    if (!jexlEnginesInitialized) {
      synchronized (GrouperUtil.class) {
        if (!jexlEnginesInitialized) {
          
          int cacheSize = GrouperConfig.retrieveConfig().propertyValueInt("jexl.cacheSize");
          for (JexlEngine jexlEngine : jexlEngines.values()) {
            jexlEngine.setCache(cacheSize);
          }
          
          jexlEnginesInitialized = true;
        }
      }
    }
  }
  
  private static void substituteExpressionInit3() {
    if (!jexlEnginesInitialized3) {
      synchronized (GrouperUtil.class) {
        if (!jexlEnginesInitialized3) {
          
          int cacheSize = GrouperConfig.retrieveConfig().propertyValueInt("jexl.cacheSize");
          { 
            Boolean silent = true;
            Boolean lenient = true;
            final org.apache.commons.jexl3.JexlEngine jexlEngine = new JexlBuilder().silent(silent).strict(!lenient).cache(cacheSize).permissions(JexlPermissions.UNRESTRICTED).create();
            jexlEngines3.put(new MultiKey(silent, lenient), jexlEngine);
          }
          {
            Boolean silent = false;
            Boolean lenient = true;
            final org.apache.commons.jexl3.JexlEngine jexlEngine = new JexlBuilder().silent(silent).strict(!lenient).cache(cacheSize).permissions(JexlPermissions.UNRESTRICTED).create();
            jexlEngines3.put(new MultiKey(silent, lenient), jexlEngine);
          }
          {
            Boolean silent = true;
            Boolean lenient = false;
            final org.apache.commons.jexl3.JexlEngine jexlEngine = new JexlBuilder().silent(silent).strict(!lenient).cache(cacheSize).permissions(JexlPermissions.UNRESTRICTED).create();
            jexlEngines3.put(new MultiKey(silent, lenient), jexlEngine);
          }
          {
            Boolean silent = false;
            Boolean lenient = false;
            final org.apache.commons.jexl3.JexlEngine jexlEngine = new JexlBuilder().silent(silent).strict(!lenient).cache(cacheSize).permissions(JexlPermissions.UNRESTRICTED).create();
            jexlEngines3.put(new MultiKey(silent, lenient), jexlEngine);
          }
          
          jexlEnginesInitialized3 = true;
        }
      }
    }
  }

  /**
   * get out of GSH with return code
   * @param returnCode
   */
  public static void gshReturn(int returnCode) {
    GrouperGroovyRuntime grouperGroovyRuntime = GrouperGroovyRuntime.retrieveGrouperGroovyRuntime();
    if (grouperGroovyRuntime == null) {
      // if in grouper shell
      throw new ExitNotification(returnCode);
    }
    // if in groovy
    grouperGroovyRuntime.gshReturn(returnCode);
  }

  /**
   * get out of gsh with normal return code
   */
  public static void gshReturn() {
    gshReturn(0);
  }
  
  /**
   * Checks to see if a specific port is available.
   *
   * @param port the port to check for availability
   * @param ipAddress
   * @return true if available
   */
  public static boolean portAvailable(int port, String ipAddress) {

    ServerSocket ss = null;
    try {

      if (isBlank(ipAddress) || "0.0.0.0".equals(ipAddress)) {
        ss = new ServerSocket(port);
      } else {
        
        Pattern pattern = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)\\.(\\d+)");
        
        Matcher matcher = pattern.matcher(ipAddress);
        
        if (!matcher.matches()) {
          throw new RuntimeException("IP address not valid! '" + ipAddress + "'");
        }
        
        byte[] b = new byte[4];
        for (int i=0;i<4;i++) {
          int theInt = intValue(matcher.group(i+1));
          if (theInt > 255 || theInt < 0) {
            System.out.println("IP address part must be between 0 and 255: '" + theInt + "'");
          }
          b[i] = (byte)theInt;
        }

        //Returns an InetAddress object given the raw IP address .
        InetAddress inetAddress = InetAddress.getByAddress(b);
        
        ss = new ServerSocket(port, 50, inetAddress);
      }
      ss.setReuseAddress(true);
      return true;
    } catch (IOException e) {
    } finally {
      if (ss != null) {
        try {
          ss.close();
        } catch (IOException e) {
          /* should not be thrown */
        }
      }
    }

    return false;
  }

  /**
   * 
   * @param port
   * @param ipAddress
   * @param seconds
   * @param expectingListening
   * @return success
   */
  public static boolean portAvailableWait(int port, String ipAddress, int seconds, boolean expectingListening) {
    for (int i=0;i<60;i++) {
      GrouperUtil.sleep(1000);
      //check port
      boolean portAvailable = portAvailable(port, ipAddress);
      if (!expectingListening) {
        if (portAvailable) {
          return true;
        }
      } else {
        if (!portAvailable) {
          return true;
        }
      }
    }
    return false;
  }
  
  /**
   * run a regex on a string and return first group or null if not matches.  regex must have group in it
   * regexGroup("^fr(u)it$", "fruit") will return "u"
   * @param regex
   * @param input
   * @return the group
   */
  public static String regexGroup(String regex, String input) {
    Pattern pattern = Pattern.compile(regex);
    Matcher matcher = pattern.matcher(input);
    if (!matcher.matches()) {
      return null;
    }
    return matcher.group(1);
  }
  
  /**
   * see if we are running on windows
   * @return true if windows
   */
  public static boolean isWindows() {
    return GrouperClientUtils.isWindows();
  }  

  /**
   * truncate an exception stack to be less than 3.5k
   * @return the stack
   * @param exception the stack
   */
  public static String exceptionTruncate(String exception) {
    if (StringUtils.length(exception) < 3500) {
      return exception;
    }
    String exceptionWithoutPackages = exceptionWithoutPackages(exception);
    if (StringUtils.length(exceptionWithoutPackages) < 3500) {
      return exceptionWithoutPackages;
    }
    return exceptionWithoutPackages;
  }

  /**
   *  at edu.provisioning.GrouperProvisioningLogicIncremental.retrieveIncrementalTargetData(GrouperProvisioningLogicIncremental.java:2508)
   * ^\s*at 
   * .+ package name
   * \.([^.]+\.[^.]+) dot Class dot Method
   * \(.*\.java:([0-9]+)\) match line number
   */
  private static Pattern exceptionClassMethodLine = Pattern.compile("^\\s*at .+\\.([^.]+\\.[^.]+)\\(.*\\.java:([0-9]+)\\)");
  
  /**
   * take out packages and whitespace from stack
   * @param exception
   * @return the new stack
   */
  public static String exceptionWithoutPackages(String exception) {
    if (exception == null) {
      return exception;
    }
    StringBuilder result = new StringBuilder();
    exception = whitespaceNormalizeNewLines(exception);
    String[] lines = splitTrim(exception, "\n");
    
    for (String line : lines) {
      Matcher matcher = exceptionClassMethodLine.matcher(line);
      if (!matcher.matches()) {
        result.append(line).append("\n");
        continue;
      }
      result.append(matcher.group(1)).append(".").append(matcher.group(2)).append("\n");
    }
    return result.toString().trim();
  }

  /**
   * take out packages and whitespace from stack
   * @param exception
   * @return the new stack
   */
  public static String exceptionWithoutDupes(String exception) {
    if (exception == null) {
      return exception;
    }
    StringBuilder result = new StringBuilder();
    exception = whitespaceNormalizeNewLines(exception);
    String[] lines = splitTrim(exception, "\n");
    Set<String> linesSeen = new HashSet<String>();
    for (String line : lines) {
      if (linesSeen.contains(line)) {
        continue;
      }
      linesSeen.add(line);
      result.append(line).append("\n");
    }
    return result.toString().trim();
  }

  /**
   * take out packages and whitespace from stack
   * @param exception
   * @return the new stack
   */
  public static String exceptionWithoutClasses(String exception) {
    if (exception == null) {
      return exception;
    }
    StringBuilder result = new StringBuilder();
    exception = whitespaceNormalizeNewLines(exception);
    String[] lines = splitTrim(exception, "\n");
    
    for (String line : lines) {
      Matcher matcher = exceptionClassMethodLine.matcher(line);
      if (!matcher.matches()) {
        result.append(line).append("\n");
        continue;
      }
      String className = prefixOrSuffix(matcher.group(1), ".", true);
      String methodName = prefixOrSuffix(matcher.group(1), ".", false);
      result.append(className.replaceAll("[a-z]", "")).append(".").append(methodName).append(".").append(matcher.group(2)).append("\n");
    }
    return result.toString().trim();
  }
  

  private static final int EXCEPTION_MAX_COLUMN_LENGTH = 3650;
  
  /**
   * take out packages and whitespace from stack
   * @param exception
   * @return the new stack
   */
  public static String exception4kZipBase64(String exception) {
    if (exception == null || exception.length() < EXCEPTION_MAX_COLUMN_LENGTH) {
      return exception;
    }
    String exceptionWithoutDupes = exceptionWithoutDupes(exception);
    if (exceptionWithoutDupes.length() < EXCEPTION_MAX_COLUMN_LENGTH) {
      return exceptionWithoutDupes;
    }
    String exceptionWithoutDupesOrPackages = exceptionWithoutPackages(exceptionWithoutDupes);
    if (exceptionWithoutDupesOrPackages.length() < EXCEPTION_MAX_COLUMN_LENGTH) {
      return exceptionWithoutDupesOrPackages;
    }
    String exceptionWithoutDupesOrClasses = exceptionWithoutClasses(exceptionWithoutDupes);
    if (exceptionWithoutDupesOrClasses.length() < EXCEPTION_MAX_COLUMN_LENGTH) {
      return exceptionWithoutDupesOrClasses;
    }
    // now we need to zip
    byte[] exceptionZip = zipGzipCompress(exceptionWithoutDupes);
    String exceptionZipBase64 = new String(Base64.encodeBase64(exceptionZip));
    if (exceptionZipBase64.length() <= EXCEPTION_MAX_COLUMN_LENGTH) {
      return "zipBase64__" + exceptionZipBase64 + "__endZipBase64";
    }
    
    exceptionZip = zipGzipCompress(exceptionWithoutDupesOrPackages);
    exceptionZipBase64 = new String(Base64.encodeBase64(exceptionZip));
    if (exceptionZipBase64.length() <= EXCEPTION_MAX_COLUMN_LENGTH) {
      return "zipBase64__" + exceptionZipBase64 + "__endZipBase64";
    }
    
    exceptionZip = zipGzipCompress(exceptionWithoutDupesOrClasses);
    exceptionZipBase64 = new String(Base64.encodeBase64(exceptionZip));
    if (exceptionZipBase64.length() <= EXCEPTION_MAX_COLUMN_LENGTH) {
      return "zipBase64__" + exceptionZipBase64 + "__endZipBase64";
    }
    
    // now we need to abbreviate
    for (int i=18;i>4;i--) {
      String exceptionTruncate = StringUtils.abbreviate(exceptionWithoutDupesOrClasses, i*1000);
      exceptionZip = zipGzipCompress(exceptionTruncate);
      exceptionZipBase64 = new String(Base64.encodeBase64(exceptionZip));
      if (exceptionZipBase64.length() <= EXCEPTION_MAX_COLUMN_LENGTH) {
        return "zipBase64__" + exceptionZipBase64 + "__endZipBase64";
      }
    }
    throw new RuntimeException("Shouldnt happen");
  }

  private static Pattern zipBase64pattern = Pattern.compile("zipBase64__(.*?)__endZipBase64");
  
  /**
   * if a string has zips and base 64s (e.g. for stack), then remove
   * @param zippedBase64Exception
   * @return
   */
  public static String zipUnBase64UnGzip(String zippedBase64Exception) {
    if (zippedBase64Exception == null) {
      return null;
    }
    if (!zippedBase64Exception.contains("zipBase64__")) {
      return zippedBase64Exception;
    }
    
    int index = 0;
    StringBuilder result = new StringBuilder();

    Matcher matcher = zipBase64pattern.matcher(zippedBase64Exception);
    //loop through and find each zip
    while (matcher.find()) {
      String startString = zippedBase64Exception.substring(index, matcher.start());
      result.append(startString);
      
      //here is the script inside the curlies
      String zip = matcher.group(1);

      //unbase64
      byte[] bytes = Base64.decodeBase64(zip);
      
      String unzip = zipGzipDecompress(bytes);

      result.append(unzip);
      
      index = matcher.end();
      
    }
      
    String endString = zippedBase64Exception.substring(index, zippedBase64Exception.length());
    result.append(endString);

    return result.toString();
  }
  
  public static byte[] zipGzipCompress(final String str) {
    if ((str == null) || (str.length() == 0)) {
      return null;
    }
    ByteArrayOutputStream obj = new ByteArrayOutputStream();
    GZIPOutputStream gzip = null;
    try {
      gzip = new GZIPOutputStream(obj);
      gzip.write(str.getBytes("UTF-8"));
      gzip.flush();
    } catch (IOException ioe) {
      throw new RuntimeException("Error zipping", ioe);
    } finally {
      closeQuietly(gzip);
    }
    return obj.toByteArray();
  }

  public static String zipGzipDecompress(final byte[] compressed) {
    final StringBuilder outStr = new StringBuilder();
    if ((compressed == null) || (compressed.length == 0)) {
      return "";
    }
    GZIPInputStream gis = null;
    BufferedReader bufferedReader = null;
    try {
      gis = new GZIPInputStream(new ByteArrayInputStream(compressed));
      bufferedReader = new BufferedReader(new InputStreamReader(gis, "UTF-8"));
  
      String line;
      while ((line = bufferedReader.readLine()) != null) {
        outStr.append(line).append("\n");
      }
      return outStr.toString().trim();
    } catch (IOException e) {
      throw new RuntimeException("Error unzipping", e);
    } finally {
      closeQuietly(bufferedReader);
    }
  }

  public static boolean zipGzipIsCompressed(final byte[] compressed) {
    return (compressed[0] == (byte) (GZIPInputStream.GZIP_MAGIC)) && (compressed[1] == (byte) (GZIPInputStream.GZIP_MAGIC >> 8));
  }

  /**
   * get a field as boolean and handle null
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the string
   */
  public static Boolean jsonJacksonGetBooleanFromJsonPointer(JsonNode jsonNode, String jsonPointer) {
    return jsonJacksonGetBooleanFromJsonPointer(jsonNode, jsonPointer, null);
  }

  /**
   * get a field as integer and handle null
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the string
   */
  public static Integer jsonJacksonGetIntegerFromJsonPointer(JsonNode jsonNode, String jsonPointer) {
    return jsonJacksonGetIntegerFromJsonPointer(jsonNode, jsonPointer, null);
  }

  /**
   * get a field as integer and handle null
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the string
   */
  public static Integer jsonJacksonGetIntegerFromJsonPointer(JsonNode jsonNode, String jsonPointer, Integer defaultInteger) {
    if (jsonNode != null) {
      JsonNode fieldNode = jsonNode.at(jsonPointer);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          if (defaultInteger != null) {
            return fieldNode.asInt(defaultInteger);
          }
          return fieldNode.asInt();
        }
      }
    }
    return defaultInteger;
  }

  /**
   * get a field as long and handle null
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the string
   */
  public static Long jsonJacksonGetLongFromJsonPointer(JsonNode jsonNode, String jsonPointer) {
    return jsonJacksonGetLongFromJsonPointer(jsonNode, jsonPointer, null);
  }

  /**
   * get a field as long and handle null
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the string
   */
  public static Long jsonJacksonGetLongFromJsonPointer(JsonNode jsonNode, String jsonPointer, Long defaultLong) {
    if (jsonNode != null) {
      JsonNode fieldNode = jsonNode.at(jsonPointer);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          if (defaultLong != null) {
            return fieldNode.asLong(defaultLong);
          }
          return fieldNode.asLong();
        }
      }
    }
    return defaultLong;
  }

  /**
   * get a field as node or array.  could return null if not there
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the node or array
   */
  public static JsonNode jsonJacksonGetNodeFromJsonPointer(JsonNode jsonNode, String jsonPointer) {
    
    if (jsonNode == null) {
      return null;
    }
    
    JsonNode fieldNode = jsonNode.at(jsonPointer);
    if (fieldNode == null || fieldNode instanceof NullNode) {
      return null;
    }
    return fieldNode;
    
  }

  /**
   * get a field as string and handle null
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the string
   */
  public static String jsonJacksonGetStringFromJsonPointer(JsonNode jsonNode, String jsonPointer) {
    return jsonJacksonGetStringFromJsonPointer(jsonNode, jsonPointer, null);
  }

  /**
   * get a field as string and handle null
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the string
   */
  public static String jsonJacksonGetStringFromJsonPointer(JsonNode jsonNode, String jsonPointer, String defaultString) {
    if (jsonNode != null) {
      JsonNode fieldNode = jsonNode.at(jsonPointer);
      if (fieldNode != null) {
        if (!(fieldNode instanceof NullNode)) {
          if (defaultString != null) {
            return fieldNode.asText(defaultString);
          }
          return fieldNode.asText();
        }
      }
    }
    return defaultString;
  }

  /**
   * get a field as string set.  could return null if not there
   * @param jsonNode
   * @param jsonPointer e.g. /a/b
   * @return the string
   */
  public static Set<String> jsonJacksonGetStringSetFromJsonPointer(JsonNode jsonNode, String jsonPointer) {
    Set<String> result = null;
    if (jsonNode != null) {
      ArrayNode fieldNode = (ArrayNode)jsonNode.at(jsonPointer);
      if (fieldNode != null) {
        result = new LinkedHashSet<String>();
        for (int i=0;i<fieldNode.size();i++) {
          JsonNode textNode = fieldNode.get(i);
          String textValue = textNode.asText();
          result.add(textValue);
        }
      }
    }
    return result;
  }

  /**
   * assertEquals("c.b.a", edu.internet2.middleware.grouper.util.GrouperUtil.stringFormatNameReverseReplaceTruncate("a:b:c", ".", -1));
   * assertEquals("c.b.", edu.internet2.middleware.grouper.util.GrouperUtil.stringFormatNameReverseReplaceTruncate("a:b:c", ".", 4));
   * @param string
   * @param string2
   * @param i
   * @return the new string
   */
  public static String stringFormatNameReverseReplaceTruncate(String name, String newSeparator, int maxLength) {
    
    if (name == null) {
      return null;
    }
    String newName = name;
    if (name.contains(":")) {
      String[] extensions = splitTrim(name, ":");
      StringBuilder newNameBuilder = new StringBuilder();
      
      for (int i=0;i<extensions.length;i++) {
        if (i>0) {
          newNameBuilder.append(newSeparator);
        }
        newNameBuilder.append(extensions[extensions.length - 1 - i]);
      }
      newName = newNameBuilder.toString();
    }
    if (maxLength >= 0 && newName.length() > maxLength) {
      newName = newName.substring(0, maxLength);
    }
    return newName;
  }

  public static void collectionRemoveNulls(Collection<?> input) {
    
    if (input == null) {
      return;
    }
    Iterator<?> iterator = input.iterator();
    while(iterator.hasNext()) {
      Object object = iterator.next();
      if (object == null) {
        iterator.remove();
      }
    }
  }
  
  /**
   * @param groups
   * @return true if membership adds/deletes in any of the given groups may propagate asynchronously to composites
   */
  public static boolean checkIfMembershipsMayPropagate(Set<Group> groups) {
    String synchronousCalculationGroupNameRegex = GrouperConfig.retrieveConfig().propertyValueString("composites.synchronousCalculationGroupNameRegex");
    for (Group group : groups) {
      boolean isSyncSynchronous = !StringUtils.isBlank(synchronousCalculationGroupNameRegex) && group.getName().matches(synchronousCalculationGroupNameRegex);
      if (!isSyncSynchronous && GrouperDAOFactory.getFactory().getComposite().findAsFactorOrHasMemberOfFactor(group.getId()).size() > 0) {
        return true;
      }
    }
    
    return false;
  }
  
  public static Set<String> setAppendStringToItems(Set<String> setOfStrings, String suffix) {
    Set<String> result = null;
    if (setOfStrings == null) {
      return result;
    }
    if (StringUtils.isEmpty(suffix)) {
      return setOfStrings;
    }
    if (setOfStrings instanceof TreeSet) {
      result = new TreeSet<>();
    } else if (setOfStrings instanceof LinkedHashSet) {
      result = new LinkedHashSet<>();
    }  else {
      result = new HashSet<>();
    }
    for (String eachString: setOfStrings) {
      result.add(eachString + suffix);
    }
    return result;
  }

  public static boolean containsConvertType(Collection set, Object value) {
    
    if (GrouperUtil.length(set) == 0) {
      return false;
    }
    
    Object first = set.iterator().next();
    if (first instanceof String) {
      value = stringValue(value);
    } else if (first instanceof Integer) {
      value = intValue(value);
    } else if (first instanceof Long) {
      value = longValue(value);
    } else if (first instanceof Float) {
      value = floatValue(value);
    } else if (first instanceof Double) {
      value = doubleValue(value);
    } 
    return set.contains(value);
  }

  /**
   * split by commas.  only keep specific attribute values.  if a regexAllowedChars is specified, then whitelist chars by regex.
   * character to replace (e.g. underscore), default is underscore.  if there isnt a value, dont put it in the list
   * @param input 
   * @param commaSeparatedAttributes 
   * @param regexAllowedChars 
   * @param replaceChar 
   * @return the list of attributes
   * 
   */
  public static List<String> splitTrimCommas(String input, String commaSeparatedAttributes, String regexAllowedChars, String replaceChar) {
  
    // uid=sw4p,ou=Account,dc=andrew,dc=cmu,dc=edu
  
    Set<String> attributeNames = GrouperUtil.splitTrimToSet(commaSeparatedAttributes, ",");
    
    List<String> results = new ArrayList<String>();
  
    if (!StringUtils.isBlank(input)) {
      
      Set<String> entries = GrouperUtil.nonNull(GrouperUtil.splitTrimToSet(input, ","));
      
      for (String entry : entries) {
        
        if (GrouperUtil.isBlank(entry)) {
          continue;
        }
                
        String name = GrouperUtil.prefixOrSuffix(entry, "=", true);
        
        if (!attributeNames.contains(name)) {
          continue;
        }
        
        String value = GrouperUtil.prefixOrSuffix(entry, "=", false);
        
        if (!StringUtils.isBlank(regexAllowedChars)) {
          
          StringBuilder valueBuilder = new StringBuilder();
          
          for (char curChar : value.toCharArray()) {
            
            if (!StringUtils.isBlank(regexAllowedChars)) {
              if (!characterMatchesRegex(curChar, regexAllowedChars)) {
                curChar = replaceChar.charAt(0);
              }
            }
  
            valueBuilder.append(curChar);
          }
         
          value = valueBuilder.toString();
        }
        
        results.add(value);
        
      }
  
    }
    
    return results;
  }

  /**
   * split by curly colons.  only keep specific attribute values.  if a regexAllowedChars is specified, then whitelist chars by regex.
   * character to replace (e.g. underscore), default is underscore.  if there isnt a value, dont put it in the list
   * @param input 
   * @param commaSeparatedAttributes 
   * @param regexAllowedChars 
   * @param replaceChar 
   * @return the list of attributes
   * 
   */
  public static List<String> splitTrimCurlyColons(String input, String commaSeparatedAttributes, String regexAllowedChars, String replaceChar) {
  
    // {jobCategory=Staff}:{campus=UM_ANN-ARBOR}:{deptId=316033}:{deptGroup=UM_HOSPITAL}:{deptDescription=MEDICAL SHORT STAY UNIT}:{deptGroupDescription=Univ Hospitals & Health Center}
    // :{deptVPArea=EXEC_VP_MED_AFF}:{jobcode=278040}:{jobFamily=31}:{emplStatus=A}:{regTemp=R}:{supervisorId=44272654}:{tenureStatus=NA}:{jobIndicator=P}
  
    Set<String> attributeNames = GrouperUtil.splitTrimToSet(commaSeparatedAttributes, ",");
    
    List<String> results = new ArrayList<String>();
  
    if (!StringUtils.isBlank(input)) {
      
      Set<String> entries = GrouperUtil.nonNull(GrouperUtil.splitTrimToSet(input, ":"));
      
      for (String entry : entries) {
        
        if (GrouperUtil.isBlank(entry)) {
          continue;
        }
        
        entry = GrouperUtil.stripStart(entry, "{");
        entry = GrouperUtil.stripSuffix(entry, "}");
        
        String name = GrouperUtil.prefixOrSuffix(entry, "=", true);
        
        if (!attributeNames.contains(name)) {
          continue;
        }
        
        String value = GrouperUtil.prefixOrSuffix(entry, "=", false);
        
        if (!StringUtils.isBlank(regexAllowedChars)) {
          
          StringBuilder valueBuilder = new StringBuilder();
          
          for (char curChar : value.toCharArray()) {
            
            if (!StringUtils.isBlank(regexAllowedChars)) {
              if (!characterMatchesRegex(curChar, regexAllowedChars)) {
                curChar = replaceChar.charAt(0);
              }
            }
  
            valueBuilder.append(curChar);
          }
         
          value = valueBuilder.toString();
        }
        
        results.add(value);
        
      }
  
    }
    
    return results;
  }

  /**
   * null safe to lower method
   * @param input
   * @return lower
   */
  public static String toLowerCase(String input) {
    return input == null ? null : input.toLowerCase();
  }

  /**
   * null safe to upper method
   * @param input
   * @return upper
   */
  public static String toUpperCase(String input) {
    return input == null ? null : input.toUpperCase();
  }

}
