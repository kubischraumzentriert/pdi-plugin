package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import org.eclipse.swt.widgets.Shell;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.database.DatabaseMeta;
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
import org.w3c.dom.Node;

@Step(id = "OpcUaServer", name = "OPC UA Server",
    description = "OPC UA Server v0.9.2-SNAPSHOT: Publishes configured variables while the transformation is running.",
    categoryDescription = "i18n:org.pentaho.di.trans.step:BaseStep.Category.Output",
    image = "io/github/kubischraumzentriert/pdi/opcua/opcua-server.svg")
public class OpcUaServerMeta extends BaseStepMeta implements StepMetaInterface {
  private String bindAddress;
  private String advertisedHost;
  private String port;
  private String path;
  private String namespaceUri;
  private String sourceNodeIdField;
  private List<OpcUaPublishedVariable> variables;

  @Override public void setDefault() {
    bindAddress = "127.0.0.1";
    advertisedHost = "127.0.0.1";
    port = "4844";
    path = "/pdi/";
    namespaceUri = "urn:pentaho:pdi:opcua:server";
    sourceNodeIdField = "";
    variables = new ArrayList<>();
    variables.add(new OpcUaPublishedVariable("Sequence", "Sequence", "Int32", "", "0"));
  }

  @Override public String getXML() throws KettleException {
    StringBuilder xml = new StringBuilder("\n")
        .append(XMLHandler.addTagValue("bindAddress", bindAddress))
        .append(XMLHandler.addTagValue("advertisedHost", advertisedHost))
        .append(XMLHandler.addTagValue("port", port))
        .append(XMLHandler.addTagValue("path", path))
        .append(XMLHandler.addTagValue("namespaceUri", namespaceUri))
        .append(XMLHandler.addTagValue("sourceNodeIdField", sourceNodeIdField))
        .append(XMLHandler.openTag("variables"));
    for (OpcUaPublishedVariable variable : variables) {
      xml.append(XMLHandler.openTag("variable"))
          .append(XMLHandler.addTagValue("nodeId", variable.getNodeId()))
          .append(XMLHandler.addTagValue("sourceNodeId", variable.getSourceNodeId()))
          .append(XMLHandler.addTagValue("browseName", variable.getBrowseName()))
          .append(XMLHandler.addTagValue("dataType", variable.getDataType()))
          .append(XMLHandler.addTagValue("inputField", variable.getInputField()))
          .append(XMLHandler.addTagValue("initialValue", variable.getInitialValue()))
          .append(XMLHandler.closeTag("variable"));
    }
    return xml.append(XMLHandler.closeTag("variables")).toString();
  }

  @Override public void loadXML(Node stepNode, List<DatabaseMeta> databases,
      java.util.Map<String, org.pentaho.di.core.Counter> counters) throws KettleXMLException {
    bindAddress = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "bindAddress"));
    advertisedHost = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "advertisedHost"));
    port = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "port"));
    path = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "path"));
    namespaceUri = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "namespaceUri"));
    sourceNodeIdField = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "sourceNodeIdField"));
    variables = new ArrayList<>();
    Node variableList = XMLHandler.getSubNode(stepNode, "variables");
    if (variableList != null) {
      for (Node node : XMLHandler.getNodes(variableList, "variable")) {
        variables.add(new OpcUaPublishedVariable(
            XMLHandler.getNodeValue(XMLHandler.getSubNode(node, "nodeId")),
            XMLHandler.getNodeValue(XMLHandler.getSubNode(node, "browseName")),
            XMLHandler.getNodeValue(XMLHandler.getSubNode(node, "dataType")),
            XMLHandler.getNodeValue(XMLHandler.getSubNode(node, "inputField")),
            XMLHandler.getNodeValue(XMLHandler.getSubNode(node, "initialValue")),
            XMLHandler.getNodeValue(XMLHandler.getSubNode(node, "sourceNodeId"))));
      }
    }
    if (bindAddress == null) bindAddress = "127.0.0.1";
    if (advertisedHost == null || advertisedHost.trim().isEmpty()) advertisedHost = bindAddress;
    if (port == null) port = "4844";
    if (path == null) path = "/pdi/";
    if (namespaceUri == null) namespaceUri = "urn:pentaho:pdi:opcua:server";
    if (sourceNodeIdField == null) sourceNodeIdField = "";
  }

  @Override public StepInterface getStep(StepMeta stepMeta, StepDataInterface stepData,
      int copyNr, TransMeta transMeta, Trans trans) {
    return new OpcUaServerStep(stepMeta, stepData, copyNr, transMeta, trans);
  }

  @Override public StepDataInterface getStepData() { return new OpcUaServerData(); }
  @Override public String getDialogClassName() { return OpcUaServerDialog.class.getName(); }

  public StepDialogInterface getDialog(Shell shell, StepMetaInterface meta,
      TransMeta transMeta, String name) {
    return new OpcUaServerDialog(shell, meta, transMeta, name);
  }

  String getBindAddress() { return bindAddress; }
  void setBindAddress(String value) { bindAddress = value; }
  String getAdvertisedHost() { return advertisedHost; }
  void setAdvertisedHost(String value) { advertisedHost = value; }
  String getPort() { return port; }
  void setPort(String value) { port = value; }
  String getPath() { return path; }
  void setPath(String value) { path = value; }
  String getNamespaceUri() { return namespaceUri; }
  void setNamespaceUri(String value) { namespaceUri = value; }
  String getSourceNodeIdField() { return sourceNodeIdField; }
  void setSourceNodeIdField(String value) { sourceNodeIdField = value == null ? "" : value.trim(); }
  List<OpcUaPublishedVariable> getVariables() { return variables; }
  void setVariables(List<OpcUaPublishedVariable> value) { variables = new ArrayList<>(value); }
}
