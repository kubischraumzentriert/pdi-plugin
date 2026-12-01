package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;

/** Keeps the trigger's delivered sample paired with the snapshot it caused. */
final class TriggerSnapshot {
  private TriggerSnapshot() { }

  static void replaceTriggerNodeValue(DataValue[] snapshot, NodeId[] nodeIds,
      NodeId triggerNodeId, DataValue triggerValue) {
    if (snapshot == null || nodeIds == null || snapshot.length != nodeIds.length) {
      throw new IllegalArgumentException("Snapshot values and NodeIds must have the same length");
    }
    for (int i = 0; i < nodeIds.length; i++) {
      if (triggerNodeId.equals(nodeIds[i])) snapshot[i] = triggerValue;
    }
  }
}
