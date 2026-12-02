package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Opt-in regression against the live local simulator: OPCUA_INTEGRATION_TEST=true. */
class OpcUaTriggerReaderIntegrationTest {
  @Test void subscriptionEmitsSnapshotsOfAllConfiguredNodesAfterTriggerChanges() throws Exception {
    Assumptions.assumeTrue("true".equalsIgnoreCase(System.getenv("OPCUA_INTEGRATION_TEST")),
        "Set OPCUA_INTEGRATION_TEST=true to run against the local simulator");
    String endpoint = env("OPCUA_ENDPOINT", "opc.tcp://127.0.0.1:4841/wii/");
    String namespace = env("OPCUA_NAMESPACE", "urn:raspberry:wii-remote-adapter");
    OpcUaConnection connection = OpcUaConnection.create(endpoint, "None", "None", "", "", "");
    try {
      connection.getClient().connect().get(15, TimeUnit.SECONDS);
      NodeId trigger = NodeIdSpec.resolve("Sequence", namespace, connection.getClient());
      NodeId acceleration = NodeIdSpec.resolve("AccelX", namespace, connection.getClient());
      DataValue before = connection.getClient().readValue(0.0, TimestampsToReturn.Both, trigger)
          .get(10, TimeUnit.SECONDS);
      try (OpcUaTriggerReader reader = new OpcUaTriggerReader(connection.getClient(), trigger,
          new NodeId[] {trigger, acceleration}, 0.0, 5_000)) {
        reader.checkConnection();
        Object previous = before.getValue().getValue();
        for (int capture = 1; capture <= 3; capture++) {
          DataValue[] snapshot = reader.nextSnapshot(10_000);
          assertNotNull(snapshot, "simulator should publish trigger changes at a 5-second interval");
          assertEquals(2, snapshot.length, "one full read must include every selected node");
          Object sequence = snapshot[0].getValue().getValue();
          assertNotEquals(previous, sequence,
              "each capture must retain its own Sequence notification, even when notifications are batched");
          previous = sequence;
        }
      }
    } finally {
      connection.close();
    }
  }

  @Test void positiveAbsoluteDeadbandIsAcceptedForNumericTriggerNodes() throws Exception {
    Assumptions.assumeTrue("true".equalsIgnoreCase(System.getenv("OPCUA_INTEGRATION_TEST")),
        "Set OPCUA_INTEGRATION_TEST=true to run against the local simulator");
    String endpoint = env("OPCUA_ENDPOINT", "opc.tcp://127.0.0.1:4841/wii/");
    String namespace = env("OPCUA_NAMESPACE", "urn:raspberry:wii-remote-adapter");
    OpcUaConnection connection = OpcUaConnection.create(endpoint, "None", "None", "", "", "");
    try {
      connection.getClient().connect().get(15, TimeUnit.SECONDS);
      NodeId trigger = NodeIdSpec.resolve("Sequence", namespace, connection.getClient());
      Object before = connection.getClient().readValue(0.0, TimestampsToReturn.Both, trigger)
          .get(10, TimeUnit.SECONDS).getValue().getValue();
      try (OpcUaTriggerReader reader = new OpcUaTriggerReader(connection.getClient(), trigger,
          new NodeId[] {trigger}, 0.5, 100)) {
        DataValue[] snapshot = reader.nextSnapshot(10_000);
        assertNotNull(snapshot, "absolute deadband should allow a capture after the threshold is crossed");
        long beforeValue = ((Number) before).longValue();
        long afterValue = ((Number) snapshot[0].getValue().getValue()).longValue();
        org.junit.jupiter.api.Assertions.assertTrue(afterValue - beforeValue >= 1,
            "capture must follow a Sequence change larger than the configured deadband");
      }
    } finally {
      connection.close();
    }
  }

  private static String env(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.trim().isEmpty() ? fallback : value.trim();
  }
}
