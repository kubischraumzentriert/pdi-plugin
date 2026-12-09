package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.database.DatabaseMeta;
import org.pentaho.di.core.encryption.Encr;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.exception.KettleXMLException;
import org.pentaho.di.core.xml.XMLHandler;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStepMeta;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.trans.step.StepInterface;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.eclipse.swt.widgets.Shell;
import org.w3c.dom.Node;

@Step(id = "OpcUaModelServer", name = "OPC UA Model Server",
    description = "OPC UA Model Server v0.11.1-SNAPSHOT: Publishes a validated NodeSet2 model with typed input bindings.",
    categoryDescription = "i18n:org.pentaho.di.trans.step:BaseStep.Category.Output",
    image = "io/github/kubischraumzentriert/pdi/opcua/opcua-model-server.svg")
public class OpcUaModelServerMeta extends BaseStepMeta implements StepMetaInterface {
  private String bindAddress, advertisedHost, port, path, modelFile;
  private String sourceIdField, sourceNodeIdField, securityPolicy, securityMode, username, password;
  private boolean usernameAuthenticationWithoutTransportSecurity;
  private List<OpcUaModelBinding> bindings = new ArrayList<>();

  @Override public void setDefault() {
    bindAddress = "127.0.0.1"; advertisedHost = "127.0.0.1"; port = "4845"; path = "/model/";
    modelFile = "classpath:/models/model-server-example-v1.nodeset2.xml";
    sourceIdField = "source_id"; sourceNodeIdField = "source_node_id";
    securityPolicy = "Basic256Sha256"; securityMode = "SignAndEncrypt"; username = ""; password = "";
    usernameAuthenticationWithoutTransportSecurity = false;
    bindings = defaultBindings();
  }

  private static List<OpcUaModelBinding> defaultBindings() {
    List<OpcUaModelBinding> values = new ArrayList<>();
    values.add(new OpcUaModelBinding("source-1035", "bucket-source-node", "bucket_transport_id",
        OpcUaModelNodeSet.MODEL_URI, "s=Workplace.1.035/BucketTransport/bucket_transport_id"));
    values.add(new OpcUaModelBinding("source-1040", "amount-source-node", "amount",
        OpcUaModelNodeSet.MODEL_URI, "s=Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value"));
    values.add(new OpcUaModelBinding("source-1040", "fill-height-source-node", "fill_height",
        OpcUaModelNodeSet.MODEL_URI, "s=Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/fill_level"));
    return values;
  }

  @Override public String getXML() throws KettleException {
    StringBuilder xml = new StringBuilder("\n")
        .append(XMLHandler.addTagValue("bindAddress", bindAddress))
        .append(XMLHandler.addTagValue("advertisedHost", advertisedHost))
        .append(XMLHandler.addTagValue("port", port)).append(XMLHandler.addTagValue("path", path))
        .append(XMLHandler.addTagValue("modelFile", modelFile))
        .append(XMLHandler.addTagValue("sourceIdField", sourceIdField))
        .append(XMLHandler.addTagValue("sourceNodeIdField", sourceNodeIdField))
        .append(XMLHandler.addTagValue("securityPolicy", securityPolicy))
        .append(XMLHandler.addTagValue("securityMode", securityMode))
        .append(XMLHandler.addTagValue("username", username))
        .append(XMLHandler.addTagValue("password", password == null || password.isEmpty()
            ? "" : Encr.encryptPasswordIfNotUsingVariables(password)))
        .append(XMLHandler.addTagValue("usernameAuthenticationWithoutTransportSecurity",
            usernameAuthenticationWithoutTransportSecurity)).append(XMLHandler.openTag("bindings"));
    for (OpcUaModelBinding binding : bindings) {
      xml.append(XMLHandler.openTag("binding"))
          .append(XMLHandler.addTagValue("sourceId", binding.getSourceId()))
          .append(XMLHandler.addTagValue("sourceNodeId", binding.getSourceNodeId()))
          .append(XMLHandler.addTagValue("inputField", binding.getInputField()))
          .append(XMLHandler.addTagValue("targetNamespaceUri", binding.getTargetNamespaceUri()))
          .append(XMLHandler.addTagValue("targetNodeId", binding.getTargetNodeId()))
          .append(XMLHandler.closeTag("binding"));
    }
    return xml.append(XMLHandler.closeTag("bindings")).toString();
  }

