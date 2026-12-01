package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

public final class OpcUaReadDialog extends BaseStepDialog implements StepDialogInterface {
  private final OpcUaReadMeta meta;
  private Text endpoint;
  private Text namespaceUri;
  private Text nodeIds;
  private Text interval;
  private Text pollCount;
  private String result;

  public OpcUaReadDialog(Shell parent, StepMetaInterface stepMeta, TransMeta transMeta, String stepName) {
    super(parent, stepMeta, transMeta, stepName);
    this.meta = (OpcUaReadMeta) stepMeta;
    this.stepname = stepName;
  }

  @Override public String open() {
    Shell parent = getParent();
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Read");
    shell.setLayout(new GridLayout(2, false));
    addField("Endpoint", endpoint = text(meta.getEndpoint()));
    addField("Namespace URI", namespaceUri = text(meta.getNamespaceUri()));
    addField("NodeIds (comma separated)", nodeIds = text(meta.getNodeIds()));
    addField("Polling interval (ms)", interval = text(meta.getPollingIntervalMs()));
    addField("Poll count", pollCount = text(meta.getPollCount()));
    Button ok = new Button(shell, SWT.PUSH);
    ok.setText("OK");
    Button cancel = new Button(shell, SWT.PUSH);
    cancel.setText("Cancel");
    ok.addListener(SWT.Selection, event -> save());
    cancel.addListener(SWT.Selection, event -> { result = null; shell.close(); });
    shell.setDefaultButton(ok);
    shell.pack();
    shell.open();
    while (!shell.isDisposed()) {
      if (!parent.getDisplay().readAndDispatch()) parent.getDisplay().sleep();
    }
    return result;
  }

  private Text text(String value) {
    Text field = new Text(shell, SWT.BORDER);
    field.setText(value == null ? "" : value);
    field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    return field;
  }

  private void addField(String label, Text field) {
    Label title = new Label(shell, SWT.NONE);
    title.setText(label);
    field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
  }

  private void save() {
    meta.setEndpoint(endpoint.getText().trim());
    meta.setNamespaceUri(namespaceUri.getText().trim());
    meta.setNodeIds(nodeIds.getText().trim());
    meta.setPollingIntervalMs(interval.getText().trim());
    meta.setPollCount(pollCount.getText().trim());
    result = stepname;
    shell.close();
  }
}
