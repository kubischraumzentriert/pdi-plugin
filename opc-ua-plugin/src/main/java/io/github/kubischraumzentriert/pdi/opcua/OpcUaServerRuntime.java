package io.github.kubischraumzentriert.pdi.opcua;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Predicate;
import org.eclipse.milo.opcua.sdk.server.OpcUaServer;
import org.eclipse.milo.opcua.sdk.server.api.config.OpcUaServerConfig;
import org.eclipse.milo.opcua.sdk.server.api.config.OpcUaServerConfigBuilder;
import org.eclipse.milo.opcua.sdk.server.identity.AnonymousIdentityValidator;
import org.eclipse.milo.opcua.sdk.server.identity.UsernameIdentityValidator;
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText;
import org.eclipse.milo.opcua.stack.core.types.structured.BuildInfo;
import org.eclipse.milo.opcua.stack.core.types.structured.UserTokenPolicy;
import org.eclipse.milo.opcua.stack.core.security.SecurityPolicy;
import org.eclipse.milo.opcua.stack.core.security.DefaultCertificateManager;
import org.eclipse.milo.opcua.stack.core.security.DefaultTrustListManager;
import org.eclipse.milo.opcua.stack.core.types.enumerated.MessageSecurityMode;
import org.eclipse.milo.opcua.stack.core.types.enumerated.UserTokenType;
import org.eclipse.milo.opcua.stack.core.transport.TransportProfile;
import org.eclipse.milo.opcua.stack.core.util.SelfSignedCertificateBuilder;
import org.eclipse.milo.opcua.stack.core.util.SelfSignedCertificateGenerator;
import org.eclipse.milo.opcua.stack.server.security.DefaultServerCertificateValidator;
import org.eclipse.milo.opcua.stack.server.EndpointConfiguration;
import org.eclipse.milo.opcua.stack.core.types.builtin.DateTime;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.io.InputStream;
import java.time.Period;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

final class OpcUaServerRuntime {
  private final OpcUaServer server;
  private final OpcUaServerAddressSpace addressSpace;
  private final DefaultTrustListManager trustList;
  private final ScheduledExecutorService diagnosticsRefresher;
  private final OpcUaMachineryTypesNamespace machineryNamespace;
  private final OpcUaDiFunctionalGroupNamespace diNamespace;
  private boolean started;

  private OpcUaServerRuntime(OpcUaServer server, OpcUaServerAddressSpace addressSpace,
      DefaultTrustListManager trustList, boolean diagnosticsEnabled,
      OpcUaMachineryTypesNamespace machineryNamespace, OpcUaDiFunctionalGroupNamespace diNamespace) {
    this.server = server;
    this.addressSpace = addressSpace;
    this.trustList = trustList;
    this.machineryNamespace = machineryNamespace;
    this.diNamespace = diNamespace;
    this.diagnosticsRefresher = diagnosticsEnabled
        ? Executors.newSingleThreadScheduledExecutor(runnable -> {
          Thread thread = new Thread(runnable, "pdi-opcua-server-diagnostics");
          thread.setDaemon(true);
          return thread;
        }) : null;
  }

  static OpcUaServerRuntime start(String bindAddress, String advertisedHost, int port,
      String path, String namespaceUri, List<OpcUaPublishedVariable> variables) throws Exception {
    return start(bindAddress, advertisedHost, port, path, namespaceUri, variables,
        "None", "None", "", "", null);
  }

  static OpcUaServerRuntime start(String bindAddress, String advertisedHost, int port,
      String path, String namespaceUri, List<OpcUaPublishedVariable> variables,
      String policyName, String modeName, String username, String password, Path securityDirectory)
      throws Exception {
    return start(bindAddress, advertisedHost, port, path, namespaceUri, variables,
        policyName, modeName, username, password, false, securityDirectory);
  }

