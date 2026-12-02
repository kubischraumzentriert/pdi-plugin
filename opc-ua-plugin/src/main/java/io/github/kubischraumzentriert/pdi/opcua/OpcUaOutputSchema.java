package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Arrays;
import java.util.List;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaDate;
import org.pentaho.di.core.row.value.ValueMetaSerializable;
import org.pentaho.di.core.row.value.ValueMetaString;

/** Fixed PDI row schema for mixed OPC UA scalar and array values. */
final class OpcUaOutputSchema {
  private OpcUaOutputSchema() { }

  static List<ValueMetaInterface> fields(String origin) {
    List<ValueMetaInterface> fields = Arrays.asList(
        new ValueMetaString("node_id"),
        new ValueMetaString("value"),
        new ValueMetaSerializable("value_native"),
        new ValueMetaString("value_type"),
        new ValueMetaString("status"),
        new ValueMetaString("source_timestamp"),
        new ValueMetaDate("source_time"),
        new ValueMetaString("capture_id"));
    for (ValueMetaInterface field : fields) field.setOrigin(origin);
    return fields;
  }
}
