package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.stack.core.AttributeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.eclipse.milo.opcua.stack.core.types.structured.ReadValueId;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStep;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepMeta;

final class OpcUaReadStep extends BaseStep {
  private RowMetaInterface outputRowMeta;

  OpcUaReadStep(StepMeta stepMeta, StepDataInterface stepData, int copyNr,
      TransMeta transMeta, Trans trans) {
    super(stepMeta, stepData, copyNr, transMeta, trans);
  }

  @Override public boolean init(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) {
    if (!super.init(stepMetaInterface, stepDataInterface)) return false;
    OpcUaReadMeta meta = (OpcUaReadMeta) stepMetaInterface;
    OpcUaReadData data = (OpcUaReadData) stepDataInterface;
    try {
      data.pollingEnabled = meta.isPollingEnabled();
      data.triggerMode = meta.isTriggerEnabled();
      data.batchReadEnabled = meta.isBatchReadEnabled() && !data.triggerMode;
      data.dynamicNodeIds = meta.isNodeIdsFromInput();
      data.routeBadStatusToError = meta.isRouteBadStatusToError();
      data.routeUncertainStatusToError = meta.isRouteUncertainStatusToError();
      data.reportCaptureGaps = meta.isReportCaptureGaps();
      if (OpcUaReadDiagnostics.requiresErrorPath(data.routeBadStatusToError,
          data.routeUncertainStatusToError, data.reportCaptureGaps)
          && (getStepMeta() == null || !getStepMeta().isDoingErrorHandling())) {
        logError("OPC UA error routing or capture-gap reporting is enabled, but this step has no PDI error-handling target. "
            + "Add an error hop in the transformation or disable these options.");
        return false;
      }
      String configuredPollCount = environmentSubstitute(meta.getPollCount()).trim();
      String configuredInterval = environmentSubstitute(data.triggerMode
          ? meta.getTriggerPublishingIntervalMs() : meta.getPollingIntervalMs()).trim();
      data.pollCount = 1;
      data.pollingIntervalMs = 0;
      if (data.triggerMode) {
        data.pollCount = Integer.parseInt(configuredPollCount);
        data.pollingIntervalMs = Long.parseLong(configuredInterval);
        if (data.pollCount < 0 || data.pollingIntervalMs < 1) {
          throw new NumberFormatException("Trigger capture count must be zero or positive and subscription interval at least one millisecond");
        }
      } else if (data.pollingEnabled) {
        data.pollCount = Integer.parseInt(configuredPollCount);
        data.pollingIntervalMs = Long.parseLong(configuredInterval);
        if (data.pollCount < 0 || data.pollingIntervalMs < 1) {
          throw new NumberFormatException("Poll count must be zero or positive and interval must be at least one millisecond");
        }
      }
      String effectivePolls = data.triggerMode ? (data.pollCount == 0 ? "unlimited captures" : data.pollCount + " captures")
          : !data.pollingEnabled ? "one pass"
          : data.pollCount == 0 ? "unlimited" : String.valueOf(data.pollCount);
      logBasic("OPC UA read config loaded: trigger=" + data.triggerMode + ", polling=" + data.pollingEnabled
          + ", batch read=" + data.batchReadEnabled
          + ", configured count=" + configuredPollCount
          + ", configured interval=" + configuredInterval + " ms"
          + ", effective passes=" + effectivePolls);
      if (meta.isTrustAllServerCertificates()
          && !"None".equalsIgnoreCase(environmentSubstitute(meta.getSecurityPolicy()).trim())) {
        logBasic("SECURITY WARNING: Trust-All is enabled. The OPC UA server certificate is not validated; "
            + "use only in a controlled test environment.");
      }

      if (!data.dynamicNodeIds) {
        data.nodeIds = meta.getNodeIds().split(",");
        if (data.nodeIds.length == 0 || data.nodeIds[0].trim().isEmpty()) {
          throw new IllegalArgumentException("At least one NodeId is required");
        }
      }
      String endpoint = environmentSubstitute(meta.getEndpoint());
      String securityPolicy = environmentSubstitute(meta.getSecurityPolicy());
      String securityMode = environmentSubstitute(meta.getSecurityMode());
      String username = environmentSubstitute(meta.getUsername());
      String password = environmentSubstitute(meta.getPassword());
      String serverCertificate = environmentSubstitute(meta.getServerCertificate());
      if (!data.dynamicNodeIds) {
        try {
          connect(data, meta);
        } catch (Exception e) {
          if (OpcUaReconnectPolicy.isTransient(e)) {
            try {
              if (!reconnect(data, meta, e)) return false;
            } catch (KettleException reconnectFailure) {
              logError(reconnectFailure.getMessage(), reconnectFailure);
              closeClient(data);
              return false;
            }
          }
          logError(OpcUaConnection.describeConnectionFailure(e, "Step-Verbindung", endpoint,
              securityPolicy, securityMode, username, password, serverCertificate,
              meta.isTrustAllServerCertificates(), data.connection));
          closeClient(data);
          return false;
        }
      }
      if (!data.dynamicNodeIds) {
        outputRowMeta = new RowMeta();
        meta.getFields(outputRowMeta, getStepname(), null, null, this);
      }
      return true;
    } catch (Exception e) {
      logError("Could not initialize OPC UA step; check polling/trigger settings, security configuration, and connection", e);
      closeClient(data);
      return false;
    }
  }

