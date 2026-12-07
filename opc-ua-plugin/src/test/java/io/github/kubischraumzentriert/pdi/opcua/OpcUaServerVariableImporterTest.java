package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.core.row.value.ValueMetaBoolean;
import org.pentaho.di.core.row.value.ValueMetaDate;
import org.pentaho.di.core.row.value.ValueMetaInteger;
import org.pentaho.di.core.row.value.ValueMetaNumber;
import org.pentaho.di.core.row.value.ValueMetaString;

class OpcUaServerVariableImporterTest {
  @Test
  void importsEveryGenericInputFieldInOrderWithItsPdiType() {
    RowMeta fields = new RowMeta();
    fields.addValueMeta(new ValueMetaString("asset"));
    fields.addValueMeta(new ValueMetaInteger("sequence"));
    fields.addValueMeta(new ValueMetaNumber("temperature"));
    fields.addValueMeta(new ValueMetaBoolean("active"));
    fields.addValueMeta(new ValueMetaDate("captured_at"));

    java.util.List<OpcUaPublishedVariable> imported = OpcUaServerVariableImporter.fromInputFields(fields);

    assertEquals(5, imported.size());
    assertEquals("asset", imported.get(0).getNodeId());
    assertEquals("asset", imported.get(0).getBrowseName());
    assertEquals("String", imported.get(0).getDataType());
    assertEquals("asset", imported.get(0).getInputField());
    assertEquals("", imported.get(0).getSourceNodeId());
    assertEquals("Int64", imported.get(1).getDataType());
    assertEquals("Double", imported.get(2).getDataType());
    assertEquals("Boolean", imported.get(3).getDataType());
    assertEquals("DateTime", imported.get(4).getDataType());
  }

  @Test
  void rejectsAnUpstreamStepWithoutFields() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> OpcUaServerVariableImporter.fromInputFields(new RowMeta()));
    assertEquals(true, error.getMessage().contains("keine importierbaren Felder"));
  }

  @Test
  void mapsOpcUaBuiltinScalarTypesToServerTypes() {
    assertEquals("Boolean", OpcUaServerVariableImporter.dataTypeName(new NodeId(0, 1)));
    assertEquals("Int32", OpcUaServerVariableImporter.dataTypeName(new NodeId(0, 6)));
    assertEquals("UInt64", OpcUaServerVariableImporter.dataTypeName(new NodeId(0, 9)));
    assertEquals("Double", OpcUaServerVariableImporter.dataTypeName(new NodeId(0, 11)));
    assertEquals("String", OpcUaServerVariableImporter.dataTypeName(new NodeId(0, 12)));
    assertEquals("ByteString", OpcUaServerVariableImporter.dataTypeName(new NodeId(0, 15)));
  }

  @Test
  void rejectsCustomAndUnsupportedOpcUaTypesWithUsefulErrors() {
    IllegalArgumentException custom = assertThrows(IllegalArgumentException.class,
        () -> OpcUaServerVariableImporter.dataTypeName(new NodeId(2, 6)));
    assertEquals(true, custom.getMessage().contains("Benutzerdefinierter OPC-UA-Datentyp"));

    IllegalArgumentException unsupported = assertThrows(IllegalArgumentException.class,
        () -> OpcUaServerVariableImporter.dataTypeName(new NodeId(0, 22)));
    assertEquals(true, unsupported.getMessage().contains("wird vom Server-Step nicht unterstützt"));
  }

  @Test
  void importsConfiguredSimulatorNodesWithTheirServerTypes() throws Exception {
    Assumptions.assumeTrue("true".equalsIgnoreCase(System.getenv("OPCUA_VARIABLE_IMPORT_TEST")),
        "Set OPCUA_VARIABLE_IMPORT_TEST=true while the local simulator is running");
    OpcUaReadMeta read = new OpcUaReadMeta();
    read.setEndpoint(System.getenv().getOrDefault("OPCUA_ENDPOINT", "opc.tcp://127.0.0.1:4841/wii/"));
    read.setNamespaceUri(System.getenv().getOrDefault("OPCUA_NAMESPACE", "urn:raspberry:wii-remote-adapter"));
    read.setNodeIds("Sequence,AccelX");
    java.util.List<OpcUaPublishedVariable> imported = OpcUaServerVariableImporter.readVariables(read,
        value -> value);

    assertEquals(2, imported.size());
    assertEquals("UInt64", imported.get(0).getDataType());
    assertEquals("value_native", imported.get(0).getInputField());
    assertEquals("Sequence", imported.get(0).getSourceNodeId());
    assertEquals("Double", imported.get(1).getDataType());
    assertEquals("AccelX", imported.get(1).getSourceNodeId());
  }
}
