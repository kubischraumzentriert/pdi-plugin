package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.eclipse.milo.opcua.stack.core.types.builtin.ByteString;
import org.junit.jupiter.api.Test;

class OpcUaServerValueConverterTest {
  @Test
  void convertsConfiguredScalarInitialValuesAndBinaryBase64() {
    assertEquals(42, OpcUaServerValueConverter.convert("42", "Int32"));
    assertEquals(true, OpcUaServerValueConverter.convert("true", "Boolean"));
    assertEquals("machine", OpcUaServerValueConverter.convert("machine", "String"));
    ByteString bytes = (ByteString) OpcUaServerValueConverter.convert("AQID", "ByteString");
    assertArrayEquals(new byte[] {1, 2, 3}, bytes.bytes());
  }

  @Test
  void usesTypeSpecificDefaultsForBlankServerInitialValues() {
    assertEquals(0, OpcUaServerValueConverter.convertInitialValue("", "Int32"));
    assertEquals(0L, OpcUaServerValueConverter.convertInitialValue("  ", "Int64"));
    assertEquals(false, OpcUaServerValueConverter.convertInitialValue("", "Boolean"));
    assertEquals("", OpcUaServerValueConverter.convertInitialValue("", "String"));
  }

  @Test
  void reportsTheConfiguredTypeWhenAnExplicitInitialValueIsInvalid() {
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> OpcUaServerValueConverter.convertInitialValue("not-a-number", "Int32"));
    assertEquals(true, error.getMessage().contains("Invalid initial value for OPC UA type Int32"));
  }

  @Test
  void rejectsInvalidInitialValuesWithTypeSpecificErrors() {
    IllegalArgumentException range = assertThrows(IllegalArgumentException.class,
        () -> OpcUaServerValueConverter.convert("2147483648", "Int32"));
    assertEquals(true, range.getMessage().contains("outside the supported range"));
    IllegalArgumentException base64 = assertThrows(IllegalArgumentException.class,
        () -> OpcUaServerValueConverter.convert("not-base64!", "ByteString"));
    assertEquals("ByteString text values must be valid Base64.", base64.getMessage());
  }
}
