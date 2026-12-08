package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.pentaho.di.core.annotations.Step;

class OpcUaPluginMetadataTest {
  @Test
  void stepDescriptionIdentifiesVersionAndTrustAllLocation() throws IOException {
    Step step = OpcUaReadMeta.class.getAnnotation(Step.class);

    assertTrue(step.description().contains("v0.10.5-SNAPSHOT"));
    assertTrue(step.description().contains("polling"));
    assertTrue(step.description().contains("input rows"));
    assertTrue(step.description().contains("Sicherheit tab"));

    try (InputStream versionResource = OpcUaPluginMetadataTest.class.getResourceAsStream("/version.xml")) {
      assertTrue(versionResource != null, "version.xml must be packaged with the plugin");
      String versionXml = new String(versionResource.readAllBytes(), StandardCharsets.UTF_8);
      assertTrue(versionXml.contains("<version>0.10.5-SNAPSHOT</version>"));
    }
  }

  @Test
  void namespaceUriDefaultsAndEmptyXmlValuesStayEmpty() {
    OpcUaReadMeta meta = new OpcUaReadMeta();
    meta.setDefault();
    assertEquals("", meta.getNamespaceUri());
    assertEquals("", OpcUaReadMeta.namespaceUriOrEmpty(null));
    assertEquals("", OpcUaReadMeta.namespaceUriOrEmpty(""));
    assertEquals("urn:example:controller", OpcUaReadMeta.namespaceUriOrEmpty("urn:example:controller"));
  }

}
