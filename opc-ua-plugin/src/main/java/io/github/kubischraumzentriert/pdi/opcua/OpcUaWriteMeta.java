package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import org.eclipse.swt.widgets.Shell;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.database.DatabaseMeta;
import org.pentaho.di.core.encryption.Encr;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.exception.KettleStepException;
import org.pentaho.di.core.exception.KettleXMLException;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaBoolean;
import org.pentaho.di.core.row.value.ValueMetaString;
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
import org.w3c.dom.Node;

@Step(id = "OpcUaWrite", name = "OPC UA Write",
    description = "OPC UA Write v0.9.11-SNAPSHOT: Writes one configured node or values from input rows and reports each write status.",
    categoryDescription = "i18n:org.pentaho.di.trans.step:BaseStep.Category.Output",
    image = "io/github/kubischraumzentriert/pdi/opcua/opcua-write.svg")
public class OpcUaWriteMeta extends BaseStepMeta implements StepMetaInterface {
  static final String MODE_SINGLE = "SINGLE";
  static final String MODE_INPUT_FIELDS = "INPUT_FIELDS";

  private String endpoint = "opc.tcp://127.0.0.1:4841/wii/";
  private String writeMode = MODE_SINGLE;
  private String staticNodeId = "";
  private String staticValue = "";
  private String staticDataType = "String";
  private String nodeIdField = "node_id";
  private String namespaceField = "namespace_uri";
  private String valueField = "value";
  private String dataTypeField = "data_type";
  private boolean continueOnBadStatus;
  private String securityPolicy = "None";
  private String securityMode = "None";
  private String username = "";
  private String password = "";
  private boolean passwordVariable;
  private String serverCertificate = "";
  private boolean trustAllServerCertificates;

