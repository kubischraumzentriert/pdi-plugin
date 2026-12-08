package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.pentaho.di.core.annotations.Step;

class OpcUaServerMetaTest {
  @BeforeAll
  static void initializePdiPasswordEncoderForTests() throws Exception {
    org.pentaho.support.encryption.KettleTwoWayPasswordEncoder encoder =
        new org.pentaho.support.encryption.KettleTwoWayPasswordEncoder();
    encoder.init();
    java.lang.reflect.Field field = org.pentaho.di.core.encryption.Encr.class.getDeclaredField("encoder");
    field.setAccessible(true);
    field.set(null, encoder);
  }

  @Test
  void registersVersionedServerStepWithSafeDefaults() {
    Step step = OpcUaServerMeta.class.getAnnotation(Step.class);
    assertNotNull(step);
    assertEquals("OpcUaServer", step.id());
    assertTrue(step.description().contains("v0.9.11-SNAPSHOT"));

    OpcUaServerMeta meta = new OpcUaServerMeta();
    meta.setDefault();
    assertEquals("127.0.0.1", meta.getBindAddress());
    assertEquals("4844", meta.getPort());
    assertEquals("Basic256Sha256", meta.getSecurityPolicy());
    assertEquals("SignAndEncrypt", meta.getSecurityMode());
    assertEquals(1, meta.getVariables().size());
    assertEquals("Sequence", meta.getVariables().get(0).getNodeId());
  }