  static OpcUaServerRuntime start(String bindAddress, String advertisedHost, int port,
      String path, String namespaceUri, List<OpcUaPublishedVariable> variables,
      String policyName, String modeName, String username, String password,
      boolean usernameAuthenticationWithoutTransportSecurity, Path securityDirectory)
      throws Exception {
    return start(bindAddress, advertisedHost, port, path, namespaceUri, variables,
        policyName, modeName, username, password, usernameAuthenticationWithoutTransportSecurity,
        securityDirectory, false, java.util.Collections.emptyList());
  }

  static OpcUaServerRuntime start(String bindAddress, String advertisedHost, int port,
      String path, String namespaceUri, List<OpcUaPublishedVariable> variables,
      String policyName, String modeName, String username, String password,
      boolean usernameAuthenticationWithoutTransportSecurity, Path securityDirectory,
      boolean diagnosticsEnabled, List<OpcUaSourceDiagnostic> sourceDiagnostics)
      throws Exception {
    return start(bindAddress, advertisedHost, port, path, namespaceUri, variables,
        policyName, modeName, username, password, usernameAuthenticationWithoutTransportSecurity,
        securityDirectory, diagnosticsEnabled, sourceDiagnostics, null);
  }

  static OpcUaServerRuntime startModel(String bindAddress, String advertisedHost, int port,
      String path, String namespaceUri, String policyName, String modeName, String username,
      String password, boolean usernameAuthenticationWithoutTransportSecurity,
      Path securityDirectory, OpcUaModelNodeSet modelNodeSet) throws Exception {
    return start(bindAddress, advertisedHost, port, path, namespaceUri,
        java.util.Collections.emptyList(), policyName, modeName, username, password,
        usernameAuthenticationWithoutTransportSecurity, securityDirectory, false,
        java.util.Collections.emptyList(), modelNodeSet);
  }

