package io.github.kubischraumzentriert.pdi.opcua;

/** One explicitly declared OPC UA variable exposed by the embedded server. */
final class OpcUaPublishedVariable {
  private final String nodeId;
  private final String sourceId;
  private final String sourceNodeId;
  private final String browseName;
  private final String dataType;
  private final String inputField;
  private final String initialValue;

  OpcUaPublishedVariable(String nodeId, String browseName, String dataType,
      String inputField, String initialValue) {
    this(nodeId, browseName, dataType, inputField, initialValue, "", "");
  }

  OpcUaPublishedVariable(String nodeId, String browseName, String dataType,
      String inputField, String initialValue, String sourceNodeId) {
    this(nodeId, browseName, dataType, inputField, initialValue, "", sourceNodeId);
  }

  OpcUaPublishedVariable(String nodeId, String browseName, String dataType,
      String inputField, String initialValue, String sourceId, String sourceNodeId) {
    this.nodeId = value(nodeId);
    this.sourceId = value(sourceId);
    this.sourceNodeId = value(sourceNodeId);
    this.browseName = value(browseName);
    this.dataType = value(dataType);
    this.inputField = value(inputField);
    this.initialValue = value(initialValue);
  }

  private static String value(String text) { return text == null ? "" : text.trim(); }
  String getNodeId() { return nodeId; }
  String getSourceId() { return sourceId; }
  String getSourceNodeId() { return sourceNodeId; }
  String getBrowseName() { return browseName; }
  String getDataType() { return dataType; }
  String getInputField() { return inputField; }
  String getInitialValue() { return initialValue; }
}
