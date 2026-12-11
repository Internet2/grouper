/**
 * @author mchyzer
 * $Id$
 */
package edu.internet2.middleware.grouper.ai.agent;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Claude models on Amazon Bedrock (POST /model/{modelId}/invoke on bedrock-runtime) over plain HTTP,
 * authenticated with a Bedrock API key sent as a bearer token.
 *
 * <p>Bedrock takes the Anthropic Messages body and returns the Anthropic response, so this reuses
 * {@link GrouperAiAnthropicClient} and only changes what Bedrock does differently:</p>
 * <ul>
 *   <li>the model goes in the URL, not in the body</li>
 *   <li>the API version goes in the body (anthropic_version), not in a header</li>
 *   <li>no server side fallback</li>
 *   <li>the conversation cache marker goes on the last block of the last message rather than at the
 *   top level of the request</li>
 * </ul>
 *
 * <p>the provider is recorded as bedrock rather than anthropic, so a turn from one is never
 * replayed with its thinking to the other: the thinking signatures are not shared.</p>
 *
 * <p>the role or user behind the API key needs bedrock:InvokeModel on the model (and on the
 * inference profile, e.g. us.anthropic.claude-...) and bedrock:CallWithBearerToken.</p>
 */
public class GrouperAiBedrockClient implements GrouperAiLlmClient {

  /** the provider name recorded on assistant turns */
  public static final String PROVIDER = "bedrock";

  /** the API version Bedrock wants in the body for Anthropic models */
  static final String BEDROCK_ANTHROPIC_VERSION = "bedrock-2023-05-31";

  /** for reading JSON */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** the bearer token external system with the endpoint and key */
  private String externalSystemConfigId;

  /** how long to wait for the provider */
  private int timeoutMillis;

  /**
   * @param theExternalSystemConfigId the bearer token external system with the endpoint (e.g.
   * https://bedrock-runtime.us-east-1.amazonaws.com) and the Bedrock API key, sent as
   * Authorization: Bearer
   * @param theTimeoutMillis how long to wait for the provider
   */
  public GrouperAiBedrockClient(String theExternalSystemConfigId, int theTimeoutMillis) {
    this.externalSystemConfigId = theExternalSystemConfigId;
    this.timeoutMillis = theTimeoutMillis;
  }

  /**
   * @see GrouperAiLlmClient#providerName()
   */
  public String providerName() {
    return PROVIDER;
  }

  /**
   * @see GrouperAiLlmClient#send(GrouperAiLlmRequest)
   */
  public GrouperAiLlmResponse send(GrouperAiLlmRequest request) {

    ObjectNode body = buildRequestBody(request);

    GrouperAiLlmHttp.HttpResult httpResult = null;
    try {
      httpResult = GrouperAiLlmHttp.postJson(this.externalSystemConfigId, invokePath(request.getModel()),
          body.toString(), null, this.timeoutMillis);
    } catch (GrouperAiLlmHttpException httpException) {
      if (isContextTooLong(httpException.getResponseCode(), httpException.getResponseBody())) {
        throw new GrouperAiLlmContextTooLongException(httpException);
      }
      throw httpException;
    }

    GrouperAiLlmResponse response = null;
    try {
      response = GrouperAiAnthropicClient.parseResponse(httpResult.getBody(), PROVIDER);
    } catch (RuntimeException re) {
      throw GrouperAiLlmHttp.unreadableResponse(this.externalSystemConfigId, httpResult, re);
    }
    response.setProviderRequestId(httpResult.getRequestId());
    return response;
  }

  /**
   * the path after the endpoint, with the model id encoded, since an id can have a colon in it
   * (e.g. ...-v1:0)
   * @param model the model or inference profile id, e.g. us.anthropic.claude-opus-5-5
   * @return e.g. /model/us.anthropic.claude-opus-5-5/invoke
   */
  static String invokePath(String model) {
    try {
      return "/model/" + URLEncoder.encode(StringUtils.trimToEmpty(model), "UTF-8") + "/invoke";
    } catch (UnsupportedEncodingException uee) {
      throw new RuntimeException(uee);
    }
  }

  /**
   * the Anthropic body, changed for Bedrock
   * @param request what to send
   * @return the body
   */
  static ObjectNode buildRequestBody(GrouperAiLlmRequest request) {

    ObjectNode body = GrouperAiAnthropicClient.buildRequestBody(request, false, PROVIDER);

    // the model is in the URL
    body.remove("model");
    body.put("anthropic_version", BEDROCK_ANTHROPIC_VERSION);

    // the top level marker caches the conversation so far.  the same thing is done with an
    // explicit marker on the last block, which Bedrock documents for Claude models
    body.remove("cache_control");
    markLastBlockForCaching(body);

    return body;
  }

  /**
   * put a cache marker on the last block of the last message, so each step of the loop reads the
   * previous steps from the cache.  only a text or tool result block of a user message is marked:
   * the agent always sends a user message last, and an assistant turn's blocks are replayed exactly
   * as they came back
   * @param body the request body
   */
  private static void markLastBlockForCaching(ObjectNode body) {
    JsonNode messages = body.get("messages");
    if (messages == null || !messages.isArray() || messages.size() == 0) {
      return;
    }
    JsonNode lastMessage = messages.get(messages.size() - 1);
    if (!StringUtils.equals("user", lastMessage.path("role").asText())) {
      return;
    }
    JsonNode content = lastMessage.get("content");
    if (content == null || !content.isArray() || content.size() == 0) {
      return;
    }
    JsonNode lastBlock = ((ArrayNode)content).get(content.size() - 1);
    String type = lastBlock.path("type").asText();
    if (lastBlock.isObject() && (StringUtils.equals("text", type) || StringUtils.equals("tool_result", type))) {
      ((ObjectNode)lastBlock).putObject("cache_control").put("type", "ephemeral");
    }
  }

  /**
   * whether an error from Bedrock means the request is more than the model can take in.  Bedrock
   * answers 400 ValidationException with {"message": "..."} carrying Anthropic's own text, e.g.
   * "prompt is too long: N tokens > M maximum", or its own "Input is too long for requested model",
   * or 413 for a request over its size limit
   * @param responseCode the HTTP status
   * @param responseBody the body, may be null
   * @return true if the conversation is too long
   */
  static boolean isContextTooLong(int responseCode, String responseBody) {
    if (responseCode == 413) {
      return true;
    }
    if (responseCode != 400 || StringUtils.isBlank(responseBody)) {
      return false;
    }
    try {
      JsonNode root = objectMapper.readTree(responseBody);
      String message = StringUtils.defaultIfBlank(root.path("message").asText(null),
          root.path("Message").asText(null));
      if (StringUtils.isBlank(message)) {
        message = root.path("error").path("message").asText(null);
      }
      message = StringUtils.lowerCase(message);
      return StringUtils.contains(message, "prompt is too long")
          || StringUtils.contains(message, "exceed context limit")
          || StringUtils.contains(message, "input is too long");
    } catch (Exception e) {
      return false;
    }
  }

  /**
   * drop thinking and redacted thinking blocks, the same as for Anthropic
   * @see GrouperAiLlmClient#stripReasoningForEditedHistory(String)
   */
  public String stripReasoningForEditedHistory(String rawJson) {
    return GrouperAiAnthropicClient.stripThinkingBlocks(rawJson);
  }

}