  private static OpcUaServerRuntime start(String bindAddress, String advertisedHost, int port,
      String path, String namespaceUri, List<OpcUaPublishedVariable> variables,
      String policyName, String modeName, String username, String password,
      boolean usernameAuthenticationWithoutTransportSecurity, Path securityDirectory,
      boolean diagnosticsEnabled, List<OpcUaSourceDiagnostic> sourceDiagnostics,
      OpcUaModelNodeSet modelNodeSet) throws Exception {
    SecurityPolicy policy = toPolicy(policyName);
    MessageSecurityMode mode = toMode(modeName);
    boolean noSecurity = policy == SecurityPolicy.None;
    if (noSecurity && mode != MessageSecurityMode.None) {
      throw new IllegalArgumentException("SecurityPolicy None requires Message security mode None.");
    }
    if (!noSecurity && mode == MessageSecurityMode.None) {
      throw new IllegalArgumentException("A secure SecurityPolicy requires Sign or SignAndEncrypt.");
    }
    boolean usernameAuthentication = !noSecurity || usernameAuthenticationWithoutTransportSecurity;
    if (usernameAuthentication && (username == null || username.trim().isEmpty()
        || password == null || password.isEmpty())) {
      throw new IllegalArgumentException("Username/password authentication requires both a username and password.");
    }
    if (usernameAuthentication && password.matches("\\$\\{[A-Za-z0-9_.-]+}")) {
      throw new IllegalArgumentException("The configured OPC UA server password variable is unresolved. "
          + "Provide it to the PDI process environment before starting the transformation.");
    }
    if (policy == SecurityPolicy.Aes256_Sha256_RsaPss) {
      Security.addProvider(new BouncyCastleProvider());
    }

    Path directory = securityDirectory == null ? defaultSecurityDirectory() : securityDirectory;
    ServerIdentity identity = noSecurity ? null : loadOrCreateIdentity(directory, advertisedHost);
    DefaultTrustListManager trustList = noSecurity ? null
        : new DefaultTrustListManager(directory.resolve("trust-list").toFile());
    EndpointConfiguration.Builder endpointBuilder = EndpointConfiguration.newBuilder()
        .setTransportProfile(TransportProfile.TCP_UASC_UABINARY)
        .setBindAddress(bindAddress)
        .setBindPort(port)
        .setHostname(advertisedHost)
        .setPath(path)
        .setSecurityPolicy(policy)
        .setSecurityMode(mode)
        .addTokenPolicies(usernameAuthentication
            ? (noSecurity ? noSecurityUsernameTokenPolicy() : OpcUaServerConfig.USER_TOKEN_POLICY_USERNAME)
            : OpcUaServerConfig.USER_TOKEN_POLICY_ANONYMOUS);
    if (identity != null) endpointBuilder.setCertificate(identity.certificate);
    Set<EndpointConfiguration> endpoints = new java.util.LinkedHashSet<>();
    endpoints.add(endpointBuilder.build());
    if (!noSecurity) {
      String basePath = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
      EndpointConfiguration discoveryEndpoint = EndpointConfiguration.newBuilder()
          .setTransportProfile(TransportProfile.TCP_UASC_UABINARY)
          .setBindAddress(bindAddress)
          .setBindPort(port)
          .setHostname(advertisedHost)
          .setPath(basePath + "/discovery")
          .setSecurityPolicy(SecurityPolicy.None)
          .setSecurityMode(MessageSecurityMode.None)
          .addTokenPolicies(OpcUaServerConfig.USER_TOKEN_POLICY_ANONYMOUS)
          .build();
      endpoints.add(discoveryEndpoint);
    }
    Predicate<UsernameIdentityValidator.AuthenticationChallenge> credentials = challenge ->
        constantTimeEquals(username, challenge.getUsername())
            && constantTimeEquals(password, challenge.getPassword());
    OpcUaServerConfigBuilder configBuilder = OpcUaServerConfig.builder()
        .setApplicationName(LocalizedText.english("PDI OPC UA Server"))
        .setApplicationUri("urn:pentaho:pdi:opcua:server")
        .setProductUri("urn:pentaho:pdi:opcua:server")
        .setBuildInfo(new BuildInfo("urn:pentaho:pdi:opcua:server", "Pentaho",
            "PDI OPC UA Server", "0.10.2-SNAPSHOT", "", DateTime.now()))
        .setEndpoints(endpoints);
    if (identity != null) {
      configBuilder.setCertificateManager(new DefaultCertificateManager(identity.keyPair, identity.certificate));
    }
    if (usernameAuthentication) {
      configBuilder.setIdentityValidator(new UsernameIdentityValidator(false, credentials));
    } else {
      configBuilder.setIdentityValidator(AnonymousIdentityValidator.INSTANCE);
    }
    if (!noSecurity) {
      configBuilder.setTrustListManager(trustList)
          .setCertificateValidator(new DefaultServerCertificateValidator(trustList));
    }
    OpcUaServerConfig config = configBuilder.build();

    OpcUaServer server = new OpcUaServer(config);
    if (modelNodeSet != null) {
      for (String uri : modelNodeSet.getNamespaceUris()) server.getNamespaceTable().addUri(uri);
      server.getNamespaceTable().addUri("http://opcfoundation.org/UA/DI/");
    }
    OpcUaServerAddressSpace addressSpace = new OpcUaServerAddressSpace(server, namespaceUri,
        variables, diagnosticsEnabled, sourceDiagnostics, modelNodeSet);
    server.getAddressSpaceManager().register(addressSpace);
    addressSpace.startup();
    OpcUaDiFunctionalGroupNamespace diNamespace = null;
    OpcUaMachineryTypesNamespace machineryNamespace = null;
    if (modelNodeSet != null) {
      diNamespace = new OpcUaDiFunctionalGroupNamespace(server);
      machineryNamespace = new OpcUaMachineryTypesNamespace(server);
      server.getAddressSpaceManager().register(diNamespace);
      server.getAddressSpaceManager().register(machineryNamespace);
      diNamespace.startup();
      machineryNamespace.startup();
      diNamespace.addMachineryItemSubtype(new org.eclipse.milo.opcua.stack.core.types.builtin.NodeId(
          server.getNamespaceTable().getIndex(OpcUaModelNodeSet.MACHINERY_URI), 1004));
    }
    OpcUaServerRuntime runtime = new OpcUaServerRuntime(server, addressSpace, trustList,
        diagnosticsEnabled, machineryNamespace, diNamespace);
    runtime.started = true;
    try {
      server.startup().get(20, TimeUnit.SECONDS);
      runtime.startDiagnosticsRefresher();
      return runtime;
    } catch (Exception e) {
      runtime.shutdown();
      throw e;
    }
  }

