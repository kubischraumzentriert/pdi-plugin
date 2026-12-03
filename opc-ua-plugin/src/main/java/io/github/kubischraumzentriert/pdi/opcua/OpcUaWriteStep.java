package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.stack.core.AttributeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode;
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant;
import org.eclipse.milo.opcua.stack.core.types.structured.WriteResponse;
import org.eclipse.milo.opcua.stack.core.types.structured.WriteValue;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStep;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepMeta;

final class OpcUaWriteStep extends BaseStep {
  OpcUaWriteStep(StepMeta stepMeta, StepDataInterface stepData, int copyNr,
      TransMeta transMeta, Trans trans) {
    super(stepMeta, stepData, copyNr, transMeta, trans);
  }

  @Override public boolean init(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) {
    if (!super.init(stepMetaInterface, stepDataInterface)) return false;
    OpcUaWriteMeta meta = (OpcUaWriteMeta) stepMetaInterface;
    OpcUaWriteData data = (OpcUaWriteData) stepDataInterface;
    try {
      if (meta.isSingleWrite()) {
        initializeSingleWrite(meta, data);
      } else {
        validateInputFieldConfiguration(meta);
      }
    } catch (RuntimeException e) {
      logError("OPC UA Write-Konfiguration ist ungültig: " + e.getMessage(), e);
      return false;
    }

    try {
      data.connection = OpcUaConnection.create(environmentSubstitute(meta.getEndpoint()),
          environmentSubstitute(meta.getSecurityPolicy()), environmentSubstitute(meta.getSecurityMode()),
          environmentSubstitute(meta.getUsername()), environmentSubstitute(meta.getPassword()),
          environmentSubstitute(meta.getServerCertificate()), meta.isTrustAllServerCertificates());
      data.connection.getClient().connect().get(15, TimeUnit.SECONDS);
      if (meta.isSingleWrite()) {
        data.staticNodeId = NodeIdSpec.resolve(data.staticNodeIdSpecification, "",
            data.connection.getClient());
        data.outputRowMeta = new RowMeta();
        addOutputFields(data.outputRowMeta, getStepname());
        logBasic("OPC UA Write initialized for one node: " + data.staticNodeId.toParseableString()
            + " (" + data.staticDataType + ").");
      } else {
        logBasic("OPC UA Write initialized from input fields: NodeId="
            + environmentSubstitute(meta.getNodeIdField()) + ", value="
            + environmentSubstitute(meta.getValueField()) + ", data type="
            + environmentSubstitute(meta.getDataTypeField()) + ", continue after Bad status="
            + meta.isContinueOnBadStatus());
      }
      if (meta.isTrustAllServerCertificates()
          && !"None".equalsIgnoreCase(environmentSubstitute(meta.getSecurityPolicy()).trim())) {
        logBasic("SECURITY WARNING: Trust-All is enabled. The OPC UA server certificate is not validated; "
            + "use only in a controlled test environment.");
      }
      return true;
    } catch (Exception e) {
      String diagnostic = OpcUaConnection.describeConnectionFailure(e, "Write-Step-Verbindung",
          environmentSubstitute(meta.getEndpoint()), environmentSubstitute(meta.getSecurityPolicy()),
          environmentSubstitute(meta.getSecurityMode()), environmentSubstitute(meta.getUsername()),
          environmentSubstitute(meta.getPassword()), environmentSubstitute(meta.getServerCertificate()),
          meta.isTrustAllServerCertificates(), data.connection);
      logError(diagnostic, e);
      closeConnection(data);
      return false;
    }
  }

  private void initializeSingleWrite(OpcUaWriteMeta meta, OpcUaWriteData data) {
    data.staticNodeIdSpecification = environmentSubstitute(meta.getStaticNodeId()).trim();
    if (data.staticNodeIdSpecification.isEmpty()) {
      throw new IllegalArgumentException("Choose a target variable with Browse or enter a full ns=/nsu= NodeId.");
    }
    if (!data.staticNodeIdSpecification.startsWith("ns=")
        && !data.staticNodeIdSpecification.startsWith("nsu=")) {
      throw new IllegalArgumentException("The target NodeId must include ns=<index> or nsu=<URI>.");
    }
    data.staticDataType = OpcUaWriteValueConverter.canonicalType(
        environmentSubstitute(meta.getStaticDataType()));
    String value = environmentSubstitute(meta.getStaticValue());
    data.staticValue = OpcUaWriteValueConverter.convert(value, data.staticDataType);
  }

