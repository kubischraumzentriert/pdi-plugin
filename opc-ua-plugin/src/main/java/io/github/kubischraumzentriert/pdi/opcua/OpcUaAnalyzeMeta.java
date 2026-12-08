package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.database.DatabaseMeta;
import org.pentaho.di.core.encryption.Encr;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.exception.KettleStepException;
import org.pentaho.di.core.exception.KettleXMLException;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaInteger;
import org.pentaho.di.core.row.value.ValueMetaString;
import org.pentaho.di.core.row.value.ValueMetaBoolean;
import org.pentaho.di.core.variables.VariableSpace;
import org.pentaho.di.core.xml.XMLHandler;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStepMeta;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.trans.step.StepInterface;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.di.ui.trans.step.BaseStepDialog;
import org.eclipse.swt.widgets.Shell;
import org.w3c.dom.Node;

@Step(id = "OpcUaAnalyze", name = "OPC UA Analyze",
    description = "OPC UA Analyze v0.10.5-SNAPSHOT: Bounded read-only inventory or time-window activity analysis.",
    categoryDescription = "i18n:org.pentaho.di.trans.step:BaseStep.Category.Input",
    image = "io/github/kubischraumzentriert/pdi/opcua/opcua-analyze.svg")
public class OpcUaAnalyzeMeta extends BaseStepMeta implements StepMetaInterface {
  static final String MODE_INVENTORY = "Inventory";
  static final String MODE_ACTIVITY = "Activity";

  private String mode = MODE_INVENTORY;
  private String endpoint = "opc.tcp://127.0.0.1:4841/wii/";
  private String namespaceUri = "";
  private String nodeIds = "";
  private String startNodeId = "";
  private String maxDepth = "4";
  private String maxNodes = "1000";
  private String maxRuntimeMs = "30000";
  private boolean readTest;
  private String expectedType = "";
  private String sampleIntervalMs = "250";
  private String observationDurationMs = "5000";
  private String securityPolicy = "None";
  private String securityMode = "None";
  private String username = "";
  private String password = "";
  private boolean passwordVariable;
  private String serverCertificate = "";
  private boolean trustAllServerCertificates;

  @Override public void setDefault() {
    mode = MODE_INVENTORY; endpoint = "opc.tcp://127.0.0.1:4841/wii/"; namespaceUri = "";
    nodeIds = ""; startNodeId = ""; maxDepth = "4"; maxNodes = "1000";
    maxRuntimeMs = "30000"; readTest = false; expectedType = "";
    sampleIntervalMs = "250"; observationDurationMs = "5000";
    securityPolicy = "None"; securityMode = "None"; username = ""; password = "";
    passwordVariable = false; serverCertificate = ""; trustAllServerCertificates = false;
  }

  @Override public String getXML() throws KettleException {
    return "\n" + XMLHandler.addTagValue("analysisMode", mode)
        + XMLHandler.addTagValue("endpoint", endpoint)
        + XMLHandler.addTagValue("namespaceUri", namespaceUri)
        + XMLHandler.addTagValue("nodeIds", nodeIds)
        + XMLHandler.addTagValue("startNodeId", startNodeId)
        + XMLHandler.addTagValue("maxDepth", maxDepth)
        + XMLHandler.addTagValue("maxNodes", maxNodes)
        + XMLHandler.addTagValue("maxRuntimeMs", maxRuntimeMs)
        + XMLHandler.addTagValue("readTest", readTest)
        + XMLHandler.addTagValue("expectedType", expectedType)
        + XMLHandler.addTagValue("sampleIntervalMs", sampleIntervalMs)
        + XMLHandler.addTagValue("observationDurationMs", observationDurationMs)
        + XMLHandler.addTagValue("securityPolicy", securityPolicy)
        + XMLHandler.addTagValue("securityMode", securityMode)
        + XMLHandler.addTagValue("username", username)
        + XMLHandler.addTagValue("password", password == null || password.isEmpty()
            ? "" : Encr.encryptPasswordIfNotUsingVariables(password))
        + XMLHandler.addTagValue("passwordVariable", passwordVariable)
        + XMLHandler.addTagValue("serverCertificate", serverCertificate)
        + XMLHandler.addTagValue("trustAllServerCertificates", trustAllServerCertificates);
  }

  @Override public void loadXML(Node stepNode, List<DatabaseMeta> databases,
      Map<String, org.pentaho.di.core.Counter> counters) throws KettleXMLException {
    mode = value(stepNode, "analysisMode"); endpoint = value(stepNode, "endpoint");
    namespaceUri = value(stepNode, "namespaceUri"); nodeIds = value(stepNode, "nodeIds");
    startNodeId = value(stepNode, "startNodeId"); maxDepth = value(stepNode, "maxDepth");
    maxNodes = value(stepNode, "maxNodes"); maxRuntimeMs = value(stepNode, "maxRuntimeMs");
    readTest = PdiXmlBoolean.parse(value(stepNode, "readTest"));
    expectedType = value(stepNode, "expectedType"); sampleIntervalMs = value(stepNode, "sampleIntervalMs");
    observationDurationMs = value(stepNode, "observationDurationMs");
    securityPolicy = value(stepNode, "securityPolicy"); securityMode = value(stepNode, "securityMode");
    username = value(stepNode, "username");
    String storedPassword = value(stepNode, "password");
    password = storedPassword == null ? "" : Encr.decryptPasswordOptionallyEncrypted(storedPassword);
    String variableFlag = value(stepNode, "passwordVariable");
    passwordVariable = variableFlag == null
        ? password != null && password.matches("\\$\\{[A-Za-z0-9_.-]+}")
        : PdiXmlBoolean.parse(variableFlag);
    serverCertificate = value(stepNode, "serverCertificate");
    trustAllServerCertificates = PdiXmlBoolean.parse(value(stepNode, "trustAllServerCertificates"));
    applyDefaults();
  }

