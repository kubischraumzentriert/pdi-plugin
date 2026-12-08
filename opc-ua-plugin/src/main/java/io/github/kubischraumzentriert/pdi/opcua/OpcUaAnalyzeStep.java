package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.sdk.client.nodes.UaNode;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode;
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant;
import org.eclipse.milo.opcua.stack.core.types.enumerated.NodeClass;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStep;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepMeta;

final class OpcUaAnalyzeStep extends BaseStep {
  private static final long DEFAULT_READ_TIMEOUT_MS = 5000;

  OpcUaAnalyzeStep(StepMeta stepMeta, StepDataInterface stepData, int copyNr,
      TransMeta transMeta, Trans trans) {
    super(stepMeta, stepData, copyNr, transMeta, trans);
  }

  @Override public boolean init(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) {
    if (!super.init(stepMetaInterface, stepDataInterface)) return false;
    OpcUaAnalyzeMeta meta = (OpcUaAnalyzeMeta) stepMetaInterface;
    OpcUaAnalyzeData data = (OpcUaAnalyzeData) stepDataInterface;
    try {
      validateConfiguration(meta);
      data.outputRowMeta = new RowMeta();
      meta.getFields(data.outputRowMeta, getStepname(), null, null, this);
      data.connection = OpcUaConnection.create(environmentSubstitute(meta.getEndpoint()),
          environmentSubstitute(meta.getSecurityPolicy()), environmentSubstitute(meta.getSecurityMode()),
          environmentSubstitute(meta.getUsername()), environmentSubstitute(meta.getPassword()),
          environmentSubstitute(meta.getServerCertificate()), meta.isTrustAllServerCertificates());
      data.connection.getClient().connect().get(DEFAULT_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS);
      logBasic("OPC UA Analyze connected. mode=" + environmentSubstitute(meta.getMode())
          + ", endpoint=" + environmentSubstitute(meta.getEndpoint()));
      return true;
    } catch (Exception e) {
      logError("OPC UA Analyze could not initialize. Check endpoint, selected security policy/mode, credentials, certificate, and mode limits.", e);
      close(data);
      return false;
    }
  }

  @Override public boolean processRow(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) throws KettleException {
    OpcUaAnalyzeMeta meta = (OpcUaAnalyzeMeta) stepMetaInterface;
    OpcUaAnalyzeData data = (OpcUaAnalyzeData) stepDataInterface;
    if (data.emitted || isStopped()) {
      close(data);
      setOutputDone();
      return false;
    }
    data.emitted = true;
    try {
      if (OpcUaAnalyzeMeta.MODE_ACTIVITY.equalsIgnoreCase(environmentSubstitute(meta.getMode()))) {
        runActivity(meta, data);
      } else {
        runInventory(meta, data);
      }
      setOutputDone();
    } catch (Exception e) {
      logError("OPC UA Analyze failed before completing the configured analysis. No write operation was performed.", e);
      setErrors(1);
      setOutputDone();
    } finally {
      close(data);
    }
    return false;
  }

  private void runInventory(OpcUaAnalyzeMeta meta, OpcUaAnalyzeData data) throws Exception {
    String[] nodeIds = splitNodeIds(environmentSubstitute(meta.getNodeIds()));
    String namespace = environmentSubstitute(meta.getNamespaceUri());
    String startNode = environmentSubstitute(meta.getStartNodeId());
    int depth = positiveOrZero(environmentSubstitute(meta.getMaxDepth()), "Maximum browse depth");
    int nodes = positive(environmentSubstitute(meta.getMaxNodes()), "Maximum node count");
    long runtime = positiveLong(environmentSubstitute(meta.getMaxRuntimeMs()), "Maximum runtime");
    if (nodes > 100000 || runtime > 3600000 || depth > 64) {
      throw new IllegalArgumentException("Inventory limits are capped at depth 64, 100000 nodes, and 3600000 ms.");
    }
    OpcUaAnalyzeInventory.Outcome outcome = OpcUaAnalyzeInventory.inspect(
        data.connection.getClient(), nodeIds, namespace, startNode, depth, nodes, runtime,
        meta.isReadTest(), environmentSubstitute(meta.getExpectedType()), this::isStopped);
    String status = outcome.analysisStatus;
    logBasic("OPC UA inventory emitted " + outcome.entries.size() + " node(s), complete="
        + outcome.complete + ", duration=" + outcome.durationMs + " ms.");
    for (OpcUaAnalyzeInventory.Entry entry : outcome.entries) {
      putRow(data.outputRowMeta, inventoryRow(entry, outcome, status));
    }
  }

