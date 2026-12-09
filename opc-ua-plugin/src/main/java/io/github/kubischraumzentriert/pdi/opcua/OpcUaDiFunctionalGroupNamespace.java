package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.milo.opcua.sdk.server.OpcUaServer;
import org.eclipse.milo.opcua.sdk.server.api.ManagedNamespaceWithLifecycle;
import org.eclipse.milo.opcua.sdk.server.nodes.UaObjectTypeNode;
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName;

/** Registers the DI FunctionalGroupType required by MachineryItemIdentificationType. */
final class OpcUaDiFunctionalGroupNamespace extends ManagedNamespaceWithLifecycle {
  OpcUaDiFunctionalGroupNamespace(OpcUaServer server) {
    super(server, "http://opcfoundation.org/UA/DI/");
    getLifecycleManager().addStartupTask(this::createType);
  }
  private void createType() {
    NodeId typeId = new NodeId(getNamespaceIndex(), 1005);
    UaObjectTypeNode type = UaObjectTypeNode.builder(getNodeContext()).setNodeId(typeId)
        .setBrowseName(new QualifiedName(getNamespaceIndex(), "FunctionalGroupType"))
        .setDisplayName(LocalizedText.english("FunctionalGroupType")).setIsAbstract(false).buildAndAdd();
    getNodeManager().addReference(new org.eclipse.milo.opcua.sdk.core.Reference(
        org.eclipse.milo.opcua.stack.core.Identifiers.FolderType,
        org.eclipse.milo.opcua.stack.core.Identifiers.HasSubtype, typeId.expanded(), true));
  }

  void addMachineryItemSubtype(NodeId machineryItemType) {
    NodeId functionalGroupType = new NodeId(getNamespaceIndex(), 1005);
    getNodeManager().addReference(new org.eclipse.milo.opcua.sdk.core.Reference(
        functionalGroupType, org.eclipse.milo.opcua.stack.core.Identifiers.HasSubtype,
        machineryItemType.expanded(), true));
  }

  public void onDataItemsCreated(java.util.List<org.eclipse.milo.opcua.sdk.server.api.DataItem> items) { }
  public void onDataItemsModified(java.util.List<org.eclipse.milo.opcua.sdk.server.api.DataItem> items) { }
  public void onDataItemsDeleted(java.util.List<org.eclipse.milo.opcua.sdk.server.api.DataItem> items) { }
  public void onMonitoringModeChanged(java.util.List<org.eclipse.milo.opcua.sdk.server.api.MonitoredItem> items) { }
  public void onEventItemsCreated(java.util.List<org.eclipse.milo.opcua.sdk.server.api.EventItem> items) { }
  public void onEventItemsModified(java.util.List<org.eclipse.milo.opcua.sdk.server.api.EventItem> items) { }
  public void onEventItemsDeleted(java.util.List<org.eclipse.milo.opcua.sdk.server.api.EventItem> items) { }
}
