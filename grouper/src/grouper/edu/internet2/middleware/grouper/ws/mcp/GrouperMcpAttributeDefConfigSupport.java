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
package edu.internet2.middleware.grouper.ws.mcp;

import java.util.Set;
import java.util.TreeSet;

import org.apache.commons.lang3.Strings;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.subject.Subject;

/**
 * what the attribute definition configuration tools share (GRP-7607): attribute_def_action,
 * attribute_def_scope and attribute_def_name_implication.
 *
 * <p>Each has a get action, which is a read, and actions which change the attribute definition,
 * which are writes.  A read needs the caller to see the attribute definition (ATTR_VIEW, or a
 * sysadmin or readonly sysadmin), like attribute_def_find.  A write needs ATTR_ADMIN, and the
 * attribute definition's folder must not be protected from MCP and must be in the OAuth readwrite
 * scope, like attribute_def_save.  A caller who cannot see the attribute definition is not told it
 * exists.</p>
 */
public class GrouperMcpAttributeDefConfigSupport {

  /** json mapper */
  static final ObjectMapper objectMapper = new ObjectMapper();

  /** the read action, the same in all three tools */
  static final String ACTION_GET = "get";

  /**
   * no instances
   */
  private GrouperMcpAttributeDefConfigSupport() {
  }

  /**
   * @param arguments tool arguments
   * @return true if the action is get, which is a read.  read the way execute reads it, so the
   * category and what runs cannot disagree
   */
  public static boolean isGet(JsonNode arguments) {
    return Strings.CS.equals(ACTION_GET, GrouperUtil.jsonJacksonGetString(arguments, "action"));
  }

  /**
   * @param attributeDef the attribute definition, found as root
   * @return error, or null if the caller may read its configuration
   */
  static String readError(AttributeDef attributeDef) {
    if (attributeDef == null) {
      return GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE;
    }
    GrouperSession grouperSession = GrouperSession.staticGrouperSession();
    Subject subject = grouperSession.getSubject();
    if (PrivilegeHelper.canAttrView(grouperSession, attributeDef, subject)
        || PrivilegeHelper.isWheelOrRootOrReadonlyRoot(subject)) {
      return null;
    }
    return GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE;
  }

  /**
   * @param authUser the caller
   * @param attributeDef the attribute definition, found as root
   * @param what what is being done, for the message
   * @return error, or null if the caller may change its configuration through MCP
   */
  static String writeError(GrouperMcpAuthUser authUser, AttributeDef attributeDef, String what) {
    String error = GrouperMcpResolvedTargetGate.checkAttributeDef(authUser, attributeDef);
    if (error == null) {
      error = GrouperMcpAttributeDefDelete.attrAdminError(attributeDef, what);
    }
    return error;
  }

  /**
   * @param node json to return
   * @return the MCP success result
   * @throws Exception if the json cannot be written
   */
  static ObjectNode successJson(JsonNode node) throws Exception {
    return successResult(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(node));
  }

  /**
   * @param text the text
   * @return the MCP success result
   */
  static ObjectNode successResult(String text) {
    return result(text, false);
  }

  /**
   * @param text the error
   * @return the MCP error result
   */
  static ObjectNode errorResult(String text) {
    return result(text, true);
  }

  /**
   * @param text the text
   * @param isError if an error
   * @return the MCP result in the standard content array format
   */
  private static ObjectNode result(String text, boolean isError) {
    ObjectNode result = objectMapper.createObjectNode();
    ArrayNode content = objectMapper.createArrayNode();
    ObjectNode textContent = objectMapper.createObjectNode();
    textContent.put("type", "text");
    textContent.put("text", text);
    content.add(textContent);
    result.set("content", content);
    result.put("isError", isError);
    return result;
  }

  /**
   * @param values strings
   * @return a sorted json array of them
   */
  static ArrayNode sortedArray(Iterable<String> values) {
    Set<String> sorted = new TreeSet<String>();
    if (values != null) {
      for (String value : values) {
        sorted.add(value);
      }
    }
    ArrayNode arrayNode = objectMapper.createArrayNode();
    for (String value : sorted) {
      arrayNode.add(value);
    }
    return arrayNode;
  }
}
