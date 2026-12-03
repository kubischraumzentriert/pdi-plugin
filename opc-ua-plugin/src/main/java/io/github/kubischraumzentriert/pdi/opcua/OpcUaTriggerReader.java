package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.sdk.client.api.subscriptions.UaMonitoredItem;
import org.eclipse.milo.opcua.sdk.client.api.subscriptions.UaSubscription;
import org.eclipse.milo.opcua.stack.core.AttributeId;
import org.eclipse.milo.opcua.stack.core.UaException;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.ExtensionObject;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned;
import org.eclipse.milo.opcua.stack.core.types.enumerated.DataChangeTrigger;
import org.eclipse.milo.opcua.stack.core.types.enumerated.MonitoringMode;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.eclipse.milo.opcua.stack.core.types.structured.DataChangeFilter;
import org.eclipse.milo.opcua.stack.core.types.structured.MonitoredItemCreateRequest;
import org.eclipse.milo.opcua.stack.core.types.structured.MonitoringParameters;
import org.eclipse.milo.opcua.stack.core.types.structured.ReadValueId;

/** Milo subscription and snapshot reader, independent of PDI step lifecycle and UI. */
final class OpcUaTriggerReader implements AutoCloseable {
  private static final int EVENT_QUEUE_CAPACITY = 1024;

  private final OpcUaClient client;
  private final NodeId triggerNodeId;
  private final NodeId[] dataNodeIds;
  private final TriggerEventBuffer triggerEvents = new TriggerEventBuffer(EVENT_QUEUE_CAPACITY);
  private UaSubscription subscription;

  OpcUaTriggerReader(OpcUaClient client, NodeId triggerNodeId, NodeId[] dataNodeIds,
      double deadband, long publishingIntervalMs) throws Exception {
    if (deadband < 0.0 || Double.isNaN(deadband) || Double.isInfinite(deadband)) {
      throw new IllegalArgumentException("Trigger deadband must be a finite non-negative number");
    }
    if (publishingIntervalMs < 1) {
      throw new IllegalArgumentException("Subscription publishing interval must be at least 1 ms");
    }
    this.client = client;
    this.triggerNodeId = triggerNodeId;
    this.dataNodeIds = Arrays.copyOf(dataNodeIds, dataNodeIds.length);

    subscription = client.getSubscriptionManager()
        .createSubscription((double) publishingIntervalMs).get(15, TimeUnit.SECONDS);

    ExtensionObject filter = deadband == 0.0 ? null : ExtensionObject.encode(
        client.getStaticSerializationContext(), new DataChangeFilter(
            DataChangeTrigger.StatusValue, Unsigned.uint(1), deadband));
    ReadValueId itemToMonitor = ReadValueId.builder()
        .nodeId(triggerNodeId)
        .attributeId(AttributeId.Value.uid())
        .build();
    MonitoringParameters parameters = MonitoringParameters.builder()
        .clientHandle(subscription.nextClientHandle())
        .samplingInterval((double) publishingIntervalMs)
        .filter(filter)
        .queueSize(Unsigned.uint(10))
        .discardOldest(true)
        .build();
    MonitoredItemCreateRequest request = new MonitoredItemCreateRequest(
        itemToMonitor, MonitoringMode.Reporting, parameters);

    List<UaMonitoredItem> items = subscription.createMonitoredItems(
        TimestampsToReturn.Both, java.util.Collections.singletonList(request),
        (item, index) -> item.setValueConsumer(this::onTriggerValue)).get(15, TimeUnit.SECONDS);
    if (items.isEmpty() || items.get(0).getStatusCode() == null
        || items.get(0).getStatusCode().isBad()) {
      String status = items.isEmpty() ? "no monitored item returned" : String.valueOf(items.get(0).getStatusCode());
      close();
      throw new IllegalStateException("OPC UA server rejected the trigger subscription: " + status
          + ". Check that the trigger NodeId is a readable variable and that its deadband is supported.");
    }
  }

  private void onTriggerValue(DataValue value) {
    // OPC UA sends a current value when a monitored item is first created. It is the baseline,
    // not a trigger event; subsequent notifications represent actual changes.
    triggerEvents.accept(value);
  }

  DataValue[] nextSnapshot(long timeoutMs) throws Exception {
    DataValue triggerValue = triggerEvents.poll(timeoutMs);
    if (triggerValue == null) return null;

    List<ReadValueId> reads = new ArrayList<>(dataNodeIds.length);
    for (NodeId nodeId : dataNodeIds) {
      reads.add(ReadValueId.builder().nodeId(nodeId).attributeId(AttributeId.Value.uid()).build());
    }
    DataValue[] values = client.read(0.0, TimestampsToReturn.Both, reads)
        .thenApply(response -> response.getResults()).get(15, TimeUnit.SECONDS);
    if (values == null || values.length != dataNodeIds.length) {
      throw new IllegalStateException("OPC UA snapshot read returned an unexpected number of values");
    }
    TriggerSnapshot.replaceTriggerNodeValue(values, dataNodeIds, triggerNodeId, triggerValue);
    return values;
  }

  long getDroppedEventCount() { return triggerEvents.getDroppedEventCount(); }

  void checkConnection() throws Exception {
    DataValue probe = client.readValue(0.0, TimestampsToReturn.Neither, triggerNodeId)
        .get(5, TimeUnit.SECONDS);
    if (probe == null || probe.getStatusCode() == null || probe.getStatusCode().isBad()) {
      if (probe == null || probe.getStatusCode() == null) {
        throw new UaException(org.eclipse.milo.opcua.stack.core.StatusCodes.Bad_CommunicationError);
      }
      throw new UaException(probe.getStatusCode());
    }
  }

  @Override public void close() {
    UaSubscription current = subscription;
    subscription = null;
    if (current != null) {
      try { client.getSubscriptionManager().deleteSubscription(current.getSubscriptionId()).get(5, TimeUnit.SECONDS); }
      catch (Exception ignored) { }
    }
  }
}
