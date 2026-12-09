package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Objects;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Group;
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

/** Configuration dialog for the separate OPC UA Write step. */
public final class OpcUaWriteDialog extends BaseStepDialog implements StepDialogInterface {
  private static final String[] POLICIES = {
      "None", "Basic128Rsa15", "Basic256Sha256", "Aes128_Sha256_RsaOaep", "Aes256_Sha256_RsaPss"
  };
  private static final String[] MODES = {"None", "Sign", "SignAndEncrypt"};
  private static final String[] PASSWORD_STORES = {"PDI Encrypted", "Environment variable"};
  private static final String[] WRITE_MODES = {"Einzelknoten (Wert manuell)", "Felder aus Eingangszeilen"};
  private static final String[] DATA_TYPES = OpcUaWriteValueConverter.DATA_TYPES.toArray(new String[0]);
  private final OpcUaWriteMeta meta;
  private Text stepNameInput, endpoint, nodeIdField, namespaceField, valueField, dataTypeField;
  private Text staticNodeId, staticValue;
  private Text username, password, serverCertificate;
  private Combo policy, mode, passwordStore, writeMode, staticDataType;
  private Group singleWriteGroup, inputFieldsGroup;
  private Button continueOnBadStatus, trustAllServerCertificates, chooseCertificate, browseNode;
  private String result;
  private String previousPolicy;

  public OpcUaWriteDialog(Shell parent, StepMetaInterface stepMeta, TransMeta transMeta, String stepName) {
    super(parent, stepMeta, transMeta, stepName);
    meta = (OpcUaWriteMeta) stepMeta;
    stepname = stepName;
    previousPolicy = nvl(meta.getSecurityPolicy());
  }

  @Override public String open() {
    Shell parent = getParent();
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Write v0.11.2-SNAPSHOT");
    shell.setLayout(new GridLayout(1, false));

    Composite heading = new Composite(shell, SWT.NONE);
    heading.setLayout(new GridLayout(2, false));
    heading.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(heading, SWT.NONE).setText("Step name");
    stepNameInput = new Text(heading, SWT.BORDER);
    stepNameInput.setText(nvl(stepname));
    stepNameInput.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    TabFolder tabs = new TabFolder(shell, SWT.NONE);
    tabs.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    buildWriteTab(tabs);
    buildSecurityTab(tabs);

    Composite buttons = new Composite(shell, SWT.NONE);
    buttons.setLayout(new GridLayout(4, false));
    buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button help = new Button(buttons, SWT.PUSH); help.setText("Hilfe");
    help.addListener(SWT.Selection, event -> OpcUaStepHelp.open(
        shell, "OPC UA Write", OpcUaStepHelp.WRITE_DOCUMENTATION_URL));
    Label spacer = new Label(buttons, SWT.NONE);
    spacer.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button ok = new Button(buttons, SWT.PUSH); ok.setText("OK");
    Button cancel = new Button(buttons, SWT.PUSH); cancel.setText("Cancel");
    ok.addListener(SWT.Selection, event -> save());
    cancel.addListener(SWT.Selection, event -> { result = null; shell.close(); });
    shell.setDefaultButton(ok);
    shell.setSize(820, 690);
    shell.open();
    while (!shell.isDisposed()) if (!parent.getDisplay().readAndDispatch()) parent.getDisplay().sleep();
    return result;
  }

