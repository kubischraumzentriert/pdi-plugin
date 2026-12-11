package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.SocketTimeoutException;
import java.net.ConnectException;
import java.util.concurrent.ExecutionException;
import org.eclipse.milo.opcua.stack.core.StatusCodes;
import org.eclipse.milo.opcua.stack.core.UaException;
import org.junit.jupiter.api.Test;

class OpcUaReconnectPolicyTest {
  @Test
  void usesCappedExponentialBackoff() {
    assertEquals(1_000, OpcUaReconnectPolicy.delayForAttempt(1));
    assertEquals(2_000, OpcUaReconnectPolicy.delayForAttempt(2));
    assertEquals(30_000, OpcUaReconnectPolicy.delayForAttempt(10));
    assertThrows(IllegalArgumentException.class,
        () -> OpcUaReconnectPolicy.delayForAttempt(0));
  }

  @Test
  void retriesTransportAndSessionFailuresButNotConfigurationFailures() {
    assertTrue(OpcUaReconnectPolicy.isTransient(new SocketTimeoutException("read timed out")));
    assertTrue(OpcUaReconnectPolicy.isTransient(new UaException(StatusCodes.Bad_CommunicationError)));
    assertTrue(OpcUaReconnectPolicy.isTransient(new UaException(StatusCodes.Bad_SessionClosed)));
    assertTrue(OpcUaReconnectPolicy.isTransient(new ExecutionException(
        new UaException(StatusCodes.Bad_ConnectionClosed, "connection closed"))));
    assertTrue(OpcUaReconnectPolicy.isTransient(new UaException(StatusCodes.Bad_ConnectionRejected,
        "connection refused", new ConnectException("connection refused"))));
    assertFalse(OpcUaReconnectPolicy.isTransient(new UaException(StatusCodes.Bad_IdentityTokenRejected)));
    assertFalse(OpcUaReconnectPolicy.isTransient(new UaException(StatusCodes.Bad_CertificateUntrusted)));
    assertFalse(OpcUaReconnectPolicy.isTransient(new UaException(StatusCodes.Bad_CertificateUriInvalid)));
    assertFalse(OpcUaReconnectPolicy.isTransient(new IllegalArgumentException("invalid NodeId")));
  }
}