  void update(String nodeId, Object value) {
    addressSpace.update(nodeId, value);
  }

  void updateModelVariable(String namespaceUri, String typedNodeId, Object value) {
    addressSpace.updateModelVariable(namespaceUri, typedNodeId, value);
  }

  void recordInput(String sourceId, java.util.Date receivedAt) {
    addressSpace.recordInput(sourceId, receivedAt);
  }

  void updateSourceState(String sourceId, String state) {
    addressSpace.updateSourceState(sourceId, state);
  }

  private void startDiagnosticsRefresher() {
    if (diagnosticsRefresher != null) {
      diagnosticsRefresher.scheduleWithFixedDelay(
          () -> addressSpace.refreshDiagnostics(System.currentTimeMillis()),
          100, 100, TimeUnit.MILLISECONDS);
    }
  }

  java.util.List<org.eclipse.milo.opcua.stack.core.types.structured.EndpointDescription> endpoints() {
    return server.getEndpointDescriptions();
  }

  static Path defaultSecurityDirectory() {
    String kettleHome = System.getenv("KETTLE_HOME");
    Path home = kettleHome == null || kettleHome.trim().isEmpty()
        ? Paths.get(System.getProperty("user.home"), ".pentaho")
        : Paths.get(kettleHome).toAbsolutePath().normalize();
    return home.resolve("opcua-server");
  }

  static Path certificatePath(Path securityDirectory) {
    return securityDirectory.resolve("server.der");
  }

  private static SecurityPolicy toPolicy(String name) {
    if (name == null || "None".equals(name.trim())) return SecurityPolicy.None;
    switch (name.trim()) {
      case "Basic256Sha256": return SecurityPolicy.Basic256Sha256;
      case "Aes128_Sha256_RsaOaep": return SecurityPolicy.Aes128_Sha256_RsaOaep;
      case "Aes256_Sha256_RsaPss": return SecurityPolicy.Aes256_Sha256_RsaPss;
      default: throw new IllegalArgumentException("Unsupported server SecurityPolicy '" + name + "'.");
    }
  }

  private static MessageSecurityMode toMode(String name) {
    if ("Sign".equals(name)) return MessageSecurityMode.Sign;
    if ("SignAndEncrypt".equals(name)) return MessageSecurityMode.SignAndEncrypt;
    if (name == null || "None".equals(name)) return MessageSecurityMode.None;
    throw new IllegalArgumentException("Unsupported server Message security mode '" + name + "'.");
  }

  private static boolean constantTimeEquals(String expected, String actual) {
    if (expected == null || actual == null) return false;
    return java.security.MessageDigest.isEqual(expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
        actual.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  private static UserTokenPolicy noSecurityUsernameTokenPolicy() {
    return UserTokenPolicy.builder()
        .policyId("pdi-username-no-security")
        .tokenType(UserTokenType.UserName)
        .securityPolicyUri(SecurityPolicy.None.getUri())
        .build();
  }

  private static synchronized ServerIdentity loadOrCreateIdentity(Path directory, String advertisedHost)
      throws Exception {
    Path certificatePath = certificatePath(directory);
    Path keyPath = directory.resolve("server.pk8");
    Files.createDirectories(directory);
    setPrivatePermissions(directory);
    if (Files.exists(certificatePath) != Files.exists(keyPath)) {
      throw new IllegalStateException("OPC UA server identity is incomplete in " + directory
          + ". Keep both server.der and server.pk8 together or remove both to regenerate.");
    }
    if (Files.isRegularFile(certificatePath)) {
      X509Certificate certificate;
      try (InputStream input = Files.newInputStream(certificatePath)) {
        certificate = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
      }
      KeyPair keyPair = new KeyPair(certificate.getPublicKey(),
          KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(keyPath))));
      setPrivatePermissions(keyPath);
      certificate.checkValidity();
      if (!hasRequiredSubjectAlternativeNames(certificate, advertisedHost)) {
        throw new IllegalStateException("The persisted OPC UA server certificate does not match the configured "
            + "Application URI or advertised host. Configure a new security directory to rotate the identity.");
      }
      return new ServerIdentity(certificate, keyPair);
    }
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    KeyPair keyPair = generator.generateKeyPair();
    SelfSignedCertificateBuilder builder = new SelfSignedCertificateBuilder(keyPair,
        new SelfSignedCertificateGenerator())
        .setCommonName("PDI OPC UA Server")
        .setOrganization("Pentaho Data Integration")
        .setApplicationUri("urn:pentaho:pdi:opcua:server")
        .setValidityPeriod(Period.ofYears(10));
    if (isIpAddress(advertisedHost)) builder.addIpAddress(advertisedHost);
    else builder.addDnsName(advertisedHost);
    if (!"localhost".equalsIgnoreCase(advertisedHost)) builder.addDnsName("localhost");
    if (!"127.0.0.1".equals(advertisedHost)) builder.addIpAddress("127.0.0.1");
    X509Certificate certificate = builder.build();
    Files.write(certificatePath, certificate.getEncoded());
    Files.write(keyPath, keyPair.getPrivate().getEncoded());
    setPrivatePermissions(keyPath);
    return new ServerIdentity(certificate, keyPair);
  }