  @Override public boolean processRow(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) throws KettleException {
    OpcUaReadMeta meta = (OpcUaReadMeta) stepMetaInterface;
    OpcUaReadData data = (OpcUaReadData) stepDataInterface;
    if (data.dynamicNodeIds && !data.dynamicInputLoaded && !loadDynamicInput(meta, data)) {
      return false;
    }
    boolean pollingComplete = !data.triggerMode && data.pollingEnabled && data.pollCount > 0
        && data.completedPolls >= data.pollCount;
    boolean singleReadComplete = !data.triggerMode && !data.pollingEnabled && data.completedPolls >= 1;
    boolean triggerComplete = data.triggerMode && data.pollCount > 0 && data.completedPolls >= data.pollCount;
    if (pollingComplete || singleReadComplete || triggerComplete || isStopped()) {
      logBasic("OPC UA read completed after " + data.completedPolls
          + (data.triggerMode ? " trigger capture(s)" : " poll cycle(s)"));
      setOutputDone();
      return false;
    }

    try {
      if (data.triggerMode) return processTriggerRow(data);
      String specification = data.nodeIds[data.nodeIndex].trim();
      NodeId nodeId = data.resolvedNodeIds[data.nodeIndex];
      DataValue value;
      if (data.batchReadEnabled) {
        if (data.currentBatchValues == null) data.currentBatchValues = readBatch(data);
        value = data.currentBatchValues[data.nodeIndex];
      } else {
        value = data.connection.getClient().readValue(0.0, TimestampsToReturn.Both, nodeId)
            .get(15, TimeUnit.SECONDS);
      }
      if (data.nodeIndex == 0) data.currentCaptureId = String.valueOf(data.completedPolls + 1);
      putMeasurementRow(data, data.nodeIndex, specification, nodeId,
          data.browseNames[data.nodeIndex], value, data.currentCaptureId);

      data.nodeIndex++;
      if (data.nodeIndex >= data.nodeIds.length) {
        data.nodeIndex = 0;
        data.currentBatchValues = null;
        data.completedPolls++;
        boolean anotherPoll = data.pollingEnabled
            && (data.pollCount == 0 || data.completedPolls < data.pollCount);
        if (anotherPoll) Thread.sleep(data.pollingIntervalMs);
      }
      return true;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      setOutputDone();
      return false;
    } catch (Exception e) {
      if (OpcUaReconnectPolicy.isTransient(e)) return reconnect(data, meta, e);
      throw new KettleException(OpcUaConnection.describeConnectionFailure(e,
          data.triggerMode ? "Trigger-Snapshot" : "Lesen",
          environmentSubstitute(meta.getEndpoint()),
          environmentSubstitute(meta.getSecurityPolicy()),
          environmentSubstitute(meta.getSecurityMode()),
          environmentSubstitute(meta.getUsername()),
          environmentSubstitute(meta.getPassword()),
          environmentSubstitute(meta.getServerCertificate()),
          meta.isTrustAllServerCertificates(), data.connection), null);
    }
  }

