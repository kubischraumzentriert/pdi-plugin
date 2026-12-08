package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class OpcUaSourceDiagnosticTest {
  @Test
  void freshnessDoesNotTreatSilenceAsFailureWithoutAnAgeLimit() {
    assertEquals("UNMONITORED", OpcUaServerAddressSpace.freshness(0, 0, 10_000));
  }

  @Test
  void freshnessIsUnknownUntilTheFirstInputAndThenUsesItsAge() {
    assertEquals("UNKNOWN", OpcUaServerAddressSpace.freshness(1000, 0, 10_000));
    assertEquals("FRESH", OpcUaServerAddressSpace.freshness(1000, 10_000, 10_999));
    assertEquals("STALE", OpcUaServerAddressSpace.freshness(1000, 10_000, 11_001));
  }

  @Test
  void distinctSourcesMayPublishTheSameSourceNodeIdToDifferentTargets() {
    OpcUaServerStep.validateConfiguration("127.0.0.1", "127.0.0.1", 4844, "urn:test:multi",
        "node_id", "source_id", "", true,
        Arrays.asList(new OpcUaSourceDiagnostic("A", 2000), new OpcUaSourceDiagnostic("B", 0)),
        Arrays.asList(variable("TempA", "A", "Temperature"),
            variable("TempB", "B", "Temperature")),
        "None", "None", "", "", false);
  }

  @Test
  void rejectsUnknownSourceAndAmbiguousSourceNodeMappings() {
    IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
        () -> OpcUaServerStep.validateConfiguration("127.0.0.1", "127.0.0.1", 4844,
            "urn:test:multi", "node_id", "source_id", "", true,
            Collections.singletonList(new OpcUaSourceDiagnostic("A", 2000)),
            Collections.singletonList(variable("Temp", "B", "Temperature")),
            "None", "None", "", "", false));
    assertEquals(true, unknown.getMessage().contains("missing from Diagnose"));

    IllegalArgumentException duplicate = assertThrows(IllegalArgumentException.class,
        () -> OpcUaServerStep.validateConfiguration("127.0.0.1", "127.0.0.1", 4844,
            "urn:test:multi", "node_id", "source_id", "", true,
            Collections.singletonList(new OpcUaSourceDiagnostic("A", 2000)),
            Arrays.asList(variable("Temp1", "A", "Temperature"),
                variable("Temp2", "A", "Temperature")),
            "None", "None", "", "", false));
    assertEquals(true, duplicate.getMessage().contains("Duplicate source mapping"));
  }

  @Test
  void existingSingleSourceMappingRemainsValidWithoutNewOptions() {
    OpcUaServerStep.validateConfiguration("127.0.0.1", "127.0.0.1", 4844, "urn:test:legacy",
        "node_id", "", "", false, Collections.emptyList(),
        Collections.singletonList(new OpcUaPublishedVariable("Temp", "Temp", "Double",
            "value_native", "0", "Temperature")),
        "None", "None", "", "", false);
  }

  private static OpcUaPublishedVariable variable(String target, String source,
      String sourceNodeId) {
    return new OpcUaPublishedVariable(target, target, "Double", "value_native", "0",
        source, sourceNodeId);
  }
}
