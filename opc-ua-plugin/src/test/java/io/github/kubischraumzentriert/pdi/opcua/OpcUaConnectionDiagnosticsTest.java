package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OpcUaConnectionDiagnosticsTest {
  @Test void certificateUriMismatchExplainsBothCertificateSides() {
    String message = OpcUaConnection.describeConnectionFailure(
        new IllegalStateException("Bad_CertificateUriInvalid: ApplicationDescription URI mismatch"),
        "Browse/Verbindung", "opc.tcp://127.0.0.1:4842/wii/", "Basic256Sha256",
        "SignAndEncrypt", "pdi-write-test", "do-not-display-this", "/tmp/server.der", false);

    assertTrue(message.contains("veröffentlichte Application-URI"));
    assertTrue(message.contains("Clientzertifikat"));
    assertTrue(message.contains("Trust-All überspringt nur die lokale Prüfung"));
    assertFalse(message.contains("do-not-display-this"));
  }
}
