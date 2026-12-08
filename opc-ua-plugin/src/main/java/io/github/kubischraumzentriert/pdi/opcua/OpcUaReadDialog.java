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
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

public final class OpcUaReadDialog extends BaseStepDialog implements StepDialogInterface {
  private static final String[] POLICIES = {
      "None", "Basic128Rsa15", "Basic256Sha256", "Aes128_Sha256_RsaOaep", "Aes256_Sha256_RsaPss"
  };
  private static final String[] MODES = {"None", "Sign", "SignAndEncrypt"};
  private static final String[] PASSWORD_STORES = {"PDI Encrypted", "Environment variable"};
  private static final String[] NAMESPACE_INPUT_TYPES = {"URI (stabil bevorzugt)", "Index (serverabhängig)"};
  private final OpcUaReadMeta meta;
  private Text stepNameInput, endpoint, namespaceUri, nodeIds, nodeIdField, namespaceUriField;
  private Text interval, pollCount, username, password, serverCertificate;
  private Text triggerNodeId, triggerDeadband, triggerPublishingInterval;
  private Label countLabel;
  private Combo policy, mode, passwordStore, namespaceInputType;
  private Button pollingEnabled, batchReadEnabled, triggerEnabled, trustAllServerCertificates, chooseCertificate;
  private Button routeBadStatusToError, routeUncertainStatusToError, reportCaptureGaps;
  private Button nodeIdsFromInput, browseNodes, previewNodes;
  private String result;
  private String previousPolicy;

  public OpcUaReadDialog(Shell parent, StepMetaInterface stepMeta, TransMeta transMeta, String stepName) {
    super(parent, stepMeta, transMeta, stepName);
    this.meta = (OpcUaReadMeta) stepMeta;
    this.stepname = stepName;
    this.previousPolicy = nvl(meta.getSecurityPolicy());
  }

  @Override public String open() {
    Shell parent = getParent();
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Read v0.10.4-SNAPSHOT");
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
    buildConnectionTab(tabs);
    buildTriggerTab(tabs);
    buildErrorDiagnosticsTab(tabs);
    buildSecurityTab(tabs);

    Composite buttons = new Composite(shell, SWT.NONE);
    buttons.setLayout(new GridLayout(4, false));
    buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button help = new Button(buttons, SWT.PUSH); help.setText("Hilfe");
    help.addListener(SWT.Selection, event -> OpcUaStepHelp.open(
        shell, "OPC UA Read", OpcUaStepHelp.READ_DOCUMENTATION_URL));
    Label spacer = new Label(buttons, SWT.NONE);
    spacer.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button ok = new Button(buttons, SWT.PUSH); ok.setText("OK");
    Button cancel = new Button(buttons, SWT.PUSH); cancel.setText("Cancel");
    ok.addListener(SWT.Selection, event -> save());
    cancel.addListener(SWT.Selection, event -> { result = null; shell.close(); });
    shell.setDefaultButton(ok);
    shell.setSize(820, 740);
    shell.open();
    while (!shell.isDisposed()) if (!parent.getDisplay().readAndDispatch()) parent.getDisplay().sleep();
    return result;
  }

