package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import org.eclipse.milo.opcua.stack.core.types.builtin.ByteString;
import org.eclipse.milo.opcua.stack.core.types.builtin.DateTime;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UByte;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.ULong;
import org.junit.jupiter.api.Test;

class OpcUaValueMapperTest {
  @Test
  void mapsUnsignedScalarsWithoutLosingTheirRange() {
    assertEquals(255, OpcUaValueMapper.toPdiValue(UByte.valueOf(255)));
    assertEquals(4_000_000_000L, OpcUaValueMapper.toPdiValue(UInteger.valueOf(4_000_000_000L)));
    assertEquals(new BigInteger("18446744073709551615"),
        OpcUaValueMapper.toPdiValue(ULong.MAX));
    assertEquals("UInt32", OpcUaValueMapper.typeName(UInteger.valueOf(1)));
  }

  @Test
  void mapsDatesBinaryValuesAndArraysToSerializableJavaValues() {
    Date expected = Date.from(Instant.parse("2026-12-02T12:00:00Z"));
    assertEquals(expected, OpcUaValueMapper.toPdiValue(new DateTime(expected)));
    assertArrayEquals(new byte[] {1, 2},
        (byte[]) OpcUaValueMapper.toPdiValue(ByteString.of(new byte[] {1, 2})));
    assertEquals(Arrays.asList(3L, 4L), OpcUaValueMapper.toPdiValue(
        new UInteger[] {UInteger.valueOf(3), UInteger.valueOf(4)}));
    assertEquals("UInt32[]", OpcUaValueMapper.typeName(
        new UInteger[] {UInteger.valueOf(3), UInteger.valueOf(4)}));
  }

  @Test
  void keepsPrimitiveValuesAndProvidesTextFallbackForStructuredTypes() {
    assertEquals(Boolean.TRUE, OpcUaValueMapper.toPdiValue(Boolean.TRUE));
    assertEquals(12, OpcUaValueMapper.toPdiValue(12));
    Object mapped = OpcUaValueMapper.toPdiValue(new Object() {
      @Override public String toString() { return "structured-value"; }
    });
    assertInstanceOf(String.class, mapped);
    assertEquals("structured-value", mapped);
  }
}
