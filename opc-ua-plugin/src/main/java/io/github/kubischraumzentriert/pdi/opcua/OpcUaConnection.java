package io.github.kubischraumzentriert.pdi.opcua;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Period;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.sdk.client.api.identity.AnonymousProvider;
import org.eclipse.milo.opcua.sdk.client.api.identity.IdentityProvider;
import org.eclipse.milo.opcua.sdk.client.api.identity.UsernameProvider;
import org.eclipse.milo.opcua.stack.client.security.ClientCertificateValidator;
import org.eclipse.milo.opcua.stack.client.security.DefaultClientCertificateValidator;
import org.eclipse.milo.opcua.stack.core.security.DefaultTrustListManager;
import org.eclipse.milo.opcua.stack.core.security.SecurityPolicy;
import org.eclipse.milo.opcua.stack.core.util.SelfSignedCertificateBuilder;
import org.eclipse.milo.opcua.stack.core.util.SelfSignedCertificateGenerator;
import org.eclipse.milo.opcua.stack.core.types.structured.EndpointDescription;
import org.eclipse.milo.opcua.stack.core.types.enumerated.MessageSecurityMode;

/** A Milo connection with an explicit endpoint policy and trusted server certificate. */
final class OpcUaConnection implements AutoCloseable {
  private final OpcUaClient client;
  private final DefaultTrustListManager trustListManager;

  private OpcUaConnection(OpcUaClient client, DefaultTrustListManager trustListManager) {
    this.client = client;
    this.trustListManager = trustListManager;
  }

  static OpcUaConnection create(String endpointUrl, String securityPolicyName,
      String securityModeName, String username, String password, String serverCertificatePath)
      throws Exception {
    SecurityPolicy policy = toPolicy(securityPolicyName);
    MessageSecurityMode mode = toMode(securityModeName);
    if (policy == SecurityPolicy.None && mode != MessageSecurityMode.None) {
      throw new IllegalArgumentException("SecurityPolicy None requires SecurityMode None");
    }
    if (policy != SecurityPolicy.None && mode == MessageSecurityMode.None) {
      throw new IllegalArgumentException("A secure SecurityPolicy requires Sign or SignAndEncrypt");
    }
    if (policy == SecurityPolicy.None && username != null && !username.trim().isEmpty()) {
      throw new IllegalArgumentException("Username/password cannot be sent over a NoSecurity endpoint");
    }

    if (policy == SecurityPolicy.Aes256_Sha256_RsaPss) {
      Security.addProvider(new BouncyCastleProvider());
    }

    DefaultTrustListManager trustList = null;
    try {
      X509Certificate clientCertificate = null;
      KeyPair clientKeyPair = null;
      ClientCertificateValidator certificateValidator = null;
      if (policy != SecurityPolicy.None) {
        if (serverCertificatePath == null || serverCertificatePath.trim().isEmpty()) {
          throw new IllegalArgumentException("Select the trusted server certificate for a secure endpoint");
        }
        X509Certificate serverCertificate = loadCertificate(Paths.get(serverCertificatePath));
        Path baseDir = getKettleHome().resolve("opcua-security");
        Files.createDirectories(baseDir);
        trustList = new DefaultTrustListManager(baseDir.resolve("trust-list").toFile());
        trustList.addTrustedCertificate(serverCertificate);
        certificateValidator = new DefaultClientCertificateValidator(trustList);
        ClientIdentity identity = loadOrCreateClientIdentity(baseDir.resolve("client-identity"));
        clientCertificate = identity.certificate;
        clientKeyPair = identity.keyPair;
      }

      final ClientCertificateValidator validator = certificateValidator;
      final X509Certificate cert = clientCertificate;
      final KeyPair keyPair = clientKeyPair;
      final IdentityProvider identityProvider = username == null || username.trim().isEmpty()
          ? new AnonymousProvider()
          : new UsernameProvider(username, password == null ? "" : password, validator);

      OpcUaClient client = OpcUaClient.create(endpointUrl,
          endpoints -> chooseEndpoint(endpoints, policy, mode), builder -> {
            builder.setIdentityProvider(identityProvider);
            if (validator != null) {
              builder.setCertificateValidator(validator);
              builder.setCertificate(cert);
              builder.setKeyPair(keyPair);
            }
            return builder.build();
          });
      return new OpcUaConnection(client, trustList);
    } catch (Exception e) {
      if (trustList != null) {
        try { trustList.close(); } catch (Exception ignored) { }
      }
      throw e;
    }
  }

