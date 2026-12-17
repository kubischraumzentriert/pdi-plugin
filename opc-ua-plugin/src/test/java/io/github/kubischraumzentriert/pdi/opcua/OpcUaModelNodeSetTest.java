package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class OpcUaModelNodeSetTest {
  @Test
  void treePathsPreserveStringIdentifiersAndQualifyNumericIdentifiers() {
    assertEquals("Workplace/Group/value", OpcUaModelNodeSet.modelTreePath("urn:model", "s=Workplace/Group/value"));
    assertEquals("/Plc/value", OpcUaModelNodeSet.modelTreePath("urn:model", "s=/Plc/value"));
    assertEquals("urn:model/i=1000", OpcUaModelNodeSet.modelTreePath("urn:model", "i=1000"));
  }

  @Test
  void loadsPinnedModelWithHierarchyStaticMetadataAndUninitializedLiveTargets() throws Exception {
    OpcUaModelNodeSet model = OpcUaModelNodeSet.load("classpath:/models/model-server-example-v1.nodeset2.xml");
    assertEquals(3, model.getNamespaceUris().size());
    assertEquals("urn:example:machine:1035", model.findNode(OpcUaModelNodeSet.MODEL_URI,
        "s=Workplace.1.035/Identification/ProductInstanceUri").value);
    OpcUaModelNodeSet.ModelNode manufacturer = model.findNode(OpcUaModelNodeSet.MODEL_URI,
        "s=Workplace.1.035/Identification/Manufacturer");
    assertEquals("LocalizedText", OpcUaModelNodeSet.dataTypeName(manufacturer.dataType));
    assertEquals("Synthetic Example", ((org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText)
        manufacturer.value).getText());
    OpcUaModelNodeSet.ModelNode material = model.findNode(OpcUaModelNodeSet.MODEL_URI,
        "s=Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value");
    assertNotNull(material);
    assertEquals("Double", OpcUaModelNodeSet.dataTypeName(material.dataType));
    assertEquals(null, material.value, "Live model values must not carry a synthetic Good value.");
    assertTrue(model.getNodes().stream().anyMatch(node -> node.nodeId.endsWith("/MeasurementPosition1/unit")
        && "mm".equals(node.value)));
  }

  @Test
  void usesStableWorkplaceIdsAndModelsCastingComponentsWithoutInventedAttachments() throws Exception {
    OpcUaModelNodeSet model = OpcUaModelNodeSet.load("classpath:/models/model-server-example-v1.nodeset2.xml");
    OpcUaModelNodeSet.ModelNode filling = model.findNode(OpcUaModelNodeSet.MODEL_URI, "i=1000");
    OpcUaModelNodeSet.ModelNode casting = model.findNode(OpcUaModelNodeSet.MODEL_URI, "i=2000");
    assertNotNull(filling);
    assertNotNull(casting);
    assertEquals("Workplace", filling.browseName.substring(filling.browseName.indexOf(':') + 1));
    assertEquals("Workplace", casting.browseName.substring(casting.browseName.indexOf(':') + 1));
    assertEquals("1.035 Filling", filling.displayName);
    assertEquals("1.040 Casting", casting.displayName);
    assertEquals("1.035", model.findNode(OpcUaModelNodeSet.MODEL_URI,
        "s=Workplace.1.035/WorkplaceId").value);
    assertEquals("1.040", model.findNode(OpcUaModelNodeSet.MODEL_URI,
        "s=Workplace.1.040/WorkplaceId").value);

    OpcUaModelNodeSet.ModelNode vessel = model.findNode(OpcUaModelNodeSet.MODEL_URI,
        "s=Workplace.1.040/CastingVessel");
    assertEquals("Gießbehälter (Gießturm)", vessel.displayName);
    assertEquals(2, targets(vessel, "HasComponent", "/Stirrer"));
    assertEquals(1, model.getNodes().stream()
        .filter(node -> "Gießbehälter (Gießturm)".equals(node.displayName)).count());
    assertEquals(4, targets(casting, "HasComponent", "/Nozzle"));
    assertEquals(4, targets(model.findNode(OpcUaModelNodeSet.MODEL_URI,
        "s=Workplace.1.040/Nozzles"), "Organizes", "/Nozzle"));
    assertTrue(model.getNodes().stream().anyMatch(node -> node.nodeId.endsWith("/Nozzles/SharedActuation")
        && String.valueOf(node.value).toLowerCase(java.util.Locale.ROOT)
            .contains("all four nozzles actuate together")));
    assertTrue(vessel.references.stream().noneMatch(ref -> ref.target.contains("/Nozzle")),
        "Nozzles must not be attached to the casting vessel without confirmed mechanics.");
  }

  private static long targets(OpcUaModelNodeSet.ModelNode node, String referenceType, String suffix) {
    return node.references.stream().filter(reference -> reference.forward
        && reference.type.equals(referenceType) && reference.target.contains(suffix)).count();
  }

  @Test
  void rejectsUnsupportedModelDependencyInsteadOfSilentlyFlattening() throws Exception {
    String xml = resourceText("/models/model-server-example-v1.nodeset2.xml")
        .replace("Version=\"1.04.2\"", "Version=\"1.04.1\"");
    Path file = Files.createTempFile("pdi-model-version-", ".xml");
    try {
      Files.write(file, xml.getBytes(StandardCharsets.UTF_8));
      IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
          () -> OpcUaModelNodeSet.load(file));
      assertTrue(error.getMessage().contains("Required model dependency"));
    } finally { Files.deleteIfExists(file); }
  }

  @Test
  void rejectsMissingModelDependencyInsteadOfLoadingItFromNetwork() throws Exception {
    String xml = resourceText("/models/model-server-example-v1.nodeset2.xml")
        .replace("ModelUri=\"http://opcfoundation.org/UA/IA/\"",
            "ModelUri=\"urn:example:missing-dependency\"");
    Path file = Files.createTempFile("pdi-model-missing-dependency-", ".xml");
    try {
      Files.write(file, xml.getBytes(StandardCharsets.UTF_8));
      IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
          () -> OpcUaModelNodeSet.load(file));
      assertTrue(error.getMessage().contains("urn:example:missing-dependency"));
      assertTrue(error.getMessage().contains("is not bundled"));
    } finally { Files.deleteIfExists(file); }
  }

  @Test
  void rejectsMachineryIdentificationWithoutMandatoryProperty() throws Exception {
    String xml = resourceText("/models/model-server-example-v1.nodeset2.xml")
        .replace("<Reference ReferenceType=\"HasProperty\">ns=3;s=Workplace.1.035/Identification/ProductInstanceUri</Reference>", "");
    Path file = Files.createTempFile("pdi-model-required-property-", ".xml");
    try {
      Files.write(file, xml.getBytes(StandardCharsets.UTF_8));
      IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
          () -> OpcUaModelNodeSet.load(file));
      assertTrue(error.getMessage().contains("missing mandatory property 'ProductInstanceUri'"));
    } finally { Files.deleteIfExists(file); }
  }

  @Test
  void rejectsDoctypeAndExternalEntity() throws Exception {
    Path file = Files.createTempFile("pdi-model-xxe-", ".xml");
    try {
      Files.write(file, "<!DOCTYPE UANodeSet [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><UANodeSet>&x;</UANodeSet>"
          .getBytes(StandardCharsets.UTF_8));
      assertThrows(Exception.class, () -> OpcUaModelNodeSet.load(file));
    } finally { Files.deleteIfExists(file); }
  }

  @Test
  void requiresTypedNodeIdsAndRejectsDuplicateTargets() throws Exception {
    OpcUaModelNodeSet model = OpcUaModelNodeSet.load("classpath:/models/model-server-example-v1.nodeset2.xml");
    java.util.List<OpcUaModelBinding> bindings = new java.util.ArrayList<>(new OpcUaModelServerMetaBindings().values());
    bindings.add(new OpcUaModelBinding("other", "signal", "v", OpcUaModelNodeSet.MODEL_URI,
        "s=Workplace.1.035/BucketTransport/bucket_transport_id"));
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
        () -> OpcUaModelServerStep.validateBindings(model, bindings));
    assertTrue(error.getMessage().contains("multiple input bindings"));
  }

  private static String resourceText(String resource) throws Exception {
    try (java.io.InputStream input = OpcUaModelNodeSetTest.class.getResourceAsStream(resource)) {
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  /** Reuses the three default bindings without exposing mutable step metadata. */
  private static final class OpcUaModelServerMetaBindings {
    java.util.List<OpcUaModelBinding> values() {
      OpcUaModelServerMeta meta = new OpcUaModelServerMeta(); meta.setDefault(); return meta.getBindings();
    }
  }
}
