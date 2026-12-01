package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant;
import org.junit.jupiter.api.Test;

class TriggerEventBufferTest {
  @Test void firstValueIsBaselineAndLaterChangesAreDelivered() throws Exception {
    TriggerEventBuffer buffer = new TriggerEventBuffer(4);
    DataValue baseline = value(10);
    DataValue change = value(11);

    buffer.accept(baseline);
    assertNull(buffer.poll(1), "initial subscription value must not create a capture");
    buffer.accept(change);
    assertEquals(change, buffer.poll(1));
  }

  @Test void queueOverflowDropsOldestEventAndKeepsNewestChanges() throws Exception {
    TriggerEventBuffer buffer = new TriggerEventBuffer(2);
    buffer.accept(value(0)); // initial value
    DataValue first = value(1);
    DataValue second = value(2);
    DataValue newest = value(3);

    buffer.accept(first);
    buffer.accept(second);
    buffer.accept(newest);

    assertEquals(second, buffer.poll(1));
    assertEquals(newest, buffer.poll(1));
    assertNull(buffer.poll(1));
    assertEquals(1, buffer.getDroppedEventCount());
  }

  @Test void invalidCapacityIsRejected() {
    org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
        () -> new TriggerEventBuffer(0));
  }

  private static DataValue value(int value) {
    return new DataValue(new Variant(value));
  }
}
