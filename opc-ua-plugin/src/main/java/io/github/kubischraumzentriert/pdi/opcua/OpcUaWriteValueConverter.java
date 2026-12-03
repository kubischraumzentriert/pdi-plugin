package io.github.kubischraumzentriert.pdi.opcua;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.eclipse.milo.opcua.stack.core.types.builtin.ByteString;
import org.eclipse.milo.opcua.stack.core.types.builtin.DateTime;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UByte;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.ULong;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UShort;

/** Strictly converts an incoming PDI value to one explicitly selected OPC UA scalar type. */
final class OpcUaWriteValueConverter {
  static final List<String> DATA_TYPES = Arrays.asList("Boolean", "SByte", "Byte", "Int16", "UInt16",
      "Int32", "UInt32", "Int64", "UInt64", "Float", "Double", "String", "DateTime", "Guid", "ByteString");

  private OpcUaWriteValueConverter() { }

  static Object convert(Object value, String dataType) {
    if (value == null) throw new IllegalArgumentException("The input value is null.");
    String type = canonicalType(dataType);
    switch (type) {
      case "Boolean": return toBoolean(value);
      case "SByte": return checkedInteger(value, BigInteger.valueOf(Byte.MIN_VALUE),
          BigInteger.valueOf(Byte.MAX_VALUE)).byteValueExact();
      case "Byte": return UByte.valueOf(checkedInteger(value, BigInteger.ZERO,
          BigInteger.valueOf(255)).toString());
      case "Int16": return checkedInteger(value, BigInteger.valueOf(Short.MIN_VALUE),
          BigInteger.valueOf(Short.MAX_VALUE)).shortValueExact();
      case "UInt16": return UShort.valueOf(checkedInteger(value, BigInteger.ZERO,
          BigInteger.valueOf(65535)).toString());
      case "Int32": return checkedInteger(value, BigInteger.valueOf(Integer.MIN_VALUE),
          BigInteger.valueOf(Integer.MAX_VALUE)).intValueExact();
      case "UInt32": return UInteger.valueOf(checkedInteger(value, BigInteger.ZERO,
          new BigInteger("4294967295")).toString());
      case "Int64": return checkedInteger(value, BigInteger.valueOf(Long.MIN_VALUE),
          BigInteger.valueOf(Long.MAX_VALUE)).longValueExact();
      case "UInt64": return ULong.valueOf(checkedInteger(value, BigInteger.ZERO,
          new BigInteger("18446744073709551615")).toString());
      case "Float": return toFloat(value);
      case "Double": return toDouble(value);
      case "String": return String.valueOf(value);
      case "DateTime": return toDateTime(value);
      case "Guid": return value instanceof UUID ? value : UUID.fromString(String.valueOf(value).trim());
      case "ByteString":
        if (value instanceof byte[]) return ByteString.of((byte[]) value);
        throw new IllegalArgumentException("ByteString requires a PDI binary value (byte[]).");
      default: throw new IllegalArgumentException("Unsupported OPC UA scalar data type: " + type);
    }
  }

  static String canonicalType(String dataType) {
    String requested = dataType == null ? "" : dataType.trim();
    for (String supported : DATA_TYPES) {
      if (supported.equalsIgnoreCase(requested)) return supported;
    }
    throw new IllegalArgumentException("Unsupported OPC UA data type '" + requested
        + "'. Supported types: " + String.join(", ", DATA_TYPES));
  }

  private static Boolean toBoolean(Object value) {
    if (value instanceof Boolean) return (Boolean) value;
    String text = String.valueOf(value).trim();
    if ("true".equalsIgnoreCase(text)) return Boolean.TRUE;
    if ("false".equalsIgnoreCase(text)) return Boolean.FALSE;
    throw new IllegalArgumentException("Boolean accepts only true or false.");
  }

  private static BigInteger checkedInteger(Object value, BigInteger minimum, BigInteger maximum) {
    BigInteger integer;
    try {
      integer = new BigDecimal(String.valueOf(value).trim()).toBigIntegerExact();
    } catch (NumberFormatException | ArithmeticException e) {
      throw new IllegalArgumentException("Value must be an integer without a fractional part: " + value, e);
    }
    if (integer.compareTo(minimum) < 0 || integer.compareTo(maximum) > 0) {
      throw new IllegalArgumentException("Integer value is outside the supported range: " + value);
    }
    return integer;
  }

  private static Float toFloat(Object value) {
    try {
      float result = value instanceof Number ? ((Number) value).floatValue()
          : Float.parseFloat(String.valueOf(value).trim());
      if (!Float.isFinite(result)) throw new IllegalArgumentException("Float must be finite.");
      return result;
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Value is not a valid Float: " + value, e);
    }
  }

  private static Double toDouble(Object value) {
    try {
      double result = value instanceof Number ? ((Number) value).doubleValue()
          : Double.parseDouble(String.valueOf(value).trim());
      if (!Double.isFinite(result)) throw new IllegalArgumentException("Double must be finite.");
      return result;
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Value is not a valid Double: " + value, e);
    }
  }

  private static DateTime toDateTime(Object value) {
    if (value instanceof DateTime) return (DateTime) value;
    if (value instanceof Date) return new DateTime((Date) value);
    if (value instanceof Instant) return new DateTime((Instant) value);
    String text = String.valueOf(value).trim();
    try {
      return new DateTime(Instant.parse(text));
    } catch (RuntimeException instantFailure) {
      try {
        return new DateTime(OffsetDateTime.parse(text).toInstant());
      } catch (RuntimeException offsetFailure) {
        throw new IllegalArgumentException("DateTime must be a PDI date or ISO-8601 timestamp: " + text,
            offsetFailure);
      }
    }
  }
}