  private void validateInputFieldConfiguration(OpcUaWriteMeta meta) {
    String namespaceField = environmentSubstitute(meta.getNamespaceField()).trim();
    String nodeIdField = environmentSubstitute(meta.getNodeIdField()).trim();
    String valueField = environmentSubstitute(meta.getValueField()).trim();
    String dataTypeField = environmentSubstitute(meta.getDataTypeField()).trim();
    if (nodeIdField.isEmpty() || valueField.isEmpty() || dataTypeField.isEmpty()) {
      throw new IllegalArgumentException("Select incoming NodeId, value and data type fields.");
    }
    if (nodeIdField.equalsIgnoreCase(valueField) || nodeIdField.equalsIgnoreCase(dataTypeField)
        || valueField.equalsIgnoreCase(dataTypeField) || (!namespaceField.isEmpty()
        && (nodeIdField.equalsIgnoreCase(namespaceField) || valueField.equalsIgnoreCase(namespaceField)
        || dataTypeField.equalsIgnoreCase(namespaceField)))) {
      throw new IllegalArgumentException("NodeId, namespace, value and data type must refer to different input fields.");
    }
  }

  @Override public boolean processRow(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) throws KettleException {
    OpcUaWriteMeta meta = (OpcUaWriteMeta) stepMetaInterface;
    OpcUaWriteData data = (OpcUaWriteData) stepDataInterface;
    if (meta.isSingleWrite()) return processSingleWrite(meta, data);
    return processInputRow(meta, data);
  }

  private boolean processSingleWrite(OpcUaWriteMeta meta, OpcUaWriteData data) throws KettleException {
    if (data.staticWriteCompleted || isStopped()) {
      setOutputDone();
      return false;
    }
    if (getInputRowMeta() != null) {
      throw new KettleException("Single-node mode writes one configured value and does not consume input rows. "
          + "Select 'Felder aus Eingangszeilen' to write values from an upstream step.");
    }
    data.staticWriteCompleted = true;
    try {
      StatusCode status = write(data, data.staticNodeId, data.staticValue);
      Object[] output = new Object[] {
          data.staticNodeId.toParseableString(), data.staticDataType, status.toString(), status.isGood()
      };
      putRow(data.outputRowMeta, output);
      incrementLinesOutput();
      handleWriteStatus(meta, status, data.staticNodeId, data.staticDataType);
      setOutputDone();
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      setOutputDone();
      return false;
    } catch (KettleException e) {
      throw e;
    } catch (Exception e) {
      throw writeFailure(meta, data, e);
    }
  }

  private boolean processInputRow(OpcUaWriteMeta meta, OpcUaWriteData data) throws KettleException {
    Object[] row = getRow();
    if (row == null || isStopped()) {
      setOutputDone();
      return false;
    }
    incrementLinesInput();
    if (!data.inputFieldsInitialized) initializeInputFields(meta, data);

    String dataType = "<empty>";
    String nodeSpecification = "<empty>";
    NodeId nodeId;
    Object typedValue;
    try {
      nodeSpecification = cellAsText(row, data.nodeIdIndex, "NodeId");
      String namespace = data.namespaceIndex < 0 ? "" : optionalCellAsText(row, data.namespaceIndex);
      dataType = OpcUaWriteValueConverter.canonicalType(
          cellAsText(row, data.dataTypeIndex, "OPC UA data type"));
      nodeId = NodeIdSpec.resolve(nodeSpecification, namespace, data.connection.getClient());
      typedValue = OpcUaWriteValueConverter.convert(row[data.valueIndex], dataType);
    } catch (RuntimeException e) {
      throw new KettleException("OPC UA Write input is invalid for NodeId '" + nodeSpecification
          + "' and data type '" + dataType + "': " + e.getMessage(), e);
    }

    try {
      StatusCode status = write(data, nodeId, typedValue);
      Object[] output = new Object[data.inputRowMeta.size() + 4];
      System.arraycopy(row, 0, output, 0, data.inputRowMeta.size());
      appendWriteResult(output, data.inputRowMeta.size(), nodeId, dataType, status);
      putRow(data.outputRowMeta, output);
      incrementLinesOutput();
      handleWriteStatus(meta, status, nodeId, dataType);
      return true;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      setOutputDone();
      return false;
    } catch (KettleException e) {
      throw e;
    } catch (Exception e) {
      throw writeFailure(meta, data, e);
    }
  }

  private StatusCode write(OpcUaWriteData data, NodeId nodeId, Object value) throws Exception {
    WriteValue writeValue = WriteValue.builder().nodeId(nodeId)
        .attributeId(AttributeId.Value.uid()).value(new DataValue(new Variant(value))).build();
    WriteResponse response = data.connection.getClient()
        .write(Collections.singletonList(writeValue)).get(15, TimeUnit.SECONDS);
    StatusCode[] results = response.getResults();
    if (results == null || results.length != 1) {
      throw new IllegalStateException("OPC UA Write returned an unexpected number of operation statuses.");
    }
    return results[0];
  }

