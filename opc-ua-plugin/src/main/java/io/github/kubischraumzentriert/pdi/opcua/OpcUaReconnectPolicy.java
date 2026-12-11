package io.github.kubischraumzentriert.pdi.opcua;

import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.channels.ClosedChannelException;
import java.util.concurrent.TimeoutException;
import org.eclipse.milo.opcua.stack.core.StatusCodes;
import org.eclipse.milo.opcua.stack.core.UaException;

/** Retry classification and capped exponential backoff for transport interruptions. */
final class OpcUaReconnectPolicy {
  static final long INITIAL_DELAY_MS = 1_000;
  static final long MAX_DELAY_MS = 30_000;

  private OpcUaReconnectPolicy() { }

  static long delayForAttempt(int attempt) {
    if (attempt < 1) throw new IllegalArgumentException("Attempt must be at least one");
    long delay = INITIAL_DELAY_MS;
    for (int i = 1; i < attempt && delay < MAX_DELAY_MS; i++) {
      delay = Math.min(delay * 2, MAX_DELAY_MS);
    }
    return delay;
  }

  static boolean isTransient(Throwable error) {
    if (error == null) return false;
    if (hasTransientCause(error)) return true;
    return UaException.extractStatusCode(error)
        .map(status -> isTransientStatus(status.getValue()))
        .orElse(false);
  }

  private static boolean hasTransientCause(Throwable error) {
    for (Throwable cause = error; cause != null && cause.getCause() != cause; cause = cause.getCause()) {
      if (cause instanceof IOException || cause instanceof SocketException
          || cause instanceof SocketTimeoutException || cause instanceof ClosedChannelException
          || cause instanceof TimeoutException) return true;
    }
    return false;
  }

  private static boolean isTransientStatus(long status) {
    return status == StatusCodes.Bad_CommunicationError
        || status == StatusCodes.Bad_Timeout
        || status == StatusCodes.Bad_ServerNotConnected
        || status == StatusCodes.Bad_NoCommunication
        || status == StatusCodes.Bad_SessionIdInvalid
        || status == StatusCodes.Bad_SessionClosed
        || status == StatusCodes.Bad_SubscriptionIdInvalid
        || status == StatusCodes.Bad_NoSubscription
        || status == StatusCodes.Bad_SecureChannelClosed
        || status == StatusCodes.Bad_ConnectionClosed
        || status == StatusCodes.Bad_NotConnected
        || status == StatusCodes.Bad_RequestTimeout;
  }
}
