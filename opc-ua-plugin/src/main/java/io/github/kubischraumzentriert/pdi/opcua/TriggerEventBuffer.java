package io.github.kubischraumzentriert.pdi.opcua;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;

/** Drops the subscription's initial baseline and buffers later changes for the PDI thread. */
final class TriggerEventBuffer {
  private final ArrayBlockingQueue<DataValue> events;
  private final AtomicBoolean initialValue = new AtomicBoolean(true);
  private final AtomicLong droppedEvents = new AtomicLong();

  TriggerEventBuffer(int capacity) {
    if (capacity < 1) throw new IllegalArgumentException("Capacity must be positive");
    events = new ArrayBlockingQueue<>(capacity);
  }

  void accept(DataValue value) {
    if (initialValue.compareAndSet(true, false)) return;
    if (!events.offer(value)) {
      events.poll();
      events.offer(value);
      droppedEvents.incrementAndGet();
    }
  }

  DataValue poll(long timeoutMs) throws InterruptedException {
    return events.poll(timeoutMs, TimeUnit.MILLISECONDS);
  }

  long getDroppedEventCount() { return droppedEvents.get(); }
}
