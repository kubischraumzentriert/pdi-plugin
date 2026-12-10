package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.pentaho.di.core.exception.KettleStepException;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.core.row.RowMetaInterface;

class OpcUaOutputSchemaTest {
  @Test
  void declaresNativeValueTypeAndDateTimestampInAStableRowLayout() {
    List<ValueMetaInterface> fields = OpcUaOutputSchema.fields("OPC UA Read");

    assertEquals(Arrays.asList("node_id", "value", "value_native", "value_type", "status",
        "source_timestamp", "source_time", "capture_id", "browse_name"), Arrays.asList(
            fields.get(0).getName(), fields.get(1).getName(), fields.get(2).getName(),
            fields.get(3).getName(), fields.get(4).getName(), fields.get(5).getName(),
            fields.get(6).getName(), fields.get(7).getName(), fields.get(8).getName()));
    assertEquals(ValueMetaInterface.TYPE_STRING, fields.get(1).getType());
    assertEquals(ValueMetaInterface.TYPE_SERIALIZABLE, fields.get(2).getType());
    assertEquals(ValueMetaInterface.TYPE_DATE, fields.get(6).getType());
    assertEquals("OPC UA Read", fields.get(2).getOrigin());
  }

  @Test
  void dynamicModePassesInputFieldsThroughAndPrefixesOpcUaFields() throws Exception {
    OpcUaReadMeta meta = new OpcUaReadMeta();
    meta.setNodeIdsFromInput(true);
    RowMetaInterface input = new RowMeta();
    input.addValueMeta(new org.pentaho.di.core.row.value.ValueMetaString("asset"));
    input.addValueMeta(new org.pentaho.di.core.row.value.ValueMetaString("node_id"));
    RowMetaInterface output = new RowMeta();
    output.addRowMeta(input);

    meta.getFields(output, "OPC UA Read", null, null, null);

    assertEquals("asset", output.getValueMeta(0).getName());
    assertEquals("node_id", output.getValueMeta(1).getName());
    assertEquals("opcua_node_id", output.getValueMeta(2).getName());
    assertEquals("opcua_value_native", output.getValueMeta(4).getName());
    assertEquals("opcua_browse_name", output.getValueMeta(10).getName());
  }

  @Test
  void dynamicModeRejectsConflictingInputOutputFieldNames() {
    OpcUaReadMeta meta = new OpcUaReadMeta();
    meta.setNodeIdsFromInput(true);
    RowMetaInterface input = new RowMeta();
    input.addValueMeta(new org.pentaho.di.core.row.value.ValueMetaString("opcua_value"));

    KettleStepException error = org.junit.jupiter.api.Assertions.assertThrows(KettleStepException.class,
        () -> meta.getFields(input, "OPC UA Read", null, null, null));

    assertTrue(error.getMessage().contains("Incoming field 'opcua_value' conflicts with an OPC UA output field."));
  }
}