  private void buildWriteTab(TabFolder tabs) {
    Composite page = tab(tabs, "Schreiben");
    page.setLayout(new GridLayout(3, false));
    endpoint = addText(page, "Endpoint", meta.getEndpoint());
    writeMode = addCombo(page, "Schreibmodus", WRITE_MODES,
        meta.isSingleWrite() ? WRITE_MODES[0] : WRITE_MODES[1]);

    singleWriteGroup = new Group(page, SWT.NONE);
    singleWriteGroup.setText("Ein Zielknoten");
    singleWriteGroup.setLayout(new GridLayout(3, false));
    singleWriteGroup.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    new Label(singleWriteGroup, SWT.NONE).setText("NodeId");
    staticNodeId = new Text(singleWriteGroup, SWT.BORDER);
    staticNodeId.setText(nvl(meta.getStaticNodeId()));
    staticNodeId.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    browseNode = new Button(singleWriteGroup, SWT.PUSH);
    browseNode.setText("Browse…");
    browseNode.addListener(SWT.Selection, event -> browseNode());
    staticValue = addText(singleWriteGroup, "Wert", meta.getStaticValue());
    staticDataType = addCombo(singleWriteGroup, "Datentyp", DATA_TYPES, meta.getStaticDataType());
    Label staticHint = new Label(singleWriteGroup, SWT.WRAP);
    staticHint.setText("Browse verbindet mit dem OPC-UA-Server und übernimmt genau eine Variable-NodeId. Der aktuelle Wert im Browse-Fenster dient als Vorschau; hier wird der zu schreibende Wert festgelegt.");
    staticHint.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));

    inputFieldsGroup = new Group(page, SWT.NONE);
    inputFieldsGroup.setText("Zuordnung aus dem Vorgänger-Step");
    inputFieldsGroup.setLayout(new GridLayout(3, false));
    inputFieldsGroup.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    nodeIdField = addText(inputFieldsGroup, "NodeId-Feld", meta.getNodeIdField());
    namespaceField = addText(inputFieldsGroup, "Namespace-Feld (optional)", meta.getNamespaceField());
    valueField = addText(inputFieldsGroup, "Werte-Feld", meta.getValueField());
    dataTypeField = addText(inputFieldsGroup, "Datentyp-Feld", meta.getDataTypeField());
    Label inputHint = new Label(inputFieldsGroup, SWT.WRAP);
    inputHint.setText("Jede Eingangszeile beschreibt einen Schreibvorgang mit NodeId, Wert und Datentyp. Unterstützte Datentypen: "
        + String.join(", ", OpcUaWriteValueConverter.DATA_TYPES)
        + ". Die Feldnamen müssen verschieden sein; der Datentyp wird je Zeile geprüft.");
    inputHint.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));

    writeMode.addListener(SWT.Selection, event -> updateWriteModeControls());
    continueOnBadStatus = new Button(page, SWT.CHECK);
    continueOnBadStatus.setText("Bei schlechtem Schreibstatus mit der nächsten Eingabezeile fortfahren");
    continueOnBadStatus.setSelection(meta.isContinueOnBadStatus());
    continueOnBadStatus.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    Label note = new Label(page, SWT.WRAP);
    note.setText("Im Einzelknotenmodus wird pro Transformationslauf ein Write ausgeführt. Im Eingangszeilenmodus wird pro Zeile ein Write ausgeführt. Ergebnisfelder opcua_write_node_id, opcua_write_data_type, opcua_write_status und opcua_write_success werden ausgegeben. Ein schlechter OPC-UA-Status wird ausgegeben und stoppt standardmäßig danach den Step.");
    note.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    updateWriteModeControls();
  }

  private void updateWriteModeControls() {
    boolean single = writeMode != null && WRITE_MODES[0].equals(writeMode.getText());
    setGroupVisible(singleWriteGroup, single);
    setGroupVisible(inputFieldsGroup, !single);
    if (continueOnBadStatus != null) {
      continueOnBadStatus.setEnabled(!single);
    }
    if (singleWriteGroup != null && !singleWriteGroup.isDisposed()) {
      singleWriteGroup.getParent().layout(true, true);
    }
  }

  private static void setGroupVisible(Group group, boolean visible) {
    if (group == null || group.isDisposed()) return;
    group.setVisible(visible);
    Object layoutData = group.getLayoutData();
    if (layoutData instanceof GridData) ((GridData) layoutData).exclude = !visible;
  }

  private void browseNode() {
    String selected = OpcUaBrowseDialog.open(shell, resolved(endpoint.getText()), policy.getText(),
        mode.getText(), resolved(username.getText()), resolved(password.getText()),
        resolved(serverCertificate.getText()), trustAllServerCertificates.getSelection(), false);
    if (selected != null && !selected.isEmpty()) staticNodeId.setText(selected);
  }

  private String resolved(String value) {
    return transMeta.environmentSubstitute(value == null ? "" : value);
  }

  private void buildSecurityTab(TabFolder tabs) {
    Composite page = tab(tabs, "Sicherheit");
    page.setLayout(new GridLayout(3, false));
    policy = addCombo(page, "Security policy", POLICIES, meta.getSecurityPolicy());
    mode = addCombo(page, "Message security mode", MODES, meta.getSecurityMode());
    trustAllServerCertificates = new Button(page, SWT.CHECK);
    trustAllServerCertificates.setText("Trust-All: Serverzertifikat nicht prüfen (unsicher; nur Tests)");
    trustAllServerCertificates.setSelection(meta.isTrustAllServerCertificates());
    trustAllServerCertificates.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    trustAllServerCertificates.addListener(SWT.Selection, event -> {
      if (trustAllServerCertificates.getSelection()) {
        MessageBox warning = new MessageBox(shell, SWT.ICON_WARNING | SWT.OK | SWT.CANCEL);
        warning.setText("Unsichere OPC-UA-Verbindung");
        warning.setMessage("Trust-All wird in der Transformation gespeichert und auch bei jedem Lauf verwendet. "
            + "Die Serveridentität wird nicht geprüft. Der Zertifikatsaustausch für Sign/SignAndEncrypt bleibt "
            + "aktiv; ein Angreifer könnte sich trotzdem als Server ausgeben und "
            + "möglicherweise Zugangsdaten erhalten. Nur in einer kontrollierten Testumgebung fortfahren?");
        if (warning.open() != SWT.OK) trustAllServerCertificates.setSelection(false);
      }
      updateTrustAllControls();
    });
    Label trustHint = new Label(page, SWT.WRAP);
    trustHint.setText("Trust-All überspringt nur die Prüfung der Serveridentität. Bei Sign oder "
        + "SignAndEncrypt bleiben Zertifikatsaustausch und Verschlüsselung aktiv. Für Produktion ausgeschaltet "
        + "lassen; bei Security policy None gibt es keine Serverzertifikatsprüfung.");
    trustHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    username = addText(page, "Username", meta.getUsername());
    passwordStore = addCombo(page, "Password storage", PASSWORD_STORES,
        meta.isPasswordVariable() ? PASSWORD_STORES[1] : PASSWORD_STORES[0]);
    new Label(page, SWT.NONE).setText("Password (masked)");
    password = new Text(page, SWT.BORDER | SWT.PASSWORD);
    password.setText(nvl(meta.getPassword()));
    password.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(page, SWT.NONE);
    new Label(page, SWT.NONE).setText("Trusted server certificate");
    serverCertificate = new Text(page, SWT.BORDER);
    serverCertificate.setText(nvl(meta.getServerCertificate()));
    serverCertificate.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    chooseCertificate = new Button(page, SWT.PUSH); chooseCertificate.setText("Browse…");
    chooseCertificate.addListener(SWT.Selection, event -> chooseCertificate());
    Label passwordHint = new Label(page, SWT.WRAP);
    passwordHint.setText("PDI Encrypted ist reversible Verschleierung. Alternativ eine Umgebungsvariable wie ${OPCUA_PASSWORD} verwenden.");
    passwordHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    policy.addListener(SWT.Selection, event -> policyChanged());
    passwordStore.addListener(SWT.Selection, event -> updatePasswordHint());
    policyChanged(); updatePasswordHint();
  }

  private Composite tab(TabFolder folder, String title) {
    TabItem item = new TabItem(folder, SWT.NONE); item.setText(title);
    Composite page = new Composite(folder, SWT.NONE); item.setControl(page); return page;
  }

  private Text addText(Composite parent, String label, String value) {
    new Label(parent, SWT.NONE).setText(label);
    Text field = new Text(parent, SWT.BORDER); field.setText(nvl(value));
    field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(parent, SWT.NONE); return field;
  }

  private Combo addCombo(Composite parent, String label, String[] choices, String value) {
    new Label(parent, SWT.NONE).setText(label);
    Combo combo = new Combo(parent, SWT.DROP_DOWN | SWT.READ_ONLY);
    combo.setItems(choices); combo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    int selected = 0;
    for (int i = 0; i < choices.length; i++) if (choices[i].equals(value)) selected = i;
    combo.select(selected); new Label(parent, SWT.NONE); return combo;
  }

  private void policyChanged() {
    String selected = policy.getText();
    if ("Basic128Rsa15".equals(selected) && !"Basic128Rsa15".equals(previousPolicy)) {
      MessageBox warning = new MessageBox(shell, SWT.ICON_WARNING | SWT.OK | SWT.CANCEL);
      warning.setText("Veraltete OPC-UA-Security-Policy");
      warning.setMessage("Basic128Rsa15 ist veraltet. Nur auswählen, wenn der Server keine aktuelle Policy anbietet. Trotzdem fortfahren?");
      if (warning.open() != SWT.OK) { policy.setText(previousPolicy); selected = previousPolicy; }
    }
    previousPolicy = selected;
    boolean secure = !"None".equals(selected);
    if (!secure) { mode.select(0); mode.setEnabled(false); }
    else { mode.setEnabled(true); if ("None".equals(mode.getText())) mode.setText("SignAndEncrypt"); }
    updateTrustAllControls();
  }

  private void updateTrustAllControls() {
    boolean secure = policy != null && !"None".equals(policy.getText());
    boolean strict = secure && !trustAllServerCertificates.getSelection();
    serverCertificate.setEnabled(strict); chooseCertificate.setEnabled(strict);
    trustAllServerCertificates.setEnabled(secure);
  }

  private void updatePasswordHint() {
    password.setMessage(PASSWORD_STORES[1].equals(passwordStore.getText()) ? "${OPCUA_PASSWORD}" : "OPC UA Passwort");
  }

  private void chooseCertificate() {
    FileDialog dialog = new FileDialog(shell, SWT.OPEN);
    dialog.setText("OPC UA Serverzertifikat auswählen");
    dialog.setFilterExtensions(new String[] {"*.der;*.cer;*.crt", "*"});
    String path = dialog.open(); if (path != null) serverCertificate.setText(path);
  }

  private void save() {
    String name = stepNameInput.getText().trim();
    if (name.isEmpty()) { error("Bitte einen Namen für den Step eingeben."); return; }
    boolean singleWrite = WRITE_MODES[0].equals(writeMode.getText());
    String writeModeValue = singleWrite ? OpcUaWriteMeta.MODE_SINGLE : OpcUaWriteMeta.MODE_INPUT_FIELDS;
    String nodeField = nodeIdField.getText().trim();
    String namespace = namespaceField.getText().trim();
    String value = valueField.getText().trim();
    String typeField = dataTypeField.getText().trim();
    String staticNodeIdValue = staticNodeId.getText().trim();
    String staticValueValue = staticValue.getText();
    String staticDataTypeValue = staticDataType.getText();
    if (singleWrite) {
      if (staticNodeIdValue.isEmpty()) {
        error("Bitte einen OPC-UA-Variablenknoten browsen oder eine vollständige NodeId mit ns= oder nsu= eintragen."); return;
      }
      if (!staticNodeIdValue.startsWith("ns=") && !staticNodeIdValue.startsWith("nsu=")) {
        error("Die NodeId muss vollständig mit ns= oder nsu= angegeben sein. Verwende Browse für eine stabile nsu-NodeId."); return;
      }
      try {
        String canonicalType = OpcUaWriteValueConverter.canonicalType(staticDataTypeValue);
        OpcUaWriteValueConverter.convert(staticValueValue, canonicalType);
      } catch (IllegalArgumentException e) {
        error("Der manuelle Schreibwert passt nicht zum Datentyp " + staticDataTypeValue + ": " + e.getMessage()); return;
      }
    } else {
      if (nodeField.isEmpty() || value.isEmpty() || typeField.isEmpty()) {
        error("NodeId-Feld, Werte-Feld und Datentyp-Feld müssen angegeben werden."); return;
      }
      if (nodeField.equalsIgnoreCase(value) || (!namespace.isEmpty() &&
          (nodeField.equalsIgnoreCase(namespace) || value.equalsIgnoreCase(namespace)))
          || typeField.equalsIgnoreCase(nodeField) || typeField.equalsIgnoreCase(value)
          || (!namespace.isEmpty() && typeField.equalsIgnoreCase(namespace))) {
        error("NodeId-, Namespace-, Werte- und Datentyp-Feld müssen verschieden sein."); return;
      }
    }
    boolean secure = !"None".equals(policy.getText());
    boolean variable = PASSWORD_STORES[1].equals(passwordStore.getText());
    if (secure && !trustAllServerCertificates.getSelection() && serverCertificate.getText().trim().isEmpty()) {
      error("Für einen sicheren Endpunkt muss ein Serverzertifikat ausgewählt werden, wenn Trust-All ausgeschaltet ist."); return;
    }
    if (!secure && (!username.getText().trim().isEmpty() || !password.getText().trim().isEmpty())) {
      error("Benutzername und Passwort können nicht mit Security policy None verwendet werden."); return;
    }
    if (variable && !password.getText().matches("\\$\\{[A-Za-z0-9_.-]+}")) {
      error("Als Passwortvariable bitte eine Referenz wie ${OPCUA_PASSWORD} eintragen."); return;
    }
    String endpointValue = endpoint.getText().trim();
    String policyValue = policy.getText();
    String modeValue = mode.getText();
    String usernameValue = username.getText().trim();
    String passwordValue = password.getText();
    String certificateValue = serverCertificate.getText().trim();
    boolean trustAll = trustAllServerCertificates.getSelection();
    boolean continueBad = continueOnBadStatus.getSelection();
    boolean changed = !Objects.equals(meta.getEndpoint(), endpointValue)
        || !Objects.equals(meta.getWriteMode(), writeModeValue)
        || !Objects.equals(meta.getStaticNodeId(), staticNodeIdValue)
        || !Objects.equals(meta.getStaticValue(), staticValueValue)
        || !Objects.equals(meta.getStaticDataType(), staticDataTypeValue)
        || !Objects.equals(meta.getNodeIdField(), nodeField)
        || !Objects.equals(meta.getNamespaceField(), namespace)
        || !Objects.equals(meta.getValueField(), value)
        || !Objects.equals(meta.getDataTypeField(), typeField)
        || meta.isContinueOnBadStatus() != continueBad
        || !Objects.equals(meta.getSecurityPolicy(), policyValue)
        || !Objects.equals(meta.getSecurityMode(), modeValue)
        || !Objects.equals(meta.getUsername(), usernameValue)
        || !Objects.equals(meta.getPassword(), passwordValue)
        || meta.isPasswordVariable() != variable
        || !Objects.equals(meta.getServerCertificate(), certificateValue)
        || meta.isTrustAllServerCertificates() != trustAll;
    meta.setEndpoint(endpointValue); meta.setWriteMode(writeModeValue);
    meta.setStaticNodeId(staticNodeIdValue); meta.setStaticValue(staticValueValue);
    meta.setStaticDataType(staticDataTypeValue);
    meta.setNodeIdField(nodeField); meta.setNamespaceField(namespace);
    meta.setValueField(value); meta.setDataTypeField(typeField); meta.setContinueOnBadStatus(continueBad);
    meta.setSecurityPolicy(policyValue); meta.setSecurityMode(modeValue); meta.setUsername(usernameValue);
    meta.setPassword(passwordValue); meta.setPasswordVariable(variable); meta.setServerCertificate(certificateValue);
    meta.setTrustAllServerCertificates(trustAll);
    if (changed) meta.setChanged();
    stepname = name; result = name; shell.close();
  }

  private void error(String message) {
    MessageBox box = new MessageBox(shell, SWT.OK | SWT.ICON_ERROR);
    box.setText("OPC UA Konfiguration"); box.setMessage(message); box.open();
  }

  private static String nvl(String value) { return value == null ? "" : value; }
}
