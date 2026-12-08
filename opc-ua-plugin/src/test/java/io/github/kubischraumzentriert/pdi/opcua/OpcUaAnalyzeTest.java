package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Date;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.DateTime;
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode;
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant;
import org.junit.jupiter.api.Test;

class OpcUaAnalyzeTest {
  @Test
  void firstProbeIsBaselineAndTimestampOnlyProgressIsNotAValueChange() {
    OpcUaActivityMetrics metrics = new OpcUaActivityMetrics(100);
    metrics.observe(sample("steady", StatusCode.GOOD, 1000L), 1000);
    metrics.observe(sample("steady", StatusCode.GOOD, 2000L), 1100);

    assertEquals(2, metrics.getSamples());
    assertEquals(0, metrics.getValueChanges());
    assertEquals(0, metrics.getStatusChanges());
    assertEquals(1, metrics.getSourceTimestampProgress());
    assertEquals("UNCHANGED_IN_WINDOW", metrics.getResult(true));
  }

  @Test
  void statusOnlyChangeIsCountedSeparatelyFromValueAndTimestamp() {
    OpcUaActivityMetrics metrics = new OpcUaActivityMetrics(100);
    metrics.observe(sample(7, StatusCode.GOOD, 1000L), 1000);
    metrics.observe(sample(7, StatusCode.UNCERTAIN, 1000L), 1100);

    assertEquals(0, metrics.getValueChanges());
    assertEquals(1, metrics.getStatusChanges());
    assertEquals(0, metrics.getSourceTimestampProgress());
    assertEquals("UNCHANGED_IN_WINDOW", metrics.getResult(true));
  }

  @Test
  void activityWithNoReadableSamplesRemainsUnreadable() {
    OpcUaActivityMetrics metrics = new OpcUaActivityMetrics(100);
    metrics.observe(badSample(1000L), 1000);
    metrics.observe(badSample(2000L), 1100);

    assertEquals(0, metrics.getReadableSamples());
    assertEquals("UNREADABLE", metrics.getResult(true));
  }

  @Test
  void oneReadableSampleAndSeveralReadFailuresIsInsufficientForComparison() {
    OpcUaActivityMetrics metrics = new OpcUaActivityMetrics(100);
    metrics.observe(sample(7, StatusCode.GOOD, 1000L), 1000);
    metrics.observe(badSample(2000L), 1100);
    metrics.observe(badSample(3000L), 1200);

    assertEquals(1, metrics.getReadableSamples());
    assertEquals(2, metrics.getUnreadableSamples());
    assertEquals("INSUFFICIENT_READABLE_SAMPLES", metrics.getResult(true));
  }

  @Test
  void twoEqualReadableSamplesAreEnoughToReportUnchanged() {
    OpcUaActivityMetrics metrics = new OpcUaActivityMetrics(100);
    metrics.observe(sample(7, StatusCode.GOOD, 1000L), 1000);
    metrics.observe(sample(7, StatusCode.GOOD, 2000L), 1100);

    assertEquals("UNCHANGED_IN_WINDOW", metrics.getResult(true));
  }

  @Test
  void twoDifferentReadableSamplesReportAValueChange() {
    OpcUaActivityMetrics metrics = new OpcUaActivityMetrics(100);
    metrics.observe(sample(7, StatusCode.GOOD, 1000L), 1000);
    metrics.observe(sample(8, StatusCode.GOOD, 2000L), 1100);

    assertEquals(1, metrics.getValueChanges());
    assertEquals("VALUE_CHANGED", metrics.getResult(true));
  }

  @Test
  void inventoryReadTestClassifiesStatusAndExpectedTypeWithoutUsingDisplayText() {
    assertEquals("READABLE", OpcUaAnalyzeInventory.classify(
        sample(7, StatusCode.GOOD, 1000L), "UInt64", "UInt64"));
    assertEquals("READABLE_UNCERTAIN", OpcUaAnalyzeInventory.classify(
        sample(7, StatusCode.UNCERTAIN, 1000L), "UInt64", "UInt64"));
    assertEquals("TYPE_MISMATCH", OpcUaAnalyzeInventory.classify(
        sample("7", StatusCode.GOOD, 1000L), "UInt64", "String"));
    assertEquals("UNREADABLE", OpcUaAnalyzeInventory.classify(
        sample(7, new StatusCode(org.eclipse.milo.opcua.stack.core.StatusCodes.Bad_Timeout), 1000L),
        "UInt64", "UInt64"));
    assertEquals("NO_READ_RIGHT", OpcUaAnalyzeInventory.classify(
        sample(7, new StatusCode(org.eclipse.milo.opcua.stack.core.StatusCodes.Bad_UserAccessDenied), 1000L),
        "UInt64", "UInt64"));
    assertEquals("NOT_FOUND", OpcUaAnalyzeInventory.classify(
        sample(7, new StatusCode(org.eclipse.milo.opcua.stack.core.StatusCodes.Bad_NodeIdUnknown), 1000L),
        "UInt64", "UInt64"));
  }