  @Override public void setDefault() {
    endpoint = "opc.tcp://127.0.0.1:4841/wii/";
    writeMode = MODE_SINGLE;
    staticNodeId = "";
    staticValue = "";
    staticDataType = "String";
    nodeIdField = "node_id";
    namespaceField = "namespace_uri";
    valueField = "value";
    dataTypeField = "data_type";
    continueOnBadStatus = false;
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
        + XMLHandler.addTagValue("writeMode", writeMode)
        + XMLHandler.addTagValue("staticNodeId", staticNodeId)
        + XMLHandler.addTagValue("staticValue", staticValue)
        + XMLHandler.addTagValue("staticDataType", staticDataType)
        + XMLHandler.addTagValue("nodeIdField", nodeIdField)
        + XMLHandler.addTagValue("namespaceField", namespaceField)
        + XMLHandler.addTagValue("valueField", valueField)
        + XMLHandler.addTagValue("dataTypeField", dataTypeField)
        + XMLHandler.addTagValue("continueOnBadStatus", continueOnBadStatus)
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
      java.util.Map<String, org.pentaho.di.core.Counter> counters) throws KettleXMLException {
    endpoint = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "endpoint"));
    String storedWriteMode = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "writeMode"));
    // Older Write-step XML always represented values as input rows.
    writeMode = writeModeFromXml(storedWriteMode);
    staticNodeId = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "staticNodeId"));
    staticValue = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "staticValue"));
    staticDataType = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "staticDataType"));
    nodeIdField = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "nodeIdField"));
    namespaceField = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "namespaceField"));
    valueField = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "valueField"));
    dataTypeField = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "dataTypeField"));
    continueOnBadStatus = PdiXmlBoolean.parse(
        XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "continueOnBadStatus")));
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
    if (staticNodeId == null) staticNodeId = "";
    if (staticValue == null) staticValue = "";
    if (staticDataType == null || staticDataType.trim().isEmpty()) staticDataType = "String";
    if (nodeIdField == null) nodeIdField = "node_id";
    if (namespaceField == null) namespaceField = "namespace_uri";
    if (valueField == null) valueField = "value";
    if (dataTypeField == null) dataTypeField = "data_type";
    if (securityPolicy == null) securityPolicy = "None";
    if (securityMode == null) securityMode = "None";
    if (username == null) username = "";
    if (password == null) password = "";
    if (serverCertificate == null) serverCertificate = "";
  }

  @Override public void getFields(RowMetaInterface rowMeta, String origin, RowMetaInterface[] info,
      StepMeta nextStep, VariableSpace space) throws KettleStepException {
    for (ValueMetaInterface field : outputFields(origin)) {
      if (rowMeta.indexOfValue(field.getName()) >= 0) {
        throw new KettleStepException("Incoming field '" + field.getName()
            + "' conflicts with an OPC UA Write result field. Rename the upstream field.");
      }
      rowMeta.addValueMeta(field);
    }
  }

  static List<ValueMetaInterface> outputFields(String origin) {
    List<ValueMetaInterface> fields = new ArrayList<>();
    fields.add(new ValueMetaString("opcua_write_node_id"));
    fields.add(new ValueMetaString("opcua_write_data_type"));
    fields.add(new ValueMetaString("opcua_write_status"));
    fields.add(new ValueMetaBoolean("opcua_write_success"));
    for (ValueMetaInterface field : fields) field.setOrigin(origin);
    return fields;
  }

  private static String normalizeWriteMode(String value) {
    String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
    return MODE_INPUT_FIELDS.equals(normalized) ? MODE_INPUT_FIELDS : MODE_SINGLE;
  }

  static String writeModeFromXml(String value) {
    return value == null || value.trim().isEmpty() ? MODE_INPUT_FIELDS : normalizeWriteMode(value);
  }

  @Override public StepInterface getStep(StepMeta stepMeta, StepDataInterface stepData,
      int copyNr, TransMeta transMeta, Trans trans) {
    return new OpcUaWriteStep(stepMeta, stepData, copyNr, transMeta, trans);
  }

  @Override public StepDataInterface getStepData() { return new OpcUaWriteData(); }
  @Override public String getDialogClassName() { return OpcUaWriteDialog.class.getName(); }

  public StepDialogInterface getDialog(Shell shell, StepMetaInterface meta, TransMeta transMeta, String name) {
    return new OpcUaWriteDialog(shell, meta, transMeta, name);
  }

  public String getEndpoint() { return endpoint; }
  public void setEndpoint(String value) { endpoint = value; }
  public String getWriteMode() { return writeMode; }
  public void setWriteMode(String value) { writeMode = normalizeWriteMode(value); }
  public boolean isSingleWrite() { return MODE_SINGLE.equals(writeMode); }
  public String getStaticNodeId() { return staticNodeId; }
  public void setStaticNodeId(String value) { staticNodeId = value; }
  public String getStaticValue() { return staticValue; }
  public void setStaticValue(String value) { staticValue = value; }
  public String getStaticDataType() { return staticDataType; }
  public void setStaticDataType(String value) { staticDataType = value; }
  public String getNodeIdField() { return nodeIdField; }
  public void setNodeIdField(String value) { nodeIdField = value; }
  public String getNamespaceField() { return namespaceField; }
  public void setNamespaceField(String value) { namespaceField = value; }
  public String getValueField() { return valueField; }
  public void setValueField(String value) { valueField = value; }
  public String getDataTypeField() { return dataTypeField; }
  public void setDataTypeField(String value) { dataTypeField = value; }
  public boolean isContinueOnBadStatus() { return continueOnBadStatus; }
  public void setContinueOnBadStatus(boolean value) { continueOnBadStatus = value; }
  public String getSecurityPolicy() { return securityPolicy; }
  public void setSecurityPolicy(String value) { securityPolicy = value; }
  public String getSecurityMode() { return securityMode; }
  public void setSecurityMode(String value) { securityMode = value; }
  public String getUsername() { return username; }
  public void setUsername(String value) { username = value; }
  public String getPassword() { return password; }
  public void setPassword(String value) { password = value; }
  public boolean isPasswordVariable() { return passwordVariable; }
  public void setPasswordVariable(boolean value) { passwordVariable = value; }
  public String getServerCertificate() { return serverCertificate; }
  public void setServerCertificate(String value) { serverCertificate = value; }
  public boolean isTrustAllServerCertificates() { return trustAllServerCertificates; }
  public void setTrustAllServerCertificates(boolean value) { trustAllServerCertificates = value; }
}
