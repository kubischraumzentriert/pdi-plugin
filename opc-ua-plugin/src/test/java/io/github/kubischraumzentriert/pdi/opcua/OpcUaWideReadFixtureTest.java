package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

class OpcUaWideReadFixtureTest {
  @Test
  void pivotsNumericValuesAsTextAndConvertsWithExplicitDecimalSymbol() throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
    factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
    factory.setXIncludeAware(false);

    Document document;
    try (InputStream fixture = getClass().getResourceAsStream(
        "/pdi/opcua-model-server-v1-read-wide.ktr")) {
      assertNotNull(fixture, "wide-read KTR fixture must be packaged with the tests");
      document = factory.newDocumentBuilder().parse(fixture);
    }

    Element denormaliser = step(document, "One row per capture");
    for (String targetName : new String[] {"amount", "fill_height"}) {
      Element field = fieldByText(denormaliser.getElementsByTagName("field"), "target_name", targetName);
      assertEquals("value", childText(field, "field_name"));
      assertEquals("String", childText(field, "target_type"),
          "Denormaliser must preserve decimal text independently of the host locale");
    }

    Element selectValues = step(document, "Select wide record fields");
    for (String numericField : new String[] {"amount", "fill_height"}) {
      Element meta = fieldByText(selectValues.getElementsByTagName("meta"), "name", numericField);
      assertEquals("Number", childText(meta, "type"));
      assertEquals(".", childText(meta, "decimal_symbol"));
      assertEquals("", childText(meta, "grouping_symbol"));
    }
  }

  private static Element step(Document document, String name) {
    NodeList steps = document.getElementsByTagName("step");
    for (int i = 0; i < steps.getLength(); i++) {
      Element step = (Element) steps.item(i);
      if (name.equals(childText(step, "name"))) return step;
    }
    throw new AssertionError("Step not found: " + name);
  }

  private static Element fieldByText(NodeList fields, String childName, String expected) {
    for (int i = 0; i < fields.getLength(); i++) {
      Element field = (Element) fields.item(i);
      if (expected.equals(childText(field, childName))) return field;
    }
    throw new AssertionError("Field not found: " + childName + "=" + expected);
  }

  private static String childText(Element parent, String name) {
    NodeList children = parent.getElementsByTagName(name);
    return children.getLength() == 0 ? "" : children.item(0).getTextContent();
  }
}