  private void runActivity(OpcUaAnalyzeMeta meta, OpcUaAnalyzeData data) throws Exception {
    String[] specifications = splitNodeIds(environmentSubstitute(meta.getNodeIds()));
    if (specifications.length == 0) {
      throw new IllegalArgumentException("Activity mode requires one or more explicitly selected variable NodeIds.");
    }
    long interval = positiveLong(environmentSubstitute(meta.getSampleIntervalMs()), "Sampling interval");
    long duration = positiveLong(environmentSubstitute(meta.getObservationDurationMs()), "Observation duration");
    if (interval > 60000 || duration > 86400000) {
      throw new IllegalArgumentException("Sampling interval is capped at 60000 ms and observation duration at 86400000 ms.");
    }
    OpcUaClient client = data.connection.getClient();
    String namespace = environmentSubstitute(meta.getNamespaceUri());
    List<ActivityTarget> targets = new ArrayList<>();
    for (String specification : specifications) {
      NodeId nodeId;
      try {
        nodeId = NodeIdSpec.resolve(specification, namespace, client);
        UaNode node = client.getAddressSpace().getNode(nodeId);
        String uri = client.getNamespaceTable().getUri(nodeId.getNamespaceIndex());
        String actualNamespace = uri == null ? "" : uri;
        if (node.getNodeClass() != NodeClass.Variable) {
          targets.add(ActivityTarget.invalid(specification, actualNamespace,
              node.getBrowseName() == null ? specification : node.getBrowseName().getName(),
              "NOT_A_VARIABLE"));
        } else {
          targets.add(ActivityTarget.valid(specification, actualNamespace, nodeId,
              node.getBrowseName() == null ? specification : node.getBrowseName().getName()));
        }
      } catch (Exception e) {
        targets.add(ActivityTarget.invalid(specification, namespace, specification,
            classifyLookupFailure(e)));
      }
    }

    long startNanos = System.nanoTime();
    long endNanos = startNanos + TimeUnit.MILLISECONDS.toNanos(duration);
    long nextProbeNanos = startNanos;
    List<OpcUaActivityMetrics> metrics = new ArrayList<>();
    List<String> lastStatuses = new ArrayList<>();
    for (int i = 0; i < targets.size(); i++) {
      metrics.add(new OpcUaActivityMetrics(interval));
      lastStatuses.add(targets.get(i).initialStatus);
    }
    boolean complete = true;
    while (!isStopped() && System.nanoTime() < endNanos) {
      long remaining = endNanos - System.nanoTime();
      if (remaining <= 0) break;
      long probeStarted = System.currentTimeMillis();
      for (int i = 0; i < targets.size(); i++) {
        if (isStopped() || System.nanoTime() >= endNanos) break;
        ActivityTarget target = targets.get(i);
        if (target.nodeId == null) continue;
        DataValue value;
        try {
          long timeout = Math.min(DEFAULT_READ_TIMEOUT_MS,
              Math.max(1, TimeUnit.NANOSECONDS.toMillis(endNanos - System.nanoTime())));
          value = client.readValue(0.0, TimestampsToReturn.Both, target.nodeId)
              .get(timeout, TimeUnit.MILLISECONDS);
        } catch (Exception readFailure) {
          value = new DataValue(Variant.NULL_VALUE, new StatusCode(org.eclipse.milo.opcua.stack.core.StatusCodes.Bad_Timeout));
        }
        metrics.get(i).observe(value, probeStarted);
        lastStatuses.set(i, value.getStatusCode() == null ? "" : value.getStatusCode().toString());
      }
      nextProbeNanos += TimeUnit.MILLISECONDS.toNanos(interval);
      while (!isStopped() && System.nanoTime() < nextProbeNanos && System.nanoTime() < endNanos) {
        TimeUnit.MILLISECONDS.sleep(Math.min(100, Math.max(1,
            TimeUnit.NANOSECONDS.toMillis(nextProbeNanos - System.nanoTime()))));
      }
      if (nextProbeNanos < System.nanoTime()) nextProbeNanos = System.nanoTime();
    }
    boolean cancelled = isStopped();
    if (cancelled || System.nanoTime() < endNanos) complete = false;
    for (int i = 0; i < targets.size(); i++) {
      if (targets.get(i).nodeId != null && metrics.get(i).getSamples() == 0) complete = false;
    }
    long actualDuration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    for (int i = 0; i < targets.size(); i++) {
      putRow(data.outputRowMeta, activityRow(targets.get(i), metrics.get(i),
          lastStatuses.get(i), complete, cancelled, interval, actualDuration));
    }
    logBasic("OPC UA activity analysis emitted " + targets.size() + " variable(s); configured duration="
        + duration + " ms, effective duration=" + actualDuration + " ms, complete=" + complete + ".");
  }

  private Object[] inventoryRow(OpcUaAnalyzeInventory.Entry entry,
      OpcUaAnalyzeInventory.Outcome outcome, String status) {
    Object[] row = emptyRow();
    row[0] = OpcUaAnalyzeMeta.MODE_INVENTORY; row[1] = entry.namespaceUri; row[2] = entry.nodeId;
    row[3] = entry.browsePath; row[4] = entry.browseName; row[5] = entry.nodeClass;
    row[6] = entry.dataType; row[7] = entry.description; row[8] = entry.engineeringUnit;
    row[9] = entry.readTest; row[10] = entry.expectedType; row[11] = entry.actualType;
    row[12] = status; row[13] = outcome.complete ? "INVENTORY_COMPLETE" : "INVENTORY_PARTIAL";
    row[14] = entry.lastStatus; row[15] = outcome.complete; row[16] = outcome.durationMs;
    row[17] = 0L; row[18] = 0L; row[19] = 0L; row[20] = 0L;
    row[21] = 0L; row[22] = 0L; row[23] = 0L; row[24] = 0L; row[25] = 0L;
    return row;
  }

