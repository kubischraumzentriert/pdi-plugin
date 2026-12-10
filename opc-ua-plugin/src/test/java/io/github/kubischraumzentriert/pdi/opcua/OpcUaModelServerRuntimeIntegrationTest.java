package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ServerSocket;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UShort;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.junit.jupiter.api.Test;

class OpcUaModelServerRuntimeIntegrationTest {
  @Test
  void resolvesModelTargetsByNamespaceUriWhenNamespaceIndexesShift() throws Exception {
    String xml;
    try (java.io.InputStream input = getClass().getResourceAsStream(
        "/models/model-server-example-v1.nodeset2.xml")) {
      xml = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    }
    xml = xml.replace("<Uri>http://opcfoundation.org/UA/Machinery/</Uri>",
            "<Uri>urn:synthetic:padding</Uri><Uri>http://opcfoundation.org/UA/Machinery/</Uri>")
        .replace("ns=3;", "ns=TMP3;").replace("ns=2;", "ns=TMP2;")
        .replace("ns=1;", "ns=2;").replace("ns=TMP2;", "ns=3;").replace("ns=TMP3;", "ns=4;")
        .replace("BrowseName=\"3:", "BrowseName=\"TMP3:")
        .replace("BrowseName=\"2:", "BrowseName=\"TMP2:")
        .replace("BrowseName=\"1:", "BrowseName=\"2:")
        .replace("BrowseName=\"TMP2:", "BrowseName=\"3:")
        .replace("BrowseName=\"TMP3:", "BrowseName=\"4:");
    java.nio.file.Path shifted = java.nio.file.Files.createTempFile("pdi-shifted-ns-", ".xml");
    OpcUaServerRuntime runtime = null;
    OpcUaClient client = null;
    boolean connected = false;
    try {
      java.nio.file.Files.write(shifted, xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      OpcUaModelNodeSet model = OpcUaModelNodeSet.load(shifted);
      int port = availablePort();
      runtime = OpcUaServerRuntime.startModel("127.0.0.1", "127.0.0.1", port,
          "/model-shifted/", OpcUaModelNodeSet.MODEL_URI, "None", "None", "", "", false,
          null, model);
      client = OpcUaClient.create("opc.tcp://127.0.0.1:" + port + "/model-shifted/");
      client.connect().get(15, TimeUnit.SECONDS); connected = true;
      UShort modelNs = client.readNamespaceTable().getIndex(OpcUaModelNodeSet.MODEL_URI);
      assertNotNull(modelNs); assertTrue(modelNs.intValue() > 2, "custom URI must not rely on NodeSet index 2");
      NodeId target = new NodeId(modelNs, "Workplace.1.035/BucketTransport/bucket_transport_id");
      assertFalse(read(client, target).getStatusCode().isGood());
      runtime.updateModelVariable(OpcUaModelNodeSet.MODEL_URI,
          "s=Workplace.1.035/BucketTransport/bucket_transport_id", "SYNTH-SHIFTED-NAMESPACE");
      assertEquals("SYNTH-SHIFTED-NAMESPACE", read(client, target).getValue().getValue());
    } finally {
      if (connected) client.disconnect().get(10, TimeUnit.SECONDS);
      if (runtime != null) runtime.shutdown();
      java.nio.file.Files.deleteIfExists(shifted);
    }
  }

  @Test
  void startsModelBeforeInputWithWaitStatusAndUpdatesOnlyOneTypedTarget() throws Exception {
    OpcUaModelNodeSet model = OpcUaModelNodeSet.load("classpath:/models/model-server-example-v1.nodeset2.xml");
    int port = availablePort();
    OpcUaServerRuntime runtime = OpcUaServerRuntime.startModel("127.0.0.1", "127.0.0.1", port,
        "/model-test/", OpcUaModelNodeSet.MODEL_URI, "None", "None", "", "", false,
        null, model);
    OpcUaClient client = OpcUaClient.create("opc.tcp://127.0.0.1:" + port + "/model-test/");
    boolean connected = false;
    try {
      client.connect().get(15, TimeUnit.SECONDS); connected = true;
      org.eclipse.milo.opcua.stack.core.NamespaceTable table = client.readNamespaceTable();
      UShort modelNs = table.getIndex(OpcUaModelNodeSet.MODEL_URI);
      UShort machineryNs = table.getIndex(OpcUaModelNodeSet.MACHINERY_URI);
      UShort diNs = table.getIndex("http://opcfoundation.org/UA/DI/");
      assertNotNull(modelNs); assertNotNull(machineryNs); assertNotNull(diNs);
      NodeId machineType = new NodeId(machineryNs, 1012);
      NodeId componentType = new NodeId(machineryNs, 1005);
      NodeId baseMachineItemType = new NodeId(machineryNs, 1004);
      NodeId functionalGroupType = new NodeId(diNs, 1005);
      assertTrue(client.getAddressSpace().browseNodes(baseMachineItemType).stream()
          .anyMatch(node -> machineType.equals(node.getNodeId())),
          "MachineIdentificationType must retain its MachineryItemIdentificationType relationship");
      assertTrue(client.getAddressSpace().browseNodes(baseMachineItemType).stream()
          .anyMatch(node -> componentType.equals(node.getNodeId())),
          "MachineryComponentIdentificationType must remain a subtype of MachineryItemIdentificationType");
      assertTrue(client.getAddressSpace().browseNodes(functionalGroupType).stream()
          .anyMatch(node -> baseMachineItemType.equals(node.getNodeId())),
          "MachineryItemIdentificationType must directly derive from DI FunctionalGroupType");
      org.eclipse.milo.opcua.stack.core.types.builtin.DataValue manufacturer = read(client,
          new NodeId(modelNs, "Workplace.1.035/Identification/Manufacturer"));
      assertEquals("Synthetic Example",
          ((org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText) manufacturer.getValue().getValue()).getText());
      NodeId filling = new NodeId(modelNs, 1000);
      assertTrue(client.getAddressSpace().browseNodes(org.eclipse.milo.opcua.stack.core.Identifiers.ObjectsFolder)
          .stream().anyMatch(node -> filling.equals(node.getNodeId())), "1.035 instance must exist before input arrives");

      NodeId bucket = new NodeId(modelNs, "Workplace.1.035/BucketTransport/bucket_transport_id");
      assertEquals("bucket_transport_id", OpcUaBrowseNames.read(client, new NodeId[] { bucket })[0]);
      NodeId amount = new NodeId(modelNs, "Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value");
      NodeId height = new NodeId(modelNs, "Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/fill_level");
      org.eclipse.milo.opcua.stack.core.types.builtin.DataValue initialBucket = read(client, bucket);
      org.eclipse.milo.opcua.stack.core.types.builtin.DataValue initialAmount = read(client, amount);
      org.eclipse.milo.opcua.stack.core.types.builtin.DataValue initialHeight = read(client, height);
      assertFalse(initialBucket.getStatusCode().isGood());
      assertFalse(initialAmount.getStatusCode().isGood());
      assertFalse(initialHeight.getStatusCode().isGood());
      assertEquals(null, initialBucket.getValue().getValue());
      assertEquals(null, initialAmount.getValue().getValue());
      assertEquals(null, initialHeight.getValue().getValue());

      runtime.updateModelVariable(OpcUaModelNodeSet.MODEL_URI,
          "s=Workplace.1.035/BucketTransport/bucket_transport_id", "SYNTH-BUCKET-0007");
      assertEquals("SYNTH-BUCKET-0007", read(client, bucket).getValue().getValue());
      assertFalse(read(client, amount).getStatusCode().isGood(), "unrelated target must retain wait status");
      assertFalse(read(client, height).getStatusCode().isGood(), "unrelated target must retain wait status");

      runtime.updateModelVariable(OpcUaModelNodeSet.MODEL_URI,
          "s=Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value", 42.5d);
      assertEquals("SYNTH-BUCKET-0007", read(client, bucket).getValue().getValue(),
          "updating the casting-vessel amount must leave bucket transport unchanged");
      assertEquals(42.5d, read(client, amount).getValue().getValue());
      assertFalse(read(client, height).getStatusCode().isGood(),
          "not-yet-updated measurement position must retain wait status");

      runtime.updateModelVariable(OpcUaModelNodeSet.MODEL_URI,
          "s=Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/fill_level", 8.25d);
      assertEquals("SYNTH-BUCKET-0007", read(client, bucket).getValue().getValue());
      assertEquals(42.5d, read(client, amount).getValue().getValue());
      assertEquals(8.25d, read(client, height).getValue().getValue());

      Object staticUnit = read(client, new NodeId(modelNs,
          "Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/unit")).getValue().getValue();
      assertEquals("kg", staticUnit);
      assertTrue(client.getAddressSpace().browseNodes(new NodeId(modelNs, "Workplace.1.040/CastingVessel"))
          .stream().anyMatch(node -> "process_snapshot".equals(node.getBrowseName().getName())));
      assertTrue(client.getAddressSpace().browseNodes(baseMachineItemType).stream()
          .anyMatch(node -> node.getNodeId().equals(machineType)),
          "Machinery MachineIdentificationType is registered as a subtype");
    } finally {
      if (connected) client.disconnect().get(10, TimeUnit.SECONDS);
      runtime.shutdown();
    }
  }

  private static org.eclipse.milo.opcua.stack.core.types.builtin.DataValue read(OpcUaClient client, NodeId id) throws Exception {
    return client.readValue(0.0, TimestampsToReturn.Both, id).get(10, TimeUnit.SECONDS);
  }
  private static int availablePort() throws Exception {
    try (ServerSocket socket = new ServerSocket(0)) { return socket.getLocalPort(); }
  }
}
