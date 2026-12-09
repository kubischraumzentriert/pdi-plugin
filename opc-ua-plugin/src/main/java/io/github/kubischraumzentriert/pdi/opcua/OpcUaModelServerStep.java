package io.github.kubischraumzentriert.pdi.opcua;

import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStep;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepMeta;

final class OpcUaModelServerStep extends BaseStep {
  OpcUaModelServerStep(StepMeta stepMeta, StepDataInterface stepData, int copyNr,
      TransMeta transMeta, Trans trans) { super(stepMeta, stepData, copyNr, transMeta, trans); }

  @Override public boolean init(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) {
    if (!super.init(stepMetaInterface, stepDataInterface)) return false;
    OpcUaModelServerMeta meta = (OpcUaModelServerMeta) stepMetaInterface;
    OpcUaModelServerData data = (OpcUaModelServerData) stepDataInterface;
    try {
      data.model = OpcUaModelNodeSet.load(environmentSubstitute(meta.getModelFile()));
      validateBindings(data.model, meta.getBindings());
      initializeBindingIndexes(meta, data);
      int port = Integer.parseInt(environmentSubstitute(meta.getPort()).trim());
      if (port < 1 || port > 65535) throw new IllegalArgumentException("Port must be from 1 through 65535.");
      String policy = environmentSubstitute(meta.getSecurityPolicy()).trim();
      String mode = environmentSubstitute(meta.getSecurityMode()).trim();
      String username = environmentSubstitute(meta.getUsername()).trim();
      String password = environmentSubstitute(meta.getPassword());
      data.runtime = OpcUaServerRuntime.startModel(
          environmentSubstitute(meta.getBindAddress()).trim(),
          environmentSubstitute(meta.getAdvertisedHost()).trim(), port,
          normalizePath(environmentSubstitute(meta.getPath())), OpcUaModelNodeSet.MODEL_URI,
          policy, mode, username, password, meta.isUsernameAuthenticationWithoutTransportSecurity(),
          OpcUaServerRuntime.defaultSecurityDirectory(), data.model);
      logBasic("OPC UA Model Server " + OpcUaModelNodeSet.MACHINERY_VERSION
          + " started at opc.tcp://" + environmentSubstitute(meta.getAdvertisedHost()) + ":" + port
          + normalizePath(environmentSubstitute(meta.getPath())) + " with " + data.model.getNodes().size()
          + " NodeSet2 nodes. Model namespace indexes were resolved by URI. Live targets start without a Good value.");
      return true;
    } catch (Exception e) {
      logError("Could not start OPC UA Model Server. Check NodeSet2 syntax and local model dependencies, "
          + "target namespace URI/typed NodeId bindings, input fields, endpoint and security settings.", e);
      if (data.runtime != null) data.runtime.shutdown();
      return false;
    }
  }

  private void initializeBindingIndexes(OpcUaModelServerMeta meta, OpcUaModelServerData data) throws Exception {
    RowMetaInterface rowMeta = getInputRowMeta();
    if (rowMeta == null) rowMeta = getTransMeta().getPrevStepFields(getStepMeta());
    if (rowMeta == null) throw new IllegalArgumentException(
        "PDI could not determine the incoming row fields before the OPC UA Model Server starts.");
    data.sourceIdIndex = index(rowMeta, environmentSubstitute(meta.getSourceIdField()), "source identifier");
    data.sourceNodeIdIndex = index(rowMeta, environmentSubstitute(meta.getSourceNodeIdField()), "source NodeId");
    for (OpcUaModelBinding binding : meta.getBindings()) {
      String field = environmentSubstitute(binding.getInputField()).trim();
      int valueIndex = index(rowMeta, field, "value input");
      OpcUaModelNodeSet.ModelNode target = data.model.findNode(binding.getTargetNamespaceUri(), binding.getTargetNodeId());
      validateInputType(rowMeta.getValueMeta(valueIndex), target, field);
      data.fieldIndexes.put(field, valueIndex);
      data.bindingsBySource.put(binding.sourceKey(), binding);
    }
  }

  private static void validateInputType(org.pentaho.di.core.row.ValueMetaInterface input,
      OpcUaModelNodeSet.ModelNode target, String field) {
    String targetType = OpcUaModelNodeSet.dataTypeName(target.dataType);
    int inputType = input.getType();
    boolean compatible;
    if ("String".equals(targetType)) compatible = inputType == org.pentaho.di.core.row.ValueMetaInterface.TYPE_STRING;
    else if ("Boolean".equals(targetType)) compatible = inputType == org.pentaho.di.core.row.ValueMetaInterface.TYPE_BOOLEAN;
    else if ("Double".equals(targetType) || "Float".equals(targetType)) {
      compatible = inputType == org.pentaho.di.core.row.ValueMetaInterface.TYPE_NUMBER
          || inputType == org.pentaho.di.core.row.ValueMetaInterface.TYPE_INTEGER
          || inputType == org.pentaho.di.core.row.ValueMetaInterface.TYPE_BIGNUMBER;
    } else {
      compatible = inputType == org.pentaho.di.core.row.ValueMetaInterface.TYPE_INTEGER
          || inputType == org.pentaho.di.core.row.ValueMetaInterface.TYPE_NUMBER;
    }
    if (!compatible) throw new IllegalArgumentException("PDI input field '" + field
        + "' has an incompatible type for target DataType '" + targetType + "'.");
  }

