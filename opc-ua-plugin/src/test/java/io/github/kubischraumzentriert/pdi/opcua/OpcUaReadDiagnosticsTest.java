package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode;
import org.junit.jupiter.api.Test;

class OpcUaReadDiagnosticsTest {
  @Test
  void routesByStatusSeverityBitsAndKeepsUncertainOptional() {
    StatusCode badWithInfoBits = new StatusCode(0x80000400L);
    StatusCode uncertainWithInfoBits = new StatusCode(0x40000001L);

    assertEquals(OpcUaReadDiagnostics.BAD_STATUS,
        OpcUaReadDiagnostics.measurementErrorCode(badWithInfoBits, true, false));
    assertEquals(OpcUaReadDiagnostics.UNCERTAIN_STATUS,
        OpcUaReadDiagnostics.measurementErrorCode(uncertainWithInfoBits, true, true));
    assertNull(OpcUaReadDiagnostics.measurementErrorCode(StatusCode.GOOD, true, true));
    assertNull(OpcUaReadDiagnostics.measurementErrorCode(uncertainWithInfoBits, true, false));
  }

  @Test
  void errorPathIsRequiredOnlyWhenAnyOptionalErrorOutputIsEnabled() {
    assertFalse(OpcUaReadDiagnostics.requiresErrorPath(false, false, false));
    assertTrue(OpcUaReadDiagnostics.requiresErrorPath(true, false, false));
    assertTrue(OpcUaReadDiagnostics.requiresErrorPath(false, true, false));
    assertTrue(OpcUaReadDiagnostics.requiresErrorPath(false, false, true));
  }

  @Test
  void reportsOnlyNewlyObservedQueueDrops() {
    assertEquals(3, OpcUaReadDiagnostics.unreportedDropCount(8, 5));
    assertEquals(0, OpcUaReadDiagnostics.unreportedDropCount(8, 8));
    assertEquals(0, OpcUaReadDiagnostics.unreportedDropCount(7, 8));
  }
}
