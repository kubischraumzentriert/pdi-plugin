package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.stack.core.AttributeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.eclipse.milo.opcua.stack.core.types.structured.ReadValueId;

/** Reads the server-defined BrowseName attribute for a list of OPC UA nodes. */
final class OpcUaBrowseNames {
  private OpcUaBrowseNames() { }

  static String[] read(OpcUaClient client, NodeId[] nodeIds) throws Exception {
    List<ReadValueId> reads = new ArrayList<>(nodeIds.length);
    for (NodeId nodeId : nodeIds) {
      reads.add(ReadValueId.builder().nodeId(nodeId).attributeId(AttributeId.BrowseName.uid()).build());
    }
    DataValue[] values = client.read(0.0, TimestampsToReturn.Neither, reads)
        .thenApply(response -> response.getResults()).get(15, TimeUnit.SECONDS);
    if (values == null || values.length != nodeIds.length) {
      throw new IllegalStateException("OPC UA BrowseName read returned an unexpected number of values");
    }
    String[] names = new String[values.length];
    for (int i = 0; i < values.length; i++) {
      Object value = values[i].getValue() == null ? null : values[i].getValue().getValue();
      names[i] = value instanceof QualifiedName ? ((QualifiedName) value).getName() : null;
    }
    return names;
  }
}
