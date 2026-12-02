package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class OpcUaEndpointSelectionTest {
  @Test void configuredIpv4ReplacesAdvertisedHostnameContainingUnderscores() {
    String configured = "opc.tcp://192.0.2.148:4840";
    String advertised = "opc.tcp://server_pc_name:4840";

    assertEquals(configured,
        OpcUaConnection.selectClientTransportEndpointUrl(configured, advertised));
  }

  @Test void configuredIpv6ReplacesDifferentAdvertisedHostname() {
    String configured = "opc.tcp://[2001:db8::148]:4840";
    String advertised = "opc.tcp://server_pc_name:4840";

    assertEquals(configured,
        OpcUaConnection.selectClientTransportEndpointUrl(configured, advertised));
  }

  @Test void configuredHostnameKeepsServerAdvertisedEndpoint() {
    String configured = "opc.tcp://pdi-client:4840";
    String advertised = "opc.tcp://server_pc_name:4840";

    assertEquals(advertised,
        OpcUaConnection.selectClientTransportEndpointUrl(configured, advertised));
  }
}
