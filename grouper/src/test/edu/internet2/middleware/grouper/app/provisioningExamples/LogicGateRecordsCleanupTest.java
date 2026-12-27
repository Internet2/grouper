package edu.internet2.middleware.grouper.app.provisioningExamples;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import edu.internet2.middleware.grouper.app.provisioningExamples.LogicGateRecordsProvisionerDao.LogicGateCommands;
import edu.internet2.middleware.grouper.app.provisioningExamples.LogicGateRecordsProvisionerDao.TheState;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import junit.textui.TestRunner;

/**
 * GRP-7709: the full sync cleanup of the LogicGate records provisioner, against a fake LogicGate on a loopback port.
 * Postgres only, like the provisioner.  The prov_logicgate tables are made for the test if they are not there
 */
public class LogicGateRecordsCleanupTest extends GrouperTest {

  /** provisioner config id, only used by this test */
  private static final String CONFIG_ID = "junitLogicGate";

  /** Penn ID of the person */
  private static final String PENN_ID = "10000001";

  /** the record with the most links, which is kept */
  private static final String KEPT = "contactKept";

  /** the other record of the person */
  private static final String DUPLICATE = "contactDuplicate";

  /** tables made by this test, to drop */
  private List<String> tablesCreated = new ArrayList<String>();

  /** the fake LogicGate */
  private FakeLogicGate fakeLogicGate;

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new LogicGateRecordsCleanupTest("testLinkAddedAfterReadOnlyRun"));
  }

  /**
   * @param name
   */
  public LogicGateRecordsCleanupTest(String name) {
    super(name);
  }

  @Override
  protected void setUp() {
    super.setUp();
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    createTable("prov_logicgate_record_work", "config_id varchar(100) not null, record_id varchar(40) not null, key_value varchar(100), "
        + "step_id varchar(40), created_millis bigint, attribute_values text, snapshot text, links text, link_count integer, "
        + "workflow_link_count integer, links_checked timestamp, last_seen timestamp not null, run_id varchar(40), "
        + "planned_action varchar(20), kept_record_id varchar(40), action_status varchar(20), action_message varchar(4000), "
        + "primary key (config_id, record_id)");
    createTable("prov_logicgate_audit", "id bigint generated always as identity primary key, config_id varchar(100) not null, "
        + "action_time timestamp not null default current_timestamp, run_id varchar(40), read_only varchar(1) not null default 'F', "
        + "action varchar(30) not null, status varchar(20) not null, record_id varchar(40), key_value varchar(100), "
        + "related_record_id varchar(40), related_workflow_id varchar(40), reason varchar(400), group_link_count integer, "
        + "workflow_link_count integer, record_snapshot text, error_message varchar(4000)");
    createTable("prov_logicgate_link_scan", "config_id varchar(100) not null, linking_record_id varchar(40) not null, "
        + "linking_workflow_id varchar(40) not null, contact_ids text, scanned timestamp, last_seen timestamp not null, "
        + "primary key (config_id, linking_record_id)");
    deleteRows();

    this.fakeLogicGate = new FakeLogicGate();
    Map<String, String> overrides = GrouperConfig.retrieveConfig().propertiesOverrideMap();
    overrides.put(CONFIG_ID + ".logicGateApi.Url", this.fakeLogicGate.start());
    overrides.put(CONFIG_ID + ".logicGateApi.client", "junitClient");
    overrides.put(CONFIG_ID + ".logicGateApi.secret", "junitSecret");
    overrides.put(CONFIG_ID + ".logicGateApi.userAttributes", "Penn ID");

    // the kept record has the most links
    this.fakeLogicGate.addContact(KEPT, PENN_ID, "stepActive");
    this.fakeLogicGate.addContact(DUPLICATE, PENN_ID, "stepActive");
    this.fakeLogicGate.link("plan1", KEPT);
    this.fakeLogicGate.link("plan2", KEPT);
    this.fakeLogicGate.link("plan2", DUPLICATE);
  }

  @Override
  protected void tearDown() {
    try {
      if (this.fakeLogicGate != null) {
        this.fakeLogicGate.stop();
        deleteRows();
      }
      for (String table : this.tablesCreated) {
        new GcDbAccess().sql("drop table " + table).executeSql();
      }
      for (String suffix : new String[] {"Url", "client", "secret", "userAttributes", "maxDeletesPerRun"}) {
        GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(CONFIG_ID + ".logicGateApi." + suffix);
      }
    } finally {
      super.tearDown();
    }
  }

  /**
   * a link added to the duplicate after the links were saved is moved before the duplicate is deleted
   */
  public void testLinkAddedAfterReadOnlyRun() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    run(true, true);
    assertEquals("a read only run changes nothing", GrouperUtil.toSet(KEPT, DUPLICATE), this.fakeLogicGate.contactIds());

    this.fakeLogicGate.link("planNew", DUPLICATE);
    LogicGateCommands logicGateCommands = run(false, true);

    assertEquals(GrouperUtil.toSet(KEPT), this.fakeLogicGate.contactIds());
    assertEquals(GrouperUtil.toSet("plan1", "plan2", "planNew"), this.fakeLogicGate.linksOf(KEPT));
    assertEquals(1, auditCount("link", "ok", KEPT, "planNew"));
    assertEquals(1, auditCount("delete", "ok", DUPLICATE, KEPT));
    assertTrue(logicGateCommands.getReportLines().toString(), logicGateCommands.getReportLines().toString().contains("planNew"));
  }

  /**
   * a link both had is moved if the kept record does not have it any more
   */
  public void testLinkRemovedFromKeptAfterReadOnlyRun() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    run(true, true);
    this.fakeLogicGate.unlink("plan2", KEPT);
    run(false, true);

    assertEquals(GrouperUtil.toSet(KEPT), this.fakeLogicGate.contactIds());
    assertEquals(GrouperUtil.toSet("plan1", "plan2"), this.fakeLogicGate.linksOf(KEPT));
  }

  /**
   * if the links cannot be looked up the duplicate is not deleted, and the next run does it
   */
  public void testLinkLookupFails() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    run(true, true);
    this.fakeLogicGate.link("planNew", DUPLICATE);
    this.fakeLogicGate.failLinksOf = DUPLICATE;
    LogicGateCommands logicGateCommands = run(false, true);

    assertEquals(GrouperUtil.toSet(KEPT, DUPLICATE), this.fakeLogicGate.contactIds());
    assertEquals(1, auditCount("delete", "error", DUPLICATE, KEPT));
    assertEquals(0, auditCount("delete", "ok", DUPLICATE, KEPT));
    assertTrue(logicGateCommands.getReportLines().toString(), logicGateCommands.getReportLines().toString().contains("was not deleted"));

    this.fakeLogicGate.failLinksOf = null;
    run(false, true);
    assertEquals(GrouperUtil.toSet(KEPT), this.fakeLogicGate.contactIds());
    assertEquals(GrouperUtil.toSet("plan1", "plan2", "planNew"), this.fakeLogicGate.linksOf(KEPT));
  }

  /**
   * links which were looked up recently are not looked up again if nothing will be deleted
   */
  public void testNoLookupIfNotDeleting() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    run(true, true);
    int lookups = this.fakeLogicGate.linkLookups;
    assertTrue("the first run looks them up", lookups > 0);

    run(true, true);
    assertEquals("read only", lookups, this.fakeLogicGate.linkLookups);

    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(CONFIG_ID + ".logicGateApi.maxDeletesPerRun", "0");
    run(false, true);
    assertEquals("over maxDeletesPerRun", lookups, this.fakeLogicGate.linkLookups);
    assertEquals(GrouperUtil.toSet(KEPT, DUPLICATE), this.fakeLogicGate.contactIds());
    assertEquals(1, auditCount("delete", "skipped_limit", DUPLICATE, KEPT));
  }

  /**
   * a person who left, with only an inactive record: a link added later is in the report and the audit
   */
  public void testInactiveRecordOfLeaver() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    this.fakeLogicGate.removeContact(KEPT);
    this.fakeLogicGate.removeContact(DUPLICATE);
    this.fakeLogicGate.addContact("contactLeft", "10000002", "stepInactive");
    run(true, false);
    this.fakeLogicGate.link("planNew", "contactLeft");
    LogicGateCommands logicGateCommands = run(false, false);

    assertEquals(Collections.emptySet(), this.fakeLogicGate.contactIds());
    assertTrue(logicGateCommands.getReportLines().toString(), logicGateCommands.getReportLines().toString().contains("planNew"));
    String snapshot = new GcDbAccess().sql("select record_snapshot from prov_logicgate_audit where config_id = ? and record_id = ? "
        + "and action = 'delete' and status = 'ok'").addBindVar(CONFIG_ID).addBindVar("contactLeft").select(String.class);
    assertTrue(snapshot, snapshot.contains("planNew"));
  }

  /**
   * one full sync read and cleanup
   * @param readOnly
   * @param provisionable true if the person should have a record
   * @return the commands, for the report
   */
  private LogicGateCommands run(boolean readOnly, boolean provisionable) {
    LogicGateCommands logicGateCommands = new TheState().initTheState(CONFIG_ID);
    logicGateCommands.assignRunState(readOnly, GrouperUtil.uniqueId(), null);
    Map<String, String[]> recordIdToAttributes = logicGateCommands.recordRetrieveAllV2(GrouperUtil.toSet(provisionable ? PENN_ID : "10000009"));
    assertEquals(provisionable ? GrouperUtil.toSet(KEPT) : Collections.emptySet(), recordIdToAttributes.keySet());
    return logicGateCommands;
  }

  /**
   * @param action
   * @param status
   * @param recordId
   * @param relatedRecordId
   * @return number of audit rows
   */
  private static int auditCount(String action, String status, String recordId, String relatedRecordId) {
    return new GcDbAccess().sql("select count(*) from prov_logicgate_audit where config_id = ? and action = ? and status = ? "
        + "and record_id = ? and related_record_id = ?").addBindVar(CONFIG_ID).addBindVar(action).addBindVar(status)
        .addBindVar(recordId).addBindVar(relatedRecordId).select(int.class);
  }

  /**
   * @param table
   * @param columns
   */
  private void createTable(String table, String columns) {
    int count = new GcDbAccess().sql("select count(*) from information_schema.tables where table_name = ? and table_schema = current_schema()")
        .addBindVar(table).select(int.class);
    if (count == 0) {
      new GcDbAccess().sql("create table " + table + " (" + columns + ")").executeSql();
      this.tablesCreated.add(table);
    }
  }

  /**
   * delete the rows of this test
   */
  private static void deleteRows() {
    for (String table : new String[] {"prov_logicgate_record_work", "prov_logicgate_audit", "prov_logicgate_link_scan"}) {
      new GcDbAccess().sql("delete from " + table + " where config_id = ?").addBindVar(CONFIG_ID).executeSql();
    }
  }

  /**
   * the parts of the LogicGate API the cleanup uses
   */
  static class FakeLogicGate implements HttpHandler {

    /** server */
    private HttpServer httpServer;

    /** contact record id to Penn ID and step id */
    private Map<String, String[]> contacts = new LinkedHashMap<String, String[]>();

    /** contact record id to action plan record ids */
    private Map<String, Set<String>> links = new LinkedHashMap<String, Set<String>>();

    /** contact record id whose links give an error */
    volatile String failLinksOf;

    /** number of link lookups */
    volatile int linkLookups;

    /**
     * @return the url
     */
    String start() {
      try {
        this.httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      } catch (IOException ioe) {
        throw new RuntimeException(ioe);
      }
      this.httpServer.createContext("/", this);
      this.httpServer.start();
      return "http://127.0.0.1:" + this.httpServer.getAddress().getPort();
    }

    /** stop */
    void stop() {
      this.httpServer.stop(0);
    }

    /**
     * @param id
     * @param pennId
     * @param stepId
     */
    synchronized void addContact(String id, String pennId, String stepId) {
      this.contacts.put(id, new String[] {pennId, stepId});
      this.links.put(id, new TreeSet<String>());
    }

    /**
     * @param id
     */
    synchronized void removeContact(String id) {
      this.contacts.remove(id);
      this.links.remove(id);
    }

    /**
     * @param planId
     * @param contactId
     */
    synchronized void link(String planId, String contactId) {
      this.links.get(contactId).add(planId);
    }

    /**
     * @param planId
     * @param contactId
     */
    synchronized void unlink(String planId, String contactId) {
      this.links.get(contactId).remove(planId);
    }

    /**
     * @return contact record ids
     */
    synchronized Set<String> contactIds() {
      return new TreeSet<String>(this.contacts.keySet());
    }

    /**
     * @param contactId
     * @return action plan record ids
     */
    synchronized Set<String> linksOf(String contactId) {
      return new TreeSet<String>(this.links.get(contactId));
    }

    @Override
    public void handle(HttpExchange httpExchange) throws IOException {
      int code = 200;
      String response = null;
      try {
        String requestBody = null;
        try (InputStream inputStream = httpExchange.getRequestBody()) {
          requestBody = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
        response = respond(httpExchange.getRequestMethod(), httpExchange.getRequestURI().getPath(),
            GrouperUtil.defaultString(httpExchange.getRequestURI().getQuery()), requestBody);
        if (response == null) {
          code = 500;
          response = "{}";
        }
      } catch (RuntimeException re) {
        code = 500;
        response = "{}";
      }
      byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
      httpExchange.getResponseHeaders().add("Content-Type", "application/json");
      httpExchange.sendResponseHeaders(code, bytes.length);
      try (OutputStream outputStream = httpExchange.getResponseBody()) {
        outputStream.write(bytes);
      }
    }

    /**
     * @param method
     * @param path
     * @param query
     * @param requestBody
     * @return the response, or null for an error
     */
    private synchronized String respond(String method, String path, String query, String requestBody) {
      if (path.equals("/v1/account/token")) {
        return "{\"access_token\":\"junitToken\",\"expires_in\":3600}";
      }
      if (path.equals("/v1/workflows")) {
        return "[{\"id\":\"workflowContacts\",\"name\":\"Contacts\"}]";
      }
      if (path.equals("/v1/records/search/summarize/workflows/workflowContacts/steps")) {
        return "[{\"step\":{\"id\":\"stepCreate\",\"name\":\"Create Contact\"}},"
            + "{\"step\":{\"id\":\"stepActive\",\"name\":\"Active Contacts Repository\"}},"
            + "{\"step\":{\"id\":\"stepInactive\",\"name\":\"Inactive Contacts Repository\"}}]";
      }
      if (path.equals("/v1/fields/workflow/workflowContacts/values")) {
        return "[{\"id\":\"fieldPennId\",\"name\":\"Penn ID\"}]";
      }
      if (path.equals("/v2/workflows")) {
        return "{\"content\":[{\"id\":\"workflowContacts\",\"name\":\"Contacts\"},{\"id\":\"workflowPlans\",\"name\":\"Action Plan\"}]}";
      }
      if (path.equals("/v2/records")) {
        ArrayNode contentNode = GrouperUtil.jsonJacksonArrayNode();
        for (Map.Entry<String, String[]> entry : this.contacts.entrySet()) {
          if (query.contains("step-id=" + entry.getValue()[1] + "&")) {
            contentNode.add(GrouperUtil.jsonJacksonNode("{\"id\":\"" + entry.getKey() + "\",\"name\":\"John Smith\","
                + "\"application\":{\"id\":\"application1\"},\"currentStep\":{\"id\":\"" + entry.getValue()[1] + "\",\"name\":\"step\"},"
                + "\"dates\":{\"created\":1700000000000},"
                + "\"fields\":[{\"name\":\"Penn ID\",\"values\":[{\"textValue\":\"" + entry.getValue()[0] + "\"}]}]}"));
          }
        }
        return page(contentNode);
      }
      String[] parts = path.split("/");
      // e.g. /v2/records/contactKept/linked
      String recordId = parts.length > 3 ? parts[3] : null;
      if (path.endsWith("/linked")) {
        this.linkLookups++;
        if (recordId.equals(this.failLinksOf)) {
          return null;
        }
        ArrayNode contentNode = GrouperUtil.jsonJacksonArrayNode();
        if (query.contains("workflow-id=workflowPlans&")) {
          for (String planId : this.links.get(recordId)) {
            contentNode.add(GrouperUtil.jsonJacksonNode("{\"id\":\"" + planId + "\"}"));
          }
        }
        return page(contentNode);
      }
      if (path.endsWith("/batch-link") && method.equals("POST")) {
        JsonNode recordIdsNode = GrouperUtil.jsonJacksonGetNode(GrouperUtil.jsonJacksonNode(requestBody), "recordIds");
        this.links.get(recordIdsNode.get(0).asText()).add(recordId);
        return "{}";
      }
      if (parts.length == 4 && method.equals("DELETE") && this.contacts.containsKey(recordId)) {
        removeContact(recordId);
        return "{}";
      }
      return null;
    }

    /**
     * @param contentNode
     * @return a response with one page
     */
    private static String page(ArrayNode contentNode) {
      ObjectNode resultNode = GrouperUtil.jsonJacksonNode();
      resultNode.set("content", contentNode);
      resultNode.set("page", GrouperUtil.jsonJacksonNode("{\"totalElements\":" + contentNode.size() + ",\"totalPages\":1}"));
      return GrouperUtil.jsonJacksonToString(resultNode);
    }
  }
}
