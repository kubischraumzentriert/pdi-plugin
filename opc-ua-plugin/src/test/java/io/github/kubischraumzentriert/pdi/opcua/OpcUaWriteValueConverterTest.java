package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.math.BigInteger;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.ULong;
import org.junit.jupiter.api.Test;

class OpcUaWriteValueConverterTest {
  @Test
  void convertsExplicitUnsignedAndBooleanTypes() {
    assertEquals("4294967295", OpcUaWriteValueConverter.convert("4294967295", "UInt32").toString());
    assertEquals("18446744073709551615", OpcUaWriteValueConverter.convert(
        new BigInteger("18446744073709551615"), "UInt64").toString());
    assertEquals(Boolean.TRUE, OpcUaWriteValueConverter.convert("true", "Boolean"));
    assertEquals("UInt32", OpcUaWriteValueConverter.canonicalType(" uint32 "));
  }

  @Test
  void convertsSignedRangesFloatingPointStringAndGuid() {
    assertEquals(Byte.valueOf((byte) -128), OpcUaWriteValueConverter.convert("-128", "SByte"));
    assertEquals(Short.valueOf((short) 32767), OpcUaWriteValueConverter.convert("32767", "Int16"));
    assertEquals(Integer.valueOf(42), OpcUaWriteValueConverter.convert("42", "Int32"));
    assertEquals(Long.valueOf(42), OpcUaWriteValueConverter.convert("42", "Int64"));
    assertEquals(Float.valueOf(1.25f), OpcUaWriteValueConverter.convert("1.25", "Float"));
    assertEquals(Double.valueOf(1.25d), OpcUaWriteValueConverter.convert("1.25", "Double"));
    assertEquals("value", OpcUaWriteValueConverter.convert("value", "String"));
    assertInstanceOf(java.util.UUID.class,
        OpcUaWriteValueConverter.convert("550e8400-e29b-41d4-a716-446655440000", "Guid"));
  }

  @Test
  void rejectsOutOfRangeAndAmbiguousBooleanValues() {
    assertThrows(IllegalArgumentException.class,
        () -> OpcUaWriteValueConverter.convert("256", "Byte"));
    assertThrows(IllegalArgumentException.class,
        () -> OpcUaWriteValueConverter.convert("1", "Boolean"));
    assertThrows(IllegalArgumentException.class,
        () -> OpcUaWriteValueConverter.convert("1.5", "Int32"));
    assertThrows(IllegalArgumentException.class,
        () -> OpcUaWriteValueConverter.convert(null, "String"));
    assertThrows(IllegalArgumentException.class,
        () -> OpcUaWriteValueConverter.convert("NaN", "Double"));
  }

  @Test
  void convertsDateAndAcceptsOnlyBinaryForByteString() {
    assertEquals(java.util.Date.class,
        ((org.eclipse.milo.opcua.stack.core.types.builtin.DateTime) OpcUaWriteValueConverter.convert(
            new java.util.Date(0), "DateTime")).getJavaDate().getClass());
    assertEquals(ULong.valueOf("7"), OpcUaWriteValueConverter.convert("7", "UInt64"));
    assertThrows(IllegalArgumentException.class,
        () -> OpcUaWriteValueConverter.convert("text", "ByteString"));
  }
}
