package io.github.kubischraumzentriert.pdi.opcua;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStep;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepMeta;

final class OpcUaServerStep extends BaseStep {
  OpcUaServerStep(StepMeta stepMeta, StepDataInterface stepData, int copyNr,
      TransMeta transMeta, Trans trans) {
    super(stepMeta, stepData, copyNr, transMeta, trans);
  }

  @Override public boolean init(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) {
    if (!super.init(stepMetaInterface, stepDataInterface)) return false;
    OpcUaServerMeta meta = (OpcUaServerMeta) stepMetaInterface;
    OpcUaServerData data = (OpcUaServerData) stepDataInterface;
    try {
      String bindAddress = environmentSubstitute(meta.getBindAddress()).trim();
      String advertisedHost = environmentSubstitute(meta.getAdvertisedHost()).trim();
      int port = Integer.parseInt(environmentSubstitute(meta.getPort()).trim());
      String path = normalizePath(environmentSubstitute(meta.getPath()));
      String namespaceUri = environmentSubstitute(meta.getNamespaceUri()).trim();
      String sourceNodeIdField = environmentSubstitute(meta.getSourceNodeIdField()).trim();
      String sourceIdField = environmentSubstitute(meta.getSourceIdField()).trim();
      String sourceStateField = environmentSubstitute(meta.getSourceStateField()).trim();
      String policy = environmentSubstitute(meta.getSecurityPolicy()).trim();
      String mode = environmentSubstitute(meta.getSecurityMode()).trim();
      String username = environmentSubstitute(meta.getUsername()).trim();
      String password = environmentSubstitute(meta.getPassword());
      boolean usernameAuthenticationWithoutTransportSecurity =
          meta.isUsernameAuthenticationWithoutTransportSecurity();
      List<OpcUaPublishedVariable> variables = substituteVariables(meta.getVariables());
      List<OpcUaSourceDiagnostic> sourceDiagnostics = substituteSources(meta.getSourceDiagnostics());
      validateConfiguration(bindAddress, advertisedHost, port, namespaceUri, sourceNodeIdField,
          sourceIdField, sourceStateField, meta.isSourceDiagnosticsEnabled(), sourceDiagnostics,
          variables, policy, mode, username, password, usernameAuthenticationWithoutTransportSecurity);
      data.runtime = OpcUaServerRuntime.start(bindAddress, advertisedHost, port, path,
          namespaceUri, variables, policy, mode, username, password,
          usernameAuthenticationWithoutTransportSecurity,
          OpcUaServerRuntime.defaultSecurityDirectory(), meta.isSourceDiagnosticsEnabled(), sourceDiagnostics);
      data.serverStarted = true;
      data.inputIndexes = new LinkedHashMap<>();
      data.sourceToPublishedNodeIds = new LinkedHashMap<>();
      data.sourceNodeIdField = sourceNodeIdField;
      data.sourceIdField = sourceIdField;
      data.sourceStateField = meta.isSourceDiagnosticsEnabled() ? sourceStateField : "";
      data.diagnosticsEnabled = meta.isSourceDiagnosticsEnabled();
      data.configuredSourceIds = new java.util.HashSet<>();
      for (OpcUaSourceDiagnostic source : sourceDiagnostics) {
        data.configuredSourceIds.add(source.getSourceId());
      }
      logBasic("OPC UA Server started at opc.tcp://" + advertisedHost + ":" + port + path
          + " with namespace " + namespaceUri + " and " + variables.size() + " read-only variable(s)."
          + " SecurityPolicy=" + policy + ", mode=" + mode
          + ("None".equals(policy)
              ? (usernameAuthenticationWithoutTransportSecurity
                  ? ", username authentication enabled WITHOUT transport encryption"
                  : ", anonymous access (test mode)")
              : ", username authentication enabled; certificate="
                  + OpcUaServerRuntime.certificatePath(OpcUaServerRuntime.defaultSecurityDirectory()))
          + (sourceNodeIdField.isEmpty() ? "" : " Input mapping by field '" + sourceNodeIdField + "'.")
          + (meta.isSourceDiagnosticsEnabled() ? " Per-source diagnostics enabled for "
              + sourceDiagnostics.size() + " source(s)." : ""));
      if ("None".equals(policy)) {
        logBasic(usernameAuthenticationWithoutTransportSecurity
            ? "SECURITY WARNING: SecurityPolicy None sends username/password credentials without encryption. "
                + "They are visible to network observers. Use only on loopback or inside a trusted encrypted VPN."
            : "SECURITY WARNING: SecurityPolicy None exposes OPC UA traffic without encryption or login. "
                + "Use it only for local testing; do not bind this endpoint to an untrusted network.");
      }
      return true;
    } catch (Exception e) {
      logError("Could not start OPC UA Server. Check the bind address, port availability, namespace URI, "
          + "variable definitions, endpoint path, credentials, server certificate identity, and trusted-client "
          + "certificate directory. Secure clients must trust the server certificate.", e);
      shutdown(data);
      return false;
    }
  }

