package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Objects;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.TabFolder;
import org.eclipse.swt.widgets.TabItem;
import org.eclipse.swt.widgets.Text;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

/** Configuration dialog for the read-only OPC UA Analyze modes. */
public final class OpcUaAnalyzeDialog extends BaseStepDialog implements StepDialogInterface {
  private static final String[] MODES = {OpcUaAnalyzeMeta.MODE_INVENTORY, OpcUaAnalyzeMeta.MODE_ACTIVITY};
  private static final String[] POLICIES = {
      "None", "Basic128Rsa15", "Basic256Sha256", "Aes128_Sha256_RsaOaep", "Aes256_Sha256_RsaPss"
  };
  private static final String[] SECURITY_MODES = {"None", "Sign", "SignAndEncrypt"};
  private static final String[] PASSWORD_STORES = {"PDI Encrypted", "Environment variable"};

  private final OpcUaAnalyzeMeta meta;
  private Text stepName, endpoint, namespaceUri, nodeIds, startNode, maxDepth, maxNodes, maxRuntime;
  private Text expectedType, sampleInterval, observationDuration, username, password, serverCertificate;
  private Combo analysisMode, policy, securityMode, passwordStore;
  private Button readTest, trustAll;
  private Label inventoryHint, activityHint;
  private String result;

  public OpcUaAnalyzeDialog(Shell parent, StepMetaInterface stepMeta, TransMeta transMeta, String stepName) {
    super(parent, stepMeta, transMeta, stepName);
    this.meta = (OpcUaAnalyzeMeta) stepMeta;
    this.stepname = stepName;
  }

