package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Objects;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.DateTime;
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode;

/** Counts independent value, status, and source-time changes for one observation window. */
final class OpcUaActivityMetrics {
  private final long intervalMs;
  private int samples;
  private int readableSamples;
  private long valueChanges;
  private long statusChanges;
  private long sourceTimestampProgress;
  private long missingSourceTimestamps;
  private long unreadableSamples;
  private long observationGaps;
  private Object previousValue;
  private Long previousStatus;
  private Long previousSourceTimestamp;
  private long previousProbeMillis;

  OpcUaActivityMetrics(long intervalMs) {
    this.intervalMs = intervalMs;
  }

  void observe(DataValue value, long probeStartedMillis) {
    samples++;
    if (previousProbeMillis > 0 && probeStartedMillis - previousProbeMillis > gapThresholdMs()) {
      observationGaps++;
    }
    previousProbeMillis = probeStartedMillis;

    StatusCode status = value == null ? null : value.getStatusCode();
    Object currentValue = value == null || value.getValue() == null
        ? null : value.getValue().getValue();
    long statusValue = status == null ? Long.MIN_VALUE : status.getValue();
    boolean readable = status != null && !status.isBad() && value.getValue() != null;
    if (!readable) unreadableSamples++;
    else readableSamples++;

    DateTime sourceTime = value == null ? null : value.getSourceTime();
    Long currentSourceTime = sourceTime == null || sourceTime.isNull()
        ? null : sourceTime.getJavaDate().getTime();
    if (currentSourceTime == null) {
      missingSourceTimestamps++;
    }

    if (readableSamples > 1) {
      if (readable && !Objects.deepEquals(previousValue, currentValue)) valueChanges++;
    }
    if (samples > 1) {
      if (previousStatus != null && previousStatus.longValue() != statusValue) statusChanges++;
      if (currentSourceTime != null && previousSourceTimestamp != null
          && currentSourceTime.longValue() > previousSourceTimestamp.longValue()) {
        sourceTimestampProgress++;
      }
    }
    if (readable) previousValue = currentValue;
    previousStatus = statusValue;
    if (currentSourceTime != null) previousSourceTimestamp = currentSourceTime;
  }

  int getSamples() { return samples; }
  int getReadableSamples() { return readableSamples; }
  long getValueChanges() { return valueChanges; }
  long getStatusChanges() { return statusChanges; }
  long getSourceTimestampProgress() { return sourceTimestampProgress; }
  long getMissingSourceTimestamps() { return missingSourceTimestamps; }
  long getUnreadableSamples() { return unreadableSamples; }
  long getObservationGaps() { return observationGaps; }

  String getResult(boolean complete) {
    if (!complete) return "INCOMPLETE";
    if (readableSamples == 0) return "UNREADABLE";
    if (readableSamples == 1) return "INSUFFICIENT_READABLE_SAMPLES";
    return valueChanges == 0 ? "UNCHANGED_IN_WINDOW" : "VALUE_CHANGED";
  }

  private long gapThresholdMs() {
    return Math.max(intervalMs * 2, intervalMs + 1000);
  }
}
