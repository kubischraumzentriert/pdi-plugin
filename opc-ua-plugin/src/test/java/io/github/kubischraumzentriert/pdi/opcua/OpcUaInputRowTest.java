package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaString;

class OpcUaInputRowTest {
  @Test
  void readsNodeIdAndNamespaceAsAnAddressPairAndCopiesInputValues() {
    RowMetaInterface meta = inputMeta();
    OpcUaInputRow.FieldIndexes fields = OpcUaInputRow.resolveFields(meta, "node_id", "namespace_uri");
    Object[] source = {"Pump-7", "Sequence", "urn:test:line-2"};

    OpcUaInputRow row = OpcUaInputRow.from(source, fields, 1);

    assertEquals("Sequence", row.nodeId);
    assertEquals("urn:test:line-2", row.namespaceUri);
    assertNotSame(source, row.values);
    assertEquals("Pump-7", row.values[0]);
  }

  @Test
  void reportsMissingConfiguredInputFieldByName() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> OpcUaInputRow.resolveFields(inputMeta(), "missing_node", "namespace_uri"));

    assertTrue(error.getMessage().contains("Incoming NodeId field 'missing_node' was not found"));
  }

  @Test
  void reportsAnEmptyAddressPartWithItsInputRowNumber() {
    OpcUaInputRow.FieldIndexes fields = OpcUaInputRow.resolveFields(inputMeta(), "node_id", "namespace_uri");

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> OpcUaInputRow.from(new Object[] {"Pump-7", "  ", "urn:test:line-2"}, fields, 4));

    assertTrue(error.getMessage().contains("Incoming row 4 has no NodeId in field 'node_id'"));
  }

  @Test
  void requiresDifferentFieldsForNodeIdAndNamespaceUri() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> OpcUaInputRow.resolveFields(inputMeta(), "node_id", "node_id"));

    assertEquals("NodeId and Namespace URI must use two different input fields.", error.getMessage());
  }

  private static RowMetaInterface inputMeta() {
    RowMeta meta = new RowMeta();
    meta.addValueMeta(new ValueMetaString("asset"));
    meta.addValueMeta(new ValueMetaString("node_id"));
    meta.addValueMeta(new ValueMetaString("namespace_uri"));
    return meta;
  }
}
