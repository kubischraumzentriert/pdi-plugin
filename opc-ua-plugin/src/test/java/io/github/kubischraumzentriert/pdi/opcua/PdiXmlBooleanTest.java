package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PdiXmlBooleanTest {
  @Test void parsesPdiAndLegacyBooleanSpellings() {
    assertTrue(PdiXmlBoolean.parse("Y"));
    assertTrue(PdiXmlBoolean.parse("true"));
    assertTrue(PdiXmlBoolean.parse("1"));
    assertFalse(PdiXmlBoolean.parse("N"));
    assertFalse(PdiXmlBoolean.parse("false"));
    assertFalse(PdiXmlBoolean.parse(null));
  }

  @Test void parsesTrustAllFlagFromPdiTransformationXml() {
    assertTrue(PdiXmlBoolean.parse("Y"));
    assertFalse(PdiXmlBoolean.parse("N"));
  }
}
