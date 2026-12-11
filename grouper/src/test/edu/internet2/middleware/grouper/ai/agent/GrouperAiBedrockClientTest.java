/**
 * @author mchyzer
 * $Id$
 */
package edu.internet2.middleware.grouper.ai.agent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import junit.framework.TestCase;
import junit.textui.TestRunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * the Amazon Bedrock request body, path and errors for Claude models.  no provider needed
 */
public class GrouperAiBedrockClientTest extends TestCase {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(GrouperAiBedrockClientTest.class);
  }

  /**
   * @param name
   */
  public GrouperAiBedrockClientTest(String name) {
    super(name);
  }

  /** for building JSON */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * @return one tool definition as the tool layer gives it
   */
  private static ArrayNode toolDefinitions() {
    ArrayNode result = objectMapper.createArrayNode();
    ObjectNode tool = result.addObject();
    tool.put("name", "group_find");
    tool.put("description", "find groups");
    tool.putObject("inputSchema").put("type", "object");
    return result;
  }

  /**
   * the Anthropic body, with the model out, the version in, no fallback, and the cache marker on the
   * last block.  bedrock turns are replayed verbatim, anthropic ones are rebuilt
   */
  public void testBuildRequestBody() {

    List<GrouperAiAgentMessage> messages = new ArrayList<GrouperAiAgentMessage>();
    messages.add(GrouperAiAgentMessage.user("find test"));

    // from this provider: replayed verbatim, thinking included
    List<GrouperAiAgentToolCall> toolCalls = new ArrayList<GrouperAiAgentToolCall>();
    toolCalls.add(new GrouperAiAgentToolCall("toolu_1", "group_find", "{\"name\":\"test\"}"));
    String raw = "[{\"type\":\"thinking\",\"thinking\":\"\",\"signature\":\"sig\"},"
        + "{\"type\":\"tool_use\",\"id\":\"toolu_1\",\"name\":\"group_find\",\"input\":{\"name\":\"test\"}}]";
    messages.add(GrouperAiAgentMessage.assistant(null, toolCalls, raw, GrouperAiBedrockClient.PROVIDER));

    List<GrouperAiAgentToolResult> toolResults = new ArrayList<GrouperAiAgentToolResult>();
    toolResults.add(new GrouperAiAgentToolResult("toolu_1", "group_find", "no such group", true));
    messages.add(GrouperAiAgentMessage.toolResults(toolResults));

    // from the Anthropic API directly: the thinking signature is not Bedrock's, so it is rebuilt
    List<GrouperAiAgentToolCall> otherToolCalls = new ArrayList<GrouperAiAgentToolCall>();
    otherToolCalls.add(new GrouperAiAgentToolCall("toolu_2", "group_find", "{\"name\":\"t\"}"));
    String otherRaw = "[{\"type\":\"thinking\",\"thinking\":\"hmm\",\"signature\":\"anthropicSig\"},"
        + "{\"type\":\"tool_use\",\"id\":\"toolu_2\",\"name\":\"group_find\",\"input\":{\"name\":\"t\"}}]";
    messages.add(GrouperAiAgentMessage.assistant("Trying again", otherToolCalls, otherRaw,
        GrouperAiAnthropicClient.PROVIDER));

    List<GrouperAiAgentToolResult> otherToolResults = new ArrayList<GrouperAiAgentToolResult>();
    otherToolResults.add(new GrouperAiAgentToolResult("toolu_2", "group_find", "found t", false));
    messages.add(GrouperAiAgentMessage.toolResults(otherToolResults));

    GrouperAiLlmRequest request = new GrouperAiLlmRequest("us.anthropic.claude-opus-5-5", "be helpful",
        messages, toolDefinitions(), 16000);

    ObjectNode body = GrouperAiBedrockClient.buildRequestBody(request);

    assertNull(body.get("model"));
    assertEquals(GrouperAiBedrockClient.BEDROCK_ANTHROPIC_VERSION, body.get("anthropic_version").asText());
    assertEquals(16000, body.get("max_tokens").asInt());
    assertNull(body.get("fallbacks"));
    assertNull(body.get("cache_control"));

    JsonNode system = body.get("system").get(0);
    assertEquals("be helpful", system.get("text").asText());
    assertEquals("ephemeral", system.path("cache_control").path("type").asText());

    assertEquals("group_find", body.get("tools").get(0).get("name").asText());

    JsonNode messagesNode = body.get("messages");
    assertEquals(5, messagesNode.size());

    // bedrock turn verbatim
    assertEquals("thinking", messagesNode.get(1).get("content").get(0).get("type").asText());
    assertEquals("sig", messagesNode.get(1).get("content").get(0).get("signature").asText());

    // only the last block of the last message carries the conversation cache marker
    assertNull(messagesNode.get(2).get("content").get(0).get("cache_control"));

    // anthropic turn rebuilt without its thinking
    JsonNode rebuilt = messagesNode.get(3).get("content");
    assertEquals("text", rebuilt.get(0).get("type").asText());
    assertEquals("Trying again", rebuilt.get(0).get("text").asText());
    assertEquals("tool_use", rebuilt.get(1).get("type").asText());
    assertFalse(rebuilt.toString(), rebuilt.toString().contains("anthropicSig"));

    JsonNode lastBlock = messagesNode.get(4).get("content").get(0);
    assertEquals("tool_result", lastBlock.get("type").asText());
    assertEquals("ephemeral", lastBlock.path("cache_control").path("type").asText());

    // a first question: the user text is marked
    List<GrouperAiAgentMessage> firstMessages = new ArrayList<GrouperAiAgentMessage>();
    firstMessages.add(GrouperAiAgentMessage.user("hello"));
    ObjectNode firstBody = GrouperAiBedrockClient.buildRequestBody(
        new GrouperAiLlmRequest("us.anthropic.claude-opus-5-5", "be helpful", firstMessages, null, 16000));
    assertEquals("ephemeral", firstBody.get("messages").get(0).get("content").get(0)
        .path("cache_control").path("type").asText());
  }

  /**
   * the model goes in the path, encoded
   */
  public void testInvokePath() {
    assertEquals("/model/us.anthropic.claude-opus-5-5/invoke",
        GrouperAiBedrockClient.invokePath("us.anthropic.claude-opus-5-5"));
    assertEquals("/model/us.anthropic.claude-3-7-sonnet-20250219-v1%3A0/invoke",
        GrouperAiBedrockClient.invokePath(" us.anthropic.claude-3-7-sonnet-20250219-v1:0 "));
    assertEquals("/model/a%2Fb/invoke", GrouperAiBedrockClient.invokePath("a/b"));
  }

  /**
   * the Anthropic response comes back as is, recorded as bedrock so it is replayed only to bedrock
   */
  public void testParseResponse() {

    // a response as Bedrock sent it for Claude Opus 5.5, signature shortened
    String responseBody = "{\"model\":\"claude-opus-5-5\",\"id\":\"msg_bdrk_1\",\"type\":\"message\","
        + "\"role\":\"assistant\",\"content\":[{\"type\":\"thinking\",\"thinking\":\"\",\"signature\":\"sig\"},"
        + "{\"type\":\"text\",\"text\":\"Hello from Claude\"}],\"container\":null,\"stop_reason\":\"end_turn\","
        + "\"stop_sequence\":null,\"stop_details\":null,\"usage\":{\"input_tokens\":24,"
        + "\"cache_creation_input_tokens\":0,\"cache_read_input_tokens\":0,\"output_tokens\":342,"
        + "\"output_tokens_details\":{\"thinking_tokens\":294},\"service_tier\":\"standard\"},"
        + "\"amazon-bedrock-guardrailAction\":\"NONE\"}";

    GrouperAiLlmResponse response = GrouperAiAnthropicClient.parseResponse(responseBody,
        GrouperAiBedrockClient.PROVIDER);

    assertEquals(GrouperAiLlmStopReason.endTurn, response.getStopReason());
    assertEquals("Hello from Claude", response.getAssistantMessage().getText());
    assertEquals(GrouperAiBedrockClient.PROVIDER, response.getAssistantMessage().getRawProvider());
    assertTrue(response.getAssistantMessage().getRawJson().contains("\"signature\":\"sig\""));
    assertEquals(24, response.getInputTokens());
    assertEquals(342, response.getOutputTokens());
  }

  /**
   * thinking goes, everything else stays
   */
  public void testStripReasoning() {
    GrouperAiBedrockClient client = new GrouperAiBedrockClient("test", 1000);
    String stripped = client.stripReasoningForEditedHistory(
        "[{\"type\":\"thinking\",\"thinking\":\"\",\"signature\":\"sig\"},{\"type\":\"text\",\"text\":\"Hi\"}]");
    assertFalse(stripped, stripped.contains("thinking"));
    assertTrue(stripped, stripped.contains("Hi"));
    assertNull(client.stripReasoningForEditedHistory("[{\"type\":\"thinking\",\"thinking\":\"\"}]"));
  }

  /**
   * Bedrock's error shape for a conversation too long for the model
   */
  public void testContextTooLong() {
    assertTrue(GrouperAiBedrockClient.isContextTooLong(400,
        "{\"message\":\"prompt is too long: 1000500 tokens > 1000000 maximum\"}"));
    assertTrue(GrouperAiBedrockClient.isContextTooLong(400,
        "{\"message\":\"Input is too long for requested model.\"}"));
    assertTrue(GrouperAiBedrockClient.isContextTooLong(400, "{\"Message\":\"input length and `max_tokens` "
        + "exceed context limit: 190000 + 16000 > 200000\"}"));
    assertTrue(GrouperAiBedrockClient.isContextTooLong(413, null));

    assertFalse(GrouperAiBedrockClient.isContextTooLong(400,
        "{\"message\":\"The provided model identifier is invalid.\"}"));
    assertFalse(GrouperAiBedrockClient.isContextTooLong(403,
        "{\"Message\":\"not authorized to perform: bedrock:CallWithBearerToken\"}"));
    assertFalse(GrouperAiBedrockClient.isContextTooLong(400, "not json"));
    assertFalse(GrouperAiBedrockClient.isContextTooLong(400, null));
  }

  /**
   * Bedrock's request id header is read by default
   */
  public void testRequestId() {
    List<String> defaultHeaderNames = GrouperUtil.splitTrimToList(
        GrouperAiLlmHttp.REQUEST_ID_HEADERS_DEFAULT, ",");
    Map<String, String> headers = new LinkedHashMap<String, String>();
    headers.put("X-Amzn-RequestId", "4a1b2c3d-0000-1111-2222-333344445555");
    assertEquals("4a1b2c3d-0000-1111-2222-333344445555",
        GrouperAiLlmHttp.requestId(headers, defaultHeaderNames));
  }

  /**
   * the provider setting makes a bedrock client
   */
  public void testProviderName() {
    assertEquals("bedrock", new GrouperAiBedrockClient("test", 1000).providerName());
  }
}
