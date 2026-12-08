package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.sdk.client.AddressSpace;
import org.eclipse.milo.opcua.sdk.client.nodes.UaNode;
import org.eclipse.milo.opcua.sdk.client.nodes.UaVariableNode;
import org.eclipse.milo.opcua.stack.core.BuiltinReferenceType;
import org.eclipse.milo.opcua.stack.core.AttributeId;
import org.eclipse.milo.opcua.stack.core.Identifiers;
import org.eclipse.milo.opcua.stack.core.StatusCodes;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger;
import org.eclipse.milo.opcua.stack.core.types.enumerated.NodeClass;
import org.eclipse.milo.opcua.stack.core.types.structured.EUInformation;

/** Bounded, read-only address-space inventory used by the Analyze step. */
final class OpcUaAnalyzeInventory {
  private OpcUaAnalyzeInventory() { }

  static Outcome inspect(OpcUaClient client, String[] nodeSpecs, String namespaceUri,
      String startNodeSpec, int maxDepth, int maxNodes, long maxRuntimeMs,
      boolean testRead, String expectedType, BooleanSupplier stopRequested) throws Exception {
    long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(maxRuntimeMs);
    Deque<PendingNode> pending = new ArrayDeque<>();
    Set<NodeId> visited = new HashSet<>();
    boolean recursive = startNodeSpec != null && !startNodeSpec.trim().isEmpty();
    if (recursive) {
      addStart(client, pending, visited, startNodeSpec.trim(), namespaceUri, "", 0);
    } else {
      for (String spec : nodeSpecs) {
        if (spec.trim().isEmpty()) continue;
        addStart(client, pending, visited, spec.trim(), namespaceUri, "", 0);
      }
    }
    if (pending.isEmpty()) throw new IllegalArgumentException("Enter at least one NodeId or a start node for inventory.");

    List<Entry> results = new ArrayList<>();
    boolean complete = true;
    boolean stopBrowsing = false;
    String analysisStatus = "COMPLETE";
    AddressSpace.BrowseOptions browseOptions = AddressSpace.BrowseOptions.builder()
        .setReferenceType(BuiltinReferenceType.HierarchicalReferences)
        .setIncludeSubtypes(true)
        .setMaxReferencesPerNode(UInteger.valueOf(Math.min(250, maxNodes)))
        .build();

    while (!pending.isEmpty()) {
      if (stopRequested.getAsBoolean()) {
        complete = false;
        analysisStatus = "CANCELLED";
        break;
      }
      if (System.nanoTime() >= deadline || results.size() >= maxNodes) {
        complete = false;
        analysisStatus = System.nanoTime() >= deadline ? "LIMIT_RUNTIME" : "LIMIT_NODE_COUNT";
        break;
      }
      PendingNode item = pending.removeFirst();
      UaNode node;
      try {
        node = client.getAddressSpace().getNodeAsync(item.nodeId)
            .get(remainingMillis(deadline), TimeUnit.MILLISECONDS);
      } catch (Exception lookupFailure) {
        if (System.nanoTime() >= deadline) {
          complete = false; analysisStatus = "LIMIT_RUNTIME"; break;
        }
        results.add(lookupFailure(item, namespaceOf(client, item.nodeId), lookupFailure));
        continue;
      }
      Entry result = describe(client, node, item, testRead, expectedType, deadline);
      results.add(result);
      if (!recursive || node.getNodeClass() == NodeClass.Variable) continue;
      if (item.depth >= maxDepth) {
        complete = false;
        analysisStatus = "LIMIT_DEPTH";
        continue;
      }
      if (stopBrowsing) continue;
      if (System.nanoTime() >= deadline) {
        complete = false;
        analysisStatus = "LIMIT_RUNTIME";
        continue;
      }
      List<? extends UaNode> children;
      try {
        children = client.getAddressSpace().browseNodesAsync(node, browseOptions)
            .get(remainingMillis(deadline), TimeUnit.MILLISECONDS);
      } catch (Exception browseFailure) {
        complete = false;
        analysisStatus = System.nanoTime() >= deadline ? "LIMIT_RUNTIME" : "BROWSE_FAILED";
        continue;
      }
      String parentPath = item.browsePath.isEmpty() ? browseName(node) : item.browsePath;
      for (UaNode child : children) {
        if (visited.add(child.getNodeId())) {
          if (results.size() + pending.size() >= maxNodes) {
            complete = false;
            analysisStatus = "LIMIT_NODE_COUNT";
            stopBrowsing = true;
            break;
          }
          String name = browseName(child);
          String path = parentPath + "/" + name;
          pending.addLast(new PendingNode(child.getNodeId(), item.depth + 1, path));
        }
      }
    }
    if (!pending.isEmpty()) {
      complete = false;
      if ("COMPLETE".equals(analysisStatus)) analysisStatus = "LIMIT_NODE_COUNT";
    }
    if (!complete && "COMPLETE".equals(analysisStatus)) analysisStatus = "PARTIAL";
    return new Outcome(results, complete, analysisStatus, System.nanoTime() - (deadline
        - TimeUnit.MILLISECONDS.toNanos(maxRuntimeMs)));
  }

