package io.github.kubischraumzentriert.pdi.opcua;

import java.util.function.Consumer;
import java.util.function.LongConsumer;

/** Serializes each source's input timestamp and freshness calculation/publication. */
final class OpcUaSourceFreshness {
  private final long maxAgeMs;
  private long lastInputMillis;

  OpcUaSourceFreshness(long maxAgeMs) {
    this.maxAgeMs = maxAgeMs;
  }

  synchronized void recordInput(long receivedAtMillis, long nowMillis,
      LongConsumer publishInputTime, Consumer<String> publishFreshness) {
    lastInputMillis = receivedAtMillis;
    publishInputTime.accept(receivedAtMillis);
    publishFreshness.accept(OpcUaServerAddressSpace.freshness(
        maxAgeMs, lastInputMillis, nowMillis));
  }

  synchronized void refresh(long nowMillis, Consumer<String> publishFreshness) {
    publishFreshness.accept(OpcUaServerAddressSpace.freshness(
        maxAgeMs, lastInputMillis, nowMillis));
  }
}
