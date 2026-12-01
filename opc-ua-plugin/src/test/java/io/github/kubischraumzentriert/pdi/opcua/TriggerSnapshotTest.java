package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant;
import org.junit.jupiter.api.Test;

class TriggerSnapshotTest {
  @Test void triggerValueUsesNotificationSampleInsteadOfLaterCurrentRead() {
    NodeId sequence = new NodeId(2, "Sequence");
    NodeId accelX = new NodeId(2, "AccelX");
    DataValue eventSequence = value(15L);
    DataValue[] snapshot = {value(18L), value(0.25)};

    TriggerSnapshot.replaceTriggerNodeValue(snapshot,
        new NodeId[] {sequence, accelX}, sequence, eventSequence);

    assertEquals(eventSequence, snapshot[0]);
    assertEquals(value(0.25), snapshot[1]);
  }

  @Test void triggerValueReplacesEverySelectedAliasOfTheTriggerNode() {
    NodeId sequence = new NodeId(2, "Sequence");
    DataValue eventSequence = value(15L);
    DataValue[] snapshot = {value(18L), value(18L)};

    TriggerSnapshot.replaceTriggerNodeValue(snapshot,
        new NodeId[] {sequence, sequence}, sequence, eventSequence);

    assertEquals(eventSequence, snapshot[0]);
    assertEquals(eventSequence, snapshot[1]);
  }

  private static DataValue value(Object value) { return new DataValue(new Variant(value)); }
}