  private static void addStart(OpcUaClient client, Deque<PendingNode> pending, Set<NodeId> visited,
      String spec, String namespaceUri, String parentPath, int depth) {
    NodeId id = NodeIdSpec.resolve(spec, namespaceUri, client);
    if (visited.add(id)) pending.addLast(new PendingNode(id, depth,
        parentPath.isEmpty() ? "" : parentPath + "/" + spec));
  }

  private static Entry describe(OpcUaClient client, UaNode node, PendingNode item,
      boolean testRead, String expectedType, long deadline) {
    String namespace = namespaceOf(client, node.getNodeId());
    String browseName = browseName(node);
    String path = item.browsePath.isEmpty() ? browseName : item.browsePath;
    String dataType = "";
    String description = text(node.getDescription());
    String unit = "";
    String readResult = "NOT_TESTED";
    String actualType = "";
    String lastStatus = "";
    if (node.getNodeClass() == NodeClass.Variable) {
      try {
        UaVariableNode variable = (UaVariableNode) node;
        DataValue dataTypeValue = variable.readAttributeAsync(AttributeId.DataType)
            .get(remainingMillis(deadline), TimeUnit.MILLISECONDS);
        if (dataTypeValue.getStatusCode() != null && !dataTypeValue.getStatusCode().isBad()
            && dataTypeValue.getValue() != null
            && dataTypeValue.getValue().getValue() instanceof NodeId) {
          dataType = dataTypeName(client, (NodeId) dataTypeValue.getValue().getValue());
        }
        try {
          EUInformation engineeringUnits = variable.readEngineeringUnitsAsync()
              .get(remainingMillis(deadline), TimeUnit.MILLISECONDS);
          if (engineeringUnits != null) unit = text(engineeringUnits.getDisplayName());
        } catch (Exception optionalUnitUnavailable) {
          // EngineeringUnits is optional in OPC UA; its absence does not make the value unreadable.
        }
        if (testRead) {
          DataValue value = client.readValue(0.0,
              org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn.Both,
              node.getNodeId()).get(remainingMillis(deadline), TimeUnit.MILLISECONDS);
          actualType = dataType;
          lastStatus = value.getStatusCode() == null ? "" : value.getStatusCode().toString();
          readResult = classify(value, expectedType, dataType);
        }
      } catch (Exception error) {
        readResult = classifyFailure(error);
      }
    }
    return new Entry(namespace, NodeIdSpec.encode(node.getNodeId(), namespace), path,
        browseName, node.getNodeClass().name(), dataType, description, unit, readResult,
        expectedType == null ? "" : expectedType, actualType, lastStatus);
  }

  static String classify(DataValue value, String expected, String actual) {
    if (value.getStatusCode() == null || value.getStatusCode().isBad()) {
      long code = value.getStatusCode() == null ? 0 : value.getStatusCode().getValue();
      if (code == StatusCodes.Bad_UserAccessDenied || code == StatusCodes.Bad_NotReadable) return "NO_READ_RIGHT";
      if (code == StatusCodes.Bad_NodeIdUnknown || code == StatusCodes.Bad_NodeIdInvalid) return "NOT_FOUND";
      return "UNREADABLE";
    }
    if (expected != null && !expected.trim().isEmpty()
        && !expected.trim().equalsIgnoreCase(actual)) return "TYPE_MISMATCH";
    return value.getStatusCode().isUncertain() ? "READABLE_UNCERTAIN" : "READABLE";
  }