  private Object[] activityRow(ActivityTarget target, OpcUaActivityMetrics metrics,
      String lastStatus, boolean complete, boolean cancelled, long interval, long duration) {
    Object[] row = emptyRow();
    row[0] = OpcUaAnalyzeMeta.MODE_ACTIVITY; row[1] = target.namespaceUri;
    row[2] = target.nodeId == null ? target.specification : NodeIdSpec.encode(target.nodeId, target.namespaceUri);
    row[3] = ""; row[4] = target.browseName; row[5] = target.nodeId == null ? "UNKNOWN" : "Variable";
    row[6] = ""; row[7] = ""; row[8] = ""; row[9] = ""; row[10] = ""; row[11] = "";
    row[12] = target.nodeId == null ? target.initialStatus : activityStatus(complete, cancelled);
    row[13] = target.nodeId == null ? target.initialStatus : metrics.getResult(complete);
    row[14] = lastStatus; row[15] = complete;
    row[16] = 0L; row[17] = interval; row[18] = duration; row[19] = (long) metrics.getSamples();
    row[20] = metrics.getValueChanges(); row[21] = metrics.getStatusChanges();
    row[22] = metrics.getSourceTimestampProgress(); row[23] = metrics.getMissingSourceTimestamps();
    row[24] = metrics.getUnreadableSamples(); row[25] = metrics.getObservationGaps();
    return row;
  }

  private static Object[] emptyRow() { return new Object[26]; }

  static String activityStatus(boolean complete, boolean cancelled) {
    if (cancelled) return "CANCELLED";
    return complete ? "COMPLETE" : "INCOMPLETE";
  }

  private static String classifyLookupFailure(Throwable error) {
    String message = String.valueOf(error);
    for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) message += " " + cause;
    if (message.contains("Bad_UserAccessDenied") || message.contains("Bad_NotReadable")) return "NO_READ_RIGHT";
    if (message.contains("Bad_NodeIdUnknown") || message.contains("Bad_NodeIdInvalid")) return "NOT_FOUND";
    return "LOOKUP_FAILED";
  }

  private static String[] splitNodeIds(String source) {
    if (source == null || source.trim().isEmpty()) return new String[0];
    List<String> values = new ArrayList<>();
    for (String item : source.split(",")) if (!item.trim().isEmpty()) values.add(item.trim());
    return values.toArray(new String[0]);
  }

  private static int positive(String source, String label) {
    int value = Integer.parseInt(source);
    if (value <= 0) throw new IllegalArgumentException(label + " must be greater than zero.");
    return value;
  }
  private static int positiveOrZero(String source, String label) {
    int value = Integer.parseInt(source);
    if (value < 0) throw new IllegalArgumentException(label + " must be zero or greater.");
    return value;
  }
  private static long positiveLong(String source, String label) {
    long value = Long.parseLong(source);
    if (value <= 0) throw new IllegalArgumentException(label + " must be greater than zero.");
    return value;
  }

  private static void validateConfiguration(OpcUaAnalyzeMeta meta) {
    String mode = meta.getMode();
    if (!OpcUaAnalyzeMeta.MODE_INVENTORY.equalsIgnoreCase(mode)
        && !OpcUaAnalyzeMeta.MODE_ACTIVITY.equalsIgnoreCase(mode)) {
      throw new IllegalArgumentException("Analysis mode must be Inventory or Activity.");
    }
    if (meta.isTrustAllServerCertificates() && !"None".equalsIgnoreCase(meta.getSecurityPolicy())) {
      // The connection dialog already supports this explicit test option and logs no credentials.
    }
  }

  @Override public void dispose(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) {
    close((OpcUaAnalyzeData) stepDataInterface);
    super.dispose(stepMetaInterface, stepDataInterface);
  }

  private static void close(OpcUaAnalyzeData data) {
    if (data != null && data.connection != null) {
      data.connection.close(); data.connection = null;
    }
  }

  private static final class ActivityTarget {
    final String specification, namespaceUri, browseName, initialStatus;
    final NodeId nodeId;
    private ActivityTarget(String specification, String namespaceUri, String browseName,
        String initialStatus, NodeId nodeId) {
      this.specification = specification; this.namespaceUri = namespaceUri;
      this.browseName = browseName; this.initialStatus = initialStatus; this.nodeId = nodeId;
    }
    static ActivityTarget valid(String spec, String namespace, NodeId nodeId, String name) {
      return new ActivityTarget(spec, namespace, name, "OBSERVING", nodeId);
    }
    static ActivityTarget invalid(String spec, String namespace, String name, String status) {
      return new ActivityTarget(spec, namespace, name, status, null);
    }
  }
}
