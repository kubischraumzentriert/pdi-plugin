package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.pentaho.di.core.annotations.Step;

class OpcUaServerMetaTest {
  @Test
  void registersVersionedServerStepWithSafeDefaults() {
    Step step = OpcUaServerMeta.class.getAnnotation(Step.class);
    assertNotNull(step);
    assertEquals("OpcUaServer", step.id());
    assertTrue(step.description().contains("v0.9.2-SNAPSHOT"));

    OpcUaServerMeta meta = new OpcUaServerMeta();
    meta.setDefault();
    assertEquals("127.0.0.1", meta.getBindAddress());
    assertEquals("4844", meta.getPort());
    assertEquals(1, meta.getVariables().size());
    assertEquals("Sequence", meta.getVariables().get(0).getNodeId());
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
}
