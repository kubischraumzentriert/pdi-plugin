package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.cert.X509Certificate;
import java.time.Period;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.sdk.client.api.identity.UsernameProvider;
import org.eclipse.milo.opcua.sdk.client.api.config.OpcUaClientConfigBuilder;
import org.eclipse.milo.opcua.stack.client.security.ClientCertificateValidator;
import org.eclipse.milo.opcua.stack.core.security.SecurityPolicy;
import org.eclipse.milo.opcua.stack.core.types.enumerated.MessageSecurityMode;
import org.eclipse.milo.opcua.stack.core.types.enumerated.UserTokenType;
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText;
import org.eclipse.milo.opcua.stack.core.util.SelfSignedCertificateBuilder;
import org.eclipse.milo.opcua.stack.core.util.SelfSignedCertificateGenerator;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UShort;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.ULong;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

class OpcUaServerRuntimeIntegrationTest {
  @Test
  void bothAuthenticatedModesRequireCompleteCredentials() {
    List<OpcUaPublishedVariable> variables = Collections.singletonList(
        new OpcUaPublishedVariable("Counter", "Counter", "Int32", "", "0"));
    IllegalArgumentException missingCredentials = org.junit.jupiter.api.Assertions.assertThrows(
        IllegalArgumentException.class, () -> OpcUaServerRuntime.start("127.0.0.1", "127.0.0.1",
            4844, "/test/", "urn:test:validation", variables, "Basic256Sha256",
            "SignAndEncrypt", "", "", null));
    assertTrue(missingCredentials.getMessage().contains("username and password"));

    IllegalArgumentException missingNoSecurityCredentials = org.junit.jupiter.api.Assertions.assertThrows(
        IllegalArgumentException.class, () -> OpcUaServerRuntime.start("127.0.0.1", "127.0.0.1",
            4844, "/test/", "urn:test:validation", variables, "None", "None",
            "operator", "", true, null));
    assertTrue(missingNoSecurityCredentials.getMessage().contains("both a username and password"));
  }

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
  void pdiStepPublishesNoSecurityUsernameAuthenticationWithoutCertificates() throws Exception {
    String endpoint = System.getenv("OPCUA_SERVER_USERNAME_TEST_ENDPOINT");
    String username = System.getenv("OPCUA_SERVER_TEST_USERNAME");
    String password = System.getenv("OPCUA_SERVER_TEST_PASSWORD");
    Assumptions.assumeTrue(endpoint != null && !endpoint.trim().isEmpty()
            && username != null && !username.isEmpty() && password != null && !password.isEmpty(),
        "Set the temporary endpoint and credentials while the Pan username-auth fixture is running");
    OpcUaClient client = noSecurityClient(endpoint.trim(), username, password);
    boolean connected = false;
    try {
      client.connect().get(15, TimeUnit.SECONDS);
      connected = true;
      UShort namespaceIndex = client.readNamespaceTable().getIndex("urn:pentaho:pdi:opcua:server:test");
      assertNotNull(namespaceIndex);
      assertEquals(22, client.readValue(0.0, TimestampsToReturn.Both,
          new NodeId(namespaceIndex, "Temperature")).get(10, TimeUnit.SECONDS).getValue().getValue());
      assertEquals(101, client.readValue(0.0, TimestampsToReturn.Both,
          new NodeId(namespaceIndex, "Pressure")).get(10, TimeUnit.SECONDS).getValue().getValue());

      OpcUaClient invalidClient = noSecurityClient(endpoint.trim(), username,
          java.util.UUID.randomUUID().toString());
      try {
        org.junit.jupiter.api.Assertions.assertThrows(java.util.concurrent.ExecutionException.class,
            () -> invalidClient.connect().get(15, TimeUnit.SECONDS));
      } finally {
        try { invalidClient.disconnect().get(5, TimeUnit.SECONDS); } catch (Exception ignored) { }
      }

      String kettleHome = System.getenv("KETTLE_HOME");
      assertTrue(kettleHome != null && !kettleHome.trim().isEmpty(),
          "Pan test must use an isolated KETTLE_HOME");
      Path serverIdentity = java.nio.file.Paths.get(kettleHome).resolve("opcua-server");
      assertTrue(Files.notExists(serverIdentity.resolve("server.der")));
      assertTrue(Files.notExists(serverIdentity.resolve("server.pk8")));
      assertTrue(Files.notExists(serverIdentity.resolve("trust-list")));
    } finally {
      if (connected) {
        try { client.disconnect().get(5, TimeUnit.SECONDS); } catch (Exception ignored) { }
      }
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
  void pdiMultiSourceGatewayPublishesIndependentValuesAndDiagnostics() throws Exception {
    String endpoint = System.getenv("OPCUA_SERVER_STEP_TEST_ENDPOINT");
    String sourceEndpoint = System.getenv("OPCUA_SOURCE_B_ENDPOINT");
    Assumptions.assumeTrue(endpoint != null && !endpoint.trim().isEmpty()
            && sourceEndpoint != null && !sourceEndpoint.trim().isEmpty(),
        "Set the gateway and SourceB endpoints while the multi-source Pan fixture is running");
    OpcUaClient client = OpcUaClient.create(endpoint.trim());
    OpcUaClient sourceClient = OpcUaClient.create(sourceEndpoint.trim());
    boolean clientConnected = false;
    boolean sourceConnected = false;
    try {
      client.connect().get(15, TimeUnit.SECONDS);
      clientConnected = true;
      sourceClient.connect().get(15, TimeUnit.SECONDS);
      sourceConnected = true;
      UShort namespaceIndex = client.readNamespaceTable()
          .getIndex("urn:pentaho:pdi:opcua:multi-source");
      assertNotNull(namespaceIndex, "The shared gateway namespace must be available");
      UShort sourceNamespaceIndex = sourceClient.readNamespaceTable()
          .getIndex("urn:raspberry:wii-remote-adapter");
      assertNotNull(sourceNamespaceIndex, "SourceB simulator namespace must be available");

      long deadline = System.currentTimeMillis() + 15000;
      Object temperature = null;
      Object sequence = null;
      Object sourceATime = null;
      Object sourceBTime = null;
      String sourceAFreshness = "UNKNOWN";
      while (System.currentTimeMillis() < deadline) {
        temperature = readObject(client, namespaceIndex, "TemperatureA");
        sequence = readObject(client, namespaceIndex, "SequenceB");
        sourceATime = readObject(client, namespaceIndex, "Diagnose/SourceA/LastInputAt");
        sourceBTime = readObject(client, namespaceIndex, "Diagnose/SourceB/LastInputAt");
        sourceAFreshness = readString(client, namespaceIndex, "Diagnose/SourceA/Freshness");
        if (sourceATime != null && sourceBTime != null && sequence instanceof ULong
            && "STALE".equals(sourceAFreshness)) break;
        Thread.sleep(100L);
      }
      assertNotNull(sourceATime, "SourceA gateway receive time must be populated");
      assertNotNull(sourceBTime, "SourceB gateway receive time must be populated");
      assertTrue(temperature instanceof Number && Double.isFinite(((Number) temperature).doubleValue()),
          "SourceA must update only its Double target");
      assertTrue(sequence instanceof ULong && ((ULong) sequence).longValue() > 0,
          "SourceB must update its UInt64 target with the simulator sequence");
      Object sourceSequence = readObject(sourceClient, sourceNamespaceIndex, "Sequence");
      long targetSequence = ((ULong) sequence).longValue();
      long currentSourceSequence = ((ULong) sourceSequence).longValue();
      assertTrue(currentSourceSequence >= targetSequence
              && currentSourceSequence - targetSequence <= 30,
          "SequenceB must match a recent SourceB Sequence value within the two-second age window; source="
              + currentSourceSequence + ", target=" + targetSequence);
      assertEquals("UNKNOWN", readString(client, namespaceIndex, "Diagnose/SourceA/SourceState"));
      assertEquals("UNKNOWN", readString(client, namespaceIndex, "Diagnose/SourceB/SourceState"));
      assertEquals("STALE", sourceAFreshness);
      assertEquals("UNMONITORED", readString(client, namespaceIndex, "Diagnose/SourceB/Freshness"));

      long stoppedATime = readDateMillis(client, namespaceIndex, "Diagnose/SourceA/LastInputAt");
      double stoppedAValue = ((Number) temperature).doubleValue();
      long initialSequence = ((ULong) sequence).longValue();
      long initialBTime = readDateMillis(client, namespaceIndex, "Diagnose/SourceB/LastInputAt");
      long laterSequence = initialSequence;
      deadline = System.currentTimeMillis() + 5000;
      while (System.currentTimeMillis() < deadline && laterSequence <= initialSequence) {
        Thread.sleep(250L);
        temperature = readObject(client, namespaceIndex, "TemperatureA");
        sequence = readObject(client, namespaceIndex, "SequenceB");
        laterSequence = ((ULong) sequence).longValue();
      }
      assertTrue(laterSequence > initialSequence,
          "SourceB's Sequence target must continue changing while SourceA has its own target");
      assertEquals(stoppedAValue, ((Number) temperature).doubleValue(),
          "SourceB rows must not overwrite SourceA's last TemperatureA value");
      assertEquals(stoppedATime,
          readDateMillis(client, namespaceIndex, "Diagnose/SourceA/LastInputAt"),
          "SourceA gateway receive time must stay fixed after its input becomes silent");
      assertTrue(readDateMillis(client, namespaceIndex, "Diagnose/SourceB/LastInputAt") > initialBTime,
          "SourceB gateway receive time must continue to advance");
    } finally {
      if (clientConnected) client.disconnect().get(10, TimeUnit.SECONDS);
      if (sourceConnected) sourceClient.disconnect().get(10, TimeUnit.SECONDS);
    }
  }

  @Test
  void pdiMultiSourceGatewayMarksBothSilentSourcesStale() throws Exception {
    String endpoint = System.getenv("OPCUA_SERVER_STEP_TEST_ENDPOINT");
    Assumptions.assumeTrue(endpoint != null && !endpoint.trim().isEmpty(),
        "Set the gateway endpoint while the silent-source Pan fixture is running");
    OpcUaClient client = OpcUaClient.create(endpoint.trim());
    boolean connected = false;
    try {
      client.connect().get(15, TimeUnit.SECONDS);
      connected = true;
      UShort namespaceIndex = client.readNamespaceTable()
          .getIndex("urn:pentaho:pdi:opcua:multi-source");
      assertNotNull(namespaceIndex);

      long deadline = System.currentTimeMillis() + 15000;
      long sourceATime = 0;
      long sourceBTime = 0;
      while (System.currentTimeMillis() < deadline && (sourceATime == 0 || sourceBTime == 0)) {
        sourceATime = readDateMillisOrZero(client, namespaceIndex, "Diagnose/SourceA/LastInputAt");
        sourceBTime = readDateMillisOrZero(client, namespaceIndex, "Diagnose/SourceB/LastInputAt");
        if (sourceATime == 0 || sourceBTime == 0) Thread.sleep(100L);
      }
      assertTrue(sourceATime > 0, "SourceA must deliver its initial row");
      assertTrue(sourceBTime > 0, "SourceB must deliver its initial row");

      deadline = System.currentTimeMillis() + 4000;
      String sourceAFreshness = "UNKNOWN";
      String sourceBFreshness = "UNKNOWN";
      while (System.currentTimeMillis() < deadline) {
        sourceAFreshness = readString(client, namespaceIndex, "Diagnose/SourceA/Freshness");
        sourceBFreshness = readString(client, namespaceIndex, "Diagnose/SourceB/Freshness");
        if ("STALE".equals(sourceAFreshness) && "STALE".equals(sourceBFreshness)) break;
        Thread.sleep(100L);
      }

      String observedSourceAFreshness = sourceAFreshness;
      String observedSourceBFreshness = sourceBFreshness;
      org.junit.jupiter.api.Assertions.assertAll(
          () -> assertEquals("STALE", observedSourceAFreshness,
              "SourceA must become stale while its poll remains connected but produces no new row"),
          () -> assertEquals("STALE", observedSourceBFreshness,
              "SourceB must become stale independently while its poll remains connected but produces no new row"));
      assertEquals(sourceATime,
          readDateMillis(client, namespaceIndex, "Diagnose/SourceA/LastInputAt"),
          "SourceA input time must not advance before the next polling interval");
      assertEquals(sourceBTime,
          readDateMillis(client, namespaceIndex, "Diagnose/SourceB/LastInputAt"),
          "SourceB input time must not advance before the next polling interval");
    } finally {
      if (connected) client.disconnect().get(10, TimeUnit.SECONDS);
    }
  }

  @Test
  void pdiMultiSourceGatewayRefreshesOnlySourceBAfterBothBecomeStale() throws Exception {
    String endpoint = System.getenv("OPCUA_SERVER_STEP_TEST_ENDPOINT");
    Assumptions.assumeTrue(endpoint != null && !endpoint.trim().isEmpty(),
        "Set the gateway endpoint while the stale-then-resume Pan fixture is running");
    OpcUaClient client = OpcUaClient.create(endpoint.trim());
    boolean connected = false;
    try {
      client.connect().get(15, TimeUnit.SECONDS);
      connected = true;
      UShort namespaceIndex = client.readNamespaceTable()
          .getIndex("urn:pentaho:pdi:opcua:multi-source");
      assertNotNull(namespaceIndex);

      long deadline = System.currentTimeMillis() + 15000;
      long sourceATime = 0;
      long sourceBTime = 0;
      while (System.currentTimeMillis() < deadline && (sourceATime == 0 || sourceBTime == 0)) {
        sourceATime = readDateMillisOrZero(client, namespaceIndex, "Diagnose/SourceA/LastInputAt");
        sourceBTime = readDateMillisOrZero(client, namespaceIndex, "Diagnose/SourceB/LastInputAt");
        if (sourceATime == 0 || sourceBTime == 0) Thread.sleep(100L);
      }
      assertTrue(sourceATime > 0, "SourceA must deliver before going silent");
      assertTrue(sourceBTime > 0, "SourceB must deliver before going silent");

      deadline = System.currentTimeMillis() + 11000;
      while (System.currentTimeMillis() < deadline) {
        if ("STALE".equals(readString(client, namespaceIndex, "Diagnose/SourceA/Freshness"))
            && "STALE".equals(readString(client, namespaceIndex, "Diagnose/SourceB/Freshness"))) break;
        Thread.sleep(100L);
      }
      assertEquals("STALE", readString(client, namespaceIndex, "Diagnose/SourceA/Freshness"));
      assertEquals("STALE", readString(client, namespaceIndex, "Diagnose/SourceB/Freshness"));
      assertEquals(sourceATime, readDateMillis(client, namespaceIndex, "Diagnose/SourceA/LastInputAt"));
      assertEquals(sourceBTime, readDateMillis(client, namespaceIndex, "Diagnose/SourceB/LastInputAt"));

      deadline = System.currentTimeMillis() + 5000;
      long resumedBTime = sourceBTime;
      Object sequenceBeforeResume = readObject(client, namespaceIndex, "SequenceB");
      Object sequenceAfterResume = sequenceBeforeResume;
      while (System.currentTimeMillis() < deadline && resumedBTime <= sourceBTime) {
        Thread.sleep(100L);
        resumedBTime = readDateMillis(client, namespaceIndex, "Diagnose/SourceB/LastInputAt");
        sequenceAfterResume = readObject(client, namespaceIndex, "SequenceB");
      }
      assertTrue(resumedBTime > sourceBTime, "SourceB must publish a new input after both sources go stale");
      assertFalse(java.util.Objects.equals(sequenceBeforeResume, sequenceAfterResume),
          "SourceB's published sequence value must update when its input resumes");

      for (int sample = 0; sample < 10; sample++) {
        assertEquals("STALE", readString(client, namespaceIndex, "Diagnose/SourceA/Freshness"),
            "silent SourceA must remain stale while SourceB resumes");
        assertEquals("FRESH", readString(client, namespaceIndex, "Diagnose/SourceB/Freshness"),
            "SourceB freshness must remain fresh after the timer's next refresh");
        assertEquals(sourceATime, readDateMillis(client, namespaceIndex, "Diagnose/SourceA/LastInputAt"));
        assertEquals(resumedBTime, readDateMillis(client, namespaceIndex, "Diagnose/SourceB/LastInputAt"));
        Thread.sleep(100L);
      }
    } finally {
      if (connected) client.disconnect().get(10, TimeUnit.SECONDS);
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

  @Test
  void sourceDiagnosticsExposeIndependentGatewayTimesStatesAndFreshness() throws Exception {
    int port = availablePort();
    String namespace = "urn:test:pdi:source-diagnostics:" + port;
    List<OpcUaPublishedVariable> variables = java.util.Arrays.asList(
        new OpcUaPublishedVariable("TemperatureA", "TemperatureA", "Double", "value_native", "0",
            "SourceA", "Temperature"),
        new OpcUaPublishedVariable("SpeedB", "SpeedB", "Double", "value_native", "0",
            "SourceB", "Speed"));
    List<OpcUaSourceDiagnostic> sources = java.util.Arrays.asList(
        new OpcUaSourceDiagnostic("SourceA", 1000), new OpcUaSourceDiagnostic("SourceB", 0));
    OpcUaServerRuntime runtime = OpcUaServerRuntime.start("127.0.0.1", "127.0.0.1", port,
        "/diagnostics/", namespace, variables, "None", "None", "", "", false, null,
        true, sources);
    OpcUaClient client = null;
    try {
      client = OpcUaClient.create("opc.tcp://127.0.0.1:" + port + "/diagnostics/");
      client.connect().get(15, TimeUnit.SECONDS);
      UShort namespaceIndex = client.readNamespaceTable().getIndex(namespace);
      assertNotNull(namespaceIndex);
      NodeId diagnoseFolder = new NodeId(namespaceIndex, "Diagnose");
      assertTrue(client.getAddressSpace().browseNodes(org.eclipse.milo.opcua.stack.core.Identifiers.ObjectsFolder)
          .stream().anyMatch(node -> "Diagnose".equals(node.getBrowseName().getName())
              && diagnoseFolder.equals(node.getNodeId())));

      assertEquals("UNKNOWN", readString(client, namespaceIndex, "Diagnose/SourceA/SourceState"));
      assertEquals("UNKNOWN", readString(client, namespaceIndex, "Diagnose/SourceA/Freshness"));
      assertEquals("UNMONITORED", readString(client, namespaceIndex, "Diagnose/SourceB/Freshness"));
      assertEquals(null, readObject(client, namespaceIndex, "Diagnose/SourceA/LastInputAt"));

      long now = System.currentTimeMillis();
      runtime.update("TemperatureA", 21.5d);
      runtime.recordInput("SourceA", new java.util.Date(now));
      assertEquals(21.5d, readObject(client, namespaceIndex, "TemperatureA"));
      assertNotNull(readObject(client, namespaceIndex, "Diagnose/SourceA/LastInputAt"));
      assertEquals("FRESH", readString(client, namespaceIndex, "Diagnose/SourceA/Freshness"));
      assertEquals("UNKNOWN", readString(client, namespaceIndex, "Diagnose/SourceB/SourceState"));
      assertEquals("UNMONITORED", readString(client, namespaceIndex, "Diagnose/SourceB/Freshness"));

      runtime.updateSourceState("SourceA", "DISCONNECTED");
      assertEquals("DISCONNECTED", readString(client, namespaceIndex, "Diagnose/SourceA/SourceState"));
      long staleDeadline = System.currentTimeMillis() + 3000;
      while (System.currentTimeMillis() < staleDeadline
          && !"STALE".equals(readString(client, namespaceIndex, "Diagnose/SourceA/Freshness"))) {
        Thread.sleep(50L);
      }
      assertEquals("STALE", readString(client, namespaceIndex, "Diagnose/SourceA/Freshness"),
          "Freshness must age out even when no new input rows are recorded");
      assertEquals("UNMONITORED", readString(client, namespaceIndex, "Diagnose/SourceB/Freshness"));

      runtime.update("SpeedB", 1200d);
      runtime.recordInput("SourceB", new java.util.Date(now + 2000));
      assertEquals(1200d, readObject(client, namespaceIndex, "SpeedB"));
      assertEquals("UNMONITORED", readString(client, namespaceIndex, "Diagnose/SourceB/Freshness"));
    } finally {
      if (client != null) client.disconnect().get(10, TimeUnit.SECONDS);
      runtime.shutdown();
    }
  }

  private static Object readObject(OpcUaClient client, UShort namespaceIndex, String nodeId)
      throws Exception {
    return client.readValue(0.0, TimestampsToReturn.Both, new NodeId(namespaceIndex, nodeId))
        .get(10, TimeUnit.SECONDS).getValue().getValue();
  }

  private static String readString(OpcUaClient client, UShort namespaceIndex, String nodeId)
      throws Exception {
    return String.valueOf(readObject(client, namespaceIndex, nodeId));
  }

  private static long readDateMillisOrZero(OpcUaClient client, UShort namespaceIndex, String nodeId)
      throws Exception {
    Object value = readObject(client, namespaceIndex, nodeId);
    if (!(value instanceof org.eclipse.milo.opcua.stack.core.types.builtin.DateTime)) return 0L;
    return ((org.eclipse.milo.opcua.stack.core.types.builtin.DateTime) value).getJavaDate().getTime();
  }

  private static long readDateMillis(OpcUaClient client, UShort namespaceIndex, String nodeId)
      throws Exception {
    Object value = readObject(client, namespaceIndex, nodeId);
    assertTrue(value instanceof org.eclipse.milo.opcua.stack.core.types.builtin.DateTime,
        "Expected OPC UA DateTime at " + nodeId);
    return ((org.eclipse.milo.opcua.stack.core.types.builtin.DateTime) value).getJavaDate().getTime();
  }

  @Test
  void noSecurityServerDoesNotCreateOrRequireCertificateIdentity() throws Exception {
    int port = availablePort();
    Path securityDirectory = Files.createTempDirectory("pdi-opcua-server-no-security-");
    OpcUaServerRuntime runtime = OpcUaServerRuntime.start("127.0.0.1", "127.0.0.1", port,
        "/test/", "urn:test:pdi:no-security:" + port,
        Collections.singletonList(new OpcUaPublishedVariable("Counter", "Counter", "Int32", "", "0")),
        "None", "None", "inactive-user", "inactive-password", false, securityDirectory);
    try {
      assertTrue(runtime.endpoints().stream().anyMatch(endpoint ->
          SecurityPolicy.None.getUri().equals(endpoint.getSecurityPolicyUri())
              && endpoint.getSecurityMode() == MessageSecurityMode.None),
          "NoSecurity mode must publish an anonymous None/None endpoint");
      assertTrue(java.util.Arrays.stream(runtime.endpoints().get(0).getUserIdentityTokens())
          .anyMatch(token -> token.getTokenType() == UserTokenType.Anonymous),
          "NoSecurity mode must ignore saved credentials unless username authentication is enabled");
      assertTrue(Files.notExists(securityDirectory.resolve("server.der")),
          "NoSecurity mode must not generate a server certificate");
      assertTrue(Files.notExists(securityDirectory.resolve("server.pk8")),
          "NoSecurity mode must not generate a private server key");
      assertTrue(Files.notExists(securityDirectory.resolve("trust-list")),
          "NoSecurity mode must not create or require a client trustlist");
    } finally {
      runtime.shutdown();
      deleteRecursively(securityDirectory);
    }
  }

  @Test
  void noSecurityServerCanAuthenticateUsernameWithoutCreatingCertificateIdentity() throws Exception {
    int port = availablePort();
    Path securityDirectory = Files.createTempDirectory("pdi-opcua-server-no-security-auth-");
    String username = "test-" + java.util.UUID.randomUUID();
    String password = java.util.UUID.randomUUID().toString();
    String namespace = "urn:test:pdi:no-security-auth:" + port;
    OpcUaServerRuntime runtime = OpcUaServerRuntime.start("127.0.0.1", "127.0.0.1", port,
        "/test/", namespace,
        Collections.singletonList(new OpcUaPublishedVariable("Counter", "Counter", "Int32", "", "14")),
        "None", "None", username, password, true, securityDirectory);
    OpcUaClient client = null;
    try {
      assertTrue(runtime.endpoints().stream().anyMatch(endpoint ->
          SecurityPolicy.None.getUri().equals(endpoint.getSecurityPolicyUri())
              && endpoint.getSecurityMode() == MessageSecurityMode.None
              && java.util.Arrays.stream(endpoint.getUserIdentityTokens())
                  .anyMatch(token -> token.getTokenType() == UserTokenType.UserName)),
          "NoSecurity endpoint must advertise username authentication when explicitly enabled");
      client = noSecurityClient("opc.tcp://127.0.0.1:" + port + "/test/", username, password);
      client.connect().get(15, TimeUnit.SECONDS);
      UShort namespaceIndex = client.readNamespaceTable().getIndex(namespace);
      assertNotNull(namespaceIndex);
      assertEquals(14, client.readValue(0.0, TimestampsToReturn.Both,
          new NodeId(namespaceIndex, "Counter")).get(10, TimeUnit.SECONDS).getValue().getValue());

      OpcUaClient invalidClient = noSecurityClient("opc.tcp://127.0.0.1:" + port + "/test/",
          username, java.util.UUID.randomUUID().toString());
      try {
        org.junit.jupiter.api.Assertions.assertThrows(java.util.concurrent.ExecutionException.class,
            () -> invalidClient.connect().get(15, TimeUnit.SECONDS));
      } finally {
        try { invalidClient.disconnect().get(5, TimeUnit.SECONDS); } catch (Exception ignored) { }
      }
      assertTrue(Files.notExists(securityDirectory.resolve("server.der")));
      assertTrue(Files.notExists(securityDirectory.resolve("server.pk8")));
      assertTrue(Files.notExists(securityDirectory.resolve("trust-list")));
    } finally {
      if (client != null) {
        try { client.disconnect().get(5, TimeUnit.SECONDS); } catch (Exception ignored) { }
      }
      runtime.shutdown();
      deleteRecursively(securityDirectory);
    }
  }

  @Test
  void secureServerRequiresTrustedClientCertificateAndValidUsernamePassword() throws Exception {
    int port = availablePort();
    Path securityDirectory = Files.createTempDirectory("pdi-opcua-server-security-");
    KeyPair clientKeyPair = SelfSignedCertificateGenerator.generateRsaKeyPair(2048);
    X509Certificate clientCertificate = new SelfSignedCertificateBuilder(clientKeyPair)
        .setCommonName("PDI OPC UA Test Client")
        .setApplicationUri("urn:pentaho:pdi:opcua:client")
        .setValidityPeriod(Period.ofDays(1))
        .addDnsName("localhost")
        .addIpAddress("127.0.0.1")
        .build();
    String username = "test-" + java.util.UUID.randomUUID();
    String password = java.util.UUID.randomUUID().toString();
    String namespace = "urn:test:pdi:secure-server:" + port;
    Path trustedClients = securityDirectory.resolve("trust-list/trusted/certs");
    Files.createDirectories(trustedClients);
    Files.write(trustedClients.resolve("test-client.der"), clientCertificate.getEncoded());
    OpcUaServerRuntime runtime = OpcUaServerRuntime.start("127.0.0.1", "127.0.0.1", port,
        "/secure/", namespace,
        Collections.singletonList(new OpcUaPublishedVariable("Counter", "Counter", "Int32", "", "9")),
        "Basic256Sha256", "SignAndEncrypt", username, password, securityDirectory);
    OpcUaClient validClient = secureClient(port, clientCertificate, clientKeyPair, username, password);
    try {
      assertTrue(runtime.endpoints().stream().anyMatch(endpoint ->
          SecurityPolicy.Basic256Sha256.getUri().equals(endpoint.getSecurityPolicyUri())
              && endpoint.getSecurityMode() == MessageSecurityMode.SignAndEncrypt),
          "secure endpoint must announce the configured policy and mode");
      validClient.connect().get(15, TimeUnit.SECONDS);
      UShort namespaceIndex = validClient.readNamespaceTable().getIndex(namespace);
      assertNotNull(namespaceIndex);
      assertEquals(9, validClient.readValue(0.0, TimestampsToReturn.Both,
          new NodeId(namespaceIndex, "Counter")).get(10, TimeUnit.SECONDS).getValue().getValue());

      OpcUaClient invalidClient = secureClient(port, clientCertificate, clientKeyPair, username,
          java.util.UUID.randomUUID().toString());
      try {
        java.util.concurrent.ExecutionException error = org.junit.jupiter.api.Assertions.assertThrows(
            java.util.concurrent.ExecutionException.class,
            () -> invalidClient.connect().get(15, TimeUnit.SECONDS));
        assertTrue(error.toString().contains("ExecutionException"));
      } finally {
        try { invalidClient.disconnect().get(5, TimeUnit.SECONDS); } catch (Exception ignored) { }
      }
    } finally {
      try { validClient.disconnect().get(5, TimeUnit.SECONDS); } catch (Exception ignored) { }
      runtime.shutdown();
      deleteRecursively(securityDirectory);
    }
  }

  private static OpcUaClient secureClient(int port, X509Certificate certificate, KeyPair keyPair,
      String username, String password) throws Exception {
    ClientCertificateValidator testServerValidator = new ClientCertificateValidator() {
      @Override public void validateCertificateChain(java.util.List<X509Certificate> chain) { }
      @Override public void validateCertificateChain(java.util.List<X509Certificate> chain,
          String applicationUri, String... hostnames) { }
    };
    return OpcUaClient.create("opc.tcp://127.0.0.1:" + port + "/secure/", endpoints -> endpoints.stream()
        .filter(endpoint -> SecurityPolicy.Basic256Sha256.getUri().equals(endpoint.getSecurityPolicyUri()))
        .filter(endpoint -> endpoint.getSecurityMode() == MessageSecurityMode.SignAndEncrypt)
        .findFirst(), builder -> {
          builder.setApplicationName(LocalizedText.english("PDI OPC UA Test Client"));
          builder.setApplicationUri("urn:pentaho:pdi:opcua:client");
          builder.setProductUri("urn:test:pdi:opcua:client");
          builder.setCertificate(certificate);
          builder.setKeyPair(keyPair);
          builder.setCertificateValidator(testServerValidator);
          builder.setIdentityProvider(new UsernameProvider(username, password, testServerValidator));
          return builder.build();
        });
  }

  private static OpcUaClient noSecurityClient(String endpoint, String username, String password) throws Exception {
    return OpcUaClient.create(endpoint,
        endpoints -> endpoints.stream()
            .filter(endpointDescription -> SecurityPolicy.None.getUri()
                .equals(endpointDescription.getSecurityPolicyUri()))
            .filter(endpointDescription -> endpointDescription.getSecurityMode() == MessageSecurityMode.None)
            .findFirst(),
        builder -> {
          builder.setApplicationName(LocalizedText.english("PDI no-security authentication test"));
          builder.setIdentityProvider(new UsernameProvider(username, password));
          return builder.build();
        });
  }

  private static void deleteRecursively(Path directory) throws Exception {
    if (!Files.exists(directory)) return;
    try (java.util.stream.Stream<Path> paths = Files.walk(directory)) {
      paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
        try { Files.deleteIfExists(path); } catch (java.io.IOException ignored) { }
      });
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