  @Test
  void masksAndEncryptsConfiguredPasswordInTransformationXml() throws Exception {
    OpcUaServerMeta meta = new OpcUaServerMeta();
    meta.setDefault();
    String password = java.util.UUID.randomUUID().toString();
    meta.setUsername("operator");
    meta.setPassword(password);
    String xml = meta.getXML();
    assertTrue(xml.contains("<password>Encrypted "));
    assertTrue(!xml.contains(password), "clear password must not be written to transformation XML");

    org.w3c.dom.Document document = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        .newDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader("<step>" + xml + "</step>")));
    String stored = org.pentaho.di.core.xml.XMLHandler.getNodeValue(
        org.pentaho.di.core.xml.XMLHandler.getSubNode(document.getDocumentElement(), "password"));
    assertEquals(password, org.pentaho.di.core.encryption.Encr.decryptPasswordOptionallyEncrypted(stored),
        "PDI encrypted value must remain usable by the server step");
  }

  @Test
  void environmentVariablePasswordReferenceRemainsExternalToTheTransformation() throws Exception {
    OpcUaServerMeta meta = new OpcUaServerMeta();
    meta.setDefault();
    meta.setPassword("${OPCUA_SERVER_PASSWORD}");
    meta.setPasswordVariable(true);
    String xml = meta.getXML();
    assertTrue(xml.contains("<password>${OPCUA_SERVER_PASSWORD}</password>"));
    assertTrue(xml.contains("<passwordVariable>Y</passwordVariable>"));
  }

  @Test
  void persistsUsernameAuthenticationForNoSecurityMode() throws Exception {
    OpcUaServerMeta meta = new OpcUaServerMeta();
    meta.setDefault();
    meta.setSecurityPolicy("None");
    meta.setSecurityMode("None");
    meta.setUsername("operator");
    meta.setPassword(java.util.UUID.randomUUID().toString());
    meta.setUsernameAuthenticationWithoutTransportSecurity(true);

    String xml = meta.getXML();
    assertTrue(xml.contains("<usernameAuthenticationWithoutTransportSecurity>Y"
        + "</usernameAuthenticationWithoutTransportSecurity>"));
    assertTrue(PdiXmlBoolean.parse("Y"), "PDI XML stores enabled checkboxes as Y");
  }

  @Test
  void serializesServerEndpointAndExplicitVariableDefinitions() throws Exception {
    OpcUaServerMeta meta = new OpcUaServerMeta();
    meta.setDefault();
    meta.setBindAddress("0.0.0.0");
    meta.setAdvertisedHost("opc-host");
    meta.setPort("4844");
    meta.setNamespaceUri("urn:example:plant");
    meta.setSourceNodeIdField("node_id");
    meta.setSourceIdField("source_id");
    meta.setSourceStateField("source_state");
    meta.setSourceDiagnosticsEnabled(true);
    meta.setSourceDiagnostics(java.util.Arrays.asList(
        new OpcUaSourceDiagnostic("LineA", 3000), new OpcUaSourceDiagnostic("LineB", 0)));
    meta.setVariables(java.util.Collections.singletonList(
        new OpcUaPublishedVariable("Temperature", "Temperature", "Double", "value_native", "21.5",
            "LineA", "ns=2;s=Temperature")));

    String xml = meta.getXML();
    assertTrue(xml.contains("<bindAddress>0.0.0.0</bindAddress>"));
    assertTrue(xml.contains("<advertisedHost>opc-host</advertisedHost>"));
    assertTrue(xml.contains("<namespaceUri>urn:example:plant</namespaceUri>"));
    assertTrue(xml.contains("<sourceNodeIdField>node_id</sourceNodeIdField>"));
    assertTrue(xml.contains("<sourceIdField>source_id</sourceIdField>"));
    assertTrue(xml.contains("<sourceStateField>source_state</sourceStateField>"));
    assertTrue(xml.contains("<sourceDiagnosticsEnabled>Y</sourceDiagnosticsEnabled>"));
    assertTrue(xml.contains("<maxAgeMs>3000</maxAgeMs>"));
    assertTrue(xml.contains("<nodeId>Temperature</nodeId>"));
    assertTrue(xml.contains("<sourceId>LineA</sourceId>"));
    assertTrue(xml.contains("<sourceNodeId>ns=2;s=Temperature</sourceNodeId>"));
    assertTrue(xml.contains("<inputField>value_native</inputField>"));
    assertTrue(xml.contains("<initialValue>21.5</initialValue>"));
    OpcUaServerMeta loaded = loadMeta(xml);
    assertEquals("source_id", loaded.getSourceIdField());
    assertEquals("source_state", loaded.getSourceStateField());
    assertTrue(loaded.isSourceDiagnosticsEnabled());
    assertEquals(2, loaded.getSourceDiagnostics().size());
    assertEquals("LineA", loaded.getVariables().get(0).getSourceId());
    assertEquals("ns=2;s=Temperature", loaded.getVariables().get(0).getSourceNodeId());
  }

  @Test
  void legacyServerXmlLoadsWithSourceDiagnosticsDisabled() throws Exception {
    String legacy = "<bindAddress>127.0.0.1</bindAddress>"
        + "<advertisedHost>127.0.0.1</advertisedHost><port>4844</port>"
        + "<namespaceUri>urn:legacy</namespaceUri><sourceNodeIdField>node_id</sourceNodeIdField>"
        + "<variables><variable><nodeId>Temp</nodeId><sourceNodeId>Temperature</sourceNodeId>"
        + "<browseName>Temp</browseName><dataType>Double</dataType><inputField>value_native</inputField>"
        + "<initialValue>0</initialValue></variable></variables>";
    OpcUaServerMeta loaded = loadMeta(legacy);
    assertEquals("", loaded.getSourceIdField());
    assertEquals("", loaded.getSourceStateField());
    assertTrue(!loaded.isSourceDiagnosticsEnabled());
    assertTrue(loaded.getSourceDiagnostics().isEmpty());
    assertEquals("", loaded.getVariables().get(0).getSourceId());
    assertEquals("Temperature", loaded.getVariables().get(0).getSourceNodeId());
  }

  @Test
  void savesAndLoadsAnEmptyVariableList() throws Exception {
    OpcUaServerMeta meta = new OpcUaServerMeta();
    meta.setDefault();
    meta.setVariables(java.util.Collections.emptyList());

    String xml = meta.getXML();
    assertTrue(xml.contains("<variables>"));
    assertTrue(xml.contains("</variables>"));

    org.w3c.dom.Document document = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        .newDocumentBuilder().parse(new org.xml.sax.InputSource(
            new java.io.StringReader("<step>" + xml + "</step>")));
    OpcUaServerMeta loaded = new OpcUaServerMeta();
    loaded.loadXML(document.getDocumentElement(), java.util.Collections.emptyList(),
        java.util.Collections.emptyMap());
    assertEquals(0, loaded.getVariables().size());
  }

  private static OpcUaServerMeta loadMeta(String innerXml) throws Exception {
    org.w3c.dom.Document document = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        .newDocumentBuilder().parse(new org.xml.sax.InputSource(
            new java.io.StringReader("<step>" + innerXml + "</step>")));
    OpcUaServerMeta loaded = new OpcUaServerMeta();
    loaded.loadXML(document.getDocumentElement(), java.util.Collections.emptyList(),
        java.util.Collections.emptyMap());
    return loaded;
  }
}
