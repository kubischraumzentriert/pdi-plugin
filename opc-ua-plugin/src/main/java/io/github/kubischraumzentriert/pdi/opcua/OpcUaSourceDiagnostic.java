package io.github.kubischraumzentriert.pdi.opcua;

/** Per-source freshness policy for optional server diagnostics. */
final class OpcUaSourceDiagnostic {
  private final String sourceId;
  private final long maxAgeMs;

  OpcUaSourceDiagnostic(String sourceId, long maxAgeMs) {
    this.sourceId = sourceId == null ? "" : sourceId.trim();
    this.maxAgeMs = maxAgeMs;
  }

  String getSourceId() { return sourceId; }
  long getMaxAgeMs() { return maxAgeMs; }
}