  @Test
  void changedValueAndMissingTimesAreVisibleAndIncompleteWindowsStayExplicit() {
    OpcUaActivityMetrics metrics = new OpcUaActivityMetrics(100);
    metrics.observe(sample(7, StatusCode.GOOD, null), 1000);
    metrics.observe(sample(8, StatusCode.GOOD, null), 1100);

    assertEquals(1, metrics.getValueChanges());
    assertEquals(2, metrics.getMissingSourceTimestamps());
    assertEquals("VALUE_CHANGED", metrics.getResult(true));
    assertEquals("INCOMPLETE", metrics.getResult(false));
    assertFalse(metrics.getObservationGaps() > 0);
    assertTrue(new OpcUaAnalyzeMeta().getMode().equals(OpcUaAnalyzeMeta.MODE_INVENTORY));
  }

  @Test
  void firstReadableProbeAfterBadSampleIsBaselineAndTimestampsResumeAfterMissingValue() {
    OpcUaActivityMetrics metrics = new OpcUaActivityMetrics(100);
    metrics.observe(sample(7, new StatusCode(org.eclipse.milo.opcua.stack.core.StatusCodes.Bad_Timeout), 1000L), 1000);
    metrics.observe(sample(7, StatusCode.GOOD, null), 1100);
    metrics.observe(sample(8, StatusCode.GOOD, 3000L), 1200);

    assertEquals(1, metrics.getValueChanges());
    assertEquals(1, metrics.getSourceTimestampProgress());
    assertEquals(1, metrics.getUnreadableSamples());
  }

  @Test
  void configurationRoundTripsBothModesAndOldXmlDefaultsToInventory() throws Exception {
    OpcUaAnalyzeMeta source = new OpcUaAnalyzeMeta();
    source.setDefault();
    source.setStartNodeId("nsu=urn:example|s=Root");
    source.setMaxDepth("3"); source.setMaxNodes("250"); source.setReadTest(true);
    source.setExpectedType("UInt64");
    assertEquals("nsu=urn:example|s=Root", load(source.getXML()).getStartNodeId());
    assertEquals("UInt64", load(source.getXML()).getExpectedType());
    assertTrue(load(source.getXML()).isReadTest());

    source.setMode(OpcUaAnalyzeMeta.MODE_ACTIVITY); source.setNodeIds("Sequence,AdapterId");
    source.setSampleIntervalMs("125"); source.setObservationDurationMs("2500");
    OpcUaAnalyzeMeta restored = load(source.getXML());
    assertEquals(OpcUaAnalyzeMeta.MODE_ACTIVITY, restored.getMode());
    assertEquals("Sequence,AdapterId", restored.getNodeIds());
    assertEquals("125", restored.getSampleIntervalMs());
    assertEquals("2500", restored.getObservationDurationMs());

    OpcUaAnalyzeMeta legacy = load("");
    assertEquals(OpcUaAnalyzeMeta.MODE_INVENTORY, legacy.getMode());
    assertFalse(legacy.isReadTest());
  }

  @Test
  void activityDistinguishesNormalCompletionIncompleteWindowAndExplicitCancellation() {
    assertEquals("COMPLETE", OpcUaAnalyzeStep.activityStatus(true, false));
    assertEquals("INCOMPLETE", OpcUaAnalyzeStep.activityStatus(false, false));
    assertEquals("CANCELLED", OpcUaAnalyzeStep.activityStatus(false, true));
  }

  private static DataValue sample(Object value, StatusCode status, Long sourceTimeMillis) {
    DateTime sourceTime = sourceTimeMillis == null ? null : new DateTime(new Date(sourceTimeMillis));
    return new DataValue(new Variant(value), status, sourceTime);
  }

  private static DataValue badSample(Long sourceTimeMillis) {
    return sample(null, new StatusCode(org.eclipse.milo.opcua.stack.core.StatusCodes.Bad_Timeout),
        sourceTimeMillis);
  }

  private static OpcUaAnalyzeMeta load(String xml) throws Exception {
    org.w3c.dom.Document document = org.pentaho.di.core.xml.XMLHandler.loadXMLString("<step>" + xml + "</step>");
    OpcUaAnalyzeMeta meta = new OpcUaAnalyzeMeta();
    meta.loadXML(document.getDocumentElement(), Collections.emptyList(), Collections.emptyMap());
    return meta;
  }
}
