package io.github.kubischraumzentriert.pdi.opcua;

import java.util.List;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.database.DatabaseMeta;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.exception.KettleStepException;
import org.pentaho.di.core.exception.KettleXMLException;
import org.pentaho.di.core.encryption.Encr;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.variables.VariableSpace;
import org.pentaho.di.core.xml.XMLHandler;
import org.eclipse.swt.widgets.Shell;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStepMeta;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.trans.step.StepInterface;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.w3c.dom.Node;

@Step(id = "OpcUaRead", name = "OPC UA Read", description = "OPC UA Read v0.10.1-SNAPSHOT: Reads selected nodes by polling, trigger subscription, or input rows. Trust All is in the Sicherheit tab.",
    categoryDescription = "i18n:org.pentaho.di.trans.step:BaseStep.Category.Input",
    image = "io/github/kubischraumzentriert/pdi/opcua/opcua.svg")
public class OpcUaReadMeta extends BaseStepMeta implements StepMetaInterface {
  private String endpoint = "opc.tcp://127.0.0.1:4841/wii/";
  private String namespaceUri = "";
  private String nodeIds = "Sequence";
  private boolean nodeIdsFromInput;
  private String nodeIdField = "node_id";
  private String namespaceUriField = "namespace_uri";
  private boolean namespaceIndexFromInput;
  private String pollingIntervalMs = "1000";
  private String pollCount = "1";
  private boolean pollingEnabled;
  private boolean batchReadEnabled;
  private boolean triggerEnabled;
  private boolean routeBadStatusToError;
  private boolean routeUncertainStatusToError;
  private boolean reportCaptureGaps;
  private String triggerNodeId = "";
  private String triggerDeadband = "0";
  private String triggerPublishingIntervalMs = "250";
  private String securityPolicy = "None";
  private String securityMode = "None";
  private String username = "";
  private String password = "";
  private boolean passwordVariable;
  private String serverCertificate = "";
  private boolean trustAllServerCertificates;

  @Override public void setDefault() {
    endpoint = "opc.tcp://127.0.0.1:4841/wii/";
    namespaceUri = "";
    nodeIds = "Sequence";
    nodeIdsFromInput = false;
    nodeIdField = "node_id";
    namespaceUriField = "namespace_uri";
    namespaceIndexFromInput = false;
    pollingIntervalMs = "1000";
    pollCount = "1";
    pollingEnabled = false;
    batchReadEnabled = false;
    triggerEnabled = false;
    routeBadStatusToError = false;
    routeUncertainStatusToError = false;
    reportCaptureGaps = false;
    triggerNodeId = "";
    triggerDeadband = "0";
    triggerPublishingIntervalMs = "250";
    securityPolicy = "None";
    securityMode = "None";
    username = "";
    password = "";
    passwordVariable = false;
    serverCertificate = "";
    trustAllServerCertificates = false;
  }

  @Override public String getXML() throws KettleException {
    return "\n" + XMLHandler.addTagValue("endpoint", endpoint)
        + XMLHandler.addTagValue("namespaceUri", namespaceUri)
        + XMLHandler.addTagValue("nodeIds", nodeIds)
        + XMLHandler.addTagValue("nodeIdsFromInput", nodeIdsFromInput)
        + XMLHandler.addTagValue("nodeIdField", nodeIdField)
        + XMLHandler.addTagValue("namespaceUriField", namespaceUriField)
        + XMLHandler.addTagValue("namespaceIndexFromInput", namespaceIndexFromInput)
        + XMLHandler.addTagValue("pollingIntervalMs", pollingIntervalMs)
        + XMLHandler.addTagValue("pollCount", pollCount)
        + XMLHandler.addTagValue("pollingEnabled", pollingEnabled)
        + XMLHandler.addTagValue("batchReadEnabled", batchReadEnabled)
        + XMLHandler.addTagValue("triggerEnabled", triggerEnabled)
        + XMLHandler.addTagValue("routeBadStatusToError", routeBadStatusToError)
        + XMLHandler.addTagValue("routeUncertainStatusToError", routeUncertainStatusToError)
        + XMLHandler.addTagValue("reportCaptureGaps", reportCaptureGaps)
        + XMLHandler.addTagValue("triggerNodeId", triggerNodeId)
        + XMLHandler.addTagValue("triggerDeadband", triggerDeadband)
        + XMLHandler.addTagValue("triggerPublishingIntervalMs", triggerPublishingIntervalMs)
        + XMLHandler.addTagValue("securityPolicy", securityPolicy)
        + XMLHandler.addTagValue("securityMode", securityMode)
        + XMLHandler.addTagValue("username", username)
        + XMLHandler.addTagValue("password", password == null || password.isEmpty()
            ? "" : Encr.encryptPasswordIfNotUsingVariables(password))
        + XMLHandler.addTagValue("passwordVariable", passwordVariable)
        + XMLHandler.addTagValue("serverCertificate", serverCertificate)
        + XMLHandler.addTagValue("trustAllServerCertificates", trustAllServerCertificates);
  }