  private static void appendWriteResult(Object[] output, int offset, NodeId nodeId,
      String dataType, StatusCode status) {
    output[offset] = nodeId.toParseableString();
    output[offset + 1] = dataType;
    output[offset + 2] = status.toString();
    output[offset + 3] = status.isGood();
  }

  private void handleWriteStatus(OpcUaWriteMeta meta, StatusCode status, NodeId nodeId,
      String dataType) throws KettleException {
    if (!status.isGood()) {
      String message = "OPC UA Write returned " + status + " for " + nodeId.toParseableString()
          + " (" + dataType + ").";
      if (!meta.isSingleWrite() && meta.isContinueOnBadStatus()) {
        logBasic("WARNING: " + message);
      } else {
        throw new KettleException(message + " The failed result row was emitted before stopping the step.");
      }
    }
  }

  private KettleException writeFailure(OpcUaWriteMeta meta, OpcUaWriteData data, Exception error) {
    return new KettleException(OpcUaConnection.describeConnectionFailure(error, "Schreiben",
        environmentSubstitute(meta.getEndpoint()), environmentSubstitute(meta.getSecurityPolicy()),
        environmentSubstitute(meta.getSecurityMode()), environmentSubstitute(meta.getUsername()),
        environmentSubstitute(meta.getPassword()), environmentSubstitute(meta.getServerCertificate()),
        meta.isTrustAllServerCertificates(), data.connection), error);
  }

  @Override public void dispose(org.pentaho.di.trans.step.StepMetaInterface meta,
      StepDataInterface stepDataInterface) {
    closeConnection((OpcUaWriteData) stepDataInterface);
    super.dispose(meta, stepDataInterface);
  }

  private void initializeInputFields(OpcUaWriteMeta meta, OpcUaWriteData data) throws KettleException {
    data.inputRowMeta = getInputRowMeta();
    if (data.inputRowMeta == null) {
      throw new KettleException("Input-row mode needs an upstream step that supplies NodeId, value and data type fields.");
    }
    data.nodeIdIndex = requiredField(data.inputRowMeta, environmentSubstitute(meta.getNodeIdField()), "NodeId");
    data.valueIndex = requiredField(data.inputRowMeta, environmentSubstitute(meta.getValueField()), "value");
    data.dataTypeIndex = requiredField(data.inputRowMeta, environmentSubstitute(meta.getDataTypeField()), "OPC UA data type");
    String namespaceField = environmentSubstitute(meta.getNamespaceField()).trim();
    data.namespaceIndex = namespaceField.isEmpty() ? -1 : requiredField(data.inputRowMeta, namespaceField, "namespace");
    if (data.nodeIdIndex == data.valueIndex || data.nodeIdIndex == data.namespaceIndex
        || data.valueIndex == data.namespaceIndex || data.dataTypeIndex == data.nodeIdIndex
        || data.dataTypeIndex == data.valueIndex || data.dataTypeIndex == data.namespaceIndex) {
      throw new KettleException("NodeId, namespace, value and data type must refer to different input fields.");
    }
    data.outputRowMeta = new RowMeta();
    data.outputRowMeta.addRowMeta(data.inputRowMeta);
    addOutputFields(data.outputRowMeta, getStepname());
    data.inputFieldsInitialized = true;
  }

  private static void addOutputFields(RowMetaInterface output, String origin) throws KettleException {
    for (org.pentaho.di.core.row.ValueMetaInterface field : OpcUaWriteMeta.outputFields(origin)) {
      if (output.indexOfValue(field.getName()) >= 0) {
        throw new KettleException("Incoming field '" + field.getName()
            + "' conflicts with an OPC UA Write result field. Rename the upstream field.");
      }
      output.addValueMeta(field);
    }
  }

  private static int requiredField(RowMetaInterface rowMeta, String fieldName, String label) {
    String field = fieldName == null ? "" : fieldName.trim();
    if (field.isEmpty()) throw new IllegalArgumentException("Select an incoming " + label + " field.");
    int index = rowMeta.indexOfValue(field);
    if (index < 0) throw new IllegalArgumentException("Incoming " + label + " field '" + field + "' was not found.");
    return index;
  }

  private static String cellAsText(Object[] row, int index, String label) {
    if (index >= row.length || row[index] == null || String.valueOf(row[index]).trim().isEmpty()) {
      throw new IllegalArgumentException("Input row has no " + label + " value.");
    }
    return String.valueOf(row[index]).trim();
  }

  private static String optionalCellAsText(Object[] row, int index) {
    if (index >= row.length) throw new IllegalArgumentException("Input row has fewer values than its field metadata.");
    return row[index] == null ? "" : String.valueOf(row[index]).trim();
  }

  private void closeConnection(OpcUaWriteData data) {
    if (data != null && data.connection != null) {
      data.connection.close();
      data.connection = null;
    }
  }
}
