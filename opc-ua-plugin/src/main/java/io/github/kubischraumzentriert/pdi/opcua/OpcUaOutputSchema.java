package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaDate;
import org.pentaho.di.core.row.value.ValueMetaInteger;
import org.pentaho.di.core.row.value.ValueMetaSerializable;
import org.pentaho.di.core.row.value.ValueMetaString;

/** Fixed PDI row schema for mixed OPC UA scalar and array values. */
final class OpcUaOutputSchema {
  static final int BASE_FIELD_COUNT = 9;
  static final int CAPTURE_GAP_FIELD_COUNT = 8;

  private OpcUaOutputSchema() { }

  static List<ValueMetaInterface> fields(String origin) {
    return fields(origin, "");
  }

  static List<ValueMetaInterface> fields(String origin, String prefix) {
    return fields(origin, prefix, false);
  }

  static List<ValueMetaInterface> fields(String origin, String prefix, boolean includeGapFields) {
    List<ValueMetaInterface> fields = new ArrayList<>(Arrays.asList(
        new ValueMetaString(prefix + "node_id"),
        new ValueMetaString(prefix + "value"),
        new ValueMetaSerializable(prefix + "value_native"),
        new ValueMetaString(prefix + "value_type"),
        new ValueMetaString(prefix + "status"),
        new ValueMetaString(prefix + "source_timestamp"),
        new ValueMetaDate(prefix + "source_time"),
        new ValueMetaString(prefix + "capture_id"),
        new ValueMetaString(prefix + "browse_name")));
    if (includeGapFields) {
      fields.add(new ValueMetaString(prefix + "event_type"));
      fields.add(new ValueMetaString(prefix + "event_code"));
      fields.add(new ValueMetaString(prefix + "event_step_instance"));
      fields.add(new ValueMetaDate(prefix + "event_observed_at"));
      fields.add(new ValueMetaDate(prefix + "observed_outage_start"));
      fields.add(new ValueMetaDate(prefix + "observed_outage_end"));
      fields.add(new ValueMetaInteger(prefix + "observed_outage_duration_ms"));
      fields.add(new ValueMetaInteger(prefix + "dropped_trigger_count"));
    }
    for (ValueMetaInterface field : fields) field.setOrigin(origin);
    return fields;
  }
}
