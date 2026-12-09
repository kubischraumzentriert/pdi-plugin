package io.github.kubischraumzentriert.pdi.opcua;

/** A PDI input field mapped to one immutable model variable identity. */
final class OpcUaModelBinding {
  private final String sourceId;
  private final String sourceNodeId;
  private final String inputField;
  private final String targetNamespaceUri;
  private final String targetNodeId;

  OpcUaModelBinding(String sourceId, String sourceNodeId, String inputField,
      String targetNamespaceUri, String targetNodeId) {
    this.sourceId = clean(sourceId);
    this.sourceNodeId = clean(sourceNodeId);
    this.inputField = clean(inputField);
    this.targetNamespaceUri = clean(targetNamespaceUri);
    this.targetNodeId = clean(targetNodeId);
  }
  String getSourceId() { return sourceId; }
  String getSourceNodeId() { return sourceNodeId; }
  String getInputField() { return inputField; }
  String getTargetNamespaceUri() { return targetNamespaceUri; }
  String getTargetNodeId() { return targetNodeId; }
  String sourceKey() { return sourceId + "|" + sourceNodeId; }
  String targetKey() { return targetNamespaceUri + "|" + targetNodeId; }
  private static String clean(String value) { return value == null ? "" : value.trim(); }
}
