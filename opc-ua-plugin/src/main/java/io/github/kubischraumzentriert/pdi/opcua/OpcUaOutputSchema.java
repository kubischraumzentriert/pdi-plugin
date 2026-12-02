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
    return fields(origin, "");
  }

  static List<ValueMetaInterface> fields(String origin, String prefix) {
    List<ValueMetaInterface> fields = Arrays.asList(
        new ValueMetaString(prefix + "node_id"),
        new ValueMetaString(prefix + "value"),
        new ValueMetaSerializable(prefix + "value_native"),
        new ValueMetaString(prefix + "value_type"),
        new ValueMetaString(prefix + "status"),
        new ValueMetaString(prefix + "source_timestamp"),
        new ValueMetaDate(prefix + "source_time"),
        new ValueMetaString(prefix + "capture_id"));
    for (ValueMetaInterface field : fields) field.setOrigin(origin);
    return fields;
  }
}