  private static boolean isIpAddress(String host) {
    return host.matches("[0-9.]+") || host.contains(":");
  }

  private static boolean hasRequiredSubjectAlternativeNames(X509Certificate certificate, String host)
      throws Exception {
    boolean hasApplicationUri = false;
    boolean hasHost = false;
    for (List<?> subjectAlternativeName : certificate.getSubjectAlternativeNames()) {
      if (subjectAlternativeName.size() < 2) continue;
      Object kind = subjectAlternativeName.get(0);
      Object value = subjectAlternativeName.get(1);
      if (!(kind instanceof Integer) || !(value instanceof String)) continue;
      if ((Integer) kind == 6 && "urn:pentaho:pdi:opcua:server".equals(value)) {
        hasApplicationUri = true;
      }
      if (isIpAddress(host) && (Integer) kind == 7 && host.equals(value)) hasHost = true;
      if (!isIpAddress(host) && (Integer) kind == 2 && host.equalsIgnoreCase((String) value)) hasHost = true;
    }
    return hasApplicationUri && hasHost;
  }

  private static void setPrivatePermissions(Path path) {
    try {
      Set<PosixFilePermission> permissions = EnumSet.of(PosixFilePermission.OWNER_READ,
          PosixFilePermission.OWNER_WRITE);
      if (Files.isDirectory(path)) permissions.add(PosixFilePermission.OWNER_EXECUTE);
      Files.setPosixFilePermissions(path, permissions);
    } catch (UnsupportedOperationException | java.io.IOException e) {
      boolean directory = Files.isDirectory(path);
      path.toFile().setReadable(false, false);
      path.toFile().setWritable(false, false);
      path.toFile().setExecutable(false, false);
      path.toFile().setReadable(true, true);
      path.toFile().setWritable(true, true);
      if (directory) path.toFile().setExecutable(true, true);
    }
  }

  private static final class ServerIdentity {
    private final X509Certificate certificate;
    private final KeyPair keyPair;
    private ServerIdentity(X509Certificate certificate, KeyPair keyPair) {
      this.certificate = certificate;
      this.keyPair = keyPair;
    }
  }

  synchronized void shutdown() {
    if (diagnosticsRefresher != null) diagnosticsRefresher.shutdownNow();
    if (machineryNamespace != null) machineryNamespace.shutdown();
    if (diNamespace != null) diNamespace.shutdown();
    if (started) {
      started = false;
      try {
        addressSpace.shutdown();
        server.shutdown().get(10, TimeUnit.SECONDS);
      } catch (Exception ignored) {
        // The transformation is already stopping; shutdown must not mask its original failure.
      }
      if (trustList != null) {
        try { trustList.close(); } catch (Exception ignored) { }
      }
    }
  }
}