  private DataValue[] readBatch(OpcUaReadData data) throws Exception {
    List<ReadValueId> reads = new ArrayList<>(data.resolvedNodeIds.length);
    for (NodeId nodeId : data.resolvedNodeIds) {
      reads.add(ReadValueId.builder().nodeId(nodeId).attributeId(AttributeId.Value.uid()).build());
    }
    DataValue[] values = data.connection.getClient()
        .read(0.0, TimestampsToReturn.Both, reads)
        .thenApply(response -> response.getResults()).get(15, TimeUnit.SECONDS);
    if (values == null || values.length != data.nodeIds.length) {
      throw new IllegalStateException("OPC UA batch read returned an unexpected number of values");
    }
    return values;
  }

  private boolean processTriggerRow(OpcUaReadData data) throws Exception {
    if (data.currentSnapshot == null) {
      data.currentSnapshot = data.triggerReader.nextSnapshot(500);
      reportDroppedTriggerEvents(data);
      if (data.currentSnapshot == null) {
        long now = System.currentTimeMillis();
        if (now - data.lastConnectivityCheckMs >= 5_000) {
          data.triggerReader.checkConnection();
          data.lastConnectivityCheckMs = now;
        }
        if (isStopped()) setOutputDone();
        return !isStopped();
      }
      data.snapshotIndex = 0;
      data.currentCaptureId = String.valueOf(data.completedPolls + 1);
    }
    int index = data.snapshotIndex;
    DataValue value = data.currentSnapshot[index];
    String specification = data.nodeIds[index].trim();
    NodeId nodeId = data.resolvedNodeIds[index];
    putMeasurementRow(data, index, specification, nodeId, data.browseNames[index], value,
        data.currentCaptureId);
    data.snapshotIndex++;
    if (data.snapshotIndex >= data.currentSnapshot.length) {
      data.currentSnapshot = null;
      data.snapshotIndex = 0;
      data.completedPolls++;
    }
    return true;
  }

  private Object[] toRow(String specification, NodeId nodeId, String browseName,
      DataValue value, String captureId,
      boolean includeGapFields) {
    Object raw = value.getValue() == null ? null : value.getValue().getValue();
    Date sourceTime = value.getSourceTime() == null ? null : value.getSourceTime().getJavaDate();
    Object[] valueRow = new Object[] { NodeIdSpec.display(specification, nodeId), raw == null ? null : String.valueOf(raw),
        OpcUaValueMapper.toPdiValue(raw), OpcUaValueMapper.typeName(raw),
        value.getStatusCode().toString(), value.getSourceTime() == null ? null : value.getSourceTime().toString(),
        sourceTime, captureId, browseName };
    return includeGapFields ? append(valueRow, emptyGapFields()) : valueRow;
  }

  private void putMeasurementRow(OpcUaReadData data, int index, String specification, NodeId nodeId,
      String browseName,
      DataValue value, String captureId) throws KettleException {
    Object[] output = toOutputRow(data, index, specification, nodeId, browseName, value, captureId);
    StatusCode status = value.getStatusCode();
    String errorCode = OpcUaReadDiagnostics.measurementErrorCode(status,
        data.routeBadStatusToError, data.routeUncertainStatusToError);
    if (errorCode != null) {
      if (data.reportCaptureGaps) {
        setGapFields(data, output, "MEASUREMENT_ERROR", errorCode, new Date(), null, null, null);
      }
      putError(outputRowMeta, output, 1,
          "OPC UA measurement has a " + (status.isBad() ? "Bad" : "Uncertain") + " status: " + status,
          errorFieldName(data), errorCode);
    } else {
      putRow(outputRowMeta, output);
      incrementLinesOutput();
    }
  }