  @Override public void loadXML(Node stepNode, List<DatabaseMeta> databases, java.util.Map<String, org.pentaho.di.core.Counter> counters)
      throws KettleXMLException {
    endpoint = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "endpoint"));
    namespaceUri = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "namespaceUri"));
    nodeIds = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "nodeIds"));
    nodeIdsFromInput = PdiXmlBoolean.parse(
        XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "nodeIdsFromInput")));
    nodeIdField = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "nodeIdField"));
    namespaceUriField = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "namespaceUriField"));
    namespaceIndexFromInput = PdiXmlBoolean.parse(
        XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "namespaceIndexFromInput")));
    pollingIntervalMs = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "pollingIntervalMs"));
    pollCount = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "pollCount"));
    String storedPollingEnabled = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "pollingEnabled"));
    pollingEnabled = PdiXmlBoolean.parse(storedPollingEnabled);
    batchReadEnabled = PdiXmlBoolean.parse(
        XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "batchReadEnabled")));
    triggerEnabled = PdiXmlBoolean.parse(XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "triggerEnabled")));
    routeBadStatusToError = PdiXmlBoolean.parse(
        XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "routeBadStatusToError")));
    routeUncertainStatusToError = PdiXmlBoolean.parse(
        XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "routeUncertainStatusToError")));
    reportCaptureGaps = PdiXmlBoolean.parse(
        XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "reportCaptureGaps")));
    triggerNodeId = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "triggerNodeId"));
    triggerDeadband = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "triggerDeadband"));
    triggerPublishingIntervalMs = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "triggerPublishingIntervalMs"));
    securityPolicy = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "securityPolicy"));
    securityMode = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "securityMode"));
    username = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "username"));
    String storedPassword = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "password"));
    password = Encr.decryptPasswordOptionallyEncrypted(storedPassword);
    String storedPasswordVariable = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "passwordVariable"));
    passwordVariable = storedPasswordVariable == null
        ? password != null && password.matches("\\$\\{[A-Za-z0-9_.-]+}")
        : PdiXmlBoolean.parse(storedPasswordVariable);
    serverCertificate = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "serverCertificate"));
    trustAllServerCertificates = PdiXmlBoolean.parse(
        XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "trustAllServerCertificates")));
    if (endpoint == null) endpoint = "opc.tcp://127.0.0.1:4841/wii/";
    namespaceUri = namespaceUriOrEmpty(namespaceUri);
    if (nodeIds == null) nodeIds = "Sequence";
    if (nodeIdField == null) nodeIdField = "node_id";
    if (namespaceUriField == null) namespaceUriField = "namespace_uri";
    if (pollingIntervalMs == null) pollingIntervalMs = "1000";
    if (pollCount == null) pollCount = "1";
    if (triggerNodeId == null) triggerNodeId = "";
    if (triggerDeadband == null) triggerDeadband = "0";
    if (triggerPublishingIntervalMs == null) triggerPublishingIntervalMs = "250";
    if (securityPolicy == null) securityPolicy = "None";
    if (securityMode == null) securityMode = "None";
    if (username == null) username = "";
    if (password == null) password = "";
    if (serverCertificate == null) serverCertificate = "";
  }

  @Override public void getFields(RowMetaInterface rowMeta, String origin, RowMetaInterface[] info,
      StepMeta nextStep, VariableSpace space) throws KettleStepException {
    String prefix = nodeIdsFromInput ? "opcua_" : "";
    for (ValueMetaInterface field : OpcUaOutputSchema.fields(origin, prefix, reportCaptureGaps)) {
      if (nodeIdsFromInput && rowMeta.indexOfValue(field.getName()) >= 0) {
        throw new KettleStepException("Incoming field '" + field.getName()
            + "' conflicts with an OPC UA output field. Rename the upstream field or choose fixed NodeIds.");
      }
      rowMeta.addValueMeta(field);
    }
  }

  @Override public StepInterface getStep(StepMeta stepMeta, StepDataInterface stepData,
      int copyNr, TransMeta transMeta, Trans trans) {
    return new OpcUaReadStep(stepMeta, stepData, copyNr, transMeta, trans);
  }

  @Override public StepDataInterface getStepData() { return new OpcUaReadData(); }
  @Override public boolean supportsErrorHandling() { return true; }
  @Override public String getDialogClassName() { return OpcUaReadDialog.class.getName(); }

  public StepDialogInterface getDialog(Shell shell, StepMetaInterface meta, TransMeta transMeta, String name) {
    return new OpcUaReadDialog(shell, meta, transMeta, name);
  }

  public String getEndpoint() { return endpoint; }
  public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
  public String getNamespaceUri() { return namespaceUri; }
  public void setNamespaceUri(String namespaceUri) { this.namespaceUri = namespaceUri; }
  static String namespaceUriOrEmpty(String value) { return value == null ? "" : value; }
  public String getNodeIds() { return nodeIds; }
  public void setNodeIds(String nodeIds) { this.nodeIds = nodeIds; }
  public boolean isNodeIdsFromInput() { return nodeIdsFromInput; }
  public void setNodeIdsFromInput(boolean value) { nodeIdsFromInput = value; }
  public String getNodeIdField() { return nodeIdField; }
  public void setNodeIdField(String value) { nodeIdField = value; }
  public String getNamespaceUriField() { return namespaceUriField; }
  public void setNamespaceUriField(String value) { namespaceUriField = value; }
  public boolean isNamespaceIndexFromInput() { return namespaceIndexFromInput; }
  public void setNamespaceIndexFromInput(boolean value) { namespaceIndexFromInput = value; }
  public String getPollingIntervalMs() { return pollingIntervalMs; }
  public void setPollingIntervalMs(String pollingIntervalMs) { this.pollingIntervalMs = pollingIntervalMs; }
  public String getPollCount() { return pollCount; }
  public void setPollCount(String pollCount) { this.pollCount = pollCount; }
  public boolean isPollingEnabled() { return pollingEnabled; }
  public void setPollingEnabled(boolean pollingEnabled) { this.pollingEnabled = pollingEnabled; }
  public boolean isBatchReadEnabled() { return batchReadEnabled; }
  public void setBatchReadEnabled(boolean value) { batchReadEnabled = value; }
  public boolean isTriggerEnabled() { return triggerEnabled; }
  public void setTriggerEnabled(boolean triggerEnabled) { this.triggerEnabled = triggerEnabled; }
  public boolean isRouteBadStatusToError() { return routeBadStatusToError; }
  public void setRouteBadStatusToError(boolean value) { routeBadStatusToError = value; }
  public boolean isRouteUncertainStatusToError() { return routeUncertainStatusToError; }
  public void setRouteUncertainStatusToError(boolean value) { routeUncertainStatusToError = value; }
  public boolean isReportCaptureGaps() { return reportCaptureGaps; }
  public void setReportCaptureGaps(boolean value) { reportCaptureGaps = value; }
  public String getTriggerNodeId() { return triggerNodeId; }
  public void setTriggerNodeId(String triggerNodeId) { this.triggerNodeId = triggerNodeId; }
  public String getTriggerDeadband() { return triggerDeadband; }
  public void setTriggerDeadband(String triggerDeadband) { this.triggerDeadband = triggerDeadband; }
  public String getTriggerPublishingIntervalMs() { return triggerPublishingIntervalMs; }
  public void setTriggerPublishingIntervalMs(String value) { this.triggerPublishingIntervalMs = value; }
  public String getSecurityPolicy() { return securityPolicy; }
  public void setSecurityPolicy(String securityPolicy) { this.securityPolicy = securityPolicy; }
  public String getSecurityMode() { return securityMode; }
  public void setSecurityMode(String securityMode) { this.securityMode = securityMode; }
  public String getUsername() { return username; }
  public void setUsername(String username) { this.username = username; }
  public String getPassword() { return password; }
  public void setPassword(String password) { this.password = password; }
  public boolean isPasswordVariable() { return passwordVariable; }
  public void setPasswordVariable(boolean passwordVariable) { this.passwordVariable = passwordVariable; }
  public String getServerCertificate() { return serverCertificate; }
  public void setServerCertificate(String serverCertificate) { this.serverCertificate = serverCertificate; }
  public boolean isTrustAllServerCertificates() { return trustAllServerCertificates; }
  public void setTrustAllServerCertificates(boolean trustAllServerCertificates) {
    this.trustAllServerCertificates = trustAllServerCertificates;
  }
}