  OpcUaClient getClient() {
    return client;
  }

  @Override public void close() {
    try { client.disconnect().get(5, TimeUnit.SECONDS); }
    catch (Exception ignored) { }
    if (trustListManager != null) {
      try { trustListManager.close(); } catch (Exception ignored) { }
    }
  }

  private static java.util.Optional<EndpointDescription> chooseEndpoint(
      List<EndpointDescription> endpoints, SecurityPolicy policy, MessageSecurityMode mode) {
    return endpoints.stream()
        .filter(endpoint -> policy.getUri().equals(endpoint.getSecurityPolicyUri()))
        .filter(endpoint -> endpoint.getSecurityMode() == mode)
        .findFirst();
  }

  private static SecurityPolicy toPolicy(String name) {
    if (name == null || name.trim().isEmpty()) return SecurityPolicy.None;
    switch (name.trim()) {
      case "None": return SecurityPolicy.None;
      case "Basic256Sha256": return SecurityPolicy.Basic256Sha256;
      case "Aes128_Sha256_RsaOaep": return SecurityPolicy.Aes128_Sha256_RsaOaep;
      case "Aes256_Sha256_RsaPss": return SecurityPolicy.Aes256_Sha256_RsaPss;
      default: throw new IllegalArgumentException("Unsupported OPC UA security policy: " + name);
    }
  }

  private static MessageSecurityMode toMode(String name) {
    if (name == null || name.trim().isEmpty()) return MessageSecurityMode.None;
    switch (name.trim()) {
      case "None": return MessageSecurityMode.None;
      case "Sign": return MessageSecurityMode.Sign;
      case "SignAndEncrypt": return MessageSecurityMode.SignAndEncrypt;
      default: throw new IllegalArgumentException("Unsupported OPC UA security mode: " + name);
    }
  }

  private static Path getKettleHome() {
    String kettleHome = System.getenv("KETTLE_HOME");
    if (kettleHome == null || kettleHome.trim().isEmpty()) {
      return Paths.get(System.getProperty("user.home"), ".pentaho");
    }
    return Paths.get(kettleHome).toAbsolutePath().normalize();
  }

  private static X509Certificate loadCertificate(Path path) throws Exception {
    try (InputStream input = Files.newInputStream(path)) {
      return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
    }
  }

  private static ClientIdentity loadOrCreateClientIdentity(Path directory) throws Exception {
    Files.createDirectories(directory);
    Path certificatePath = directory.resolve("client.der");
    Path privateKeyPath = directory.resolve("client.pk8");
    if (Files.isRegularFile(certificatePath) && Files.isRegularFile(privateKeyPath)) {
      X509Certificate certificate = loadCertificate(certificatePath);
      KeyPair keyPair = new KeyPair(certificate.getPublicKey(),
          KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(privateKeyPath))));
      return new ClientIdentity(certificate, keyPair);
    }

    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    KeyPair keyPair = generator.generateKeyPair();
    X509Certificate certificate = new SelfSignedCertificateBuilder(keyPair,
        new SelfSignedCertificateGenerator())
        .setCommonName("PDI OPC UA Client")
        .setOrganization("Pentaho Data Integration")
        .setApplicationUri("urn:pentaho:pdi:opcua:client")
        .setValidityPeriod(Period.ofYears(10))
        .addDnsName("localhost")
        .addIpAddress("127.0.0.1")
        .build();
    Files.write(certificatePath, certificate.getEncoded());
    Files.write(privateKeyPath, keyPair.getPrivate().getEncoded());
    setPrivatePermissions(privateKeyPath);
    return new ClientIdentity(certificate, keyPair);
  }

  private static void setPrivatePermissions(Path path) {
    try {
      Set<PosixFilePermission> permissions = EnumSet.of(
          PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
      Files.setPosixFilePermissions(path, permissions);
    } catch (UnsupportedOperationException | java.io.IOException ignored) {
      path.toFile().setReadable(false, false);
      path.toFile().setWritable(false, false);
      path.toFile().setReadable(true, true);
      path.toFile().setWritable(true, true);
    }
  }

  private static final class ClientIdentity {
    private final X509Certificate certificate;
    private final KeyPair keyPair;

    private ClientIdentity(X509Certificate certificate, KeyPair keyPair) {
      this.certificate = certificate;
      this.keyPair = keyPair;
    }
  }
}
