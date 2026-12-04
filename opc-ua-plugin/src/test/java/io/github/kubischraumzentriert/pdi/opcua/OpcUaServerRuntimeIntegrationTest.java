package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ServerSocket;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UShort;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.ULong;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

class OpcUaServerRuntimeIntegrationTest {
  @Test
  void pdiStepPublishesConfiguredVariableToAnExternalClient() throws Exception {
    String endpoint = System.getenv("OPCUA_SERVER_STEP_TEST_ENDPOINT");
    Assumptions.assumeTrue(endpoint != null && !endpoint.trim().isEmpty(),
        "Set OPCUA_SERVER_STEP_TEST_ENDPOINT while the versioned Pan fixture is running");
    String namespace = "urn:pentaho:pdi:opcua:server:test";
    OpcUaClient client = OpcUaClient.create(endpoint.trim());
    try {
      client.connect().get(15, TimeUnit.SECONDS);
      UShort namespaceIndex = client.readNamespaceTable().getIndex(namespace);
      assertNotNull(namespaceIndex, "PDI step must register its configured namespace");
      NodeId temperatureId = new NodeId(namespaceIndex, "Temperature");
      NodeId pressureId = new NodeId(namespaceIndex, "Pressure");
      NodeId folderId = new NodeId(namespaceIndex, "PDI");
      assertTrue(client.getAddressSpace().browseNodes(org.eclipse.milo.opcua.stack.core.Identifiers.ObjectsFolder)
          .stream().anyMatch(node -> "PDI".equals(node.getBrowseName().getName())
              && folderId.equals(node.getNodeId())), "PDI folder must be browseable below Objects");
      java.util.List<String> publishedNames = client.getAddressSpace().browseNodes(folderId).stream()
          .map(node -> node.getBrowseName().getName()).collect(java.util.stream.Collectors.toList());
      assertTrue(publishedNames.contains("Temperature"));
      assertTrue(publishedNames.contains("Pressure"));
      assertEquals(22, client.readValue(0.0, TimestampsToReturn.Both, temperatureId)
          .get(10, TimeUnit.SECONDS).getValue().getValue());
      assertEquals(101, client.readValue(0.0, TimestampsToReturn.Both, pressureId)
          .get(10, TimeUnit.SECONDS).getValue().getValue());
    } finally {
      client.disconnect().get(10, TimeUnit.SECONDS);
    }
  }

  @Test
  void pdiGatewayReadsSimulatorRowsAndPublishesTheMappedValue() throws Exception {
    String sourceEndpoint = System.getenv("OPCUA_GATEWAY_SOURCE_ENDPOINT");
    String serverEndpoint = System.getenv("OPCUA_SERVER_STEP_TEST_ENDPOINT");
    Assumptions.assumeTrue(sourceEndpoint != null && !sourceEndpoint.trim().isEmpty()
            && serverEndpoint != null && !serverEndpoint.trim().isEmpty(),
        "Set gateway source and server endpoints while the versioned Pan fixture is running");
    String sourceNamespace = "urn:raspberry:wii-remote-adapter";
    String serverNamespace = "urn:pentaho:pdi:opcua:gateway:test";
    OpcUaClient source = OpcUaClient.create(sourceEndpoint.trim());
    OpcUaClient published = OpcUaClient.create(serverEndpoint.trim());
    boolean sourceConnected = false;
    boolean publishedConnected = false;
    try {
      source.connect().get(15, TimeUnit.SECONDS);
      sourceConnected = true;
      published.connect().get(15, TimeUnit.SECONDS);
      publishedConnected = true;
      UShort sourceIndex = source.readNamespaceTable().getIndex(sourceNamespace);
      UShort publishedIndex = published.readNamespaceTable().getIndex(serverNamespace);
      assertNotNull(sourceIndex, "source simulator must register its namespace");
      assertNotNull(publishedIndex, "PDI gateway must register its namespace");
      NodeId sourceId = new NodeId(sourceIndex, "Sequence");
      NodeId targetId = new NodeId(publishedIndex, "Sequence");
      NodeId folderId = new NodeId(publishedIndex, "PDI");
      assertTrue(published.getAddressSpace().browseNodes(folderId).stream()
          .anyMatch(node -> "Sequence".equals(node.getBrowseName().getName())),
          "the mapped source value must be available as a browseable server variable");

      long sourceBefore = readUnsignedLong(source, sourceId);
      long targetBefore = readUnsignedLong(published, targetId);
      TimeUnit.MILLISECONDS.sleep(800);
      long sourceAfter = readUnsignedLong(source, sourceId);
      long targetAfter = readUnsignedLong(published, targetId);
      assertTrue(sourceAfter > sourceBefore, "the simulator Sequence must continue changing");
      assertTrue(targetAfter > targetBefore, "the published Sequence must follow input rows");
      assertTrue(Math.abs(sourceAfter - targetAfter) <= 20,
          "the published value must stay close to the source counter");
    } finally {
      if (sourceConnected) source.disconnect().get(10, TimeUnit.SECONDS);
      if (publishedConnected) published.disconnect().get(10, TimeUnit.SECONDS);
    }
  }

