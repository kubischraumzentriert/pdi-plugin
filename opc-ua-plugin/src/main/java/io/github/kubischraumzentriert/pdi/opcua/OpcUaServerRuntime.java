package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.sdk.server.OpcUaServer;
import org.eclipse.milo.opcua.sdk.server.api.config.OpcUaServerConfig;
import org.eclipse.milo.opcua.sdk.server.identity.AnonymousIdentityValidator;
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText;
import org.eclipse.milo.opcua.stack.core.types.structured.BuildInfo;
import org.eclipse.milo.opcua.stack.core.security.SecurityPolicy;
import org.eclipse.milo.opcua.stack.core.types.enumerated.MessageSecurityMode;
import org.eclipse.milo.opcua.stack.core.transport.TransportProfile;
import org.eclipse.milo.opcua.stack.server.EndpointConfiguration;
import org.eclipse.milo.opcua.stack.core.types.builtin.DateTime;

final class OpcUaServerRuntime {
  private final OpcUaServer server;
  private final OpcUaServerAddressSpace addressSpace;
  private boolean started;

  private OpcUaServerRuntime(OpcUaServer server, OpcUaServerAddressSpace addressSpace) {
    this.server = server;
    this.addressSpace = addressSpace;
  }

  static OpcUaServerRuntime start(String bindAddress, String advertisedHost, int port,
      String path, String namespaceUri, List<OpcUaPublishedVariable> variables) throws Exception {
    EndpointConfiguration endpoint = EndpointConfiguration.newBuilder()
        .setTransportProfile(TransportProfile.TCP_UASC_UABINARY)
        .setBindAddress(bindAddress)
        .setBindPort(port)
        .setHostname(advertisedHost)
        .setPath(path)
        .setSecurityPolicy(SecurityPolicy.None)
        .setSecurityMode(MessageSecurityMode.None)
        .addTokenPolicies(OpcUaServerConfig.USER_TOKEN_POLICY_ANONYMOUS)
        .build();
    OpcUaServerConfig config = OpcUaServerConfig.builder()
        .setApplicationName(LocalizedText.english("PDI OPC UA Server"))
        .setApplicationUri("urn:pentaho:pdi:opcua:server")
        .setProductUri("urn:pentaho:pdi:opcua:server")
        .setBuildInfo(new BuildInfo("urn:pentaho:pdi:opcua:server", "Pentaho",
            "PDI OPC UA Server", "0.9.2-SNAPSHOT", "", DateTime.now()))
        .setEndpoints(Collections.singleton(endpoint))
        .setIdentityValidator(AnonymousIdentityValidator.INSTANCE)
        .build();

    OpcUaServer server = new OpcUaServer(config);
    OpcUaServerAddressSpace addressSpace = new OpcUaServerAddressSpace(server, namespaceUri, variables);
    server.getAddressSpaceManager().register(addressSpace);
    addressSpace.startup();
    OpcUaServerRuntime runtime = new OpcUaServerRuntime(server, addressSpace);
    runtime.started = true;
    try {
      server.startup().get(20, TimeUnit.SECONDS);
      return runtime;
    } catch (Exception e) {
      runtime.shutdown();
      throw e;
    }
  }

  void update(String nodeId, Object value) {
    addressSpace.update(nodeId, value);
  }

  synchronized void shutdown() {
    if (started) {
      started = false;
      try {
        addressSpace.shutdown();
        server.shutdown().get(10, TimeUnit.SECONDS);
      } catch (Exception ignored) {
        // The transformation is already stopping; shutdown must not mask its original failure.
      }
    }
  }
}