  private static String classifyFailure(Throwable error) {
    String chain = String.valueOf(error);
    for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
      chain += " " + cause;
    }
    if (chain.contains("Bad_UserAccessDenied") || chain.contains("Bad_NotReadable")) return "NO_READ_RIGHT";
    if (chain.contains("Bad_NodeIdUnknown") || chain.contains("Bad_NodeIdInvalid")) return "NOT_FOUND";
    return "UNREADABLE";
  }

  private static Entry lookupFailure(PendingNode item, String namespace, Throwable error) {
    String status = classifyFailure(error);
    return new Entry(namespace, NodeIdSpec.encode(item.nodeId, namespace), item.browsePath,
        item.nodeId.toParseableString(), "UNKNOWN", "", "", "", status, "", "", "");
  }

  private static String dataTypeName(OpcUaClient client, NodeId dataType) {
    String name = dataType.getNamespaceIndex().intValue() == 0
        ? builtinName(dataType) : "";
    String namespace = namespaceOf(client, dataType);
    return name.isEmpty() ? NodeIdSpec.encode(dataType, namespace) : name;
  }

  private static String builtinName(NodeId id) {
    if (id.equals(Identifiers.Boolean)) return "Boolean";
    if (id.equals(Identifiers.SByte)) return "SByte";
    if (id.equals(Identifiers.Byte)) return "Byte";
    if (id.equals(Identifiers.Int16)) return "Int16";
    if (id.equals(Identifiers.UInt16)) return "UInt16";
    if (id.equals(Identifiers.Int32)) return "Int32";
    if (id.equals(Identifiers.UInt32)) return "UInt32";
    if (id.equals(Identifiers.Int64)) return "Int64";
    if (id.equals(Identifiers.UInt64)) return "UInt64";
    if (id.equals(Identifiers.Float)) return "Float";
    if (id.equals(Identifiers.Double)) return "Double";
    if (id.equals(Identifiers.String)) return "String";
    if (id.equals(Identifiers.DateTime)) return "DateTime";
    if (id.equals(Identifiers.ByteString)) return "ByteString";
    return "";
  }

  private static String namespaceOf(OpcUaClient client, NodeId id) {
    String namespace = client.getNamespaceTable().getUri(id.getNamespaceIndex());
    return namespace == null ? "" : namespace;
  }

  private static String browseName(UaNode node) {
    return node.getBrowseName() == null || node.getBrowseName().getName() == null
        ? node.getNodeId().toParseableString() : node.getBrowseName().getName();
  }

  private static String text(LocalizedText text) {
    return text == null || text.getText() == null ? "" : text.getText();
  }

  private static long remainingMillis(long deadline) throws java.util.concurrent.TimeoutException {
    long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
    if (remaining <= 0) throw new java.util.concurrent.TimeoutException("Inventory runtime limit reached");
    return Math.max(1, remaining);
  }

  static final class Outcome {
    final List<Entry> entries;
    final boolean complete;
    final String analysisStatus;
    final long durationMs;
    Outcome(List<Entry> entries, boolean complete, String analysisStatus, long elapsedNanos) {
      this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
      this.complete = complete;
      this.analysisStatus = analysisStatus;
      this.durationMs = TimeUnit.NANOSECONDS.toMillis(elapsedNanos);
    }
  }

  static final class Entry {
    final String namespaceUri, nodeId, browsePath, browseName, nodeClass, dataType,
        description, engineeringUnit, readTest, expectedType, actualType, lastStatus;
    Entry(String namespaceUri, String nodeId, String browsePath, String browseName,
        String nodeClass, String dataType, String description, String engineeringUnit,
        String readTest, String expectedType, String actualType, String lastStatus) {
      this.namespaceUri = namespaceUri; this.nodeId = nodeId; this.browsePath = browsePath;
      this.browseName = browseName; this.nodeClass = nodeClass; this.dataType = dataType;
      this.description = description; this.engineeringUnit = engineeringUnit;
      this.readTest = readTest; this.expectedType = expectedType; this.actualType = actualType;
      this.lastStatus = lastStatus;
    }
  }

  private static final class PendingNode {
    final NodeId nodeId;
    final int depth;
    final String browsePath;
    PendingNode(NodeId nodeId, int depth, String browsePath) {
      this.nodeId = nodeId; this.depth = depth; this.browsePath = browsePath;
    }
  }
}
