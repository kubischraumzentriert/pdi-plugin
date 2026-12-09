package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.milo.opcua.sdk.server.OpcUaServer;
import org.eclipse.milo.opcua.sdk.server.api.ManagedNamespaceWithLifecycle;
import org.eclipse.milo.opcua.sdk.server.nodes.UaObjectTypeNode;
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UShort;
import org.eclipse.milo.opcua.stack.core.Identifiers;

/** Registers the Machinery identification types referenced by the pinned NodeSet2 instance. */
final class OpcUaMachineryTypesNamespace extends ManagedNamespaceWithLifecycle {
  OpcUaMachineryTypesNamespace(OpcUaServer server) {
    super(server, OpcUaModelNodeSet.MACHINERY_URI);
    getLifecycleManager().addStartupTask(this::createTypes);
  }

  private void createTypes() {
    UShort ns = getNamespaceIndex();
    UaObjectTypeNode item = addType(ns, 1004, "MachineryItemIdentificationType", true);
    UaObjectTypeNode component = addType(ns, 1005, "MachineryComponentIdentificationType", false);
    UaObjectTypeNode machine = addType(ns, 1012, "MachineIdentificationType", false);
    getNodeManager().addReference(new org.eclipse.milo.opcua.sdk.core.Reference(
        Identifiers.BaseObjectType, Identifiers.HasSubtype, item.getNodeId().expanded(), true));
    getNodeManager().addReference(new org.eclipse.milo.opcua.sdk.core.Reference(item.getNodeId(),
        Identifiers.HasSubtype, component.getNodeId().expanded(), true));
    getNodeManager().addReference(new org.eclipse.milo.opcua.sdk.core.Reference(item.getNodeId(),
        Identifiers.HasSubtype, machine.getNodeId().expanded(), true));
  }

  private UaObjectTypeNode addType(UShort ns, int id, String name, boolean abstractType) {
    UaObjectTypeNode node = UaObjectTypeNode.builder(getNodeContext())
        .setNodeId(new NodeId(ns, id)).setBrowseName(new QualifiedName(ns, name))
        .setDisplayName(LocalizedText.english(name)).setIsAbstract(abstractType).build();
    getNodeManager().addNode(node);
    return node;
  }

  public void onDataItemsCreated(java.util.List<org.eclipse.milo.opcua.sdk.server.api.DataItem> items) { }
  public void onDataItemsModified(java.util.List<org.eclipse.milo.opcua.sdk.server.api.DataItem> items) { }
  public void onDataItemsDeleted(java.util.List<org.eclipse.milo.opcua.sdk.server.api.DataItem> items) { }
  public void onMonitoringModeChanged(java.util.List<org.eclipse.milo.opcua.sdk.server.api.MonitoredItem> items) { }
  public void onEventItemsCreated(java.util.List<org.eclipse.milo.opcua.sdk.server.api.EventItem> items) { }
  public void onEventItemsModified(java.util.List<org.eclipse.milo.opcua.sdk.server.api.EventItem> items) { }
  public void onEventItemsDeleted(java.util.List<org.eclipse.milo.opcua.sdk.server.api.EventItem> items) { }
}
