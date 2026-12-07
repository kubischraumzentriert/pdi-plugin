package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.sdk.client.nodes.UaVariableNode;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;

/** Imports configured OPC UA nodes or the fields offered by a generic predecessor step. */
final class OpcUaServerVariableImporter {
  private OpcUaServerVariableImporter() { }

  static List<OpcUaPublishedVariable> fromInputFields(RowMetaInterface fields) {
    if (fields == null || fields.size() == 0) {
      throw new IllegalArgumentException("Der Vorgänger-Step bietet keine importierbaren Felder an.");
    }
    List<OpcUaPublishedVariable> result = new ArrayList<>(fields.size());
    for (int i = 0; i < fields.size(); i++) {
      ValueMetaInterface field = fields.getValueMeta(i);
      String name = field == null || field.getName() == null ? "" : field.getName().trim();
      if (name.isEmpty()) {
        throw new IllegalArgumentException("Ein Feld des Vorgänger-Steps hat keinen Namen und kann nicht importiert werden.");
      }
      result.add(new OpcUaPublishedVariable(name, name, pdiTypeName(field), name, ""));
    }
    return result;
  }

  static String pdiTypeName(ValueMetaInterface field) {
    switch (field.getType()) {
      case ValueMetaInterface.TYPE_INTEGER: return "Int64";
      case ValueMetaInterface.TYPE_NUMBER: return "Double";
      case ValueMetaInterface.TYPE_DATE: return "DateTime";
      case ValueMetaInterface.TYPE_BOOLEAN: return "Boolean";
      case ValueMetaInterface.TYPE_BINARY: return "ByteString";
      case ValueMetaInterface.TYPE_STRING:
      case ValueMetaInterface.TYPE_BIGNUMBER:
      default: return "String";
    }
  }

  static List<OpcUaPublishedVariable> readVariables(OpcUaReadMeta readMeta,
      TransMetaContext context) throws Exception {
    if (readMeta.isNodeIdsFromInput()) {
      throw new IllegalArgumentException("Der ausgewählte OPC-UA-Read-Step bezieht NodeIds aus Zeilen. "
          + "Für den Import muss dort eine feste NodeId-Liste konfiguriert sein.");
    }
    String endpoint = context.substitute(readMeta.getEndpoint());
    String namespace = context.substitute(readMeta.getNamespaceUri());
    String password = readMeta.isPasswordVariable()
        ? context.substitute(readMeta.getPassword()) : readMeta.getPassword();
    String certificate = context.substitute(readMeta.getServerCertificate());
    List<OpcUaPublishedVariable> result = new ArrayList<>();
    try (OpcUaConnection connection = OpcUaConnection.create(endpoint,
        context.substitute(readMeta.getSecurityPolicy()), context.substitute(readMeta.getSecurityMode()),
        context.substitute(readMeta.getUsername()), password, certificate,
        readMeta.isTrustAllServerCertificates())) {
      OpcUaClient client = connection.getClient();
      client.connect().get(15, java.util.concurrent.TimeUnit.SECONDS);
      client.readNamespaceTable();
      for (String specification : readMeta.getNodeIds().split(",")) {
        String nodeSpec = specification.trim();
        if (nodeSpec.isEmpty()) continue;
        NodeId nodeId = NodeIdSpec.resolve(nodeSpec, namespace, client);
        try {
          UaVariableNode node = client.getAddressSpace().getVariableNode(nodeId);
          String type = dataTypeName(node.getDataType());
          String browseName = node.getBrowseName().getName();
          result.add(new OpcUaPublishedVariable(browseName, browseName, type,
              "value_native", "", NodeIdSpec.display(nodeSpec, nodeId)));
        } catch (Exception e) {
          throw new IllegalArgumentException("NodeId '" + nodeSpec
              + "' konnte nicht als unterstützte OPC-UA-Variable importiert werden: "
              + OpcUaConnection.describeFailure(e), e);
        }
      }
    }
    if (result.isEmpty()) {
      throw new IllegalArgumentException("Der ausgewählte OPC-UA-Read-Step enthält keine festen NodeIds.");
    }
    return result;
  }

  static String dataTypeName(NodeId dataType) {
    if (dataType.getNamespaceIndex().intValue() != 0) {
      throw new IllegalArgumentException("Benutzerdefinierter OPC-UA-Datentyp wird nicht unterstützt: " + dataType);
    }
    final int typeId;
    try {
      typeId = Integer.parseInt(dataType.getIdentifier().toString());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Ungültige OPC-UA-Datentyp-ID: " + dataType, e);
    }
    switch (typeId) {
      case 1: return "Boolean";
      case 2: return "SByte";
      case 3: return "Byte";
      case 4: return "Int16";
      case 5: return "UInt16";
      case 6: return "Int32";
      case 7: return "UInt32";
      case 8: return "Int64";
      case 9: return "UInt64";
      case 10: return "Float";
      case 11: return "Double";
      case 12: return "String";
      case 13: return "DateTime";
      case 14: return "Guid";
      case 15: return "ByteString";
      default: throw new IllegalArgumentException("OPC-UA-Datentyp-ID " + dataType
          + " wird vom Server-Step nicht unterstützt.");
    }
  }

  interface TransMetaContext {
    String substitute(String value);
  }
}
