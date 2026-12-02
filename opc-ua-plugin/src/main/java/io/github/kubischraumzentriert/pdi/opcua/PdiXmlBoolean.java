package io.github.kubischraumzentriert.pdi.opcua;

/** PDI writes booleans as Y/N in transformation XML, while older/custom files may use true/false. */
final class PdiXmlBoolean {
  private PdiXmlBoolean() { }

  static boolean parse(String value) {
    return "Y".equalsIgnoreCase(value) || "true".equalsIgnoreCase(value) || "1".equals(value);
  }
}