  private Object[] toOutputRow(OpcUaReadData data, int index, String specification, NodeId nodeId,
      String browseName,
      DataValue value, String captureId) {
    Object[] valueRow = toRow(specification, nodeId, browseName, value, captureId,
        data.reportCaptureGaps);
    if (!data.dynamicNodeIds) return valueRow;
    Object[] inputRow = data.inputRows.get(index).values;
    Object[] output = new Object[inputRow.length + valueRow.length];
    System.arraycopy(inputRow, 0, output, 0, inputRow.length);
    System.arraycopy(valueRow, 0, output, inputRow.length, valueRow.length);
    return output;
  }

  private String errorFieldName(OpcUaReadData data) {
    return data.dynamicNodeIds ? "opcua_status" : "status";
  }

  private static Object[] emptyGapFields() {
    return new Object[OpcUaOutputSchema.CAPTURE_GAP_FIELD_COUNT];
  }

  private static Object[] append(Object[] first, Object[] second) {
    Object[] result = new Object[first.length + second.length];
    System.arraycopy(first, 0, result, 0, first.length);
    System.arraycopy(second, 0, result, first.length, second.length);
    return result;
  }

  private void setGapFields(OpcUaReadData data, Object[] row, String type, String code,
      Date observedAt, Date windowStart, Date windowEnd, Long droppedCount) {
    int dataOffset = data.dynamicNodeIds ? getInputRowMeta().size() : 0;
    int gapOffset = dataOffset + OpcUaOutputSchema.BASE_FIELD_COUNT;
    row[gapOffset] = type;
    row[gapOffset + 1] = code;
    row[gapOffset + 2] = getStepname() + "." + getCopy();
    row[gapOffset + 3] = observedAt;
    row[gapOffset + 4] = windowStart;
    row[gapOffset + 5] = windowEnd;
    row[gapOffset + 6] = windowStart == null || windowEnd == null
        ? null : Math.max(0L, windowEnd.getTime() - windowStart.getTime());
    row[gapOffset + 7] = droppedCount;
  }

  private void emitCaptureGap(OpcUaReadData data, String code, String description,
      Date observedAt, Date windowStart, Date windowEnd, Long droppedCount) throws KettleException {
    if (!data.reportCaptureGaps) return;
    logBasic("Reporting OPC UA capture-gap event '" + code + "' to the PDI error path.");
    int inputFieldCount = data.dynamicNodeIds && getInputRowMeta() != null ? getInputRowMeta().size() : 0;
    Object[] eventRow = new Object[inputFieldCount + OpcUaOutputSchema.BASE_FIELD_COUNT
        + OpcUaOutputSchema.CAPTURE_GAP_FIELD_COUNT];
    setGapFields(data, eventRow, "CAPTURE_GAP", code, observedAt, windowStart, windowEnd, droppedCount);
    putError(outputRowMeta, eventRow, 1, description, "event_code,event_type", code);
  }

  private void reportDroppedTriggerEvents(OpcUaReadData data) throws KettleException {
    if (data.triggerReader == null) return;
    long dropped = data.triggerReader.getDroppedEventCount();
    long newlyDropped = OpcUaReadDiagnostics.unreportedDropCount(
        dropped, data.reportedDroppedTriggerEvents);
    if (newlyDropped <= 0) return;
    data.reportedDroppedTriggerEvents = dropped;
    Date observedAt = new Date();
    String description = newlyDropped + " OPC UA trigger notification(s) were dropped because the subscription queue overflowed.";
    logBasic("WARNING: " + description);
    emitCaptureGap(data, OpcUaReadDiagnostics.TRIGGER_QUEUE_OVERFLOW, description,
        observedAt, null, null, newlyDropped);
  }

