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
      String policy = environmentSubstitute(meta.getSecurityPolicy()).trim();
      String mode = environmentSubstitute(meta.getSecurityMode()).trim();
      String username = environmentSubstitute(meta.getUsername()).trim();
      String password = environmentSubstitute(meta.getPassword());
      boolean usernameAuthenticationWithoutTransportSecurity =
          meta.isUsernameAuthenticationWithoutTransportSecurity();
      List<OpcUaPublishedVariable> variables = substituteVariables(meta.getVariables());
      validateConfiguration(bindAddress, advertisedHost, port, namespaceUri, sourceNodeIdField, variables,
          policy, mode, username, password, usernameAuthenticationWithoutTransportSecurity);
      data.runtime = OpcUaServerRuntime.start(bindAddress, advertisedHost, port, path,
          namespaceUri, variables, policy, mode, username, password,
          usernameAuthenticationWithoutTransportSecurity,
          OpcUaServerRuntime.defaultSecurityDirectory());
      data.serverStarted = true;
      data.inputIndexes = new LinkedHashMap<>();
      data.sourceToPublishedNodeIds = new LinkedHashMap<>();
      data.sourceNodeIdField = sourceNodeIdField;
      logBasic("OPC UA Server started at opc.tcp://" + advertisedHost + ":" + port + path
          + " with namespace " + namespaceUri + " and " + variables.size() + " read-only variable(s)."
          + " SecurityPolicy=" + policy + ", mode=" + mode
          + ("None".equals(policy)
              ? (usernameAuthenticationWithoutTransportSecurity
                  ? ", username authentication enabled WITHOUT transport encryption"
                  : ", anonymous access (test mode)")
              : ", username authentication enabled; certificate="
                  + OpcUaServerRuntime.certificatePath(OpcUaServerRuntime.defaultSecurityDirectory()))
          + (sourceNodeIdField.isEmpty() ? "" : " Input mapping by field '" + sourceNodeIdField + "'."));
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
      while (!isStopped()) Thread.sleep(250L);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    return finish(data);
  }

  private void updateFromRow(List<OpcUaPublishedVariable> variables, OpcUaServerData data,
      Object[] row) {
    if (!data.inputIndexesInitialized) initializeInputIndexes(variables, data);
    if (data.sourceNodeIdIndex >= 0) {
      updateMappedVariable(variables, data, row);
      return;
    }
    for (OpcUaPublishedVariable variable : variables) {
      Integer index = data.inputIndexes.get(variable.getNodeId());
      if (index == null) continue;
      Object input = row[index];
      if (input == null) throw new IllegalArgumentException("Input field '" + variable.getInputField()
          + "' is null for variable '" + variable.getBrowseName() + "'.");
      Object typed = OpcUaServerValueConverter.convert(input, variable.getDataType());
      data.runtime.update(variable.getNodeId(), typed);
    }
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
    OpcUaPublishedVariable variable = variables.stream()
        .filter(candidate -> candidate.getNodeId().equals(publishedNodeId)).findFirst()
        .orElseThrow(() -> new IllegalStateException("Mapped server variable '" + publishedNodeId
            + "' is not configured."));
    Integer valueIndex = data.inputIndexes.get(publishedNodeId);
    Object input = row[valueIndex];
    if (input == null) {
      throw new IllegalArgumentException("Input field '" + variable.getInputField()
          + "' is null for variable '" + variable.getBrowseName() + "'.");
    }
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
        data.sourceToPublishedNodeIds.put(variable.getSourceNodeId(), variable.getNodeId());
      }
    }
    data.inputIndexesInitialized = true;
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
          environmentSubstitute(variable.getInitialValue()), variable.getSourceNodeId()));
    }
    return result;
  }

  private static void validateConfiguration(String bindAddress, String host, int port,
      String namespaceUri, String sourceNodeIdField, List<OpcUaPublishedVariable> variables,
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
    Map<String, Boolean> sourceNodeIds = new LinkedHashMap<>();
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
        if (sourceNodeIds.put(variable.getSourceNodeId(), Boolean.TRUE) != null) {
          throw new IllegalArgumentException("Duplicate source NodeId mapping '"
              + variable.getSourceNodeId() + "'.");
        }
        if (variable.getInputField().isEmpty()) {
          throw new IllegalArgumentException("A value input field is required for mapped variable '"
              + variable.getBrowseName() + "'.");
        }
      }
    }
    if (!sourceNodeIdField.isEmpty() && sourceNodeIds.size() != variables.size()) {
      throw new IllegalArgumentException("When mapping by source NodeId, every published variable needs "
          + "a unique source NodeId and a value input field.");
    }
    if (sourceNodeIdField.isEmpty() && !sourceNodeIds.isEmpty()) {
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