  private static String value(Node node, String tag) {
    return XMLHandler.getNodeValue(XMLHandler.getSubNode(node, tag));
  }

  private void applyDefaults() {
    if (mode == null || mode.trim().isEmpty()) mode = MODE_INVENTORY;
    if (endpoint == null || endpoint.trim().isEmpty()) endpoint = "opc.tcp://127.0.0.1:4841/wii/";
    if (namespaceUri == null) namespaceUri = ""; if (nodeIds == null) nodeIds = "";
    if (startNodeId == null) startNodeId = ""; if (maxDepth == null) maxDepth = "4";
    if (maxNodes == null) maxNodes = "1000"; if (maxRuntimeMs == null) maxRuntimeMs = "30000";
    if (expectedType == null) expectedType = ""; if (sampleIntervalMs == null) sampleIntervalMs = "250";
    if (observationDurationMs == null) observationDurationMs = "5000";
    if (securityPolicy == null) securityPolicy = "None"; if (securityMode == null) securityMode = "None";
    if (username == null) username = ""; if (password == null) password = "";
    if (serverCertificate == null) serverCertificate = "";
  }

  @Override public void getFields(RowMetaInterface rowMeta, String origin, RowMetaInterface[] info,
      StepMeta nextStep, VariableSpace space) throws KettleStepException {
    for (ValueMetaInterface field : fields(origin)) rowMeta.addValueMeta(field);
  }

  static List<ValueMetaInterface> fields(String origin) {
    List<ValueMetaInterface> fields = new ArrayList<>();
    String[] strings = {"analysis_mode", "namespace_uri", "node_id", "browse_path", "browse_name",
        "node_class", "data_type", "description", "engineering_unit", "read_test", "expected_type",
        "actual_type", "analysis_status", "analysis_result", "last_status"};
    for (String name : strings) { ValueMetaString field = new ValueMetaString(name); field.setOrigin(origin); fields.add(field); }
    ValueMetaBoolean complete = new ValueMetaBoolean("scan_complete"); complete.setOrigin(origin); fields.add(complete);
    String[] numbers = {"scan_duration_ms", "sample_interval_ms", "observation_duration_ms", "sample_count",
        "value_changes", "status_changes", "source_timestamp_progress", "missing_source_timestamps",
        "unreadable_samples", "observation_gaps"};
    for (String name : numbers) { ValueMetaInteger field = new ValueMetaInteger(name); field.setOrigin(origin); fields.add(field); }
    return fields;
  }

  @Override public StepInterface getStep(StepMeta stepMeta, StepDataInterface stepData,
      int copyNr, TransMeta transMeta, Trans trans) {
    return new OpcUaAnalyzeStep(stepMeta, stepData, copyNr, transMeta, trans);
  }
  @Override public StepDataInterface getStepData() { return new OpcUaAnalyzeData(); }
  @Override public String getDialogClassName() { return OpcUaAnalyzeDialog.class.getName(); }
  public StepDialogInterface getDialog(Shell shell, StepMetaInterface meta, TransMeta transMeta, String name) {
    return new OpcUaAnalyzeDialog(shell, meta, transMeta, name);
  }

  String getMode() { return mode; } void setMode(String value) { mode = value; }
  String getEndpoint() { return endpoint; } void setEndpoint(String value) { endpoint = value; }
  String getNamespaceUri() { return namespaceUri; } void setNamespaceUri(String value) { namespaceUri = value; }
  String getNodeIds() { return nodeIds; } void setNodeIds(String value) { nodeIds = value; }
  String getStartNodeId() { return startNodeId; } void setStartNodeId(String value) { startNodeId = value; }
  String getMaxDepth() { return maxDepth; } void setMaxDepth(String value) { maxDepth = value; }
  String getMaxNodes() { return maxNodes; } void setMaxNodes(String value) { maxNodes = value; }
  String getMaxRuntimeMs() { return maxRuntimeMs; } void setMaxRuntimeMs(String value) { maxRuntimeMs = value; }
  boolean isReadTest() { return readTest; } void setReadTest(boolean value) { readTest = value; }
  String getExpectedType() { return expectedType; } void setExpectedType(String value) { expectedType = value; }
  String getSampleIntervalMs() { return sampleIntervalMs; } void setSampleIntervalMs(String value) { sampleIntervalMs = value; }
  String getObservationDurationMs() { return observationDurationMs; } void setObservationDurationMs(String value) { observationDurationMs = value; }
  String getSecurityPolicy() { return securityPolicy; } void setSecurityPolicy(String value) { securityPolicy = value; }
  String getSecurityMode() { return securityMode; } void setSecurityMode(String value) { securityMode = value; }
  String getUsername() { return username; } void setUsername(String value) { username = value; }
  String getPassword() { return password; } void setPassword(String value) { password = value; }
  boolean isPasswordVariable() { return passwordVariable; } void setPasswordVariable(boolean value) { passwordVariable = value; }
  String getServerCertificate() { return serverCertificate; } void setServerCertificate(String value) { serverCertificate = value; }
  boolean isTrustAllServerCertificates() { return trustAllServerCertificates; }
  void setTrustAllServerCertificates(boolean value) { trustAllServerCertificates = value; }
}