  private boolean loadDynamicInput(OpcUaReadMeta meta, OpcUaReadData data) throws KettleException {
    Object[] firstRow = getRow();
    if (isStopped()) {
      setOutputDone();
      return false;
    }
    if (firstRow == null) {
      logBasic("OPC UA dynamic input contained no rows; no nodes were read.");
      setOutputDone();
      return false;
    }
    RowMetaInterface inputMeta = getInputRowMeta();
    OpcUaInputRow.FieldIndexes fields;
    try {
      fields = OpcUaInputRow.resolveFields(inputMeta, environmentSubstitute(meta.getNodeIdField()),
          environmentSubstitute(meta.getNamespaceUriField()));
    } catch (IllegalArgumentException e) {
      throw new KettleException("Cannot read dynamic OPC UA NodeIds: " + e.getMessage(), e);
    }

    List<OpcUaInputRow> rows = new ArrayList<>();
    int rowNumber = 0;
    Object[] row = firstRow;
    while (!isStopped() && row != null) {
      rowNumber++;
      try {
        rows.add(OpcUaInputRow.from(row, fields, rowNumber, inputMeta.size()));
      } catch (IllegalArgumentException e) {
        throw new KettleException("Cannot read dynamic OPC UA NodeIds: " + e.getMessage(), e);
      }
      row = getRow();
    }
    if (isStopped()) {
      setOutputDone();
      return false;
    }
    data.inputRows = rows;
    data.nodeIds = new String[rows.size()];
    data.namespaces = new String[rows.size()];
    for (int i = 0; i < rows.size(); i++) {
      data.nodeIds[i] = rows.get(i).nodeId;
      data.namespaces[i] = rows.get(i).namespace;
    }
    outputRowMeta = new RowMeta();
    outputRowMeta.addRowMeta(inputMeta);
    for (org.pentaho.di.core.row.ValueMetaInterface field : OpcUaOutputSchema.fields(
        getStepname(), "opcua_", data.reportCaptureGaps)) {
      if (outputRowMeta.indexOfValue(field.getName()) >= 0) {
        throw new KettleException("Incoming field '" + field.getName()
            + "' conflicts with an OPC UA output field. Rename the upstream field or choose fixed NodeIds.");
      }
      outputRowMeta.addValueMeta(field);
    }

    try {
      connect(data, meta);
    } catch (Exception e) {
      if (OpcUaReconnectPolicy.isTransient(e)) {
        if (!reconnect(data, meta, e)) return false;
      } else {
        throw new KettleException(OpcUaConnection.describeConnectionFailure(e, "Dynamische NodeId-Eingabe",
            environmentSubstitute(meta.getEndpoint()), environmentSubstitute(meta.getSecurityPolicy()),
            environmentSubstitute(meta.getSecurityMode()), environmentSubstitute(meta.getUsername()),
            environmentSubstitute(meta.getPassword()), environmentSubstitute(meta.getServerCertificate()),
            meta.isTrustAllServerCertificates(), data.connection), e);
      }
    }
    data.dynamicInputLoaded = true;
    logBasic("OPC UA dynamic input loaded " + rows.size() + " NodeId/namespace pair(s) from upstream rows.");
    return true;
  }

  private void connect(OpcUaReadData data, OpcUaReadMeta meta) throws Exception {
    closeClient(data);
    data.currentBatchValues = null;
    String endpoint = environmentSubstitute(meta.getEndpoint());
    String namespaceUri = environmentSubstitute(meta.getNamespaceUri());
    data.connection = OpcUaConnection.create(endpoint,
        environmentSubstitute(meta.getSecurityPolicy()),
        environmentSubstitute(meta.getSecurityMode()), environmentSubstitute(meta.getUsername()),
        environmentSubstitute(meta.getPassword()), environmentSubstitute(meta.getServerCertificate()),
        meta.isTrustAllServerCertificates());
    data.connection.getClient().connect().get(15, TimeUnit.SECONDS);
    data.connectionEstablished = true;

    data.resolvedNodeIds = new NodeId[data.nodeIds.length];
    for (int i = 0; i < data.nodeIds.length; i++) {
      String specification = data.nodeIds[i];
      if (specification.trim().isEmpty()) {
        throw new IllegalArgumentException("NodeId list contains an empty entry");
      }
      String nodeNamespace = data.dynamicNodeIds ? data.namespaces[i] : namespaceUri;
      data.resolvedNodeIds[i] = NodeIdSpec.resolve(specification, nodeNamespace,
          data.dynamicNodeIds && meta.isNamespaceIndexFromInput(), data.connection.getClient());
    }
    try {
      data.browseNames = OpcUaBrowseNames.read(data.connection.getClient(), data.resolvedNodeIds);
    } catch (Exception e) {
      data.browseNames = new String[data.resolvedNodeIds.length];
      logBasic("WARNING: OPC UA BrowseName attributes could not be read; browse_name will be empty ("
          + e.getClass().getSimpleName() + ").");
    }
    if (data.triggerMode) {
      NodeId triggerNode = NodeIdSpec.resolve(environmentSubstitute(meta.getTriggerNodeId()),
          namespaceUri, data.connection.getClient());
      double deadband = Double.parseDouble(environmentSubstitute(meta.getTriggerDeadband()).trim());
      data.triggerReader = new OpcUaTriggerReader(data.connection.getClient(), triggerNode,
          data.resolvedNodeIds, deadband, data.pollingIntervalMs);
    }
    data.lastConnectivityCheckMs = System.currentTimeMillis();
  }