  @Override public boolean processRow(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) throws KettleException {
    OpcUaServerMeta meta = (OpcUaServerMeta) stepMetaInterface;
    OpcUaServerData data = (OpcUaServerData) stepDataInterface;
    if (isStopped()) return finish(data);

    if (!data.inputFinished) {
      Object[] row = getRow();
      if (row != null) {
        incrementLinesInput();
        try {
          updateFromRow(meta.getVariables(), data, row);
          data.runtime.refreshDiagnostics(System.currentTimeMillis());
          return true;
        } catch (Exception e) {
          shutdown(data);
          throw new KettleException("OPC UA Server could not update a configured variable from the input row: "
              + e.getMessage(), e);
        }
      }
      data.inputFinished = true;
      logBasic("OPC UA Server input ended; server remains available until the transformation is stopped.");
    }

    try {
      while (!isStopped()) {
        data.runtime.refreshDiagnostics(System.currentTimeMillis());
        Thread.sleep(250L);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    return finish(data);
  }

  private void updateFromRow(List<OpcUaPublishedVariable> variables, OpcUaServerData data,
      Object[] row) {
    if (!data.inputIndexesInitialized) initializeInputIndexes(variables, data);
    if (data.sourceNodeIdIndex >= 0) {
      if (data.sourceIdIndex >= 0) {
        updateSourceMappedVariable(variables, data, row);
        return;
      }
      updateMappedVariable(variables, data, row);
      return;
    }
    for (OpcUaPublishedVariable variable : variables) {
      Integer index = data.inputIndexes.get(variable.getNodeId());
      if (index == null) continue;
      Object input = row[index];
      if (input == null) continue;
      Object typed = OpcUaServerValueConverter.convert(input, variable.getDataType());
      data.runtime.update(variable.getNodeId(), typed);
    }
  }

  private void updateSourceMappedVariable(List<OpcUaPublishedVariable> variables,
      OpcUaServerData data, Object[] row) {
    String sourceId = rowText(row, data.sourceIdIndex);
    if (sourceId.isEmpty()) throw new IllegalArgumentException("Incoming source identifier field '"
        + data.sourceIdField + "' is empty.");
    if (data.diagnosticsEnabled && !data.configuredSourceIds.contains(sourceId)) {
      throw new IllegalArgumentException("Unknown source '" + sourceId
          + "'. Add it to the Server step's Diagnose source list.");
    }

    String stateSignal = data.sourceStateIndex < 0 ? "" : rowText(row, data.sourceStateIndex);
    if (!stateSignal.isEmpty()) {
      String state = parseSourceState(stateSignal);
      if (!data.diagnosticsEnabled) {
        throw new IllegalArgumentException("A source state field is configured, but source diagnostics are disabled.");
      }
      data.runtime.updateSourceState(sourceId, state);
    }

    String sourceNodeId = rowText(row, data.sourceNodeIdIndex);
    if (sourceNodeId.isEmpty()) {
      if (!stateSignal.isEmpty()) return;
      throw new IllegalArgumentException("Incoming row has neither a source NodeId nor an explicit source state.");
    }
    String key = sourceMappingKey(sourceId, sourceNodeId);
    String publishedNodeId = data.sourceToPublishedNodeIds.get(key);
    if (publishedNodeId == null) {
      throw new IllegalArgumentException("No published variable is mapped to source '" + sourceId
          + "' and source NodeId '" + sourceNodeId + "'. Check the source and NodeId mappings.");
    }
    OpcUaPublishedVariable variable = variableByNodeId(variables, publishedNodeId);
    Integer valueIndex = data.inputIndexes.get(publishedNodeId);
    Object input = row[valueIndex];
    if (input == null) return;

    Object typedValue = OpcUaServerValueConverter.convert(input, variable.getDataType());
    data.runtime.update(publishedNodeId, typedValue);
    if (data.diagnosticsEnabled) data.runtime.recordInput(sourceId, new java.util.Date());
    logDetailed("Mapped source '" + sourceId + "' NodeId '" + sourceNodeId
        + "' to server NodeId '" + publishedNodeId + "' using value field '"
        + variable.getInputField() + "'.");
  }

  private void updateMappedVariable(List<OpcUaPublishedVariable> variables, OpcUaServerData data,
      Object[] row) {
    Object sourceValue = row[data.sourceNodeIdIndex];
    if (sourceValue == null || String.valueOf(sourceValue).trim().isEmpty()) {
      throw new IllegalArgumentException("Incoming source NodeId field is empty.");
    }
    String sourceNodeId = String.valueOf(sourceValue).trim();
    String publishedNodeId = data.sourceToPublishedNodeIds.get(sourceNodeId);
    if (publishedNodeId == null) {
      throw new IllegalArgumentException("No published variable is mapped to incoming source NodeId '"
          + sourceNodeId + "'. Add it to the Server step's source NodeId mapping.");
    }
    OpcUaPublishedVariable variable = variableByNodeId(variables, publishedNodeId);
    Integer valueIndex = data.inputIndexes.get(publishedNodeId);
    Object input = row[valueIndex];
    if (input == null) return;
    Object typedValue = OpcUaServerValueConverter.convert(input, variable.getDataType());
    logDetailed("Mapped source NodeId '" + sourceNodeId + "' to server NodeId '"
        + publishedNodeId + "' using value field '" + variable.getInputField()
        + "' = " + typedValue + ".");
    data.runtime.update(publishedNodeId, typedValue);
  }

  private void initializeInputIndexes(List<OpcUaPublishedVariable> variables, OpcUaServerData data) {
    RowMetaInterface rowMeta = getInputRowMeta();
    String sourceField = environmentSubstitute(data.sourceNodeIdField).trim();
    if (!sourceField.isEmpty()) {
      data.sourceNodeIdIndex = rowMeta == null ? -1 : rowMeta.indexOfValue(sourceField);
      if (data.sourceNodeIdIndex < 0) {
        throw new IllegalArgumentException("Configured source NodeId field '" + sourceField
            + "' was not found in the incoming row.");
      }
    }
    String sourceIdField = environmentSubstitute(data.sourceIdField).trim();
    if (!sourceIdField.isEmpty()) {
      data.sourceIdIndex = rowMeta == null ? -1 : rowMeta.indexOfValue(sourceIdField);
      if (data.sourceIdIndex < 0) {
        throw new IllegalArgumentException("Configured source identifier field '" + sourceIdField
            + "' was not found in the incoming row.");
      }
    }
    String stateField = environmentSubstitute(data.sourceStateField).trim();
    if (!stateField.isEmpty()) {
      data.sourceStateIndex = rowMeta == null ? -1 : rowMeta.indexOfValue(stateField);
      if (data.sourceStateIndex < 0) {
        throw new IllegalArgumentException("Configured source state field '" + stateField
            + "' was not found in the incoming row.");
      }
    }
    for (OpcUaPublishedVariable variable : variables) {
      String field = environmentSubstitute(variable.getInputField()).trim();
      if (field.isEmpty()) {
        if (data.sourceNodeIdIndex >= 0) {
          throw new IllegalArgumentException("No value input field is configured for published variable '"
              + variable.getBrowseName() + "'.");
        }
        continue;
      }
      int index = rowMeta == null ? -1 : rowMeta.indexOfValue(field);
      if (index < 0) throw new IllegalArgumentException("Configured input field '" + field
          + "' for variable '" + variable.getBrowseName() + "' was not found in the incoming row.");
      data.inputIndexes.put(variable.getNodeId(), index);
      if (data.sourceNodeIdIndex >= 0) {
        String key = data.sourceIdIndex >= 0
            ? sourceMappingKey(variable.getSourceId(), variable.getSourceNodeId())
            : variable.getSourceNodeId();
        data.sourceToPublishedNodeIds.put(key, variable.getNodeId());
      }
    }
    data.inputIndexesInitialized = true;
  }

  private static String rowText(Object[] row, int index) {
    if (index < 0 || index >= row.length || row[index] == null) return "";
    return String.valueOf(row[index]).trim();
  }

  private static String parseSourceState(String value) {
    if ("CONNECTED".equalsIgnoreCase(value.trim())) return "CONNECTED";
    if ("DISCONNECTED".equalsIgnoreCase(value.trim())) return "DISCONNECTED";
    if ("UNKNOWN".equalsIgnoreCase(value.trim())) return "UNKNOWN";
    throw new IllegalArgumentException("Source state '" + value
        + "' is not recognized. Use CONNECTED or DISCONNECTED, or leave it empty for UNKNOWN.");
  }

  private static String sourceMappingKey(String sourceId, String sourceNodeId) {
    return sourceId + "\u0000" + sourceNodeId;
  }

  private static OpcUaPublishedVariable variableByNodeId(List<OpcUaPublishedVariable> variables,
      String nodeId) {
    return variables.stream().filter(candidate -> candidate.getNodeId().equals(nodeId)).findFirst()
        .orElseThrow(() -> new IllegalStateException("Mapped server variable '" + nodeId
            + "' is not configured."));
  }

  private boolean finish(OpcUaServerData data) {
    shutdown(data);
    setOutputDone();
    return false;
  }

  @Override public void dispose(org.pentaho.di.trans.step.StepMetaInterface stepMetaInterface,
      StepDataInterface stepDataInterface) {
    shutdown((OpcUaServerData) stepDataInterface);
    super.dispose(stepMetaInterface, stepDataInterface);
  }

  private void shutdown(OpcUaServerData data) {
    if (data != null && data.runtime != null) {
      data.runtime.shutdown();
      data.runtime = null;
      data.serverStarted = false;
    }
  }

  private List<OpcUaPublishedVariable> substituteVariables(List<OpcUaPublishedVariable> source) {
    List<OpcUaPublishedVariable> result = new java.util.ArrayList<>();
    if (source == null) return result;
    for (OpcUaPublishedVariable variable : source) {
      result.add(new OpcUaPublishedVariable(variable.getNodeId(), variable.getBrowseName(),
          variable.getDataType(), environmentSubstitute(variable.getInputField()),
          environmentSubstitute(variable.getInitialValue()),
          environmentSubstitute(variable.getSourceId()), variable.getSourceNodeId()));
    }
    return result;
  }

  private List<OpcUaSourceDiagnostic> substituteSources(List<OpcUaSourceDiagnostic> source) {
    List<OpcUaSourceDiagnostic> result = new java.util.ArrayList<>();
    if (source == null) return result;
    for (OpcUaSourceDiagnostic diagnostic : source) {
      result.add(new OpcUaSourceDiagnostic(environmentSubstitute(diagnostic.getSourceId()),
          diagnostic.getMaxAgeMs()));
    }
    return result;
  }

  static void validateConfiguration(String bindAddress, String host, int port,
      String namespaceUri, String sourceNodeIdField, String sourceIdField, String sourceStateField,
      boolean diagnosticsEnabled, List<OpcUaSourceDiagnostic> sourceDiagnostics,
      List<OpcUaPublishedVariable> variables,
      String policy, String mode, String username, String password,
      boolean usernameAuthenticationWithoutTransportSecurity) {
    if (bindAddress.isEmpty() || host.isEmpty()) throw new IllegalArgumentException("Bind address and advertised host are required.");
    if (port < 1 || port > 65535) throw new IllegalArgumentException("Port must be between 1 and 65535.");
    boolean noSecurity = "None".equals(policy);
    if (noSecurity && !"None".equals(mode)) {
      throw new IllegalArgumentException("SecurityPolicy None requires Message security mode None.");
    }
    if (!noSecurity && ("None".equals(mode) || mode.isEmpty())) {
      throw new IllegalArgumentException("A secure SecurityPolicy requires Sign or SignAndEncrypt.");
    }
    boolean usernameAuthentication = !noSecurity || usernameAuthenticationWithoutTransportSecurity;
    if (usernameAuthentication && (username.isEmpty() || password.isEmpty())) {
      throw new IllegalArgumentException("Username/password authentication requires both values. "
          + "For an environment variable, enter its reference such as ${OPCUA_SERVER_PASSWORD}.");
    }
    if (usernameAuthentication && password.matches("\\$\\{[A-Za-z0-9_.-]+}")) {
      throw new IllegalArgumentException("The configured OPC UA server password variable is unresolved. "
          + "Provide it to the PDI process environment before starting the transformation.");
    }
    if (!namespaceUri.startsWith("urn:") && !namespaceUri.startsWith("http://")
        && !namespaceUri.startsWith("https://")) {
      throw new IllegalArgumentException("Namespace URI must start with urn:, http://, or https://.");
    }
    if (variables == null || variables.isEmpty()) throw new IllegalArgumentException("Configure at least one OPC UA variable.");
    Map<String, Boolean> nodeIds = new LinkedHashMap<>();
    Map<String, Boolean> sourceMappings = new LinkedHashMap<>();
    Map<String, Boolean> sourceIds = new LinkedHashMap<>();
    if (!sourceIdField.isEmpty() && sourceNodeIdField.isEmpty()) {
      throw new IllegalArgumentException("Configure the incoming source NodeId field when using a source identifier field.");
    }
    if (diagnosticsEnabled && sourceIdField.isEmpty()) {
      throw new IllegalArgumentException("Source diagnostics require an incoming source identifier field.");
    }
    if (diagnosticsEnabled && (sourceDiagnostics == null || sourceDiagnostics.isEmpty())) {
      throw new IllegalArgumentException("Source diagnostics are enabled, but no sources are configured.");
    }
    if (sourceDiagnostics != null) {
      for (OpcUaSourceDiagnostic diagnostic : sourceDiagnostics) {
        if (diagnostic.getSourceId().isEmpty()) throw new IllegalArgumentException("Every diagnostic source needs an identifier.");
        if (diagnostic.getMaxAgeMs() < 0) throw new IllegalArgumentException("Maximum source age must be zero or greater.");
        if (sourceIds.put(diagnostic.getSourceId(), Boolean.TRUE) != null) {
          throw new IllegalArgumentException("Duplicate diagnostic source identifier '" + diagnostic.getSourceId() + "'.");
        }
      }
    }
    for (OpcUaPublishedVariable variable : variables) {
      if (variable.getNodeId().isEmpty() || variable.getBrowseName().isEmpty()) {
        throw new IllegalArgumentException("Every variable needs a NodeId and browse name.");
      }
      if (nodeIds.put(variable.getNodeId(), Boolean.TRUE) != null) {
        throw new IllegalArgumentException("Duplicate NodeId '" + variable.getNodeId() + "'.");
      }
      OpcUaWriteValueConverter.canonicalType(variable.getDataType());
      OpcUaServerValueConverter.convertInitialValue(variable.getInitialValue(), variable.getDataType());
      if (!variable.getSourceNodeId().isEmpty()) {
        if (sourceIdField.isEmpty() && !variable.getSourceId().isEmpty()) {
          throw new IllegalArgumentException("Variable '" + variable.getBrowseName()
              + "' has a source identifier, but no incoming source identifier field is configured.");
        }
        if (!sourceIdField.isEmpty() && variable.getSourceId().isEmpty()) {
          throw new IllegalArgumentException("Variable '" + variable.getBrowseName()
              + "' needs a source identifier for composite source mapping.");
        }
        if (diagnosticsEnabled && !sourceIds.containsKey(variable.getSourceId())) {
          throw new IllegalArgumentException("Variable '" + variable.getBrowseName()
              + "' refers to source '" + variable.getSourceId() + "', which is missing from Diagnose.");
        }
        String key = sourceIdField.isEmpty() ? variable.getSourceNodeId()
            : sourceMappingKey(variable.getSourceId(), variable.getSourceNodeId());
        if (sourceMappings.put(key, Boolean.TRUE) != null) {
          throw new IllegalArgumentException("Duplicate source mapping for '" + variable.getSourceId()
              + "' / '" + variable.getSourceNodeId() + "'.");
        }
        if (variable.getInputField().isEmpty()) {
          throw new IllegalArgumentException("A value input field is required for mapped variable '"
              + variable.getBrowseName() + "'.");
        }
      }
    }
    if (!sourceNodeIdField.isEmpty() && sourceMappings.size() != variables.size()) {
      throw new IllegalArgumentException("When mapping by source NodeId, every published variable needs "
          + "a unique source NodeId and a value input field.");
    }
    if (sourceNodeIdField.isEmpty() && !sourceMappings.isEmpty()) {
      throw new IllegalArgumentException("Configure the incoming source NodeId field to use source NodeId mappings.");
    }
  }

  private static String normalizePath(String value) {
    String path = value == null ? "" : value.trim();
    if (path.isEmpty()) path = "/pdi/";
    if (!path.startsWith("/")) path = "/" + path;
    if (!path.endsWith("/")) path += "/";
    return path;
  }

}
