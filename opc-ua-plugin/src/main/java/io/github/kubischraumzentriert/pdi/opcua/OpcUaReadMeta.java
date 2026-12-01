package io.github.kubischraumzentriert.pdi.opcua;

import java.util.List;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.database.DatabaseMeta;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.exception.KettleStepException;
import org.pentaho.di.core.exception.KettleXMLException;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaString;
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

@Step(id = "OpcUaRead", name = "OPC UA Read", description = "Read selected OPC UA nodes into PDI rows",
    categoryDescription = "i18n:org.pentaho.di.trans.step:BaseStep.Category.Input",
    image = "io/github/kubischraumzentriert/pdi/opcua/opcua.svg")
public class OpcUaReadMeta extends BaseStepMeta implements StepMetaInterface {
  private String endpoint = "opc.tcp://127.0.0.1:4841/wii/";
  private String namespaceUri = "urn:raspberry:wii-remote-adapter";
  private String nodeIds = "Sequence";
  private String pollingIntervalMs = "1000";
  private String pollCount = "1";

  @Override public void setDefault() {
    endpoint = "opc.tcp://127.0.0.1:4841/wii/";
    namespaceUri = "urn:raspberry:wii-remote-adapter";
    nodeIds = "Sequence";
    pollingIntervalMs = "1000";
    pollCount = "1";
  }

  @Override public String getXML() throws KettleException {
    return "\n" + XMLHandler.addTagValue("endpoint", endpoint)
        + XMLHandler.addTagValue("namespaceUri", namespaceUri)
        + XMLHandler.addTagValue("nodeIds", nodeIds)
        + XMLHandler.addTagValue("pollingIntervalMs", pollingIntervalMs)
        + XMLHandler.addTagValue("pollCount", pollCount);
  }

  @Override public void loadXML(Node stepNode, List<DatabaseMeta> databases, java.util.Map<String, org.pentaho.di.core.Counter> counters)
      throws KettleXMLException {
    endpoint = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "endpoint"));
    namespaceUri = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "namespaceUri"));
    nodeIds = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "nodeIds"));
    pollingIntervalMs = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "pollingIntervalMs"));
    pollCount = XMLHandler.getNodeValue(XMLHandler.getSubNode(stepNode, "pollCount"));
    if (endpoint == null) endpoint = "opc.tcp://127.0.0.1:4841/wii/";
    if (namespaceUri == null) namespaceUri = "urn:raspberry:wii-remote-adapter";
    if (nodeIds == null) nodeIds = "Sequence";
    if (pollingIntervalMs == null) pollingIntervalMs = "1000";
    if (pollCount == null) pollCount = "1";
  }

  @Override public void getFields(RowMetaInterface rowMeta, String origin, RowMetaInterface[] info,
      StepMeta nextStep, VariableSpace space) throws KettleStepException {
    addField(rowMeta, "node_id", origin);
    addField(rowMeta, "value", origin);
    addField(rowMeta, "status", origin);
    addField(rowMeta, "source_timestamp", origin);
  }

  private void addField(RowMetaInterface rowMeta, String name, String origin) {
    ValueMetaInterface field = new ValueMetaString(name);
    field.setOrigin(origin);
    rowMeta.addValueMeta(field);
  }

  @Override public StepInterface getStep(StepMeta stepMeta, StepDataInterface stepData,
      int copyNr, TransMeta transMeta, Trans trans) {
    return new OpcUaReadStep(stepMeta, stepData, copyNr, transMeta, trans);
  }

  @Override public StepDataInterface getStepData() { return new OpcUaReadData(); }
  @Override public String getDialogClassName() { return OpcUaReadDialog.class.getName(); }

  public StepDialogInterface getDialog(Shell shell, StepMetaInterface meta, TransMeta transMeta, String name) {
    return new OpcUaReadDialog(shell, meta, transMeta, name);
  }

  public String getEndpoint() { return endpoint; }
  public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
  public String getNamespaceUri() { return namespaceUri; }
  public void setNamespaceUri(String namespaceUri) { this.namespaceUri = namespaceUri; }
  public String getNodeIds() { return nodeIds; }
  public void setNodeIds(String nodeIds) { this.nodeIds = nodeIds; }
  public String getPollingIntervalMs() { return pollingIntervalMs; }
  public void setPollingIntervalMs(String pollingIntervalMs) { this.pollingIntervalMs = pollingIntervalMs; }
  public String getPollCount() { return pollCount; }
  public void setPollCount(String pollCount) { this.pollCount = pollCount; }
}
