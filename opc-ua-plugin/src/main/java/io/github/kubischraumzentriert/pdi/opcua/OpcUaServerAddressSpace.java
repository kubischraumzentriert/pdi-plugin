package io.github.kubischraumzentriert.pdi.opcua;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.milo.opcua.sdk.core.AccessLevel;
import org.eclipse.milo.opcua.sdk.core.Reference;
import org.eclipse.milo.opcua.sdk.server.OpcUaServer;
import org.eclipse.milo.opcua.sdk.server.api.ManagedNamespaceWithLifecycle;
import org.eclipse.milo.opcua.sdk.server.api.DataItem;
import org.eclipse.milo.opcua.sdk.server.api.EventItem;
import org.eclipse.milo.opcua.sdk.server.api.MonitoredItem;
import org.eclipse.milo.opcua.sdk.server.nodes.UaFolderNode;
import org.eclipse.milo.opcua.sdk.server.nodes.UaVariableNode;
import org.eclipse.milo.opcua.sdk.server.util.SubscriptionModel;
import org.eclipse.milo.opcua.stack.core.Identifiers;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.DateTime;
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName;
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode;
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UShort;

final class OpcUaServerAddressSpace extends ManagedNamespaceWithLifecycle {
  private final List<OpcUaPublishedVariable> definitions;
  private final Map<String, UaVariableNode> nodes = new LinkedHashMap<>();
  private final SubscriptionModel subscriptionModel;

  OpcUaServerAddressSpace(OpcUaServer server, String namespaceUri,
      List<OpcUaPublishedVariable> definitions) {
    super(server, namespaceUri);
    this.definitions = definitions;
    subscriptionModel = new SubscriptionModel(server, this);
    getLifecycleManager().addLifecycle(subscriptionModel);
    getLifecycleManager().addStartupTask(this::createNodes);
  }

  public void onDataItemsCreated(List<DataItem> items) { subscriptionModel.onDataItemsCreated(items); }
  public void onDataItemsModified(List<DataItem> items) { subscriptionModel.onDataItemsModified(items); }
  public void onDataItemsDeleted(List<DataItem> items) { subscriptionModel.onDataItemsDeleted(items); }
  public void onMonitoringModeChanged(List<MonitoredItem> items) { subscriptionModel.onMonitoringModeChanged(items); }
  public void onEventItemsCreated(List<EventItem> items) { }
  public void onEventItemsModified(List<EventItem> items) { }
  public void onEventItemsDeleted(List<EventItem> items) { }

  Map<String, UaVariableNode> getNodes() { return nodes; }

  void update(String nodeId, Object value) {
    UaVariableNode node = nodes.get(nodeId);
    if (node == null) throw new IllegalArgumentException("No configured OPC UA variable for NodeId '" + nodeId + "'.");
    DateTime now = DateTime.now();
    node.setValue(new DataValue(new Variant(value), StatusCode.GOOD, now, now));
  }

  private void createNodes() {
    UShort index = getNamespaceIndex();
    UaFolderNode folder = new UaFolderNode(getNodeContext(), new NodeId(index, "PDI"),
        new QualifiedName(index, "PDI"), LocalizedText.english("PDI"));
    getNodeManager().addNode(folder);
    getNodeManager().addReference(new Reference(Identifiers.ObjectsFolder,
        Identifiers.Organizes, folder.getNodeId().expanded(), true));

    for (OpcUaPublishedVariable definition : definitions) {
      Object value = OpcUaServerValueConverter.convertInitialValue(
          definition.getInitialValue(), definition.getDataType());
      NodeId nodeId = new NodeId(index, definition.getNodeId());
      UaVariableNode node = UaVariableNode.builder(getNodeContext())
          .setNodeId(nodeId)
          .setBrowseName(new QualifiedName(index, definition.getBrowseName()))
          .setDisplayName(LocalizedText.english(definition.getBrowseName()))
          .setDescription(LocalizedText.english("Published by Pentaho Data Integration"))
          .setDataType(dataTypeId(definition.getDataType()))
          .setTypeDefinition(Identifiers.BaseDataVariableType)
          .setValueRank(-1)
          .setAccessLevel(AccessLevel.CurrentRead)
          .setUserAccessLevel(AccessLevel.CurrentRead)
          .setValue(new DataValue(new Variant(value), StatusCode.GOOD, DateTime.now(), DateTime.now()))
          .buildAndAdd();
      folder.addOrganizes(node);
      nodes.put(definition.getNodeId(), node);
    }
  }

  private static NodeId dataTypeId(String type) {
    switch (OpcUaWriteValueConverter.canonicalType(type)) {
      case "Boolean": return Identifiers.Boolean;
      case "SByte": return Identifiers.SByte;
      case "Byte": return Identifiers.Byte;
      case "Int16": return Identifiers.Int16;
      case "UInt16": return Identifiers.UInt16;
      case "Int32": return Identifiers.Int32;
      case "UInt32": return Identifiers.UInt32;
      case "Int64": return Identifiers.Int64;
      case "UInt64": return Identifiers.UInt64;
      case "Float": return Identifiers.Float;
      case "Double": return Identifiers.Double;
      case "String": return Identifiers.String;
      case "DateTime": return Identifiers.DateTime;
      case "Guid": return Identifiers.Guid;
      case "ByteString": return Identifiers.ByteString;
      default: throw new IllegalArgumentException("Unsupported OPC UA data type: " + type);
    }
  }
}
