package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.pentaho.di.core.row.ValueMetaInterface;

class OpcUaOutputSchemaTest {
  @Test
  void declaresNativeValueTypeAndDateTimestampInAStableRowLayout() {
    List<ValueMetaInterface> fields = OpcUaOutputSchema.fields("OPC UA Read");

    assertEquals(Arrays.asList("node_id", "value", "value_native", "value_type", "status",
        "source_timestamp", "source_time", "capture_id"), Arrays.asList(
            fields.get(0).getName(), fields.get(1).getName(), fields.get(2).getName(),
            fields.get(3).getName(), fields.get(4).getName(), fields.get(5).getName(),
            fields.get(6).getName(), fields.get(7).getName()));
    assertEquals(ValueMetaInterface.TYPE_STRING, fields.get(1).getType());
    assertEquals(ValueMetaInterface.TYPE_SERIALIZABLE, fields.get(2).getType());
    assertEquals(ValueMetaInterface.TYPE_DATE, fields.get(6).getType());
    assertEquals("OPC UA Read", fields.get(2).getOrigin());
  }
}
