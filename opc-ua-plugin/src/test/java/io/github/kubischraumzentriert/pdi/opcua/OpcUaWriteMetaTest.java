package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.row.ValueMetaInterface;

class OpcUaWriteMetaTest {
  @Test
  void registersWriteAsIndependentVersionedStep() {
    Step step = OpcUaWriteMeta.class.getAnnotation(Step.class);
    assertNotNull(step);
    assertEquals("OpcUaWrite", step.id());
    assertTrue(step.description().contains("v0.6.0-SNAPSHOT"));
    assertTrue(step.image().endsWith("opcua-write.svg"));

    OpcUaWriteMeta meta = new OpcUaWriteMeta();
    meta.setDefault();
    assertEquals("data_type", meta.getDataTypeField());
    assertFalse(meta.isContinueOnBadStatus());
  }

  @Test
  void appendsStableWriteResultFields() {
    List<ValueMetaInterface> fields = OpcUaWriteMeta.outputFields("Write");
    assertEquals(List.of("opcua_write_node_id", "opcua_write_data_type", "opcua_write_status",
        "opcua_write_success"), fields.stream().map(ValueMetaInterface::getName).collect(java.util.stream.Collectors.toList()));
  }
}
