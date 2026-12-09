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
  private final OpcUaDiFunctionalGroupNamespace diNamespace;

  OpcUaMachineryTypesNamespace(OpcUaServer server, OpcUaDiFunctionalGroupNamespace diNamespace) {
    super(server, OpcUaModelNodeSet.MACHINERY_URI);
    this.diNamespace = diNamespace;
    getLifecycleManager().addStartupTask(this::createTypes);
  }

  private void createTypes() {
    UShort ns = getNamespaceIndex();
    UaObjectTypeNode item = addType(ns, 1004, "MachineryItemIdentificationType", true);
    UaObjectTypeNode component = addType(ns, 1005, "MachineryComponentIdentificationType", false);
    UaObjectTypeNode machine = addType(ns, 1012, "MachineIdentificationType", false);
    diNamespace.addMachineryItemSubtype(item.getNodeId());
    getNodeManager().addReference(new org.eclipse.milo.opcua.sdk.core.Reference(item.getNodeId(),
        Identifiers.HasSubtype, component.getNodeId().expanded(), true));
    getNodeManager().addReference(new org.eclipse.milo.opcua.sdk.core.Reference(item.getNodeId(),
        Identifiers.HasSubtype, machine.getNodeId().expanded(), true));
    addInverseSubtype(item.getNodeId(), new NodeId(diNamespace.getNamespaceIndex(), 1005));
    addInverseSubtype(component.getNodeId(), item.getNodeId());
    addInverseSubtype(machine.getNodeId(), item.getNodeId());
  }

  private void addInverseSubtype(NodeId subtype, NodeId baseType) {
    getNodeManager().addReference(new org.eclipse.milo.opcua.sdk.core.Reference(
        subtype, Identifiers.HasSubtype, baseType.expanded(), false));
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