  @Override public String open() {
    shell = new Shell(getParent(), SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Analyze v0.12.0-SNAPSHOT");
    shell.setLayout(new GridLayout(1, false));
    Composite heading = new Composite(shell, SWT.NONE);
    heading.setLayout(new GridLayout(2, false));
    heading.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(heading, SWT.NONE).setText("Step name");
    stepName = new Text(heading, SWT.BORDER);
    stepName.setText(nvl(stepname)); stepName.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    TabFolder tabs = new TabFolder(shell, SWT.NONE);
    tabs.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    buildAnalysisTab(tabs); buildSecurityTab(tabs);

    Composite buttons = new Composite(shell, SWT.NONE);
    buttons.setLayout(new GridLayout(4, false)); buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button help = new Button(buttons, SWT.PUSH); help.setText("Hilfe");
    help.addListener(SWT.Selection, event -> OpcUaStepHelp.open(
        shell, "OPC UA Analyze", OpcUaStepHelp.ANALYZE_DOCUMENTATION_URL));
    Label spacer = new Label(buttons, SWT.NONE);
    spacer.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button ok = new Button(buttons, SWT.PUSH); ok.setText("OK");
    Button cancel = new Button(buttons, SWT.PUSH); cancel.setText("Cancel");
    ok.addListener(SWT.Selection, event -> save());
    cancel.addListener(SWT.Selection, event -> { result = null; shell.close(); });
    shell.setDefaultButton(ok); shell.setSize(840, 740); shell.open();
    while (!shell.isDisposed()) if (!getParent().getDisplay().readAndDispatch()) getParent().getDisplay().sleep();
    return result;
  }

  private void buildAnalysisTab(TabFolder tabs) {
    Composite page = tab(tabs, "Analyse"); page.setLayout(new GridLayout(3, false));
    analysisMode = addCombo(page, "Modus", MODES, meta.getMode());
    endpoint = addText(page, "Endpoint", meta.getEndpoint());
    namespaceUri = addText(page, "Namespace URI (Fallback)", meta.getNamespaceUri());
    new Label(page, SWT.NONE).setText("Variablen / NodeIds");
    nodeIds = new Text(page, SWT.BORDER | SWT.MULTI | SWT.V_SCROLL | SWT.WRAP);
    nodeIds.setText(nvl(meta.getNodeIds()));
    GridData nodeData = new GridData(SWT.FILL, SWT.FILL, true, false); nodeData.heightHint = 58;
    nodeIds.setLayoutData(nodeData);
    Button browse = new Button(page, SWT.PUSH); browse.setText("Variablen browsen…");
    browse.addListener(SWT.Selection, event -> browseVariables());
    Label nodeHint = new Label(page, SWT.WRAP);
    nodeHint.setText("Kommagetrennte NodeIds oder Mehrfachauswahl über Browse. NodeIds aus Browse enthalten die Namespace-URI. Im Inventory kann zusätzlich ein Startknoten rekursiv durchsucht werden.");
    nodeHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    startNode = addText(page, "Startknoten für Inventory (optional)", meta.getStartNodeId());

    maxDepth = addText(page, "Maximale Browse-Tiefe", meta.getMaxDepth());
    maxNodes = addText(page, "Maximale Knotenzahl", meta.getMaxNodes());
    maxRuntime = addText(page, "Maximale Laufzeit (ms)", meta.getMaxRuntimeMs());
    readTest = new Button(page, SWT.CHECK); readTest.setText("Variablen-Lesetest aktivieren");
    readTest.setSelection(meta.isReadTest()); readTest.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    expectedType = addText(page, "Solltyp (optional)", meta.getExpectedType());
    inventoryHint = new Label(page, SWT.WRAP);
    inventoryHint.setText("Inventory ist der Standardmodus. Ohne Startknoten werden nur explizit angegebene NodeIds geprüft. Abbruch- oder Limit-Teilergebnisse tragen scan_complete=false und einen analysis_status.");
    inventoryHint.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    sampleInterval = addText(page, "Sampling-Intervall (ms)", meta.getSampleIntervalMs());
    observationDuration = addText(page, "Beobachtungsdauer (ms)", meta.getObservationDurationMs());
    activityHint = new Label(page, SWT.WRAP);
    activityHint.setText("Activity beobachtet nur die oben explizit ausgewählten Variablen. Die erste Probe ist Baseline. Wert-, Status- und SourceTimestamp-Fortschritt werden getrennt gezählt.");
    activityHint.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    analysisMode.addListener(SWT.Selection, event -> updateModeControls());
    readTest.addListener(SWT.Selection, event -> updateModeControls());
    updateModeControls();
  }

  private void buildSecurityTab(TabFolder tabs) {
    Composite page = tab(tabs, "Sicherheit"); page.setLayout(new GridLayout(3, false));
    policy = addCombo(page, "Security policy", POLICIES, meta.getSecurityPolicy());
    securityMode = addCombo(page, "Message security mode", SECURITY_MODES, meta.getSecurityMode());
    trustAll = new Button(page, SWT.CHECK);
    trustAll.setText("Trust-All: Serverzertifikat nicht prüfen (unsicher; nur Tests)");
    trustAll.setSelection(meta.isTrustAllServerCertificates());
    trustAll.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    Label trustHint = new Label(page, SWT.WRAP);
    trustHint.setText("Trust-All überspringt nur die Serveridentitätsprüfung. Bei sicheren Policies bleiben Zertifikatsaustausch und Verschlüsselung aktiv.");
    trustHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    username = addText(page, "Username", meta.getUsername());
    passwordStore = addCombo(page, "Password storage", PASSWORD_STORES,
        meta.isPasswordVariable() ? PASSWORD_STORES[1] : PASSWORD_STORES[0]);
    new Label(page, SWT.NONE).setText("Password (masked)");
    password = new Text(page, SWT.BORDER | SWT.PASSWORD); password.setText(nvl(meta.getPassword()));
    password.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false)); new Label(page, SWT.NONE);
    new Label(page, SWT.NONE).setText("Trusted server certificate");
    serverCertificate = new Text(page, SWT.BORDER); serverCertificate.setText(nvl(meta.getServerCertificate()));
    serverCertificate.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button choose = new Button(page, SWT.PUSH); choose.setText("Browse…");
    choose.addListener(SWT.Selection, event -> chooseCertificate());
    policy.addListener(SWT.Selection, event -> updateSecurityControls());
    trustAll.addListener(SWT.Selection, event -> updateSecurityControls());
    passwordStore.addListener(SWT.Selection, event -> password.setMessage(
        PASSWORD_STORES[1].equals(passwordStore.getText()) ? "${OPCUA_PASSWORD}" : "OPC UA Passwort"));
    updateSecurityControls();
  }

  private void updateModeControls() {
    boolean inventory = OpcUaAnalyzeMeta.MODE_INVENTORY.equals(analysisMode.getText());
    startNode.setEnabled(inventory); maxDepth.setEnabled(inventory); maxNodes.setEnabled(inventory);
    maxRuntime.setEnabled(inventory); readTest.setEnabled(inventory);
    expectedType.setEnabled(inventory && readTest.getSelection());
    sampleInterval.setEnabled(!inventory); observationDuration.setEnabled(!inventory);
    inventoryHint.setEnabled(inventory); activityHint.setEnabled(!inventory);
  }

  private void updateSecurityControls() {
    boolean secure = !"None".equals(policy.getText());
    securityMode.setEnabled(secure);
    if (!secure) securityMode.select(0);
    else if ("None".equals(securityMode.getText())) securityMode.setText("SignAndEncrypt");
    trustAll.setEnabled(secure);
    serverCertificate.setEnabled(secure && !trustAll.getSelection());
  }

  private void browseVariables() {
    String selected = OpcUaBrowseDialog.open(shell, resolved(endpoint.getText()), policy.getText(),
        securityMode.getText(), resolved(username.getText()), resolved(password.getText()),
        resolved(serverCertificate.getText()), trustAll.getSelection(), true);
    if (selected == null || selected.trim().isEmpty()) return;
    String current = nodeIds.getText().replace('\n', ',').replace('\r', ',').trim();
    java.util.Set<String> existing = new java.util.HashSet<>();
    for (String id : current.split(",")) if (!id.trim().isEmpty()) existing.add(id.trim());
    for (String id : selected.split(",")) {
      String value = id.trim();
      if (!value.isEmpty() && existing.add(value)) current = current.isEmpty() ? value : current + "," + value;
    }
    nodeIds.setText(current);
  }

  private void chooseCertificate() {
    FileDialog dialog = new FileDialog(shell, SWT.OPEN); dialog.setText("OPC UA Serverzertifikat auswählen");
    dialog.setFilterExtensions(new String[] {"*.der;*.cer;*.crt", "*"});
    String path = dialog.open(); if (path != null) serverCertificate.setText(path);
  }

  private void save() {
    String name = stepName.getText().trim();
    if (name.isEmpty()) { error("Bitte einen Namen für den Step eingeben."); return; }
    String modeValue = analysisMode.getText();
    String ids = nodeIds.getText().replace('\n', ',').replace('\r', ',').trim();
    if (ids.isEmpty() && (OpcUaAnalyzeMeta.MODE_ACTIVITY.equals(modeValue) || startNode.getText().trim().isEmpty())) {
      error("Bitte mindestens eine Variable browsen/eintragen oder im Inventory einen Startknoten angeben."); return;
    }
    try {
      if (OpcUaAnalyzeMeta.MODE_INVENTORY.equals(modeValue)) {
        int depth = Integer.parseInt(resolved(maxDepth.getText()).trim());
        int nodes = Integer.parseInt(resolved(maxNodes.getText()).trim());
        long runtime = Long.parseLong(resolved(maxRuntime.getText()).trim());
        if (depth < 0 || depth > 64 || nodes < 1 || nodes > 100000 || runtime < 1 || runtime > 3600000) {
          throw new NumberFormatException();
        }
      } else {
        long interval = Long.parseLong(resolved(sampleInterval.getText()).trim());
        long duration = Long.parseLong(resolved(observationDuration.getText()).trim());
        if (interval < 1 || interval > 60000 || duration < 1 || duration > 86400000) throw new NumberFormatException();
      }
    } catch (NumberFormatException e) {
      error("Limits müssen gültige Zahlen sein: Inventory max. Tiefe 0–64, 1–100000 Knoten, 1–3600000 ms; Activity Intervall 1–60000 ms und Dauer 1–86400000 ms."); return;
    }
    boolean secure = !"None".equals(policy.getText());
    boolean variablePassword = PASSWORD_STORES[1].equals(passwordStore.getText());
    if (secure && !trustAll.getSelection() && serverCertificate.getText().trim().isEmpty()) {
      error("Für eine sichere Verbindung muss ein Serverzertifikat ausgewählt oder Trust-All ausdrücklich aktiviert werden."); return;
    }
    if (!secure && !username.getText().trim().isEmpty()) {
      error("Username/Password wird bei Security policy None nicht verwendet. Wählen Sie eine sichere Policy."); return;
    }
    if (variablePassword && !password.getText().matches("\\$\\{[A-Za-z0-9_.-]+}")) {
      error("Als Passwortvariable bitte eine Referenz wie ${OPCUA_PASSWORD} eintragen."); return;
    }
    boolean changed = !Objects.equals(meta.getMode(), modeValue) || !Objects.equals(meta.getEndpoint(), endpoint.getText().trim())
        || !Objects.equals(meta.getNamespaceUri(), namespaceUri.getText().trim()) || !Objects.equals(meta.getNodeIds(), ids)
        || !Objects.equals(meta.getStartNodeId(), startNode.getText().trim()) || !Objects.equals(meta.getMaxDepth(), maxDepth.getText().trim())
        || !Objects.equals(meta.getMaxNodes(), maxNodes.getText().trim()) || !Objects.equals(meta.getMaxRuntimeMs(), maxRuntime.getText().trim())
        || meta.isReadTest() != readTest.getSelection() || !Objects.equals(meta.getExpectedType(), expectedType.getText().trim())
        || !Objects.equals(meta.getSampleIntervalMs(), sampleInterval.getText().trim())
        || !Objects.equals(meta.getObservationDurationMs(), observationDuration.getText().trim())
        || !Objects.equals(meta.getSecurityPolicy(), policy.getText()) || !Objects.equals(meta.getSecurityMode(), securityMode.getText())
        || !Objects.equals(meta.getUsername(), username.getText().trim()) || !Objects.equals(meta.getPassword(), password.getText())
        || meta.isPasswordVariable() != variablePassword || !Objects.equals(meta.getServerCertificate(), serverCertificate.getText().trim())
        || meta.isTrustAllServerCertificates() != trustAll.getSelection();
    meta.setMode(modeValue); meta.setEndpoint(endpoint.getText().trim()); meta.setNamespaceUri(namespaceUri.getText().trim());
    meta.setNodeIds(ids); meta.setStartNodeId(startNode.getText().trim()); meta.setMaxDepth(maxDepth.getText().trim());
    meta.setMaxNodes(maxNodes.getText().trim()); meta.setMaxRuntimeMs(maxRuntime.getText().trim());
    meta.setReadTest(readTest.getSelection()); meta.setExpectedType(expectedType.getText().trim());
    meta.setSampleIntervalMs(sampleInterval.getText().trim()); meta.setObservationDurationMs(observationDuration.getText().trim());
    meta.setSecurityPolicy(policy.getText()); meta.setSecurityMode(securityMode.getText());
    meta.setUsername(username.getText().trim()); meta.setPassword(password.getText()); meta.setPasswordVariable(variablePassword);
    meta.setServerCertificate(serverCertificate.getText().trim()); meta.setTrustAllServerCertificates(trustAll.getSelection());
    if (changed || !Objects.equals(stepname, name)) meta.setChanged();
    stepname = name; result = name; shell.close();
  }

  private Composite tab(TabFolder folder, String title) {
    TabItem item = new TabItem(folder, SWT.NONE); item.setText(title);
    Composite page = new Composite(folder, SWT.NONE); item.setControl(page); return page;
  }
  private Text addText(Composite parent, String label, String value) {
    new Label(parent, SWT.NONE).setText(label); Text field = new Text(parent, SWT.BORDER);
    field.setText(nvl(value)); field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false)); new Label(parent, SWT.NONE);
    return field;
  }
  private Combo addCombo(Composite parent, String label, String[] choices, String value) {
    new Label(parent, SWT.NONE).setText(label); Combo combo = new Combo(parent, SWT.DROP_DOWN | SWT.READ_ONLY);
    combo.setItems(choices); combo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    int selected = 0; for (int i = 0; i < choices.length; i++) if (choices[i].equals(value)) selected = i;
    combo.select(selected); new Label(parent, SWT.NONE); return combo;
  }
  private String resolved(String value) { return transMeta.environmentSubstitute(value == null ? "" : value); }
  private void error(String message) {
    MessageBox box = new MessageBox(shell, SWT.OK | SWT.ICON_ERROR); box.setText("OPC UA Analyze"); box.setMessage(message); box.open();
  }
  private static String nvl(String value) { return value == null ? "" : value; }
}
