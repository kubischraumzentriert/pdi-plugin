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
    assertTrue(step.description().contains("v0.9.7-SNAPSHOT"));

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
    meta.setVariables(java.util.Collections.singletonList(
        new OpcUaPublishedVariable("Temperature", "Temperature", "Double", "value_native", "21.5",
            "ns=2;s=Temperature")));

    String xml = meta.getXML();
    assertTrue(xml.contains("<bindAddress>0.0.0.0</bindAddress>"));
    assertTrue(xml.contains("<advertisedHost>opc-host</advertisedHost>"));
    assertTrue(xml.contains("<namespaceUri>urn:example:plant</namespaceUri>"));
    assertTrue(xml.contains("<sourceNodeIdField>node_id</sourceNodeIdField>"));
    assertTrue(xml.contains("<nodeId>Temperature</nodeId>"));
    assertTrue(xml.contains("<sourceNodeId>ns=2;s=Temperature</sourceNodeId>"));
    assertTrue(xml.contains("<inputField>value_native</inputField>"));
    assertTrue(xml.contains("<initialValue>21.5</initialValue>"));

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
}
