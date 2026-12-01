package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UShort;

/** Encodes browsed NodeIds with their namespace URI so namespace indexes may change. */
final class NodeIdSpec {
  private static final String PREFIX = "nsu=";

  private NodeIdSpec() { }

  static String encode(NodeId nodeId, String namespaceUri) {
    String parseable = nodeId.toParseableString();
    int separator = parseable.indexOf(';');
    String identifier = separator >= 0 ? parseable.substring(separator + 1) : parseable;
    return PREFIX + namespaceUri + "|" + identifier;
  }

  static NodeId resolve(String specification, String defaultNamespaceUri, OpcUaClient client)
      throws IllegalArgumentException {
    String value = specification == null ? "" : specification.trim();
    if (value.startsWith(PREFIX)) {
      String payload = value.substring(PREFIX.length());
      int separator = payload.indexOf('|');
      if (separator <= 0 || separator == payload.length() - 1) {
        throw new IllegalArgumentException("Invalid browsed NodeId specification");
      }
      String namespaceUri = payload.substring(0, separator);
      String identifier = payload.substring(separator + 1);
      UShort namespaceIndex = client.getNamespaceTable().getIndex(namespaceUri);
      if (namespaceIndex == null) {
        throw new IllegalArgumentException("Namespace URI is not available on the server: " + namespaceUri);
      }
      return NodeId.parse("ns=" + namespaceIndex.intValue() + ";" + identifier);
    }

    UShort namespaceIndex = client.getNamespaceTable().getIndex(defaultNamespaceUri);
    if (namespaceIndex == null) {
      throw new IllegalArgumentException("Namespace URI was not found on the OPC UA server: "
          + defaultNamespaceUri);
    }
    return new NodeId(namespaceIndex, value);
  }

  static String display(String specification, NodeId resolved) {
    return specification != null && specification.trim().startsWith(PREFIX)
        ? resolved.toParseableString()
        : specification == null ? "" : specification.trim();
  }
}
