package io.github.kubischraumzentriert.pdi.opcua;

import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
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
      data.nodeIds = meta.getNodeIds().split(",");
      if (data.nodeIds.length == 0 || data.nodeIds[0].trim().isEmpty()) {
        throw new IllegalArgumentException("At least one NodeId is required");
      }
      data.connection = OpcUaConnection.create(
          environmentSubstitute(meta.getEndpoint()),
          environmentSubstitute(meta.getSecurityPolicy()),
          environmentSubstitute(meta.getSecurityMode()),
          environmentSubstitute(meta.getUsername()),
          environmentSubstitute(meta.getPassword()),
          environmentSubstitute(meta.getServerCertificate()));
      data.connection.getClient().connect().get(15, TimeUnit.SECONDS);
      String defaultNamespaceUri = environmentSubstitute(meta.getNamespaceUri());
      for (String specification : data.nodeIds) {
        if (specification.trim().isEmpty()) throw new IllegalArgumentException("NodeId list contains an empty entry");
        NodeIdSpec.resolve(specification, defaultNamespaceUri, data.connection.getClient());
      }
      outputRowMeta = new RowMeta();
      meta.getFields(outputRowMeta, getStepname(), null, null, this);
      return true;
    } catch (Exception e) {
      logError("Could not connect to OPC UA endpoint or resolve namespace", e);
      closeClient(data);
      return false;
    }
  }

  @Override public boolean processRow(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) throws KettleException {
    OpcUaReadMeta meta = (OpcUaReadMeta) stepMetaInterface;
    OpcUaReadData data = (OpcUaReadData) stepDataInterface;
    int maxPolls;
    long interval;
    try {
      maxPolls = Integer.parseInt(environmentSubstitute(meta.getPollCount()));
      interval = Long.parseLong(environmentSubstitute(meta.getPollingIntervalMs()));
      if (maxPolls < 1 || interval < 0) throw new NumberFormatException("Poll count must be positive and interval non-negative");
    } catch (NumberFormatException e) {
      throw new KettleException("Invalid OPC UA polling settings", e);
    }

    if (data.completedPolls >= maxPolls || isStopped()) {
      setOutputDone();
      return false;
    }

    try {
      String specification = data.nodeIds[data.nodeIndex].trim();
      NodeId nodeId = NodeIdSpec.resolve(specification,
          environmentSubstitute(meta.getNamespaceUri()), data.connection.getClient());
      DataValue value = data.connection.getClient().readValue(0.0, TimestampsToReturn.Both, nodeId).get(15, TimeUnit.SECONDS);
      Object raw = value.getValue() == null ? null : value.getValue().getValue();
      String timestamp = value.getSourceTime() == null ? null : value.getSourceTime().toString();
      putRow(outputRowMeta, new Object[] { NodeIdSpec.display(specification, nodeId), raw == null ? null : String.valueOf(raw),
          value.getStatusCode().toString(), timestamp });
      incrementLinesOutput();

      data.nodeIndex++;
      if (data.nodeIndex >= data.nodeIds.length) {
        data.nodeIndex = 0;
        data.completedPolls++;
        if (data.completedPolls < maxPolls && interval > 0) Thread.sleep(interval);
      }
      return true;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      setOutputDone();
      return false;
    } catch (Exception e) {
      throw new KettleException("Failed reading OPC UA node", e);
    }
  }

  @Override public void dispose(org.pentaho.di.trans.step.StepMetaInterface meta,
      StepDataInterface stepDataInterface) {
    closeClient((OpcUaReadData) stepDataInterface);
    super.dispose(meta, stepDataInterface);
  }

  private void closeClient(OpcUaReadData data) {
    if (data != null && data.connection != null) {
      data.connection.close();
      data.connection = null;
    }
  }
}
