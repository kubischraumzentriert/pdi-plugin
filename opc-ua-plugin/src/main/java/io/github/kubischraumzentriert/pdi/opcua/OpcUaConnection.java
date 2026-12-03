package io.github.kubischraumzentriert.pdi.opcua;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.net.URI;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Period;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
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
  private static final String CLIENT_APPLICATION_URI = "urn:pentaho:pdi:opcua:client";
  private final OpcUaClient client;
  private final DefaultTrustListManager trustListManager;
  private final AtomicReference<String> endpointResolutionInfo;

  private OpcUaConnection(OpcUaClient client, DefaultTrustListManager trustListManager,
      AtomicReference<String> endpointResolutionInfo) {
    this.client = client;
    this.trustListManager = trustListManager;
    this.endpointResolutionInfo = endpointResolutionInfo;
  }

  static OpcUaConnection create(String endpointUrl, String securityPolicyName,
      String securityModeName, String username, String password, String serverCertificatePath)
      throws Exception {
    return create(endpointUrl, securityPolicyName, securityModeName, username, password,
        serverCertificatePath, false);
  }

  static OpcUaConnection create(String endpointUrl, String securityPolicyName,
      String securityModeName, String username, String password, String serverCertificatePath,
      boolean acceptAnyServerCertificate) throws Exception {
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
    boolean trustAnyCertificate = acceptAnyServerCertificate && policy != SecurityPolicy.None;

    if (policy == SecurityPolicy.Aes256_Sha256_RsaPss) {
      Security.addProvider(new BouncyCastleProvider());
    }

    DefaultTrustListManager trustList = null;
    try {
      X509Certificate clientCertificate = null;
      KeyPair clientKeyPair = null;
      ClientCertificateValidator certificateValidator = null;
      if (policy != SecurityPolicy.None) {
        if (trustAnyCertificate) {
          // Explicit test-only setting; callers must make the risk visible to the user.
          certificateValidator = new ClientCertificateValidator() {
            @Override public void validateCertificateChain(List<X509Certificate> certificateChain) { }

            @Override public void validateCertificateChain(List<X509Certificate> certificateChain,
                String applicationUri, String... hostNames) { }
          };
        } else {
          if (serverCertificatePath == null || serverCertificatePath.trim().isEmpty()) {
            throw new IllegalArgumentException("Select the trusted server certificate for a secure endpoint");
          }
          X509Certificate serverCertificate = loadCertificate(Paths.get(serverCertificatePath));
          Path baseDir = getKettleHome().resolve("opcua-security");
          Files.createDirectories(baseDir);
          trustList = new DefaultTrustListManager(baseDir.resolve("trust-list").toFile());
          trustList.addTrustedCertificate(serverCertificate);
          certificateValidator = new DefaultClientCertificateValidator(trustList);
        }
        Path baseDir = getKettleHome().resolve("opcua-security");
        Files.createDirectories(baseDir);
        ClientIdentity identity = loadOrCreateClientIdentity(baseDir.resolve("client-identity"));
        clientCertificate = identity.certificate;
        clientKeyPair = identity.keyPair;
      }

      final ClientCertificateValidator validator = certificateValidator;
      final X509Certificate cert = clientCertificate;
      final KeyPair keyPair = clientKeyPair;
      final AtomicReference<String> endpointInfo = new AtomicReference<>();
      final IdentityProvider identityProvider = username == null || username.trim().isEmpty()
          ? new AnonymousProvider()
          : new UsernameProvider(username, password == null ? "" : password, validator);

      OpcUaClient client = OpcUaClient.create(endpointUrl,
          endpoints -> chooseEndpoint(endpoints, policy, mode, endpointUrl, endpointInfo), builder -> {
            builder.setApplicationUri(CLIENT_APPLICATION_URI);
            builder.setIdentityProvider(identityProvider);
            if (validator != null) {
              builder.setCertificateValidator(validator);
              builder.setCertificate(cert);
              builder.setKeyPair(keyPair);
            }
            return builder.build();
          });
      return new OpcUaConnection(client, trustList, endpointInfo);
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

  String getEndpointResolutionInfo() {
    return endpointResolutionInfo.get();
  }

  @Override public void close() {
    try { client.disconnect().get(5, TimeUnit.SECONDS); }
    catch (Exception ignored) { }
    if (trustListManager != null) {
      try { trustListManager.close(); } catch (Exception ignored) { }
    }
  }

  private static java.util.Optional<EndpointDescription> chooseEndpoint(
      List<EndpointDescription> endpoints, SecurityPolicy policy, MessageSecurityMode mode,
      String configuredEndpointUrl, AtomicReference<String> endpointResolutionInfo) {
    java.util.Optional<EndpointDescription> selected = endpoints.stream()
        .filter(endpoint -> policy.getUri().equals(endpoint.getSecurityPolicyUri()))
        .filter(endpoint -> endpoint.getSecurityMode() == mode)
        .findFirst();
    if (selected.isPresent()) {
      EndpointDescription endpoint = selected.get();
      String transportEndpointUrl = selectClientTransportEndpointUrl(
          configuredEndpointUrl, endpoint.getEndpointUrl());
      if (!transportEndpointUrl.equals(endpoint.getEndpointUrl())) {
        // OPC UA servers sometimes announce an internal DNS name even when discovery was reached
        // by IP. Keep the selected endpoint's security metadata, but use the reachable URL that
        // the user configured for the transport connection.
        endpointResolutionInfo.set("Server announced endpoint: " + endpoint.getEndpointUrl()
            + "\nClient transport endpoint after IP correction: " + configuredEndpointUrl);
        return java.util.Optional.of(endpoint.toBuilder().endpointUrl(transportEndpointUrl).build());
      }
      endpointResolutionInfo.set("Server announced endpoint: " + endpoint.getEndpointUrl()
          + "\nClient transport endpoint: " + endpoint.getEndpointUrl());
      return selected;
    }

    String offered = endpoints.stream()
        .map(endpoint -> endpoint.getEndpointUrl()
            + " [policy=" + endpoint.getSecurityPolicyUri()
            + ", mode=" + endpoint.getSecurityMode()
            + ", userTokens=" + java.util.Arrays.toString(endpoint.getUserIdentityTokens()) + "]")
        .collect(java.util.stream.Collectors.joining("; "));
    throw new IllegalStateException("No server endpoint matches requested policy " + policy
        + " and mode " + mode + ". Endpoints offered by the server: "
        + (offered.isEmpty() ? "<none>" : offered));
  }

  static String selectClientTransportEndpointUrl(String configuredEndpointUrl,
      String advertisedEndpointUrl) {
    if (configuredEndpointUsesIp(configuredEndpointUrl)
        && hasDifferentHost(configuredEndpointUrl, advertisedEndpointUrl)) {
      return configuredEndpointUrl;
    }
    return advertisedEndpointUrl;
  }

  private static boolean configuredEndpointUsesIp(String endpointUrl) {
    try {
      String host = endpointHost(endpointUrl);
      if (host == null) return false;
      if (host.indexOf(':') >= 0) return host.matches("[0-9a-fA-F:.%]+") && host.indexOf(':') >= 0;
      String[] octets = host.split("\\.");
      if (octets.length != 4) return false;
      for (String octet : octets) {
        if (octet.isEmpty() || !octet.matches("\\d{1,3}") || Integer.parseInt(octet) > 255) return false;
      }
      return true;
    } catch (RuntimeException e) {
      return false;
    }
  }

  private static boolean hasDifferentHost(String configuredEndpointUrl, String advertisedEndpointUrl) {
    try {
      String configuredHost = endpointHost(configuredEndpointUrl);
      String advertisedHost = endpointHost(advertisedEndpointUrl);
      return configuredHost != null && advertisedHost != null
          && !configuredHost.equalsIgnoreCase(advertisedHost);
    } catch (RuntimeException e) {
      return false;
    }
  }

  private static String endpointHost(String endpointUrl) {
    URI uri = URI.create(endpointUrl);
    String authority = uri.getRawAuthority();
    if (authority == null || authority.isEmpty()) return null;
    int userInfoEnd = authority.lastIndexOf('@');
    if (userInfoEnd >= 0) authority = authority.substring(userInfoEnd + 1);
    if (authority.startsWith("[")) {
      int closingBracket = authority.indexOf(']');
      return closingBracket > 1 ? authority.substring(1, closingBracket) : null;
    }
    int firstColon = authority.indexOf(':');
    int lastColon = authority.lastIndexOf(':');
    if (firstColon >= 0 && firstColon == lastColon) return authority.substring(0, firstColon);
    return authority;
  }

  static String describeFailure(Throwable error) {
    return describeFailure(error, new String[0]);
  }

  static String describeConnectionFailure(Throwable error, String operation, String endpointUrl,
      String policyName, String modeName, String username, String password,
      String serverCertificatePath, boolean trustAllServerCertificates) {
    return describeConnectionFailure(error, operation, endpointUrl, policyName, modeName,
        username, password, serverCertificatePath, trustAllServerCertificates, null);
  }

  static String describeConnectionFailure(Throwable error, String operation, String endpointUrl,
      String policyName, String modeName, String username, String password,
      String serverCertificatePath, boolean trustAllServerCertificates, OpcUaConnection connection) {
    String causeDetails = describeFailure(error, username, password);
    StringBuilder details = new StringBuilder();
    details.append("OPC-UA ").append(operation).append(" fehlgeschlagen.")
        .append("\nEndpoint: ").append(redact(endpointUrl, username, password))
        .append("\nSecurity policy: ").append(displayValue(policyName))
        .append("\nMessage security mode: ").append(displayValue(modeName))
        .append("\nAnmeldung: ").append(username == null || username.trim().isEmpty() ? "Anonymous" : "Username")
        .append("\nServerzertifikat: ");
    if ("None".equalsIgnoreCase(policyName == null ? "" : policyName.trim())) {
      details.append("bei Policy None nicht verwendet");
    } else if (trustAllServerCertificates) {
      details.append("Trust-All aktiviert (Prüfung übersprungen)");
    } else if (serverCertificatePath != null && !serverCertificatePath.trim().isEmpty()) {
      details.append("Zertifikat ausgewählt");
    } else {
      details.append("kein Zertifikat ausgewählt");
    }
    details.append("\n\nNächster Prüfschritt: ").append(connectionHint(error))
        .append("\n\nEndpoint-Auflösung:\n");
    String endpointInfo = connection == null ? null : connection.getEndpointResolutionInfo();
    details.append(endpointInfo == null ? "Serverantwort wurde noch nicht ausgewertet."
        : redact(endpointInfo, username, password));
    details.append("\n\nUrsachenkette:\n").append(causeDetails);
    return details.toString();
  }

  static String describeFailure(Throwable error, String... secrets) {
    StringBuilder details = new StringBuilder();
    Throwable cause = error;
    Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
    int depth = 0;
    while (cause != null && depth < 16 && seen.add(cause)) {
      if (details.length() > 0) details.append("\nCaused by: ");
      details.append(cause.getClass().getName());
      String message = cause.getMessage();
      if (message != null && !message.trim().isEmpty()) details.append(": ").append(redact(message, secrets));
      cause = cause.getCause();
      depth++;
    }
    if (cause != null) details.append("\nCaused by: <weitere Ursachen ausgelassen>");
    return details.toString();
  }

  private static String connectionHint(Throwable error) {
    String causeText = describeFailure(error).toLowerCase(Locale.ROOT);
    if (containsAny(causeText, "bad_certificateuriinvalid",
        "applicationdescription does not match the uri in the certificate",
        "application description does not match the uri in the certificate")) {
      return "ApplicationDescription.applicationUri und URI-SAN des präsentierten OPC-UA-"
          + "Anwendungszertifikats müssen übereinstimmen. Prüfen Sie beide Seiten getrennt: "
          + "Beim PDI-Client muss die Application-URI " + CLIENT_APPLICATION_URI
          + " im Clientzertifikat stehen; beim Server muss dessen veröffentlichte Application-URI "
          + "zum ausgewählten Serverzertifikat passen. Trust-All überspringt nur die lokale Prüfung "
          + "des Serverzertifikats und behebt keine URI-Abweichung oder ein vom Server abgelehntes Clientzertifikat.";
    }
    if (containsAny(causeText, "unknownhostexception", "unknown host", "name or service not known")) {
      return "Wenn im Fehler ein Hostname statt der eingetragenen IP steht, die darunter angezeigte"
          + " Endpoint-Auflösung vergleichen: Der konfigurierte IP-Endpoint sollte auch als Client-"
          + "Transport-Endpoint erscheinen. Falls dort weiterhin der Server-Hostname steht, wurde"
          + " die IP-Korrektur nicht angewendet. Andernfalls die angezeigte Ursache mit dem"
          + " konfigurierten Host/IP und der Erreichbarkeit vom PDI-Rechner vergleichen.";
    }
    if (containsAny(causeText, "connectexception", "connection refused", "actively refused", "no route to host", "network is unreachable")) {
      return "Netzwerkverbindung prüfen: Endpoint-Host und Port, laufenden OPC-UA-Server, Firewall/VPN"
          + " sowie Erreichbarkeit des TCP-Ports direkt vom PDI-Rechner.";
    }
    if (causeText.contains("timeout") || causeText.contains("timed out")) {
      return "Zeitüberschreitung: Endpoint-Host/Port und Netzwerkroute vom PDI-Rechner prüfen;"
          + " anschließend Server- und Firewall-Logs zum selben Zeitpunkt vergleichen.";
    }
    if (containsAny(causeText, "no server endpoint matches requested policy", "bad_securitypolicyrejected",
        "bad_securitymoderejected", "bad_securitymodeinsufficient", "security policy", "security mode")) {
      return "Security policy und Message security mode müssen exakt zu einem Server-Endpoint passen."
          + " Bei einer Endpoint-Auflistung in der Ursachenkette die dort angebotenen Werte vergleichen.";
    }
    if (containsAny(causeText, "bad_identitytokenrejected", "bad_identitytokeninvalid", "bad_useraccessdenied",
        "authentication", "username", "password", "user identity token")) {
      return "Anmeldemethode und Zugangsdaten prüfen. Username/Passwort funktionieren nur, wenn der"
          + " Server diesen Token-Typ für den gewählten sicheren Endpoint anbietet.";
    }
    if (containsAny(causeText, "certificate", "bad_certificate", "x509", "trust list", "trustlist")) {
      return "Zertifikatsfehler: Serverzertifikat, Gültigkeit und Trust-Konfiguration prüfen."
          + " Trust-All übergeht nur die Serverzertifikatsprüfung und behebt keine Policy-, Netzwerk- oder Loginfehler.";
    }
    if (containsAny(causeText, "bad_securitychecksfailed", "securitychecksfailed")) {
      return "Der Server oder Client hat den sicheren Kanal abgelehnt. Serverlog, Clientzertifikat,"
          + " Security policy und Message security mode zum selben Zeitpunkt vergleichen.";
    }
    return "Die Ursachenkette unten enthält Java-/Milo-Fehlerklasse und Meldung. Endpoint, Security-Einstellungen"
        + " und Serverlog zum selben Zeitpunkt vergleichen; Zugangsdaten werden nicht ausgegeben.";
  }

  private static boolean containsAny(String text, String... fragments) {
    for (String fragment : fragments) if (text.contains(fragment)) return true;
    return false;
  }

  private static String displayValue(String value) {
    return value == null || value.trim().isEmpty() ? "<leer>" : value.trim();
  }

  private static String redact(String value, String... secrets) {
    if (value == null) return "";
    String redacted = value;
    if (secrets != null) {
      for (String secret : secrets) {
        if (secret != null && !secret.isEmpty()) redacted = redacted.replace(secret, "<redacted>");
      }
    }
    return redacted;
  }

  private static SecurityPolicy toPolicy(String name) {
    if (name == null || name.trim().isEmpty()) return SecurityPolicy.None;
    switch (name.trim()) {
      case "None": return SecurityPolicy.None;
      case "Basic128Rsa15": return SecurityPolicy.Basic128Rsa15;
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
        .setApplicationUri(CLIENT_APPLICATION_URI)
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