  @Override public void loadXML(Node stepNode, List<DatabaseMeta> databases,
      Map<String, org.pentaho.di.core.Counter> counters) throws KettleXMLException {
    bindAddress = value(stepNode, "bindAddress"); advertisedHost = value(stepNode, "advertisedHost");
    port = value(stepNode, "port"); path = value(stepNode, "path"); modelFile = value(stepNode, "modelFile");
    sourceIdField = value(stepNode, "sourceIdField"); sourceNodeIdField = value(stepNode, "sourceNodeIdField");
    securityPolicy = value(stepNode, "securityPolicy"); securityMode = value(stepNode, "securityMode");
    username = value(stepNode, "username"); String encrypted = value(stepNode, "password");
    password = encrypted == null ? "" : Encr.decryptPasswordOptionallyEncrypted(encrypted);
    usernameAuthenticationWithoutTransportSecurity = PdiXmlBoolean.parse(value(stepNode,
        "usernameAuthenticationWithoutTransportSecurity"));
    bindings = new ArrayList<>();
    Node list = XMLHandler.getSubNode(stepNode, "bindings");
    if (list != null) for (Node node : XMLHandler.getNodes(list, "binding")) {
      bindings.add(new OpcUaModelBinding(value(node, "sourceId"), value(node, "sourceNodeId"),
          value(node, "inputField"), value(node, "targetNamespaceUri"), value(node, "targetNodeId")));
    }
    defaults();
  }

  private void defaults() {
    if (bindAddress == null) bindAddress = "127.0.0.1";
    if (advertisedHost == null || advertisedHost.trim().isEmpty()) advertisedHost = bindAddress;
    if (port == null) port = "4845"; if (path == null) path = "/model/";
    if (modelFile == null || modelFile.trim().isEmpty()) modelFile = "classpath:/models/model-server-example-v1.nodeset2.xml";
    if (sourceIdField == null) sourceIdField = "source_id";
    if (sourceNodeIdField == null) sourceNodeIdField = "source_node_id";
    if (securityPolicy == null) securityPolicy = "Basic256Sha256";
    if (securityMode == null) securityMode = "SignAndEncrypt";
    if (username == null) username = ""; if (password == null) password = "";
  }

  private static String value(Node node, String tag) { return XMLHandler.getNodeValue(XMLHandler.getSubNode(node, tag)); }
  @Override public StepInterface getStep(StepMeta stepMeta, StepDataInterface stepData, int copyNr,
      TransMeta transMeta, Trans trans) { return new OpcUaModelServerStep(stepMeta, stepData, copyNr, transMeta, trans); }
  @Override public StepDataInterface getStepData() { return new OpcUaModelServerData(); }
  @Override public String getDialogClassName() { return OpcUaModelServerDialog.class.getName(); }
  public StepDialogInterface getDialog(Shell shell, StepMetaInterface meta, TransMeta transMeta, String name) {
    return new OpcUaModelServerDialog(shell, meta, transMeta, name);
  }

  String getBindAddress() { return bindAddress; } void setBindAddress(String value) { bindAddress = value; }
  String getAdvertisedHost() { return advertisedHost; } void setAdvertisedHost(String value) { advertisedHost = value; }
  String getPort() { return port; } void setPort(String value) { port = value; }
  String getPath() { return path; } void setPath(String value) { path = value; }
  String getModelFile() { return modelFile; } void setModelFile(String value) { modelFile = value; }
  String getSourceIdField() { return sourceIdField; } void setSourceIdField(String value) { sourceIdField = value; }
  String getSourceNodeIdField() { return sourceNodeIdField; } void setSourceNodeIdField(String value) { sourceNodeIdField = value; }
  String getSecurityPolicy() { return securityPolicy; } void setSecurityPolicy(String value) { securityPolicy = value; }
  String getSecurityMode() { return securityMode; } void setSecurityMode(String value) { securityMode = value; }
  String getUsername() { return username; } void setUsername(String value) { username = value; }
  String getPassword() { return password; } void setPassword(String value) { password = value; }
  boolean isUsernameAuthenticationWithoutTransportSecurity() { return usernameAuthenticationWithoutTransportSecurity; }
  void setUsernameAuthenticationWithoutTransportSecurity(boolean value) { usernameAuthenticationWithoutTransportSecurity = value; }
  List<OpcUaModelBinding> getBindings() { return bindings; }
  void setBindings(List<OpcUaModelBinding> value) { bindings = value == null ? new ArrayList<>() : new ArrayList<>(value); }
}