  private boolean reconnect(OpcUaReadData data, OpcUaReadMeta meta, Exception cause)
      throws KettleException {
    reportDroppedTriggerEvents(data);
    boolean reportOutage = data.connectionEstablished && data.reportCaptureGaps;
    Date outageStartedAt = new Date();
    String operation = data.triggerMode ? "Trigger-Snapshot" : "Lesen";
    String endpoint = environmentSubstitute(meta.getEndpoint());
    String outageDetails = OpcUaConnection.describeConnectionFailure(cause,
        "Verbindungsunterbrechung während " + operation, endpoint,
        environmentSubstitute(meta.getSecurityPolicy()), environmentSubstitute(meta.getSecurityMode()),
        environmentSubstitute(meta.getUsername()), environmentSubstitute(meta.getPassword()),
        environmentSubstitute(meta.getServerCertificate()), meta.isTrustAllServerCertificates(),
        data.connection);
    logBasic("WARNING: " + outageDetails
        + "\nAutomatic reconnection is starting. Trigger events or values during the outage may be lost.");
    int attempt = 0;
    while (!isStopped()) {
      attempt++;
      long delay = OpcUaReconnectPolicy.delayForAttempt(attempt);
      try {
        long remaining = delay;
        while (remaining > 0 && !isStopped()) {
          long sleep = Math.min(remaining, 250);
          Thread.sleep(sleep);
          remaining -= sleep;
        }
        if (isStopped()) break;
        connect(data, meta);
        logBasic("OPC UA connection restored after " + attempt
            + " reconnect attempt(s). The trigger subscription was recreated; events during the outage may have been lost.");
        if (reportOutage) {
          Date restoredAt = new Date();
          emitCaptureGap(data, OpcUaReadDiagnostics.CONNECTION_OUTAGE,
              "OPC UA connection was restored. Completeness of observations during the outage is unknown.",
              restoredAt, outageStartedAt, restoredAt, null);
        }
        return true;
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        setOutputDone();
        return false;
      } catch (Exception retryFailure) {
        if (!OpcUaReconnectPolicy.isTransient(retryFailure)) {
          throw new KettleException(OpcUaConnection.describeConnectionFailure(retryFailure,
              "Wiederverbindung", endpoint, environmentSubstitute(meta.getSecurityPolicy()),
              environmentSubstitute(meta.getSecurityMode()), environmentSubstitute(meta.getUsername()),
              environmentSubstitute(meta.getPassword()), environmentSubstitute(meta.getServerCertificate()),
              meta.isTrustAllServerCertificates(), data.connection), null);
        }
        logBasic("WARNING: OPC UA reconnect attempt " + attempt + " failed for " + endpoint
            + "; retrying after " + OpcUaReconnectPolicy.delayForAttempt(attempt + 1) + " ms. Cause: "
            + retryFailure.getMessage());
      }
    }
    setOutputDone();
    return false;
  }

  @Override public void dispose(org.pentaho.di.trans.step.StepMetaInterface meta,
      StepDataInterface stepDataInterface) {
    closeClient((OpcUaReadData) stepDataInterface);
    super.dispose(meta, stepDataInterface);
  }

  private void closeClient(OpcUaReadData data) {
    if (data != null && data.connection != null) {
      if (data.triggerReader != null) {
        data.triggerReader.close();
        data.triggerReader = null;
      }
      data.connection.close();
      data.connection = null;
    }
  }
}