  private void buildConnectionTab(TabFolder tabs) {
    Composite page = tab(tabs, "Verbindung & Lesen");
    page.setLayout(new GridLayout(3, false));
    endpoint = addText(page, "Endpoint", meta.getEndpoint());
    namespaceUri = addText(page, "Namespace URI", meta.getNamespaceUri());
    Label namespaceHint = new Label(page, SWT.WRAP);
    namespaceHint.setText("Beispiel (nur Hinweis): urn:example:controller. Leer lassen, wenn die NodeIds bereits nsu=... oder ns=... enthalten.");
    namespaceHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));

    new Label(page, SWT.NONE).setText("NodeIds (comma separated)");
    nodeIds = new Text(page, SWT.BORDER);
    nodeIds.setText(nvl(meta.getNodeIds()));
    nodeIds.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Composite actions = new Composite(page, SWT.NONE);
    actions.setLayout(new GridLayout(2, true));
    browseNodes = new Button(actions, SWT.PUSH); browseNodes.setText("Browse…");
    previewNodes = new Button(actions, SWT.PUSH); previewNodes.setText("Preview");
    browseNodes.addListener(SWT.Selection, event -> browse());
    previewNodes.addListener(SWT.Selection, event -> preview());
    Label nodeIdHint = new Label(page, SWT.WRAP);
    nodeIdHint.setText("Direkt eingeben: ns=<Index>;s=<Kennung> oder nsu=<URI>|s=<Kennung>. Browse übernimmt die URI-basierte Adresse.");
    nodeIdHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));

    nodeIdsFromInput = new Button(page, SWT.CHECK);
    nodeIdsFromInput.setText("NodeIds aus eingehenden Zeilen beziehen");
    nodeIdsFromInput.setSelection(meta.isNodeIdsFromInput());
    nodeIdsFromInput.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    nodeIdField = addText(page, "NodeId-Feld", meta.getNodeIdField());
    namespaceUriField = addText(page, "Namespace-Feld (optional)", meta.getNamespaceUriField());
    namespaceInputType = addCombo(page, "Namespace-Typ", NAMESPACE_INPUT_TYPES,
        meta.isNamespaceIndexFromInput() ? NAMESPACE_INPUT_TYPES[1] : NAMESPACE_INPUT_TYPES[0]);
    Label inputHint = new Label(page, SWT.WRAP);
    inputHint.setText("Die NodeId-Spalte darf eine vollständige Adresse mit ns=<Index> oder nsu=<URI> enthalten. Alternativ kann das optionale Namespace-Feld eine URI (empfohlen) oder einen Index liefern. Die Ergebnisse werden an die Eingangszeilen angehängt; OPC-UA-Ausgabefelder erhalten das Präfix opcua_. Alle Eingangszeilen werden vor dem Lesen gesammelt.");
    inputHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    nodeIdsFromInput.addListener(SWT.Selection, event -> updateNodeInputControls());
    updateNodeInputControls();

    batchReadEnabled = new Button(page, SWT.CHECK);
    batchReadEnabled.setText("Sammel-Lesen: alle NodeIds je Durchlauf in einem OPC-UA-Aufruf lesen");
    batchReadEnabled.setSelection(meta.isBatchReadEnabled());
    batchReadEnabled.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    batchReadEnabled.setToolTipText("Trigger-Snapshots lesen bereits gesammelt; diese Auswahl gilt für normales Lesen und Polling.");
    updateBatchReadControls();

    pollingEnabled = new Button(page, SWT.CHECK);
    pollingEnabled.setText("Polling aktivieren");
    pollingEnabled.setSelection(meta.isPollingEnabled());
    pollingEnabled.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    interval = addText(page, "Polling interval (ms)", meta.getPollingIntervalMs());
    countLabel = new Label(page, SWT.NONE);
    countLabel.setText("Polling count");
    pollCount = new Text(page, SWT.BORDER);
    pollCount.setText(nvl(meta.getPollCount()));
    pollCount.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(page, SWT.NONE);
    Label countHint = new Label(page, SWT.WRAP);
    countHint.setText("Bei aktiviertem Polling: 0 = unbegrenzt; eine positive Zahl = Anzahl der Durchläufe. Das Intervall liegt zwischen vollständigen Durchläufen aller NodeIds.");
    countHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    pollingEnabled.addListener(SWT.Selection, event -> {
      if (pollingEnabled.getSelection() && triggerEnabled != null) triggerEnabled.setSelection(false);
      updatePollingControls();
    });
    updatePollingControls();
  }

  private void buildTriggerTab(TabFolder tabs) {
    Composite page = tab(tabs, "Trigger & Subscription");
    page.setLayout(new GridLayout(3, false));
    triggerEnabled = new Button(page, SWT.CHECK);
    triggerEnabled.setText("Trigger-Modus aktivieren");
    triggerEnabled.setSelection(meta.isTriggerEnabled());
    if (triggerEnabled.getSelection()) pollingEnabled.setSelection(false);
    triggerEnabled.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));

    new Label(page, SWT.NONE).setText("Trigger-NodeId");
    triggerNodeId = new Text(page, SWT.BORDER);
    triggerNodeId.setText(nvl(meta.getTriggerNodeId()));
    triggerNodeId.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button browseTrigger = new Button(page, SWT.PUSH);
    browseTrigger.setText("Browse…");
    browseTrigger.addListener(SWT.Selection, event -> browseTrigger());

    triggerDeadband = addText(page, "Absolutes Toleranzband", meta.getTriggerDeadband());
    triggerPublishingInterval = addText(page, "Subscription-Intervall (ms)", meta.getTriggerPublishingIntervalMs());
    Label note = new Label(page, SWT.WRAP);
    note.setText("Nach der ersten Subscription-Baseline löst jede Trigger-Änderung eine gemeinsame Momentaufnahme aller oben ausgewählten NodeIds aus. Toleranzband 0 meldet jede Wertänderung. Ein positives absolutes Band meldet numerische Änderungen nur, wenn der Betrag der Änderung größer als der Grenzwert ist: Bei 1 wird eine Sequenzänderung um genau 1 also unterdrückt. Das Subscription-Intervall ist der angeforderte Zustellzyklus; der Server kann mehrere gepufferte Änderungen gemeinsam senden. Poll count begrenzt die Anzahl der Momentaufnahmen (0 = unbegrenzt). capture_id gruppiert die Zeilen einer Momentaufnahme.");
    note.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    triggerEnabled.addListener(SWT.Selection, event -> {
      if (triggerEnabled.getSelection()) pollingEnabled.setSelection(false);
      updatePollingControls();
      updateBatchReadControls();
    });
    updatePollingControls();
    updateBatchReadControls();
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
        warning.setMessage("Trust-All wird in der Transformation gespeichert und auch bei jedem Lauf "
            + "sowie in Browse und Preview verwendet. Die Serveridentität wird nicht geprüft. "
            + "Der Zertifikatsaustausch für Sign/SignAndEncrypt bleibt aktiv; ein Angreifer könnte sich "
            + "trotzdem als Server ausgeben und möglicherweise Zugangsdaten erhalten. "
            + "Nur in einer kontrollierten Testumgebung fortfahren?");
        if (warning.open() != SWT.OK) trustAllServerCertificates.setSelection(false);
      }
      updateTrustAllControls();
    });
    Label trustAllHint = new Label(page, SWT.WRAP);
    trustAllHint.setText("Trust-All überspringt nur die Prüfung der Serveridentität. Bei Sign oder "
        + "SignAndEncrypt bleiben Zertifikatsaustausch und Verschlüsselung aktiv. Für Produktion ausgeschaltet "
        + "lassen; bei Security policy None gibt es keine Serverzertifikatsprüfung.");
    trustAllHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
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
    passwordHint.setText("PDI Encrypted ist reversible Verschleierung. Für produktive Deployments kann stattdessen eine Umgebungsvariable wie ${OPCUA_PASSWORD} verwendet werden.");
    passwordHint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    policy.addListener(SWT.Selection, event -> policyChanged());
    passwordStore.addListener(SWT.Selection, event -> updatePasswordHint());
    policyChanged(); updatePasswordHint();
  }

  private void buildErrorDiagnosticsTab(TabFolder tabs) {
    Composite page = tab(tabs, "Fehler & Diagnose");
    page.setLayout(new GridLayout(1, false));

    routeBadStatusToError = new Button(page, SWT.CHECK);
    routeBadStatusToError.setText("OPC-UA-Status Bad über den PDI-Fehlerpfad ausleiten");
    routeBadStatusToError.setSelection(meta.isRouteBadStatusToError());
    routeBadStatusToError.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    routeUncertainStatusToError = new Button(page, SWT.CHECK);
    routeUncertainStatusToError.setText("Status Uncertain ebenfalls über den Fehlerpfad ausleiten");
    routeUncertainStatusToError.setSelection(meta.isRouteUncertainStatusToError());
    routeUncertainStatusToError.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    Label qualityHint = new Label(page, SWT.WRAP);
    qualityHint.setText("Good bleibt im normalen Datenstrom. Uncertain bleibt standardmäßig ebenfalls dort. "
        + "Ausgeleitete Messwertfehler behalten Eingangszeile, NodeId, OPC-UA-Status, Quellzeit und capture_id. "
        + "Sie benötigen am Step einen konfigurierten PDI-Fehlerpfad.");
    qualityHint.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));

    reportCaptureGaps = new Button(page, SWT.CHECK);
    reportCaptureGaps.setText("Aufnahmelücken als Diagnoseereignisse über den PDI-Fehlerpfad ausgeben");
    reportCaptureGaps.setSelection(meta.isReportCaptureGaps());
    reportCaptureGaps.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    Label gapHint = new Label(page, SWT.WRAP);
    gapHint.setText("Standardmäßig aus. Meldet eine beobachtete Verbindungsunterbrechung erst nach erfolgreichem Reconnect "
        + "und nachgewiesene Queue-Verluste einmalig. Messwerte werden dabei nicht erzeugt; Diagnosezeilen sind "
        + "durch event_type/event_code markiert. Nicht bekannte Verlustzahlen oder Zeitfenster bleiben leer. "
        + "Auch diese Option benötigt einen konfigurierten PDI-Fehlerpfad.");
    gapHint.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
  }

  private Composite tab(TabFolder folder, String title) {
    TabItem item = new TabItem(folder, SWT.NONE);
    item.setText(title);
    Composite page = new Composite(folder, SWT.NONE);
    item.setControl(page);
    return page;
  }

  private Text addText(Composite parent, String label, String value) {
    new Label(parent, SWT.NONE).setText(label);
    Text field = new Text(parent, SWT.BORDER);
    field.setText(nvl(value)); field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(parent, SWT.NONE);
    return field;
  }

  private Combo addCombo(Composite parent, String label, String[] choices, String value) {
    new Label(parent, SWT.NONE).setText(label);
    Combo combo = new Combo(parent, SWT.DROP_DOWN | SWT.READ_ONLY);
    combo.setItems(choices); combo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    combo.select(indexOf(choices, value)); new Label(parent, SWT.NONE); return combo;
  }

  private static int indexOf(String[] values, String value) {
    for (int i = 0; i < values.length; i++) if (values[i].equals(value)) return i;
    return 0;
  }

  private void updatePollingControls() {
    boolean trigger = triggerEnabled != null && triggerEnabled.getSelection();
    pollingEnabled.setEnabled(!trigger);
    interval.setEnabled(pollingEnabled.getSelection() && !trigger);
    pollCount.setEnabled(trigger || pollingEnabled.getSelection());
    if (countLabel != null) countLabel.setText(trigger ? "Trigger capture count" : "Polling count");
    if (triggerNodeId != null) {
      triggerNodeId.setEnabled(trigger);
      triggerDeadband.setEnabled(trigger);
      triggerPublishingInterval.setEnabled(trigger);
    }
  }

  private void updateBatchReadControls() {
    if (batchReadEnabled != null) {
      batchReadEnabled.setEnabled(triggerEnabled == null || !triggerEnabled.getSelection());
    }
  }

  private void updateNodeInputControls() {
    boolean fromInput = nodeIdsFromInput != null && nodeIdsFromInput.getSelection();
    if (nodeIds != null) nodeIds.setEnabled(!fromInput);
    if (browseNodes != null) browseNodes.setEnabled(!fromInput);
    if (previewNodes != null) previewNodes.setEnabled(!fromInput);
    if (nodeIdField != null) nodeIdField.setEnabled(fromInput);
    if (namespaceUriField != null) namespaceUriField.setEnabled(fromInput);
    if (namespaceInputType != null) namespaceInputType.setEnabled(fromInput);
  }

  private void policyChanged() {
    String selectedPolicy = policy.getText();
    if ("Basic128Rsa15".equals(selectedPolicy) && !"Basic128Rsa15".equals(previousPolicy)) {
      MessageBox warning = new MessageBox(shell, SWT.ICON_WARNING | SWT.OK | SWT.CANCEL);
      warning.setText("Veraltete OPC-UA-Security-Policy");
      warning.setMessage("Basic128Rsa15 ist veraltet und sollte nur verwendet werden, wenn der Server "
          + "keine aktuelle Policy anbietet. Wenn möglich, konfiguriere Basic256Sha256 oder eine neuere Policy. "
          + "Basic128Rsa15 trotzdem für diesen Kompatibilitätstest auswählen?");
      if (warning.open() != SWT.OK) {
        policy.setText(previousPolicy);
        selectedPolicy = previousPolicy;
      }
    }
    previousPolicy = selectedPolicy;
    boolean secure = policy.getText().length() > 0 && !"None".equals(policy.getText());
    if (!secure) { mode.select(0); mode.setEnabled(false); }
    else { mode.setEnabled(true); if ("None".equals(mode.getText())) mode.setText("SignAndEncrypt"); }
    updateTrustAllControls();
  }

  private void updateTrustAllControls() {
    boolean secure = policy != null && policy.getText().length() > 0 && !"None".equals(policy.getText());
    boolean strictCertificateCheck = secure && !trustAllServerCertificates.getSelection();
    serverCertificate.setEnabled(strictCertificateCheck);
    chooseCertificate.setEnabled(strictCertificateCheck);
    trustAllServerCertificates.setEnabled(secure);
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
        resolved(username.getText()), resolved(password.getText()), resolved(serverCertificate.getText()),
        trustAllServerCertificates.getSelection(), true);
    if (selected != null && !selected.isEmpty()) {
      for (String nodeId : selected.split(",")) appendNodeId(nodeId);
    }
  }

  private void browseTrigger() {
    String selected = OpcUaBrowseDialog.open(shell, resolved(endpoint.getText()), policy.getText(), mode.getText(),
        resolved(username.getText()), resolved(password.getText()), resolved(serverCertificate.getText()),
        trustAllServerCertificates.getSelection(), false);
    if (selected != null && !selected.isEmpty()) triggerNodeId.setText(selected);
  }

  private void preview() {
    OpcUaPreviewDialog.open(shell, resolved(endpoint.getText()), namespaceUri.getText().trim(), nodeIds.getText().trim(),
        policy.getText(), mode.getText(), resolved(username.getText()), resolved(password.getText()),
        resolved(serverCertificate.getText()), trustAllServerCertificates.getSelection());
  }

  private String resolved(String value) { return transMeta.environmentSubstitute(value == null ? "" : value); }

  private void appendNodeId(String selectedNode) {
    String current = nodeIds.getText().trim();
    for (String item : current.split(",")) if (item.trim().equals(selectedNode)) return;
    nodeIds.setText(current.isEmpty() ? selectedNode : current + "," + selectedNode);
  }

  private void save() {
    String stepNameValue = stepNameInput.getText().trim();
    if (stepNameValue.isEmpty()) { error("Bitte einen Namen für den Step eingeben."); return; }
    boolean secure = !"None".equals(policy.getText());
    boolean variable = PASSWORD_STORES[1].equals(passwordStore.getText());
    boolean trigger = triggerEnabled.getSelection();
    boolean dynamicNodes = nodeIdsFromInput.getSelection();
    String nodeIdFieldValue = nodeIdField.getText().trim();
    String namespaceUriFieldValue = namespaceUriField.getText().trim();
    if (dynamicNodes) {
      if (nodeIdFieldValue.isEmpty()) {
        error("Für dynamische NodeIds bitte ein NodeId-Feld angeben."); return;
      }
      if (!namespaceUriFieldValue.isEmpty() && nodeIdFieldValue.equalsIgnoreCase(namespaceUriFieldValue)) {
        error("NodeId-Feld und Namespace-URI-Feld müssen verschieden sein."); return;
      }
    } else if (nodeIds.getText().trim().isEmpty()) {
      error("Bitte mindestens eine NodeId eingeben oder den Bezug aus Eingangszeilen aktivieren."); return;
    }
    if (!dynamicNodes && namespaceUri.getText().trim().isEmpty()) {
      for (String specification : nodeIds.getText().split(",")) {
        String nodeId = specification.trim();
        if (!nodeId.isEmpty() && !nodeId.startsWith("ns=") && !nodeId.startsWith("nsu=")) {
          error("Die Namespace-URI ist leer. Bitte eine URI eintragen oder jede NodeId vollständig mit ns= bzw. nsu= angeben."); return;
        }
      }
      String triggerId = triggerNodeId.getText().trim();
      if (triggerEnabled.getSelection() && !triggerId.isEmpty()
          && !triggerId.startsWith("ns=") && !triggerId.startsWith("nsu=")) {
        error("Die Namespace-URI ist leer. Bitte auch die Trigger-NodeId vollständig mit ns= oder nsu= angeben."); return;
      }
    }
    if (trigger) {
      if (triggerNodeId.getText().trim().isEmpty()) { error("Für den Trigger-Modus muss eine Trigger-NodeId gewählt werden."); return; }
      try {
        String countValue = resolved(pollCount.getText()).trim();
        if (!isVariableReference(countValue) && Integer.parseInt(countValue) < 0) throw new NumberFormatException();
        double deadband = Double.parseDouble(resolved(triggerDeadband.getText()).trim());
        long publishing = Long.parseLong(resolved(triggerPublishingInterval.getText()).trim());
        if (Double.isNaN(deadband) || Double.isInfinite(deadband) || deadband < 0 || publishing < 1) throw new NumberFormatException();
      } catch (NumberFormatException e) {
        error("Das Toleranzband muss eine endliche Zahl ab 0 und das Subscription-Intervall mindestens 1 ms sein."); return;
      }
    }
    if (pollingEnabled.getSelection()) {
      try {
        String countValue = resolved(pollCount.getText()).trim();
        String intervalValue = resolved(interval.getText()).trim();
        if (!isVariableReference(countValue) && Integer.parseInt(countValue) < 0) throw new NumberFormatException();
        if (!isVariableReference(intervalValue) && Long.parseLong(intervalValue) < 1) throw new NumberFormatException();
      } catch (NumberFormatException e) {
        error("Bei aktiviertem Polling muss Polling count mindestens 0 und das Intervall mindestens 1 ms sein."); return;
      }
    }
    if (secure && !trustAllServerCertificates.getSelection() && serverCertificate.getText().trim().isEmpty()) {
      error("Für einen sicheren Endpunkt muss das Serverzertifikat ausgewählt werden, wenn Trust-All ausgeschaltet ist."); return;
    }
    if (!secure && !username.getText().trim().isEmpty()) { error("Benutzername und Passwort können nicht mit Security policy None verwendet werden."); return; }
    if (variable && !password.getText().matches("\\$\\{[A-Za-z0-9_.-]+}")) { error("Als Passwortvariable bitte eine Referenz wie ${OPCUA_PASSWORD} eintragen."); return; }
    String endpointValue = endpoint.getText().trim();
    String namespaceValue = namespaceUri.getText().trim();
    String nodeIdsValue = nodeIds.getText().trim();
    String intervalValue = interval.getText().trim();
    String pollCountValue = pollCount.getText().trim();
    String policyValue = policy.getText();
    String modeValue = mode.getText();
    String usernameValue = username.getText().trim();
    String passwordValue = password.getText();
    String certificateValue = serverCertificate.getText().trim();
    String triggerNodeValue = triggerNodeId.getText().trim();
    String triggerDeadbandValue = triggerDeadband.getText().trim();
    String triggerPublishingValue = triggerPublishingInterval.getText().trim();
    boolean trustAllValue = trustAllServerCertificates.getSelection();
    boolean batchReadValue = batchReadEnabled.getSelection();
    boolean changed = !Objects.equals(meta.getEndpoint(), endpointValue)
        || !Objects.equals(meta.getNamespaceUri(), namespaceValue)
        || !Objects.equals(meta.getNodeIds(), nodeIdsValue)
        || meta.isNodeIdsFromInput() != dynamicNodes
        || !Objects.equals(meta.getNodeIdField(), nodeIdFieldValue)
        || !Objects.equals(meta.getNamespaceUriField(), namespaceUriFieldValue)
        || meta.isNamespaceIndexFromInput() != (namespaceInputType.getSelectionIndex() == 1)
        || !Objects.equals(meta.getPollingIntervalMs(), intervalValue)
        || !Objects.equals(meta.getPollCount(), pollCountValue)
        || meta.isPollingEnabled() != pollingEnabled.getSelection()
        || meta.isBatchReadEnabled() != batchReadValue
        || meta.isTriggerEnabled() != trigger
        || meta.isRouteBadStatusToError() != routeBadStatusToError.getSelection()
        || meta.isRouteUncertainStatusToError() != routeUncertainStatusToError.getSelection()
        || meta.isReportCaptureGaps() != reportCaptureGaps.getSelection()
        || !Objects.equals(meta.getTriggerNodeId(), triggerNodeValue)
        || !Objects.equals(meta.getTriggerDeadband(), triggerDeadbandValue)
        || !Objects.equals(meta.getTriggerPublishingIntervalMs(), triggerPublishingValue)
        || !Objects.equals(meta.getSecurityPolicy(), policyValue)
        || !Objects.equals(meta.getSecurityMode(), modeValue)
        || !Objects.equals(meta.getUsername(), usernameValue)
        || !Objects.equals(meta.getPassword(), passwordValue)
        || meta.isPasswordVariable() != variable
        || !Objects.equals(meta.getServerCertificate(), certificateValue)
        || meta.isTrustAllServerCertificates() != trustAllValue;
    meta.setEndpoint(endpointValue); meta.setNamespaceUri(namespaceValue);
    meta.setNodeIds(nodeIdsValue); meta.setPollingEnabled(pollingEnabled.getSelection());
    meta.setNodeIdsFromInput(dynamicNodes);
    meta.setBatchReadEnabled(batchReadValue);
    meta.setNodeIdField(nodeIdFieldValue); meta.setNamespaceUriField(namespaceUriFieldValue);
    meta.setNamespaceIndexFromInput(namespaceInputType.getSelectionIndex() == 1);
    meta.setTriggerEnabled(trigger); meta.setTriggerNodeId(triggerNodeValue);
    meta.setRouteBadStatusToError(routeBadStatusToError.getSelection());
    meta.setRouteUncertainStatusToError(routeUncertainStatusToError.getSelection());
    meta.setReportCaptureGaps(reportCaptureGaps.getSelection());
    meta.setTriggerDeadband(triggerDeadbandValue); meta.setTriggerPublishingIntervalMs(triggerPublishingValue);
    meta.setPollingIntervalMs(intervalValue); meta.setPollCount(pollCountValue);
    meta.setSecurityPolicy(policyValue); meta.setSecurityMode(modeValue);
    meta.setUsername(usernameValue); meta.setPassword(passwordValue);
    meta.setPasswordVariable(variable); meta.setServerCertificate(certificateValue);
    meta.setTrustAllServerCertificates(trustAllValue);
    if (changed) meta.setChanged();
    stepname = stepNameValue;
    result = stepNameValue;
    shell.close();
  }

  private void error(String message) {
    MessageBox box = new MessageBox(shell, SWT.OK | SWT.ICON_ERROR); box.setText("OPC UA Konfiguration");
    box.setMessage(message); box.open();
  }

  private static boolean isVariableReference(String value) {
    return value.matches("\\$\\{[A-Za-z0-9_.-]+}");
  }

  private static String nvl(String value) { return value == null ? "" : value; }
}
