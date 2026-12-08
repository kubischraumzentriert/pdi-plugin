package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class OpcUaSourceFreshnessTest {
  @Test
  void aStalePublicationAlreadyInProgressCannotOverwriteTheFollowingFreshInput() throws Exception {
    OpcUaSourceFreshness freshness = new OpcUaSourceFreshness(1000);
    AtomicReference<String> published = new AtomicReference<>();
    freshness.recordInput(1000, 1000, ignored -> { }, published::set);

    CountDownLatch stalePublicationStarted = new CountDownLatch(1);
    CountDownLatch allowStalePublicationToFinish = new CountDownLatch(1);
    CountDownLatch freshInputFinished = new CountDownLatch(1);
    Thread timer = new Thread(() -> freshness.refresh(2501, value -> {
      if ("STALE".equals(value)) {
        stalePublicationStarted.countDown();
        await(allowStalePublicationToFinish);
      }
      published.set(value);
    }), "freshness-timer-test");
    Thread input = new Thread(() -> {
      freshness.recordInput(2600, 2600, ignored -> { }, published::set);
      freshInputFinished.countDown();
    }, "freshness-input-test");

    timer.start();
    assertTrue(stalePublicationStarted.await(2, TimeUnit.SECONDS),
        "timer must reach the stale publication before the new row arrives");
    input.start();
    try {
      assertFalse(freshInputFinished.await(150, TimeUnit.MILLISECONDS),
          "input publication must wait for the in-flight per-source stale publication");
    } finally {
      allowStalePublicationToFinish.countDown();
    }

    timer.join(2000);
    input.join(2000);
    assertFalse(timer.isAlive(), "timer publication must finish");
    assertFalse(input.isAlive(), "new input publication must finish");
    assertEquals("FRESH", published.get(),
        "the timer's older stale calculation must not be published after the new input");
  }

  private static void await(CountDownLatch latch) {
    try {
      if (!latch.await(2, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for test release");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError("Interrupted while controlling freshness publication", e);
    }
  }
}
