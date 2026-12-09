package io.github.kubischraumzentriert.pdi.opcua;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Date;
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
  private final Map<String, SourceDiagnosticNodes> diagnosticNodes = new LinkedHashMap<>();
  private final List<OpcUaSourceDiagnostic> sourceDiagnostics;
  private final boolean diagnosticsEnabled;
  private final SubscriptionModel subscriptionModel;
  private final OpcUaModelNodeSet modelNodeSet;
  private final Map<String, UaVariableNode> modelVariables = new LinkedHashMap<>();

  OpcUaServerAddressSpace(OpcUaServer server, String namespaceUri,
      List<OpcUaPublishedVariable> definitions) {
    this(server, namespaceUri, definitions, false, java.util.Collections.emptyList());
  }

  OpcUaServerAddressSpace(OpcUaServer server, String namespaceUri,
      List<OpcUaPublishedVariable> definitions, boolean diagnosticsEnabled,
      List<OpcUaSourceDiagnostic> sourceDiagnostics) {
    this(server, namespaceUri, definitions, diagnosticsEnabled, sourceDiagnostics, null);
  }

  OpcUaServerAddressSpace(OpcUaServer server, String namespaceUri,
      List<OpcUaPublishedVariable> definitions, boolean diagnosticsEnabled,
      List<OpcUaSourceDiagnostic> sourceDiagnostics, OpcUaModelNodeSet modelNodeSet) {
    super(server, namespaceUri);
    this.definitions = definitions;
    this.diagnosticsEnabled = diagnosticsEnabled;
    this.sourceDiagnostics = sourceDiagnostics == null
        ? java.util.Collections.emptyList() : sourceDiagnostics;
    this.modelNodeSet = modelNodeSet;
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

  void updateModelVariable(String namespaceUri, String typedNodeId, Object value) {
    UaVariableNode node = modelVariables.get(modelKey(namespaceUri, typedNodeId));
    if (node == null) throw new IllegalArgumentException("Model target is not a loaded variable: "
        + "nsu=" + namespaceUri + "|" + typedNodeId);
    DateTime now = DateTime.now();
    node.setValue(new DataValue(new Variant(value), StatusCode.GOOD, now, now));
  }

  void recordInput(String sourceId, Date receivedAt) {
    SourceDiagnosticNodes source = requireDiagnostics(sourceId);
    long time = receivedAt.getTime();
    source.freshness.recordInput(time, System.currentTimeMillis(),
        inputTime -> setDiagnosticValue(source.lastInputAt,
            new DateTime(new Date(inputTime))),
        status -> setDiagnosticValue(source.freshnessNode, status));
  }

  void updateSourceState(String sourceId, String state) {
    SourceDiagnosticNodes source = requireDiagnostics(sourceId);
    source.state = state;
    setDiagnosticValue(source.sourceState, state);
  }

  void refreshDiagnostics(long nowMillis) {
    if (!diagnosticsEnabled) return;
    for (SourceDiagnosticNodes source : diagnosticNodes.values()) refreshFreshness(source, nowMillis);
  }

  private void createNodes() {
    if (modelNodeSet != null) {
      createModelNodes();
      return;
    }
    UShort index = getNamespaceIndex();
    UaFolderNode folder = new UaFolderNode(getNodeContext(), new NodeId(index, "PDI"),
        new QualifiedName(index, "PDI"), LocalizedText.english("PDI"));
    getNodeManager().addNode(folder);
    getNodeManager().addReference(new Reference(Identifiers.ObjectsFolder,
        Identifiers.Organizes, folder.getNodeId().expanded(), true));

    if (diagnosticsEnabled) createDiagnosticNodes(index);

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

  private void createModelNodes() {
    Map<String, org.eclipse.milo.opcua.sdk.server.nodes.UaNode> loaded = new LinkedHashMap<>();
    for (OpcUaModelNodeSet.ModelNode model : modelNodeSet.getNodes()) {
      NodeId nodeId = modelNodeId(model.nodeId);
      String[] browse = model.browseName.split(":", 2);
      UShort browseIndex = browse.length == 2
          ? modelNamespaceIndex(Integer.parseInt(browse[0])) : UShort.valueOf(0);
      String browseText = browse.length == 2 ? browse[1] : browse[0];
      QualifiedName browseName = new QualifiedName(browseIndex, browseText);
      LocalizedText display = LocalizedText.english(model.displayName.isEmpty() ? browseText : model.displayName);
      org.eclipse.milo.opcua.sdk.server.nodes.UaNode node;
      if ("UAObject".equals(model.kind)) {
        NodeId typeDefinition = modelNodeId(model.typeDefinition);
        node = org.eclipse.milo.opcua.sdk.server.nodes.UaObjectNode.builder(getNodeContext())
            .setNodeId(nodeId).setBrowseName(browseName).setDisplayName(display)
            .setDescription(model.description.isEmpty() ? null : LocalizedText.english(model.description))
            .setTypeDefinition(typeDefinition).build();
      } else {
        NodeId typeDefinition = modelNodeId(model.typeDefinition);
        NodeId dataType = dataTypeId(model.dataType);
        DataValue initialValue = model.value == null
            ? new DataValue(Variant.NULL_VALUE, new StatusCode(org.eclipse.milo.opcua.stack.core.StatusCodes.Bad_WaitingForInitialData), DateTime.NULL_VALUE, DateTime.NULL_VALUE)
            : new DataValue(new Variant(model.value), StatusCode.GOOD, DateTime.now(), DateTime.now());
        node = org.eclipse.milo.opcua.sdk.server.nodes.UaVariableNode.builder(getNodeContext())
            .setNodeId(nodeId).setBrowseName(browseName).setDisplayName(display)
            .setDescription(model.description.isEmpty() ? null : LocalizedText.english(model.description))
            .setDataType(dataType).setValueRank(Integer.parseInt(model.valueRank))
            .setTypeDefinition(typeDefinition).setAccessLevel(AccessLevel.CurrentRead)
            .setUserAccessLevel(AccessLevel.CurrentRead).setValue(initialValue).build();
        if (model.value == null) {
          modelVariables.put(modelKey(OpcUaModelNodeSet.namespaceUriFor(model.nodeId,
              modelNodeSet.getNamespaceUris()), OpcUaModelNodeSet.identifier(model.nodeId)),
              (UaVariableNode) node);
        }
      }
      getNodeManager().addNode(node);
      loaded.put(model.nodeId, node);
    }
    for (OpcUaModelNodeSet.ModelNode model : modelNodeSet.getNodes()) {
      for (OpcUaModelNodeSet.ModelReference reference : model.references) {
        if ("HasTypeDefinition".equals(reference.type) || "i=40".equals(reference.type)) continue;
        NodeId source = reference.forward ? modelNodeId(model.nodeId) : modelNodeId(reference.target);
        NodeId target = reference.forward ? modelNodeId(reference.target) : modelNodeId(model.nodeId);
        getNodeManager().addReference(new Reference(source, referenceTypeId(reference.type),
            target.expanded(), true));
      }
    }
  }

  private UShort modelNamespaceIndex(int nodeSetIndex) {
    if (nodeSetIndex == 0) return UShort.valueOf(0);
    if (nodeSetIndex > modelNodeSet.getNamespaceUris().size()) {
      throw new IllegalArgumentException("NodeSet namespace index is outside the declared URI table: " + nodeSetIndex);
    }
    UShort index = getServer().getNamespaceTable().getIndex(modelNodeSet.getNamespaceUris().get(nodeSetIndex - 1));
    if (index == null) throw new IllegalStateException("Namespace URI was not registered: "
        + modelNodeSet.getNamespaceUris().get(nodeSetIndex - 1));
    return index;
  }

  private NodeId modelNodeId(String nodeId) {
    int ns = OpcUaModelNodeSet.namespaceIndex(nodeId);
    String identifier = OpcUaModelNodeSet.identifier(nodeId);
    UShort namespace = modelNamespaceIndex(ns);
    return NodeId.parse("ns=" + namespace.intValue() + ";" + identifier);
  }

  private static NodeId referenceTypeId(String type) {
    switch (type) {
      case "Organizes": return Identifiers.Organizes;
      case "HasComponent": return Identifiers.HasComponent;
      case "HasProperty": return Identifiers.HasProperty;
      default: return NodeId.parse(type);
    }
  }

  private static String modelKey(String uri, String identifier) { return uri + "|" + identifier; }


  private void createDiagnosticNodes(UShort index) {
    NodeId rootId = new NodeId(index, "Diagnose");
    UaFolderNode root = new UaFolderNode(getNodeContext(), rootId,
        new QualifiedName(index, "Diagnose"), LocalizedText.english("Diagnose"));
    getNodeManager().addNode(root);
    getNodeManager().addReference(new Reference(Identifiers.ObjectsFolder,
        Identifiers.Organizes, rootId.expanded(), true));

    for (OpcUaSourceDiagnostic definition : sourceDiagnostics) {
      String sourceId = definition.getSourceId();
      String sourcePath = "Diagnose/" + sourceId;
      NodeId sourceFolderId = new NodeId(index, sourcePath);
      UaFolderNode sourceFolder = new UaFolderNode(getNodeContext(), sourceFolderId,
          new QualifiedName(index, sourceId), LocalizedText.english(sourceId));
      getNodeManager().addNode(sourceFolder);
      root.addOrganizes(sourceFolder);

      SourceDiagnosticNodes source = new SourceDiagnosticNodes(definition);
      source.lastInputAt = addDiagnosticVariable(index, sourceFolder, sourcePath + "/LastInputAt",
          "LastInputAt", Identifiers.DateTime, null);
      source.sourceState = addDiagnosticVariable(index, sourceFolder, sourcePath + "/SourceState",
          "SourceState", Identifiers.String, source.state);
      source.freshnessNode = addDiagnosticVariable(index, sourceFolder, sourcePath + "/Freshness",
          "Freshness", Identifiers.String, initialFreshness(definition));
      diagnosticNodes.put(sourceId, source);
    }
  }

  private UaVariableNode addDiagnosticVariable(UShort index, UaFolderNode folder, String nodeIdText,
      String browseName, NodeId dataType, Object initialValue) {
    DateTime now = DateTime.now();
    UaVariableNode node = UaVariableNode.builder(getNodeContext())
        .setNodeId(new NodeId(index, nodeIdText))
        .setBrowseName(new QualifiedName(index, browseName))
        .setDisplayName(LocalizedText.english(browseName))
        .setDescription(LocalizedText.english("Gateway source diagnostic"))
        .setDataType(dataType)
        .setTypeDefinition(Identifiers.BaseDataVariableType)
        .setValueRank(-1)
        .setAccessLevel(AccessLevel.CurrentRead)
        .setUserAccessLevel(AccessLevel.CurrentRead)
        .setValue(new DataValue(new Variant(initialValue), StatusCode.GOOD, now, now))
        .buildAndAdd();
    folder.addOrganizes(node);
    return node;
  }

  private SourceDiagnosticNodes requireDiagnostics(String sourceId) {
    SourceDiagnosticNodes source = diagnosticNodes.get(sourceId);
    if (source == null) throw new IllegalArgumentException(
        "No source diagnostics are configured for source '" + sourceId + "'.");
    return source;
  }

  private void refreshFreshness(SourceDiagnosticNodes source, long nowMillis) {
    source.freshness.refresh(nowMillis,
        status -> setDiagnosticValue(source.freshnessNode, status));
  }

  static String freshness(long maxAgeMs, long lastInputMillis, long nowMillis) {
    if (maxAgeMs <= 0) return "UNMONITORED";
    if (lastInputMillis == 0) return "UNKNOWN";
    return nowMillis - lastInputMillis > maxAgeMs ? "STALE" : "FRESH";
  }

  private static String initialFreshness(OpcUaSourceDiagnostic definition) {
    return definition.getMaxAgeMs() <= 0 ? "UNMONITORED" : "UNKNOWN";
  }

  private static void setDiagnosticValue(UaVariableNode node, Object value) {
    DateTime now = DateTime.now();
    node.setValue(new DataValue(new Variant(value), StatusCode.GOOD, now, now));
  }

  private static final class SourceDiagnosticNodes {
    private UaVariableNode lastInputAt;
    private UaVariableNode sourceState;
    private UaVariableNode freshnessNode;
    private final OpcUaSourceFreshness freshness;
    private String state = "UNKNOWN";

    private SourceDiagnosticNodes(OpcUaSourceDiagnostic definition) {
      this.freshness = new OpcUaSourceFreshness(definition.getMaxAgeMs());
    }
  }

  private static NodeId dataTypeId(String type) {
    if ("LocalizedText".equals(type)) return Identifiers.LocalizedText;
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
      case "LocalizedText": return Identifiers.LocalizedText;
      case "DateTime": return Identifiers.DateTime;
      case "Guid": return Identifiers.Guid;
      case "ByteString": return Identifiers.ByteString;
      default: throw new IllegalArgumentException("Unsupported OPC UA data type: " + type);
    }
  }
}
