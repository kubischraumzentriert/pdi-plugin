package io.github.kubischraumzentriert.pdi.opcua;

import org.pentaho.di.core.row.RowMetaInterface;
import java.util.Arrays;

/** One buffered input row and its paired OPC UA address. */
final class OpcUaInputRow {
  final String nodeId;
  final String namespace;
  final Object[] values;

  private OpcUaInputRow(String nodeId, String namespace, Object[] values, int inputFieldCount) {
    this.nodeId = nodeId;
    this.namespace = namespace;
    this.values = Arrays.copyOf(values, inputFieldCount);
  }

  static FieldIndexes resolveFields(RowMetaInterface rowMeta, String nodeIdField,
      String namespaceField) {
    if (rowMeta == null) {
      throw new IllegalArgumentException("No incoming fields are available. Connect an upstream step.");
    }
    String nodeField = cleanFieldName(nodeIdField, "NodeId");
    String namespaceFieldName = namespaceField == null ? "" : namespaceField.trim();
    int nodeIndex = rowMeta.indexOfValue(nodeField);
    if (nodeIndex < 0) {
      throw new IllegalArgumentException("Incoming NodeId field '" + nodeField
          + "' was not found. Check the upstream field name and the hop into OPC UA Read.");
    }
    int namespaceIndex = -1;
    if (!namespaceFieldName.isEmpty()) {
      namespaceIndex = rowMeta.indexOfValue(namespaceFieldName);
      if (namespaceIndex < 0) {
        throw new IllegalArgumentException("Incoming namespace field '" + namespaceFieldName
            + "' was not found. Check the upstream field name and the hop into OPC UA Read.");
      }
    }
    if (nodeIndex == namespaceIndex && namespaceIndex >= 0) {
      throw new IllegalArgumentException("NodeId and Namespace URI must use two different input fields.");
    }
    return new FieldIndexes(nodeIndex, namespaceIndex, nodeField, namespaceFieldName);
  }

  static OpcUaInputRow from(Object[] row, FieldIndexes fields, int rowNumber) {
    return from(row, fields, rowNumber, row == null ? 0 : row.length);
  }

  static OpcUaInputRow from(Object[] row, FieldIndexes fields, int rowNumber, int inputFieldCount) {
    if (row == null) {
      throw new IllegalArgumentException("Incoming row " + rowNumber + " is empty.");
    }
    String nodeId = cell(row, fields.nodeIdIndex, fields.nodeIdField, "NodeId", rowNumber);
    String namespace = fields.namespaceIndex < 0 ? ""
        : optionalCell(row, fields.namespaceIndex, fields.namespaceField, rowNumber);
    if (inputFieldCount > row.length) {
      throw new IllegalArgumentException("Incoming row " + rowNumber + " has fewer values than its field metadata.");
    }
    return new OpcUaInputRow(nodeId, namespace, row, inputFieldCount);
  }

  private static String optionalCell(Object[] row, int index, String fieldName, int rowNumber) {
    if (index >= row.length) {
      throw new IllegalArgumentException("Incoming row " + rowNumber
          + " has fewer values than its field metadata.");
    }
    return row[index] == null ? "" : String.valueOf(row[index]).trim();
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
    final int namespaceIndex;
    final String nodeIdField;
    final String namespaceField;

    FieldIndexes(int nodeIdIndex, int namespaceUriIndex, String nodeIdField,
        String namespaceField) {
      this.nodeIdIndex = nodeIdIndex;
      this.namespaceIndex = namespaceUriIndex;
      this.nodeIdField = nodeIdField;
      this.namespaceField = namespaceField;
    }
  }
}
