package io.github.kubischraumzentriert.pdi.opcua;

import org.pentaho.di.core.row.RowMetaInterface;
import java.util.Arrays;

/** One buffered input row and its paired OPC UA address. */
final class OpcUaInputRow {
  final String nodeId;
  final String namespaceUri;
  final Object[] values;

  private OpcUaInputRow(String nodeId, String namespaceUri, Object[] values, int inputFieldCount) {
    this.nodeId = nodeId;
    this.namespaceUri = namespaceUri;
    this.values = Arrays.copyOf(values, inputFieldCount);
  }

  static FieldIndexes resolveFields(RowMetaInterface rowMeta, String nodeIdField,
      String namespaceUriField) {
    if (rowMeta == null) {
      throw new IllegalArgumentException("No incoming fields are available. Connect an upstream step.");
    }
    String nodeField = cleanFieldName(nodeIdField, "NodeId");
    String namespaceField = cleanFieldName(namespaceUriField, "Namespace URI");
    int nodeIndex = rowMeta.indexOfValue(nodeField);
    if (nodeIndex < 0) {
      throw new IllegalArgumentException("Incoming NodeId field '" + nodeField
          + "' was not found. Check the upstream field name and the hop into OPC UA Read.");
    }
    int namespaceIndex = rowMeta.indexOfValue(namespaceField);
    if (namespaceIndex < 0) {
      throw new IllegalArgumentException("Incoming Namespace URI field '" + namespaceField
          + "' was not found. Check the upstream field name and the hop into OPC UA Read.");
    }
    if (nodeIndex == namespaceIndex) {
      throw new IllegalArgumentException("NodeId and Namespace URI must use two different input fields.");
    }
    return new FieldIndexes(nodeIndex, namespaceIndex, nodeField, namespaceField);
  }

  static OpcUaInputRow from(Object[] row, FieldIndexes fields, int rowNumber) {
    return from(row, fields, rowNumber, row == null ? 0 : row.length);
  }

  static OpcUaInputRow from(Object[] row, FieldIndexes fields, int rowNumber, int inputFieldCount) {
    if (row == null) {
      throw new IllegalArgumentException("Incoming row " + rowNumber + " is empty.");
    }
    String nodeId = cell(row, fields.nodeIdIndex, fields.nodeIdField, "NodeId", rowNumber);
    String namespaceUri = cell(row, fields.namespaceUriIndex, fields.namespaceUriField,
        "Namespace URI", rowNumber);
    if (inputFieldCount > row.length) {
      throw new IllegalArgumentException("Incoming row " + rowNumber + " has fewer values than its field metadata.");
    }
    return new OpcUaInputRow(nodeId, namespaceUri, row, inputFieldCount);
  }

  private static String cell(Object[] row, int index, String fieldName, String label, int rowNumber) {
    if (index >= row.length || row[index] == null || String.valueOf(row[index]).trim().isEmpty()) {
      throw new IllegalArgumentException("Incoming row " + rowNumber + " has no " + label
          + " in field '" + fieldName + "'.");
    }
    return String.valueOf(row[index]).trim();
  }

  private static String cleanFieldName(String value, String label) {
    String fieldName = value == null ? "" : value.trim();
    if (fieldName.isEmpty()) {
      throw new IllegalArgumentException("Select an incoming " + label + " field.");
    }
    return fieldName;
  }

  static final class FieldIndexes {
    final int nodeIdIndex;
    final int namespaceUriIndex;
    final String nodeIdField;
    final String namespaceUriField;

    FieldIndexes(int nodeIdIndex, int namespaceUriIndex, String nodeIdField,
        String namespaceUriField) {
      this.nodeIdIndex = nodeIdIndex;
      this.namespaceUriIndex = namespaceUriIndex;
      this.nodeIdField = nodeIdField;
      this.namespaceUriField = namespaceUriField;
    }
  }
}
