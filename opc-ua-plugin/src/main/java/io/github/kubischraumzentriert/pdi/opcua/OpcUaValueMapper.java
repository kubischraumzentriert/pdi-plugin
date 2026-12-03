package io.github.kubischraumzentriert.pdi.opcua;

import java.lang.reflect.Array;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.eclipse.milo.opcua.stack.core.types.builtin.ByteString;
import org.eclipse.milo.opcua.stack.core.types.builtin.DateTime;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UByte;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.ULong;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UShort;

/** Converts Milo values into stable, serializable Java values suitable for PDI rows. */
final class OpcUaValueMapper {
  private OpcUaValueMapper() { }

  static Object toPdiValue(Object value) {
    if (value == null) return null;
    if (value instanceof UByte) return ((UByte) value).intValue();
    if (value instanceof UShort) return ((UShort) value).intValue();
    if (value instanceof UInteger) return ((UInteger) value).longValue();
    if (value instanceof ULong) return new BigInteger(value.toString());
    if (value instanceof DateTime) return ((DateTime) value).getJavaDate();
    if (value instanceof ByteString) return ((ByteString) value).bytesOrEmpty();
    if (value.getClass().isArray()) return mapArray(value);
    if (value instanceof Boolean || value instanceof Byte || value instanceof Short
        || value instanceof Integer || value instanceof Long || value instanceof Float
        || value instanceof Double || value instanceof BigInteger || value instanceof java.math.BigDecimal
        || value instanceof String || value instanceof Date || value instanceof byte[]
        || value instanceof java.util.UUID) {
      return value;
    }
    // Milo's structured built-ins are not always Java-serializable. Their textual form is stable
    // for PDI consumers, while value_type retains the original OPC UA type name.
    return String.valueOf(value);
  }

  static String typeName(Object value) {
    if (value == null) return "Null";
    Class<?> type = value.getClass();
    if (type.isArray()) return typeNameForClass(type.getComponentType()) + "[]";
    return typeNameForClass(type);
  }

  private static Object mapArray(Object array) {
    int length = Array.getLength(array);
    List<Object> mapped = new ArrayList<>(length);
    for (int i = 0; i < length; i++) mapped.add(toPdiValue(Array.get(array, i)));
    return mapped;
  }

  private static String typeNameForClass(Class<?> type) {
    if (type == boolean.class || type == Boolean.class) return "Boolean";
    if (type == byte.class || type == Byte.class) return "SByte";
    if (type == UByte.class) return "Byte";
    if (type == short.class || type == Short.class) return "Int16";
    if (type == UShort.class) return "UInt16";
    if (type == int.class || type == Integer.class) return "Int32";
    if (type == UInteger.class) return "UInt32";
    if (type == long.class || type == Long.class) return "Int64";
    if (type == ULong.class) return "UInt64";
    if (type == float.class || type == Float.class) return "Float";
    if (type == double.class || type == Double.class) return "Double";
    if (type == String.class) return "String";
    if (type == DateTime.class || type == Date.class) return "DateTime";
    if (type == ByteString.class || type == byte[].class) return "ByteString";
    if (type == java.util.UUID.class) return "Guid";
    return type.getSimpleName();
  }
}
