package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode;

/** Stable classifications and event codes emitted by the OPC UA Read step. */
final class OpcUaReadDiagnostics {
  static final String BAD_STATUS = "OPCUA_BAD_STATUS";
  static final String UNCERTAIN_STATUS = "OPCUA_UNCERTAIN_STATUS";
  static final String CONNECTION_OUTAGE = "OPCUA_GAP_CONNECTION_OUTAGE";
  static final String TRIGGER_QUEUE_OVERFLOW = "OPCUA_GAP_TRIGGER_QUEUE_OVERFLOW";

  private OpcUaReadDiagnostics() { }

  static String measurementErrorCode(StatusCode status, boolean routeBad, boolean routeUncertain) {
    if (status == null) return null;
    if (status.isBad() && routeBad) return BAD_STATUS;
    if (status.isUncertain() && routeUncertain) return UNCERTAIN_STATUS;
    return null;
  }

  static boolean requiresErrorPath(boolean routeBad, boolean routeUncertain, boolean reportGaps) {
    return routeBad || routeUncertain || reportGaps;
  }

  static long unreportedDropCount(long totalDropped, long alreadyReported) {
    return Math.max(0L, totalDropped - alreadyReported);
  }
}