  @Test
  void pdiServerConvertsTheReadStepsTextValueToAnInt32Variable() throws Exception {
    String sourceEndpoint = System.getenv("OPCUA_GATEWAY_SOURCE_ENDPOINT");
    String serverEndpoint = System.getenv("OPCUA_SERVER_STEP_TEST_ENDPOINT");
    Assumptions.assumeTrue(sourceEndpoint != null && !sourceEndpoint.trim().isEmpty()
            && serverEndpoint != null && !serverEndpoint.trim().isEmpty(),
        "Set gateway source and server endpoints while the Int32 Pan fixture is running");
    String sourceNamespace = "urn:raspberry:wii-remote-adapter";
    String serverNamespace = "urn:pentaho:pdi:opcua:gateway:test";
    OpcUaClient source = OpcUaClient.create(sourceEndpoint.trim());
    OpcUaClient published = OpcUaClient.create(serverEndpoint.trim());
    boolean sourceConnected = false;
    boolean publishedConnected = false;
    try {
      source.connect().get(15, TimeUnit.SECONDS);
      sourceConnected = true;
      published.connect().get(15, TimeUnit.SECONDS);
      publishedConnected = true;
      UShort sourceIndex = source.readNamespaceTable().getIndex(sourceNamespace);
      UShort publishedIndex = published.readNamespaceTable().getIndex(serverNamespace);
      assertNotNull(sourceIndex);
      assertNotNull(publishedIndex);
      NodeId sourceId = new NodeId(sourceIndex, "Sequence");
      NodeId targetId = new NodeId(publishedIndex, "Sequence");

      Object targetBeforeValue = published.readValue(0.0, TimestampsToReturn.Both, targetId)
          .get(10, TimeUnit.SECONDS).getValue().getValue();
      assertTrue(targetBeforeValue instanceof Integer,
          "String-valued Read field must be converted to OPC UA Int32, got "
              + targetBeforeValue.getClass().getName());
      long sourceBefore = readUnsignedLong(source, sourceId);
      int targetBefore = (Integer) targetBeforeValue;
      TimeUnit.MILLISECONDS.sleep(800);
      long sourceAfter = readUnsignedLong(source, sourceId);
      Object targetAfterValue = published.readValue(0.0, TimestampsToReturn.Both, targetId)
          .get(10, TimeUnit.SECONDS).getValue().getValue();
      assertTrue(targetAfterValue instanceof Integer,
          "Published value must remain OPC UA Int32 after updates");
      int targetAfter = (Integer) targetAfterValue;
      assertTrue(sourceAfter > sourceBefore, "the simulator Sequence must continue changing");
      assertTrue(targetAfter > targetBefore, "the published Int32 must follow input rows");
      assertTrue(Math.abs(sourceAfter - targetAfter) <= 20,
          "the converted Int32 value must stay close to the source counter");
    } finally {
      if (sourceConnected) source.disconnect().get(10, TimeUnit.SECONDS);
      if (publishedConnected) published.disconnect().get(10, TimeUnit.SECONDS);
    }
  }

  @Test
  void clientsCanBrowseReadAndObserveUpdatesFromTheRunningServer() throws Exception {
    int port = availablePort();
    String namespace = "urn:test:pdi:server:" + port;
    OpcUaServerRuntime runtime = OpcUaServerRuntime.start("127.0.0.1", "127.0.0.1", port,
        "/test/", namespace,
        Collections.singletonList(new OpcUaPublishedVariable("Counter", "Counter", "Int32", "", "7")));
    OpcUaClient client = null;
    try {
      client = OpcUaClient.create("opc.tcp://127.0.0.1:" + port + "/test/");
      client.connect().get(15, TimeUnit.SECONDS);

      UShort namespaceIndex = client.readNamespaceTable().getIndex(namespace);
      assertNotNull(namespaceIndex, "server must register the configured namespace URI");
      NodeId variableId = new NodeId(namespaceIndex, "Counter");
      NodeId folderId = new NodeId(namespaceIndex, "PDI");
      assertTrue(client.getAddressSpace().browseNodes(org.eclipse.milo.opcua.stack.core.Identifiers.ObjectsFolder)
          .stream().anyMatch(node -> "PDI".equals(node.getBrowseName().getName())
              && folderId.equals(node.getNodeId())), "PDI folder must be browseable below Objects");
      assertTrue(client.getAddressSpace().browseNodes(folderId).stream()
          .anyMatch(node -> "Counter".equals(node.getBrowseName().getName())),
          "configured variable must be discoverable under Objects/PDI");

      assertEquals(7, client.readValue(0.0, TimestampsToReturn.Both, variableId)
          .get(10, TimeUnit.SECONDS).getValue().getValue());
      runtime.update("Counter", 12);
      assertEquals(12, client.readValue(0.0, TimestampsToReturn.Both, variableId)
          .get(10, TimeUnit.SECONDS).getValue().getValue());
    } finally {
      if (client != null) client.disconnect().get(10, TimeUnit.SECONDS);
      runtime.shutdown();
    }
  }

  private static int availablePort() throws Exception {
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }

  private static long readUnsignedLong(OpcUaClient client, NodeId nodeId) throws Exception {
    Object value = client.readValue(0.0, TimestampsToReturn.Both, nodeId)
        .get(10, TimeUnit.SECONDS).getValue().getValue();
    assertTrue(value instanceof ULong, "Sequence must retain OPC UA UInt64 type, got " + value);
    return ((ULong) value).longValue();
  }
}
