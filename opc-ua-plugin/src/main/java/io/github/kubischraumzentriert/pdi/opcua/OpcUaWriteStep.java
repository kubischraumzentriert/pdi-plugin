package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Collections;
import java.util.List;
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
    String dataTypeField = environmentSubstitute(meta.getDataTypeField()).trim();
    try {
      String namespaceField = environmentSubstitute(meta.getNamespaceField()).trim();
      String nodeIdField = environmentSubstitute(meta.getNodeIdField()).trim();
      String valueField = environmentSubstitute(meta.getValueField()).trim();
      if (nodeIdField.isEmpty() || valueField.isEmpty() || dataTypeField.isEmpty()) {
        throw new IllegalArgumentException("Select incoming NodeId, value and data type fields.");
      }
      if (nodeIdField.equalsIgnoreCase(valueField) || nodeIdField.equalsIgnoreCase(dataTypeField)
          || valueField.equalsIgnoreCase(dataTypeField) || (!namespaceField.isEmpty()
          && (nodeIdField.equalsIgnoreCase(namespaceField) || valueField.equalsIgnoreCase(namespaceField)
          || dataTypeField.equalsIgnoreCase(namespaceField)))) {
        throw new IllegalArgumentException("NodeId, namespace, value and data type must refer to different input fields.");
      }
    } catch (Exception e) {
      logError("OPC UA Write-Konfiguration ist ungültig: " + e.getMessage(), e);
      return false;
    }

    try {
      data.connection = OpcUaConnection.create(environmentSubstitute(meta.getEndpoint()),
          environmentSubstitute(meta.getSecurityPolicy()), environmentSubstitute(meta.getSecurityMode()),
          environmentSubstitute(meta.getUsername()), environmentSubstitute(meta.getPassword()),
          environmentSubstitute(meta.getServerCertificate()), meta.isTrustAllServerCertificates());
      data.connection.getClient().connect().get(15, TimeUnit.SECONDS);
      if (meta.isTrustAllServerCertificates()
          && !"None".equalsIgnoreCase(environmentSubstitute(meta.getSecurityPolicy()).trim())) {
        logBasic("SECURITY WARNING: Trust-All is enabled. The OPC UA server certificate is not validated; "
            + "use only in a controlled test environment.");
      }
      logBasic("OPC UA Write initialized: data type field=" + dataTypeField
          + ", NodeId field=" + environmentSubstitute(meta.getNodeIdField())
          + ", value field=" + environmentSubstitute(meta.getValueField())
          + ", continue after Bad status=" + meta.isContinueOnBadStatus());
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

  @Override public boolean processRow(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) throws KettleException {
    OpcUaWriteMeta meta = (OpcUaWriteMeta) stepMetaInterface;
    OpcUaWriteData data = (OpcUaWriteData) stepDataInterface;
    Object[] row = getRow();
    if (row == null || isStopped()) {
      setOutputDone();
      return false;
    }
    incrementLinesInput();

    if (!data.inputFieldsInitialized) initializeInputFields(meta, data);

    String dataType = "<empty>";
    String nodeSpecification = "<empty>";
    String namespace;
    NodeId nodeId;
    Object typedValue;
    try {
      nodeSpecification = cellAsText(row, data.nodeIdIndex, "NodeId");
      namespace = data.namespaceIndex < 0 ? "" : optionalCellAsText(row, data.namespaceIndex);
      dataType = OpcUaWriteValueConverter.canonicalType(cellAsText(row, data.dataTypeIndex, "OPC UA data type"));
      nodeId = NodeIdSpec.resolve(nodeSpecification, namespace, data.connection.getClient());
      typedValue = OpcUaWriteValueConverter.convert(row[data.valueIndex], dataType);
    } catch (RuntimeException e) {
      throw new KettleException("OPC UA Write input is invalid for NodeId '" + nodeSpecification
          + "' and data type '" + dataType + "': " + e.getMessage(), e);
    }

    try {
      WriteValue writeValue = WriteValue.builder().nodeId(nodeId)
          .attributeId(AttributeId.Value.uid()).value(new DataValue(new Variant(typedValue))).build();
      WriteResponse response = data.connection.getClient()
          .write(Collections.singletonList(writeValue)).get(15, TimeUnit.SECONDS);
      StatusCode[] results = response.getResults();
      if (results == null || results.length != 1) {
        throw new IllegalStateException("OPC UA Write returned an unexpected number of operation statuses.");
      }
      StatusCode status = results[0];
      int inputFieldCount = data.inputRowMeta.size();
      Object[] output = new Object[inputFieldCount + 4];
      System.arraycopy(row, 0, output, 0, inputFieldCount);
      output[inputFieldCount] = nodeId.toParseableString();
      output[inputFieldCount + 1] = dataType;
      output[inputFieldCount + 2] = status.toString();
      output[inputFieldCount + 3] = status.isGood();
      putRow(data.outputRowMeta, output);
      incrementLinesOutput();

      if (!status.isGood()) {
        String message = "OPC UA Write returned " + status + " for " + nodeId.toParseableString()
            + " (" + dataType + ").";
        if (meta.isContinueOnBadStatus()) {
          logBasic("WARNING: " + message);
        } else {
          throw new KettleException(message + " The failed result row was emitted before stopping the step.");
        }
      }
      return true;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      setOutputDone();
      return false;
    } catch (KettleException e) {
      throw e;
    } catch (Exception e) {
      throw new KettleException(OpcUaConnection.describeConnectionFailure(e, "Schreiben",
          environmentSubstitute(meta.getEndpoint()), environmentSubstitute(meta.getSecurityPolicy()),
          environmentSubstitute(meta.getSecurityMode()), environmentSubstitute(meta.getUsername()),
          environmentSubstitute(meta.getPassword()), environmentSubstitute(meta.getServerCertificate()),
          meta.isTrustAllServerCertificates(), data.connection), e);
    }
  }

  @Override public void dispose(org.pentaho.di.trans.step.StepMetaInterface meta,
      StepDataInterface stepDataInterface) {
    closeConnection((OpcUaWriteData) stepDataInterface);
    super.dispose(meta, stepDataInterface);
  }

  private static int requiredField(RowMetaInterface rowMeta, String fieldName, String label) {
    String field = fieldName == null ? "" : fieldName.trim();
    if (field.isEmpty()) throw new IllegalArgumentException("Select an incoming " + label + " field.");
    int index = rowMeta.indexOfValue(field);
    if (index < 0) throw new IllegalArgumentException("Incoming " + label + " field '" + field + "' was not found.");
    return index;
  }

  private void initializeInputFields(OpcUaWriteMeta meta, OpcUaWriteData data) throws KettleException {
    data.inputRowMeta = getInputRowMeta();
    if (data.inputRowMeta == null) {
      throw new KettleException("OPC UA Write needs an upstream step that supplies NodeId, value and data type fields.");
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
    for (org.pentaho.di.core.row.ValueMetaInterface field : OpcUaWriteMeta.outputFields(getStepname())) {
      if (data.outputRowMeta.indexOfValue(field.getName()) >= 0) {
        throw new KettleException("Incoming field '" + field.getName()
            + "' conflicts with an OPC UA Write result field. Rename the upstream field.");
      }
      data.outputRowMeta.addValueMeta(field);
    }
    data.inputFieldsInitialized = true;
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