  private int index(RowMetaInterface meta, String field, String role) {
    if (field == null || field.trim().isEmpty()) throw new IllegalArgumentException("Configure the " + role + " field.");
    int index = meta == null ? -1 : meta.indexOfValue(field.trim());
    if (index < 0) throw new IllegalArgumentException("Configured " + role + " field '" + field + "' was not found in the incoming row.");
    return index;
  }

  @Override public boolean processRow(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) throws KettleException {
    OpcUaModelServerMeta meta = (OpcUaModelServerMeta) stepMetaInterface;
    OpcUaModelServerData data = (OpcUaModelServerData) stepDataInterface;
    if (isStopped()) return finish(data);
    if (!data.inputFinished) {
      Object[] row = getRow();
      if (row != null) {
        incrementLinesInput();
        try { updateFromRow(row, data); }
        catch (Exception e) {
          shutdown(data);
          throw new KettleException("OPC UA Model Server rejected an input row: " + e.getMessage(), e);
        }
        return true;
      }
      data.inputFinished = true;
      logBasic("OPC UA Model Server input ended; server remains available until the transformation is stopped.");
    }
    try { while (!isStopped()) Thread.sleep(250L); }
    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    return finish(data);
  }

  private void updateFromRow(Object[] row, OpcUaModelServerData data) {
    String sourceId = text(row, data.sourceIdIndex);
    String sourceNodeId = text(row, data.sourceNodeIdIndex);
    if (sourceId.isEmpty() || sourceNodeId.isEmpty()) throw new IllegalArgumentException(
        "Incoming source identifier and source NodeId must both be populated.");
    OpcUaModelBinding binding = data.bindingsBySource.get(sourceId + "|" + sourceNodeId);
    if (binding == null) throw new IllegalArgumentException("No model binding exists for source '"
        + sourceId + "' and NodeId '" + sourceNodeId + "'.");
    Integer index = data.fieldIndexes.get(environmentSubstitute(binding.getInputField()).trim());
    Object input = row[index];
    if (input == null) return;
    OpcUaModelNodeSet.ModelNode target = data.model.findNode(binding.getTargetNamespaceUri(), binding.getTargetNodeId());
    String typeName = OpcUaModelNodeSet.dataTypeName(target.dataType);
    Object value = OpcUaServerValueConverter.convert(input, typeName);
    data.runtime.updateModelVariable(binding.getTargetNamespaceUri(), binding.getTargetNodeId(), value);
    incrementLinesOutput();
  }

  private static String text(Object[] row, int index) {
    return index < 0 || index >= row.length || row[index] == null ? "" : String.valueOf(row[index]).trim();
  }

  static void validateBindings(OpcUaModelNodeSet model, java.util.List<OpcUaModelBinding> bindings) {
    if (bindings == null || bindings.isEmpty()) throw new IllegalArgumentException("At least one model binding is required.");
    Map<String, String> sources = new LinkedHashMap<>();
    java.util.Set<String> targets = new java.util.HashSet<>();
    for (OpcUaModelBinding binding : bindings) {
      if (binding.getSourceId().isEmpty() || binding.getSourceNodeId().isEmpty() || binding.getInputField().isEmpty()) {
        throw new IllegalArgumentException("Each mapping needs source identifier, source NodeId and PDI input field.");
      }
      OpcUaModelNodeSet.ModelNode target = model.findNode(binding.getTargetNamespaceUri(), binding.getTargetNodeId());
      if (target == null || !"UAVariable".equals(target.kind)) throw new IllegalArgumentException(
          "Target is not a variable in the loaded model: nsu=" + binding.getTargetNamespaceUri() + "|" + binding.getTargetNodeId());
      if (target.value != null) throw new IllegalArgumentException("Static model values cannot be live-bound: " + binding.getTargetNodeId());
      if (!sources.containsKey(binding.sourceKey())) sources.put(binding.sourceKey(), binding.targetKey());
      else throw new IllegalArgumentException("Source '" + binding.sourceKey() + "' maps more than once; each source signal must have one target.");
      if (!targets.add(binding.targetKey())) throw new IllegalArgumentException("Model target is assigned by multiple input bindings: " + binding.targetKey());
    }
  }

  private boolean finish(OpcUaModelServerData data) {
    shutdown(data); setOutputDone(); return false;
  }
  private void shutdown(OpcUaModelServerData data) {
    if (data.runtime != null) { data.runtime.shutdown(); data.runtime = null; }
  }
  private static String normalizePath(String value) {
    String path = value == null ? "/model/" : value.trim();
    if (!path.startsWith("/")) path = "/" + path;
    if (!path.endsWith("/")) path += "/";
    return path;
  }
}
