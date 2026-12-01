package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

public final class OpcUaReadDialog extends BaseStepDialog implements StepDialogInterface {
  private static final String[] POLICIES = {
      "None", "Basic256Sha256", "Aes128_Sha256_RsaOaep", "Aes256_Sha256_RsaPss"
  };
  private static final String[] MODES = {"None", "Sign", "SignAndEncrypt"};
  private static final String[] PASSWORD_STORES = {"PDI Encrypted", "Environment variable"};
  private final OpcUaReadMeta meta;
  private Text endpoint, namespaceUri, nodeIds, interval, pollCount, username, password, serverCertificate;
  private Combo policy, mode, passwordStore;
  private Button browseNodes, preview;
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
    shell.setLayout(new GridLayout(3, false));
    endpoint = addText("Endpoint", meta.getEndpoint());
    namespaceUri = addText("Namespace URI", meta.getNamespaceUri());
    new Label(shell, SWT.NONE).setText("NodeIds (comma separated)");
    nodeIds = new Text(shell, SWT.BORDER);
    nodeIds.setText(nvl(meta.getNodeIds()));
    nodeIds.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    org.eclipse.swt.widgets.Composite actions = new org.eclipse.swt.widgets.Composite(shell, SWT.NONE);
    actions.setLayout(new GridLayout(2, true));
    browseNodes = new Button(actions, SWT.PUSH); browseNodes.setText("Browse…");
    preview = new Button(actions, SWT.PUSH); preview.setText("Preview");
    policy = addCombo("Security policy", POLICIES, meta.getSecurityPolicy());
    mode = addCombo("Message security mode", MODES, meta.getSecurityMode());
    new Label(shell, SWT.NONE);
    username = addText("Username", meta.getUsername());
    passwordStore = addCombo("Password storage", PASSWORD_STORES,
        meta.isPasswordVariable() ? PASSWORD_STORES[1] : PASSWORD_STORES[0]);
    new Label(shell, SWT.NONE).setText("Password (masked)");
    password = new Text(shell, SWT.BORDER | SWT.PASSWORD);
    password.setText(nvl(meta.getPassword()));
    password.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(shell, SWT.NONE);
    serverCertificate = addText("Trusted server certificate", meta.getServerCertificate());
    Button chooseCert = new Button(shell, SWT.PUSH); chooseCert.setText("Browse…");
    chooseCert.addListener(SWT.Selection, event -> chooseCertificate());
    addText("Polling interval (ms)", meta.getPollingIntervalMs());
    interval = lastText;
    addText("Poll count", meta.getPollCount());
    pollCount = lastText;
    policy.addListener(SWT.Selection, event -> policyChanged());
    passwordStore.addListener(SWT.Selection, event -> updatePasswordHint());
    browseNodes.addListener(SWT.Selection, event -> browse());
    preview.addListener(SWT.Selection, event -> preview());
    policyChanged(); updatePasswordHint();
    new Label(shell, SWT.NONE); new Label(shell, SWT.NONE);
    org.eclipse.swt.widgets.Composite buttons = new org.eclipse.swt.widgets.Composite(shell, SWT.NONE);
    buttons.setLayout(new GridLayout(2, true));
    Button ok = new Button(buttons, SWT.PUSH); ok.setText("OK");
    Button cancel = new Button(buttons, SWT.PUSH); cancel.setText("Cancel");
    ok.addListener(SWT.Selection, event -> save());
    cancel.addListener(SWT.Selection, event -> { result = null; shell.close(); });
    shell.setDefaultButton(ok);
    shell.setSize(850, 560);
    shell.open();
    while (!shell.isDisposed()) if (!parent.getDisplay().readAndDispatch()) parent.getDisplay().sleep();
    return result;
  }

  private Text lastText;
  private Text addText(String label, String value) {
    new Label(shell, SWT.NONE).setText(label);
    Text field = new Text(shell, SWT.BORDER);
    field.setText(nvl(value)); field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(shell, SWT.NONE); lastText = field; return field;
  }

  private Combo addCombo(String label, String[] choices, String value) {
    new Label(shell, SWT.NONE).setText(label);
    Combo combo = new Combo(shell, SWT.DROP_DOWN | SWT.READ_ONLY);
    combo.setItems(choices); combo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    combo.select(indexOf(choices, value)); new Label(shell, SWT.NONE); return combo;
  }

  private static int indexOf(String[] values, String value) {
    for (int i = 0; i < values.length; i++) if (values[i].equals(value)) return i;
    return 0;
  }

  private void policyChanged() {
    boolean secure = policy.getText().length() > 0 && !"None".equals(policy.getText());
    if (!secure) { mode.select(0); mode.setEnabled(false); }
    else { mode.setEnabled(true); if ("None".equals(mode.getText())) mode.setText("SignAndEncrypt"); }
    serverCertificate.setEnabled(secure);
  }

  private void updatePasswordHint() {
    boolean variable = PASSWORD_STORES[1].equals(passwordStore.getText());
    password.setMessage(variable ? "${OPCUA_PASSWORD}" : "OPC UA Passwort");
  }

  private void chooseCertificate() {
    FileDialog dialog = new FileDialog(shell, SWT.OPEN);
    dialog.setText("OPC UA Serverzertifikat auswählen");
    dialog.setFilterExtensions(new String[] {"*.der;*.cer;*.crt", "*"});
    String path = dialog.open(); if (path != null) serverCertificate.setText(path);
  }

  private void browse() {
    String selected = OpcUaBrowseDialog.open(shell, resolved(endpoint.getText()), policy.getText(), mode.getText(),
        resolved(username.getText()), resolved(password.getText()), resolved(serverCertificate.getText()));
    if (selected != null && !selected.isEmpty()) appendNodeId(selected);
  }

  private void preview() {
    OpcUaPreviewDialog.open(shell, resolved(endpoint.getText()), namespaceUri.getText().trim(), nodeIds.getText().trim(),
        policy.getText(), mode.getText(), resolved(username.getText()), resolved(password.getText()),
        resolved(serverCertificate.getText()));
  }

  private String resolved(String value) { return transMeta.environmentSubstitute(value == null ? "" : value); }

  private void appendNodeId(String selectedNode) {
    String current = nodeIds.getText().trim();
    for (String item : current.split(",")) if (item.trim().equals(selectedNode)) return;
    nodeIds.setText(current.isEmpty() ? selectedNode : current + "," + selectedNode);
  }

  private void save() {
    boolean secure = !"None".equals(policy.getText());
    boolean variable = PASSWORD_STORES[1].equals(passwordStore.getText());
    if (secure && serverCertificate.getText().trim().isEmpty()) { error("Für einen sicheren Endpunkt muss das Serverzertifikat ausgewählt werden."); return; }
    if (!secure && !username.getText().trim().isEmpty()) { error("Benutzername und Passwort können nicht mit Security policy None verwendet werden."); return; }
    if (variable && !password.getText().matches("\\$\\{[A-Za-z0-9_.-]+}")) { error("Als Passwortvariable bitte eine Referenz wie ${OPCUA_PASSWORD} eintragen."); return; }
    meta.setEndpoint(endpoint.getText().trim()); meta.setNamespaceUri(namespaceUri.getText().trim());
    meta.setNodeIds(nodeIds.getText().trim()); meta.setPollingIntervalMs(interval.getText().trim());
    meta.setPollCount(pollCount.getText().trim()); meta.setSecurityPolicy(policy.getText());
    meta.setSecurityMode(mode.getText()); meta.setUsername(username.getText().trim());
    meta.setPassword(password.getText()); meta.setPasswordVariable(variable);
    meta.setServerCertificate(serverCertificate.getText().trim());
    result = stepname; shell.close();
  }

  private void error(String message) {
    MessageBox box = new MessageBox(shell, SWT.OK | SWT.ICON_ERROR); box.setText("OPC UA Konfiguration");
    box.setMessage(message); box.open();
  }

  private static String nvl(String value) { return value == null ? "" : value; }
}
