package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class NodeIdSpecTest {
  @Test
  void resolvesNumericIdentifierWithNamespaceIndex() {
    assertEquals("ns=2;i=1001", NodeIdSpec.resolve("ns=2;i=1001", "", null).toParseableString());
  }

  @Test
  void resolvesStringIdentifierWithNamespaceIndex() {
    assertEquals("ns=2;s=Pump/Speed", NodeIdSpec.resolve("ns=2;s=Pump/Speed", "", null).toParseableString());
  }
}
