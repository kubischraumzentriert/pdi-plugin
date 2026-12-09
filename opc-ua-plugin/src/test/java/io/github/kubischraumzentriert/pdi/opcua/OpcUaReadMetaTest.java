package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.pentaho.di.core.row.RowMeta;

class OpcUaReadMetaTest {
  @BeforeAll
  static void initializePdiPasswordEncoderForTests() throws Exception {
    org.pentaho.support.encryption.KettleTwoWayPasswordEncoder encoder =
        new org.pentaho.support.encryption.KettleTwoWayPasswordEncoder();
    encoder.init();
    java.lang.reflect.Field field = org.pentaho.di.core.encryption.Encr.class.getDeclaredField("encoder");
    field.setAccessible(true);
    field.set(null, encoder);
  }

  @Test
  void existingTransformationsDefaultToNormalQualityAndNoGapEvents() {
    OpcUaReadMeta meta = new OpcUaReadMeta();
    meta.setDefault();

    assertFalse(meta.isRouteBadStatusToError());
    assertFalse(meta.isRouteUncertainStatusToError());
    assertFalse(meta.isReportCaptureGaps());
    assertTrue(meta.supportsErrorHandling());
  }

  @Test
  void savesAndLoadsAllQualityAndGapOptions() throws Exception {
    OpcUaReadMeta original = new OpcUaReadMeta();
    original.setDefault();
    original.setRouteBadStatusToError(true);
    original.setRouteUncertainStatusToError(true);
    original.setReportCaptureGaps(true);

    OpcUaReadMeta restored = load(original.getXML());

    assertTrue(restored.isRouteBadStatusToError());
    assertTrue(restored.isRouteUncertainStatusToError());
    assertTrue(restored.isReportCaptureGaps());
    RowMeta fields = new RowMeta();
    restored.getFields(fields, "Read", null, null, null);
    assertEquals("observed_outage_duration_ms", fields.getValueMeta(fields.size() - 2).getName());
    assertEquals("dropped_trigger_count", fields.getValueMeta(fields.size() - 1).getName());
  }

  @Test
  void oldXmlWithoutNewTagsLoadsOptionsAsDisabled() throws Exception {
    OpcUaReadMeta original = new OpcUaReadMeta();
    original.setDefault();
    String legacyXml = original.getXML()
        .replaceAll("(?s)<routeBadStatusToError>.*?</routeBadStatusToError>\\s*", "")
        .replaceAll("(?s)<routeUncertainStatusToError>.*?</routeUncertainStatusToError>\\s*", "")
        .replaceAll("(?s)<reportCaptureGaps>.*?</reportCaptureGaps>\\s*", "");

    OpcUaReadMeta restored = load(legacyXml);

    assertFalse(restored.isRouteBadStatusToError());
    assertFalse(restored.isRouteUncertainStatusToError());
    assertFalse(restored.isReportCaptureGaps());
  }

  private static OpcUaReadMeta load(String xml) throws Exception {
    org.w3c.dom.Document document = org.pentaho.di.core.xml.XMLHandler
        .loadXMLString("<step>" + xml + "</step>");
    OpcUaReadMeta result = new OpcUaReadMeta();
    result.loadXML(document.getDocumentElement(), Collections.emptyList(), Collections.emptyMap());
    return result;
  }
}
