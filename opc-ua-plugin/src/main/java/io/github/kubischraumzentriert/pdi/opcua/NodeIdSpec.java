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
    return resolve(specification, defaultNamespaceUri, false, client);
  }

  static NodeId resolve(String specification, String namespace, boolean namespaceIsIndex,
      OpcUaClient client) throws IllegalArgumentException {
    String value = specification == null ? "" : specification.trim();
    if (value.startsWith(PREFIX)) {
      String payload = value.substring(PREFIX.length());
      int separator = payload.indexOf('|');
      if (separator > 0 && separator < payload.length() - 1) {
        return resolveUri(payload.substring(0, separator), payload.substring(separator + 1), client);
      }
      int identifierSeparator = expandedIdentifierSeparator(payload);
      if (identifierSeparator > 0 && identifierSeparator < payload.length() - 1) {
        return resolveUri(payload.substring(0, identifierSeparator),
            payload.substring(identifierSeparator + 1), client);
      }
      throw new IllegalArgumentException("Invalid namespace-URI NodeId. Use nsu=<URI>|<identifier> or nsu=<URI>;<identifier>.");
    }

    if (value.startsWith("ns=")) {
      return NodeId.parse(value);
    }

    String namespaceValue = namespace == null ? "" : namespace.trim();
    if (namespaceValue.startsWith("ns=")) {
      namespaceIsIndex = true;
      namespaceValue = namespaceValue.substring(3);
    } else if (namespaceValue.startsWith(PREFIX)) {
      namespaceIsIndex = false;
      namespaceValue = namespaceValue.substring(PREFIX.length());
    }

    if (namespaceIsIndex) {
      UShort namespaceIndex = parseNamespaceIndex(namespaceValue);
      return createNodeId(namespaceIndex, value);
    }

    if (namespaceValue.isEmpty()) {
      throw new IllegalArgumentException("NodeId must include ns=<index> or nsu=<URI>, or a namespace field must be configured.");
    }
    UShort namespaceIndex = client.getNamespaceTable().getIndex(namespaceValue);
    if (namespaceIndex == null) {
      throw new IllegalArgumentException("Namespace URI was not found on the OPC UA server: "
          + namespaceValue);
    }
    return createNodeId(namespaceIndex, value);
  }

  private static NodeId resolveUri(String namespaceUri, String identifier, OpcUaClient client) {
    UShort namespaceIndex = client.getNamespaceTable().getIndex(namespaceUri);
    if (namespaceIndex == null) {
      throw new IllegalArgumentException("Namespace URI is not available on the server: " + namespaceUri);
    }
    return createNodeId(namespaceIndex, identifier);
  }

  private static NodeId createNodeId(UShort namespaceIndex, String identifier) {
    if (identifier.matches("[isgb]=.*")) {
      return NodeId.parse("ns=" + namespaceIndex.intValue() + ";" + identifier);
    }
    return new NodeId(namespaceIndex, identifier);
  }

  private static UShort parseNamespaceIndex(String value) {
    try {
      int index = Integer.parseInt(value);
      if (index < 0 || index > 65535) throw new NumberFormatException("out of range");
      return UShort.valueOf(index);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Namespace index must be an integer from 0 to 65535: " + value, e);
    }
  }

  private static int expandedIdentifierSeparator(String value) {
    int separator = -1;
    for (String identifierType : new String[] {";i=", ";s=", ";g=", ";b="}) {
      int candidate = value.indexOf(identifierType);
      if (candidate >= 0 && (separator < 0 || candidate < separator)) separator = candidate;
    }
    return separator;
  }

  static String display(String specification, NodeId resolved) {
    return specification != null && specification.trim().startsWith(PREFIX)
        ? resolved.toParseableString()
        : specification == null ? "" : specification.trim();
  }
}
