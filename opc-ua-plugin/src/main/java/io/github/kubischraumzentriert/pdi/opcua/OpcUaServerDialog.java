package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.TableEditor;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.TransHopMeta;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

/** Dialog for endpoint settings and the explicitly published variables. */
final class OpcUaServerDialog extends BaseStepDialog implements StepDialogInterface {
  private static final String[] DATA_TYPES = OpcUaWriteValueConverter.DATA_TYPES.toArray(new String[0]);
  private static final String[] POLICIES = {"Basic256Sha256", "Aes128_Sha256_RsaOaep",
      "Aes256_Sha256_RsaPss", "None"};
  private static final String[] MODES = {"SignAndEncrypt", "Sign", "None"};
  private static final String[] PASSWORD_STORES = {"PDI Encrypted", "Environment variable"};
  private final OpcUaServerMeta meta;
  private Text stepName, bindAddress, advertisedHost, port, path, namespaceUri;
  private Combo sourceNodeIdField, sourceStepSelector;
  private Text sourceIdField, sourceStateField;
  private Combo securityPolicy, securityMode, passwordStore;
  private Button usernameAuthenticationWithoutTransportSecurity;
  private Button removeSelectedVariables, removeAllVariables;
  private Button sourceDiagnosticsEnabled, removeSourceDiagnostic;
  private Table sourceDiagnosticsTable;
  private Composite sourceDiagnosticsControls;
  private Text username, password;
  private Label noSecurityAuthenticationWarning;
  private Label certificateInfo, trustInfo;
  private Table variables;
  private final OpcUaTableSelectionSnapshot<TableItem> selectedVariableItems = new OpcUaTableSelectionSnapshot<>();
  private String result;

  OpcUaServerDialog(Shell parent, StepMetaInterface stepMeta, TransMeta transMeta, String stepName) {
    super(parent, stepMeta, transMeta, stepName);
    meta = (OpcUaServerMeta) stepMeta;
    stepname = stepName;
  }

  @Override public String open() {
    Shell parent = getParent();
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Server v0.10.4-SNAPSHOT");
    shell.setLayout(new GridLayout(1, false));

    Composite heading = new Composite(shell, SWT.NONE);
    heading.setLayout(new GridLayout(2, false));
    heading.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(heading, SWT.NONE).setText("Step name");
    stepName = new Text(heading, SWT.BORDER);
    stepName.setText(nvl(stepname));
    stepName.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    org.eclipse.swt.widgets.TabFolder tabs = new org.eclipse.swt.widgets.TabFolder(shell, SWT.NONE);
    tabs.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    buildEndpointTab(tabs);
    buildVariablesTab(tabs);
    buildDiagnosticsTab(tabs);
    buildSecurityTab(tabs);

    Composite buttons = new Composite(shell, SWT.NONE);
    buttons.setLayout(new GridLayout(4, false));
    buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button help = new Button(buttons, SWT.PUSH); help.setText("Hilfe");
    help.addListener(SWT.Selection, event -> OpcUaStepHelp.open(
        shell, "OPC UA Server", OpcUaStepHelp.SERVER_DOCUMENTATION_URL));
    Label spacer = new Label(buttons, SWT.NONE);
    spacer.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button ok = new Button(buttons, SWT.PUSH); ok.setText("OK");
    Button cancel = new Button(buttons, SWT.PUSH); cancel.setText("Cancel");
    ok.addListener(SWT.Selection, event -> save());
    cancel.addListener(SWT.Selection, event -> { result = null; shell.close(); });
    shell.setDefaultButton(ok);
    shell.setSize(900, 690);
    shell.open();
    while (!shell.isDisposed()) if (!parent.getDisplay().readAndDispatch()) parent.getDisplay().sleep();
    return result;
  }

  private void buildEndpointTab(org.eclipse.swt.widgets.TabFolder tabs) {
    Composite page = page(tabs, "Server");
    page.setLayout(new GridLayout(2, false));
    bindAddress = addText(page, "Bind-Adresse", meta.getBindAddress());
    advertisedHost = addText(page, "Angekündigter Host", meta.getAdvertisedHost());
    port = addText(page, "Port", meta.getPort());
    path = addText(page, "Endpoint-Pfad", meta.getPath());
    namespaceUri = addText(page, "Namespace-URI", meta.getNamespaceUri());
    Label note = new Label(page, SWT.WRAP);
    note.setText("Die Transformation muss laufen, solange der OPC-UA-Server erreichbar sein soll. "
        + "Nach Ende der Eingangszeilen bleibt der Server bis zum manuellen Stop aktiv.");
    note.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1));
  }

  private void buildVariablesTab(org.eclipse.swt.widgets.TabFolder tabs) {
    Composite page = page(tabs, "Variablen");
    page.setLayout(new GridLayout(1, false));
    Composite mapping = new Composite(page, SWT.NONE);
    mapping.setLayout(new GridLayout(2, false));
    mapping.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(mapping, SWT.NONE).setText("Eingehendes NodeId-Feld");
    sourceNodeIdField = new Combo(mapping, SWT.DROP_DOWN);
    sourceNodeIdField.setItems(fieldSuggestionsWithCurrent(meta.getSourceNodeIdField()));
    sourceNodeIdField.setText(nvl(meta.getSourceNodeIdField()));
    sourceNodeIdField.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(mapping, SWT.NONE).setText("Quell-ID-Feld (optional)");
    sourceIdField = new Text(mapping, SWT.BORDER);
    sourceIdField.setText(nvl(meta.getSourceIdField()));
    sourceIdField.setMessage("z. B. source_id");
    sourceIdField.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    variables = new Table(page, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI);
    variables.setHeaderVisible(true);
    variables.setLinesVisible(true);
    variables.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    String[] headers = {"Server-NodeId", "Quelle", "Quell-NodeId (Zeilenwert)", "Anzeigename", "Datentyp",
        "Wertefeld (optional)", "Startwert"};
    int[] widths = {130, 105, 180, 130, 95, 155, 120};
    for (int i = 0; i < headers.length; i++) {
      TableColumn column = new TableColumn(variables, SWT.NONE);
      column.setText(headers[i]); column.setWidth(widths[i]);
    }
    for (OpcUaPublishedVariable variable : meta.getVariables()) addVariableRow(variable);
    variables.addListener(SWT.MouseDoubleClick, event -> editSelectedCell(event.x, event.y));
    variables.addListener(SWT.Selection, event -> {
      selectedVariableItems.capture(variables.getSelection());
      updateVariableActions();
    });

    Composite importControls = new Composite(page, SWT.NONE);
    importControls.setLayout(new GridLayout(3, false));
    importControls.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(importControls, SWT.NONE).setText("Vorgänger-Step");
    sourceStepSelector = new Combo(importControls, SWT.DROP_DOWN | SWT.READ_ONLY);
    populatePreviousSteps();
    sourceStepSelector.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button importSelected = new Button(importControls, SWT.PUSH);
    importSelected.setText("Aus Vorgänger-Step importieren");
    importSelected.setToolTipText("Übernimmt alle angebotenen Variablen des ausgewählten Vorgänger-Steps.");
    importSelected.setEnabled(sourceStepSelector.getItemCount() > 0);
    importSelected.addListener(SWT.Selection, event -> importPreviousStepVariables());

    Composite controls = new Composite(page, SWT.NONE);
    controls.setLayout(new GridLayout(3, false));
    controls.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));
    Button add = new Button(controls, SWT.PUSH); add.setText("Variable hinzufügen");
    removeSelectedVariables = new Button(controls, SWT.PUSH);
    removeSelectedVariables.setText("Ausgewählte löschen");
    removeAllVariables = new Button(controls, SWT.PUSH);
    removeAllVariables.setText("Alle löschen");
    add.addListener(SWT.Selection, event -> {
      addVariableRow(new OpcUaPublishedVariable("NewVariable", "NewVariable", "String", "", ""));
      updateVariableActions();
    });
    removeSelectedVariables.addListener(SWT.Selection, event -> deleteSelectedVariables());
    removeAllVariables.addListener(SWT.Selection, event -> confirmDeleteAllVariables());
    updateVariableActions();
    Label note = new Label(page, SWT.WRAP);
    note.setText("Doppelklick auf eine Zelle zum Bearbeiten. Bei gefülltem Eingangs-NodeId-Feld wird jede Zeile "
        + "nur der Variablen zugeordnet, deren Quell-NodeId exakt zum Zeilenwert passt. Mit Quell-ID-Feld wird "
        + "zusätzlich Quelle + Quell-NodeId abgeglichen. Quelle und NodeId kommen als normale PDI-Eingabefelder; "
        + "der Server-Step ist nicht an OPC-UA-Read gebunden. Bei leerem NodeId-Feld bleibt die bisherige "
        + "Zuordnung über Wertefeld aktiv. Ein OPC-UA-Read-Step importiert feste NodeIds mit echtem "
        + "OPC-UA-Typ und verwendet value_native; andere Steps importieren alle angebotenen Felder mit ihrem PDI-Typ. "
        + "Ein leerer Startwert wird passend zum Datentyp initialisiert (z. B. 0 für Int32).");
    note.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
  }

  private void buildDiagnosticsTab(org.eclipse.swt.widgets.TabFolder tabs) {
    Composite page = page(tabs, "Diagnose");
    page.setLayout(new GridLayout(1, false));
    sourceDiagnosticsEnabled = new Button(page, SWT.CHECK);
    sourceDiagnosticsEnabled.setText("Quellendiagnose am OPC-UA-Endpunkt veröffentlichen");
    sourceDiagnosticsEnabled.setSelection(meta.isSourceDiagnosticsEnabled());
    sourceDiagnosticsEnabled.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    sourceDiagnosticsControls = new Composite(page, SWT.NONE);
    sourceDiagnosticsControls.setLayout(new GridLayout(2, false));
    sourceDiagnosticsControls.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    new Label(sourceDiagnosticsControls, SWT.NONE).setText("Quellen-Zustandsfeld (optional)");
    sourceStateField = new Text(sourceDiagnosticsControls, SWT.BORDER);
    sourceStateField.setText(nvl(meta.getSourceStateField()));
    sourceStateField.setMessage("CONNECTED / DISCONNECTED");
    sourceStateField.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    Label stateHint = new Label(sourceDiagnosticsControls, SWT.WRAP);
    stateHint.setText("Nur explizite Feldwerte CONNECTED oder DISCONNECTED ändern den Quellenzustand. "
        + "Ohne Zustandsfeld bleibt er UNKNOWN. Ein erfolgreicher Messwert allein wird nicht als "
        + "Verbindungsstatus ausgegeben.");
    stateHint.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1));

    sourceDiagnosticsTable = new Table(sourceDiagnosticsControls, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI);
    sourceDiagnosticsTable.setHeaderVisible(true);
    sourceDiagnosticsTable.setLinesVisible(true);
    sourceDiagnosticsTable.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1));
    String[] headers = {"Quell-ID", "Max. Alter (ms, 0 = aus)"};
    int[] widths = {220, 210};
    for (int i = 0; i < headers.length; i++) {
      TableColumn column = new TableColumn(sourceDiagnosticsTable, SWT.NONE);
      column.setText(headers[i]);
      column.setWidth(widths[i]);
    }
    for (OpcUaSourceDiagnostic source : meta.getSourceDiagnostics()) addSourceDiagnosticRow(source);
    sourceDiagnosticsTable.addListener(SWT.MouseDoubleClick,
        event -> editSourceDiagnosticCell(event.x, event.y));
    sourceDiagnosticsTable.addListener(SWT.Selection, event -> updateSourceDiagnosticActions());

    Composite controls = new Composite(sourceDiagnosticsControls, SWT.NONE);
    controls.setLayout(new GridLayout(2, false));
    Button add = new Button(controls, SWT.PUSH);
    add.setText("Quelle hinzufügen");
    removeSourceDiagnostic = new Button(controls, SWT.PUSH);
    removeSourceDiagnostic.setText("Quelle entfernen");
    add.addListener(SWT.Selection, event -> {
      addSourceDiagnosticRow(new OpcUaSourceDiagnostic("Source" + (sourceDiagnosticsTable.getItemCount() + 1), 0));
      updateSourceDiagnosticActions();
    });
    removeSourceDiagnostic.addListener(SWT.Selection, event -> {
      for (TableItem item : sourceDiagnosticsTable.getSelection()) item.dispose();
      updateSourceDiagnosticActions();
    });
    sourceDiagnosticsEnabled.addListener(SWT.Selection, event -> updateDiagnosticsControls());
    updateSourceDiagnosticActions();
    updateDiagnosticsControls();
  }

  private void updateDiagnosticsControls() {
    sourceDiagnosticsControls.setEnabled(sourceDiagnosticsEnabled.getSelection());
    updateSourceDiagnosticActions();
  }

  private void updateSourceDiagnosticActions() {
    if (removeSourceDiagnostic != null && !removeSourceDiagnostic.isDisposed()) {
      removeSourceDiagnostic.setEnabled(sourceDiagnosticsEnabled.getSelection()
          && sourceDiagnosticsTable.getSelectionCount() > 0);
    }
  }

  private void addSourceDiagnosticRow(OpcUaSourceDiagnostic source) {
    TableItem item = new TableItem(sourceDiagnosticsTable, SWT.NONE);
    item.setText(new String[] {source.getSourceId(), String.valueOf(source.getMaxAgeMs())});
  }

  private void editSourceDiagnosticCell(int x, int y) {
    TableItem item = sourceDiagnosticsTable.getItem(new Point(x, y));
    if (item == null) return;
    int column = item.getBounds(0).contains(x, y) ? 0 : item.getBounds(1).contains(x, y) ? 1 : -1;
    if (column < 0) return;
    TableEditor editor = new TableEditor(sourceDiagnosticsTable);
    editor.horizontalAlignment = SWT.LEFT;
    editor.grabHorizontal = true;
    Text text = new Text(sourceDiagnosticsTable, SWT.SINGLE | SWT.BORDER);
    text.setText(item.getText(column));
    editor.setEditor(text, item, column);
    text.addListener(SWT.FocusOut, event -> commitEditor(editor, item, column, text.getText()));
    text.addListener(SWT.Traverse, event -> {
      if (event.detail == SWT.TRAVERSE_RETURN) commitEditor(editor, item, column, text.getText());
    });
    text.selectAll();
    text.setFocus();
  }

  private void populatePreviousSteps() {
    StepMeta currentStep = transMeta.findStep(stepname);
    if (currentStep == null) return;
    for (TransHopMeta hop : transMeta.getTransHops()) {
      if (hop.getToStep() == currentStep) sourceStepSelector.add(hop.getFromStep().getName());
    }
    if (sourceStepSelector.getItemCount() > 0) sourceStepSelector.select(0);
  }

  private void importPreviousStepVariables() {
    int selected = sourceStepSelector.getSelectionIndex();
    if (selected < 0) {
      showImportError("Bitte wähle zuerst einen Vorgänger-Step aus.");
      return;
    }
    try {
      StepMeta sourceStep = transMeta.findStep(sourceStepSelector.getItem(selected));
      if (sourceStep == null) throw new IllegalArgumentException("Der ausgewählte Vorgänger-Step wurde nicht gefunden.");
      List<OpcUaPublishedVariable> imported;
      if (sourceStep.getStepMetaInterface() instanceof OpcUaReadMeta
          && !((OpcUaReadMeta) sourceStep.getStepMetaInterface()).isNodeIdsFromInput()) {
        OpcUaReadMeta readMeta = (OpcUaReadMeta) sourceStep.getStepMetaInterface();
        imported = OpcUaServerVariableImporter.readVariables(readMeta,
            value -> transMeta.environmentSubstitute(value == null ? "" : value));
        sourceNodeIdField.setText("node_id");
      } else {
        imported = OpcUaServerVariableImporter.fromInputFields(transMeta.getStepFields(sourceStep));
        sourceNodeIdField.setText("");
      }
      mergeImportedVariables(imported);
      updateVariableActions();
      org.eclipse.swt.widgets.MessageBox message = new org.eclipse.swt.widgets.MessageBox(shell, SWT.ICON_INFORMATION | SWT.OK);
      message.setText("OPC-UA-Variablen importiert");
      message.setMessage(imported.size() + " Variable(n) wurden aus '" + sourceStep.getName()
          + "' übernommen. Prüfe bei Bedarf Ziel-NodeIds, Wertefeld und Startwerte.");
      message.open();
    } catch (Exception e) {
      showImportError("Import aus '" + sourceStepSelector.getText() + "' fehlgeschlagen.\n\n"
          + OpcUaConnection.describeFailure(e));
    }
  }

  private void deleteSelectedVariables() {
    List<TableItem> selected = liveSelectedVariableItems();
    removeSelectedVariableRows(variables, selected);
    selectedVariableItems.clear();
    updateVariableActions();
  }

  private void confirmDeleteAllVariables() {
    int count = variables.getItemCount();
    if (count == 0) return;
    org.eclipse.swt.widgets.MessageBox confirm = new org.eclipse.swt.widgets.MessageBox(
        shell, SWT.ICON_QUESTION | SWT.OK | SWT.CANCEL);
    confirm.setText("Alle Variablen löschen?");
    confirm.setMessage("Alle " + count + " Variablen aus der Liste entfernen?");
    if (confirm.open() == SWT.OK) {
      removeAllVariableRows(variables);
      selectedVariableItems.clear();
    }
    updateVariableActions();
  }

  private List<TableItem> liveSelectedVariableItems() {
    return selectedVariableItems.resolve(variables.getSelection());
  }

  static void removeSelectedVariableRows(Table table, List<TableItem> selectedItems) {
    for (int i = selectedItems.size() - 1; i >= 0; i--) {
      TableItem item = selectedItems.get(i);
      if (item != null && !item.isDisposed() && item.getParent() == table) item.dispose();
    }
  }

  static void removeAllVariableRows(Table table) {
    int itemCount = table.getItemCount();
    if (itemCount > 0) table.remove(0, itemCount - 1);
  }

  private void updateVariableActions() {
    if (removeSelectedVariables != null && !removeSelectedVariables.isDisposed()) {
      removeSelectedVariables.setEnabled(!liveSelectedVariableItems().isEmpty());
    }
    if (removeAllVariables != null && !removeAllVariables.isDisposed()) {
      removeAllVariables.setEnabled(variables.getItemCount() > 0);
    }
  }

  private void mergeImportedVariables(List<OpcUaPublishedVariable> imported) {
    java.util.Map<String, TableItem> existingItems = new java.util.HashMap<>();
    for (TableItem item : variables.getItems()) {
    String identity = importIdentity(item.getText(0), item.getText(2));
      existingItems.put(identity, item);
    }
    for (OpcUaPublishedVariable variable : imported) {
      String identity = importIdentity(variable.getNodeId(), variable.getSourceNodeId());
      TableItem existing = existingItems.get(identity);
      if (existing == null) {
        addVariableRow(variable);
        existingItems.put(identity, variables.getItem(variables.getItemCount() - 1));
      } else {
      existing.setText(3, variable.getBrowseName());
      existing.setText(4, variable.getDataType());
      existing.setText(5, variable.getInputField());
      }
    }
  }

  private static String importIdentity(String nodeId, String sourceNodeId) {
    return sourceNodeId == null || sourceNodeId.trim().isEmpty()
        ? "target:" + nodeId : "source:" + sourceNodeId;
  }

  private void showImportError(String text) {
    org.eclipse.swt.widgets.MessageBox message = new org.eclipse.swt.widgets.MessageBox(shell, SWT.ICON_ERROR | SWT.OK);
    message.setText("OPC-UA-Variablenimport");
    message.setMessage(text);
    message.open();
  }

  private void buildSecurityTab(org.eclipse.swt.widgets.TabFolder tabs) {
    Composite page = page(tabs, "Sicherheit");
    page.setLayout(new GridLayout(3, false));
    securityPolicy = addCombo(page, "Security policy", POLICIES, meta.getSecurityPolicy());
    securityMode = addCombo(page, "Message security mode", MODES, meta.getSecurityMode());
    usernameAuthenticationWithoutTransportSecurity = new Button(page, SWT.CHECK);
    usernameAuthenticationWithoutTransportSecurity.setText(
        "Username/Password bei Policy None erlauben (Passwort unverschlüsselt)");
    usernameAuthenticationWithoutTransportSecurity.setSelection(
        meta.isUsernameAuthenticationWithoutTransportSecurity());
    usernameAuthenticationWithoutTransportSecurity.setLayoutData(
        new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
    new Label(page, SWT.NONE);
    new Label(page, SWT.NONE);
    new Label(page, SWT.NONE);
    username = addText(page, "Username", meta.getUsername());
    new Label(page, SWT.NONE).setText("Password storage");
    passwordStore = new Combo(page, SWT.DROP_DOWN | SWT.READ_ONLY);
    passwordStore.setItems(PASSWORD_STORES);
    passwordStore.select(meta.isPasswordVariable() ? 1 : 0);
    passwordStore.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(page, SWT.NONE);
    new Label(page, SWT.NONE).setText("Password (masked)");
    password = new Text(page, SWT.BORDER | SWT.PASSWORD);
    password.setText(nvl(meta.getPassword()));
    password.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(page, SWT.NONE);
    certificateInfo = new Label(page, SWT.WRAP);
    certificateInfo.setText("Serverzertifikat wird beim ersten sicheren Start erzeugt und bleibt stabil unter "
        + OpcUaServerRuntime.defaultSecurityDirectory() + ". Zertifikat: server.der; privater Schlüssel: server.pk8. "
        + "Clients müssen server.der als vertrauenswürdig importieren.");
    certificateInfo.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    trustInfo = new Label(page, SWT.WRAP);
    trustInfo.setText("Nur bekannte Client-Anwendungszertifikate werden akzeptiert. Lege deren DER-Dateien unter "
        + OpcUaServerRuntime.defaultSecurityDirectory().resolve("trust-list/trusted/certs")
        + " ab. Beim PDI Read/Write-Client ist es dessen client.der. Trust-All auf der Client-Seite ersetzt "
        + "diese Client-Zertifikatsprüfung nicht.");
    trustInfo.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    Label hint = new Label(page, SWT.WRAP);
    hint.setText("Sign/SignAndEncrypt verwenden immer Zertifikate; diese Checkbox schaltet deren Austausch "
        + "nicht ab und ist nur für Policy None verfügbar. Bei None/None kann der Server ohne Zertifikatsdateien "
        + "laufen; die optionale Anmeldung überträgt das Passwort unverschlüsselt. PDI Encrypted ist reversible "
        + "Verschleierung. Für produktive Deployments kann eine Umgebungsvariable wie "
        + "${OPCUA_SERVER_PASSWORD} verwendet werden.");
    hint.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1));
    noSecurityAuthenticationWarning = new Label(page, SWT.WRAP);
    noSecurityAuthenticationWarning.setText("");
    GridData warningLayout = new GridData(SWT.FILL, SWT.TOP, true, false, 3, 1);
    warningLayout.exclude = true;
    noSecurityAuthenticationWarning.setLayoutData(warningLayout);
    securityPolicy.addListener(SWT.Selection, event -> {
      if ("None".equals(securityPolicy.getText())
          && !usernameAuthenticationWithoutTransportSecurity.getSelection()
          && !username.getText().trim().isEmpty() && !password.getText().isEmpty()) {
        usernameAuthenticationWithoutTransportSecurity.setSelection(true);
      }
      updateSecurityControls();
    });
    securityMode.addListener(SWT.Selection, event -> updateSecurityControls());
    usernameAuthenticationWithoutTransportSecurity.addListener(SWT.Selection,
        event -> updateSecurityControls());
    updateSecurityControls();
  }

  private void updateSecurityControls() {
    boolean none = "None".equals(securityPolicy.getText());
    securityMode.setEnabled(!none);
    if (none) securityMode.setText("None");
    else if ("None".equals(securityMode.getText())) securityMode.setText("SignAndEncrypt");
    usernameAuthenticationWithoutTransportSecurity.setEnabled(none);
    setExcluded(certificateInfo, none);
    setExcluded(trustInfo, none);
    username.setEnabled(true);
    password.setEnabled(true);
    passwordStore.setEnabled(true);
    if (none && usernameAuthenticationWithoutTransportSecurity.getSelection()) {
      noSecurityAuthenticationWarning.setText("Unsicher: Bei Security policy None werden Benutzername und Passwort "
          + "unverschlüsselt übertragen. Nur lokal oder innerhalb eines vertrauenswürdigen, verschlüsselten VPNs "
          + "verwenden. Für verschlüsselte Anmeldung eine sichere Policy und Sign oder SignAndEncrypt wählen.");
    } else {
      noSecurityAuthenticationWarning.setText("Ohne diese Option ist der None-Endpoint anonym; eingetragene "
          + "Zugangsdaten werden dann nicht zur Anmeldung verwendet.");
    }
    noSecurityAuthenticationWarning.setVisible(none);
    ((GridData) noSecurityAuthenticationWarning.getLayoutData()).exclude = !none;
    noSecurityAuthenticationWarning.getParent().layout(true, true);
  }

  private static void setExcluded(Label label, boolean excluded) {
    label.setVisible(!excluded);
    ((GridData) label.getLayoutData()).exclude = excluded;
  }

  private Combo addCombo(Composite parent, String label, String[] choices, String value) {
    new Label(parent, SWT.NONE).setText(label);
    Combo combo = new Combo(parent, SWT.DROP_DOWN | SWT.READ_ONLY);
    combo.setItems(choices);
    int index = combo.indexOf(nvl(value));
    combo.select(index < 0 ? 0 : index);
    combo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(parent, SWT.NONE);
    return combo;
  }

  private void editSelectedCell(int x, int y) {
    TableItem item = variables.getItem(new Point(x, y));
    if (item == null) return;
    int column = -1;
    for (int i = 0; i < variables.getColumnCount(); i++) {
      if (item.getBounds(i).contains(x, y)) { column = i; break; }
    }
    if (column < 0) return;
    final int cell = column;
    TableEditor editor = new TableEditor(variables);
    editor.horizontalAlignment = SWT.LEFT;
    editor.grabHorizontal = true;
    if (cell == 4) {
      Combo combo = new Combo(variables, SWT.READ_ONLY);
      combo.setItems(DATA_TYPES);
      int selected = combo.indexOf(item.getText(cell));
      combo.select(selected < 0 ? 0 : selected);
      combo.addListener(SWT.FocusOut, event -> combo.getDisplay().asyncExec(() -> {
        if (editor.getEditor() == combo && !combo.isDisposed() && !combo.getListVisible()) {
          commitEditor(editor, item, cell, combo.getText());
        }
      }));
      combo.addListener(SWT.Selection, event -> commitEditor(editor, item, cell, combo.getText()));
      editor.setEditor(combo, item, cell);
      combo.setFocus();
    } else if (cell == 5) {
      Combo combo = new Combo(variables, SWT.DROP_DOWN);
      combo.setItems(fieldSuggestionsWithCurrent(item.getText(cell)));
      combo.setText(item.getText(cell));
      combo.addListener(SWT.FocusOut, event -> commitEditor(editor, item, cell, combo.getText()));
      combo.addListener(SWT.Traverse, event -> {
        if (event.detail == SWT.TRAVERSE_RETURN) commitEditor(editor, item, cell, combo.getText());
      });
      editor.setEditor(combo, item, cell);
      combo.setFocus();
    } else {
      Text text = new Text(variables, SWT.SINGLE);
      text.setText(item.getText(cell));
      text.addListener(SWT.FocusOut, event -> commitEditor(editor, item, cell, text.getText()));
      text.addListener(SWT.Traverse, event -> {
        if (event.detail == SWT.TRAVERSE_RETURN) commitEditor(editor, item, cell, text.getText());
      });
      editor.setEditor(text, item, cell);
      text.selectAll(); text.setFocus();
    }
  }

  private static void commitEditor(TableEditor editor, TableItem item, int column, String value) {
    if (editor.getEditor() == null || editor.getEditor().isDisposed()) return;
    item.setText(column, value == null ? "" : value.trim());
    editor.getEditor().dispose();
    editor.dispose();
  }

  private void addVariableRow(OpcUaPublishedVariable variable) {
    TableItem item = new TableItem(variables, SWT.NONE);
    item.setText(new String[] {variable.getNodeId(), variable.getSourceId(), variable.getSourceNodeId(),
        variable.getBrowseName(), variable.getDataType(), variable.getInputField(), variable.getInitialValue()});
  }

  private String[] fieldSuggestionsWithCurrent(String current) {
    List<String> fields = new ArrayList<>();
    fields.add("");
    try {
      StepMeta currentStep = transMeta.findStep(stepname);
      if (currentStep != null) {
        org.pentaho.di.core.row.RowMetaInterface previous = transMeta.getPrevStepFields(currentStep);
        if (previous != null) {
          for (String field : previous.getFieldNames()) if (!fields.contains(field)) fields.add(field);
        }
      }
    } catch (Exception ignored) {
      // Keep manual entry available when the upstream schema cannot be resolved yet.
    }
    if (current != null && !current.trim().isEmpty() && !fields.contains(current.trim())) {
      fields.add(current.trim());
    }
    return fields.toArray(new String[0]);
  }

  private void save() {
    try {
      int parsedPort = Integer.parseInt(port.getText().trim());
      if (parsedPort < 1 || parsedPort > 65535) throw new IllegalArgumentException("Port must be between 1 and 65535.");
      List<OpcUaPublishedVariable> definitions = new ArrayList<>();
      for (TableItem item : variables.getItems()) {
        OpcUaPublishedVariable variable = new OpcUaPublishedVariable(item.getText(0), item.getText(3),
            item.getText(4), item.getText(5), item.getText(6), item.getText(1), item.getText(2));
        if (variable.getNodeId().isEmpty() || variable.getBrowseName().isEmpty()) {
          throw new IllegalArgumentException("Every variable needs a NodeId and browse name.");
        }
        OpcUaWriteValueConverter.canonicalType(variable.getDataType());
        OpcUaServerValueConverter.convertInitialValue(variable.getInitialValue(), variable.getDataType());
        definitions.add(variable);
      }
      List<OpcUaSourceDiagnostic> sources = readSourceDiagnostics();
      String sourceNodeField = sourceNodeIdField.getText().trim();
      String sourceIdentifierField = sourceIdField.getText().trim();
      String sourceStateInputField = sourceStateField.getText().trim();
      validateSourceMappings(sourceNodeField, sourceIdentifierField, definitions);
      OpcUaServerStep.validateConfiguration(bindAddress.getText().trim(), advertisedHost.getText().trim(),
          parsedPort, namespaceUri.getText().trim(), sourceNodeField, sourceIdentifierField,
          sourceStateInputField, sourceDiagnosticsEnabled.getSelection(), sources, definitions,
          securityPolicy.getText(), securityMode.getText(), username.getText().trim(), password.getText(),
          usernameAuthenticationWithoutTransportSecurity.getSelection());
      boolean secureEndpoint = !"None".equals(securityPolicy.getText());
      boolean useUsernameAuthentication = secureEndpoint
          || usernameAuthenticationWithoutTransportSecurity.getSelection();
      if (useUsernameAuthentication && (username.getText().trim().isEmpty() || password.getText().isEmpty())) {
        throw new IllegalArgumentException("Username/password authentication requires both values.");
      }
      if (useUsernameAuthentication && passwordStore.getSelectionIndex() == 1
          && !password.getText().matches("\\$\\{[A-Za-z0-9_.-]+}")) {
        throw new IllegalArgumentException("Environment variable storage requires a reference like "
            + "${OPCUA_SERVER_PASSWORD}, not a literal password.");
      }
      boolean changed = !nvl(meta.getBindAddress()).equals(bindAddress.getText().trim())
          || !nvl(meta.getAdvertisedHost()).equals(advertisedHost.getText().trim())
          || !nvl(meta.getPort()).equals(port.getText().trim())
          || !nvl(meta.getPath()).equals(path.getText().trim())
          || !nvl(meta.getNamespaceUri()).equals(namespaceUri.getText().trim())
          || !nvl(meta.getSourceNodeIdField()).equals(sourceNodeField)
          || !nvl(meta.getSourceIdField()).equals(sourceIdentifierField)
          || !nvl(meta.getSourceStateField()).equals(sourceStateInputField)
          || meta.isSourceDiagnosticsEnabled() != sourceDiagnosticsEnabled.getSelection()
          || !sameSources(meta.getSourceDiagnostics(), sources)
          || !nvl(meta.getSecurityPolicy()).equals(securityPolicy.getText())
          || !nvl(meta.getSecurityMode()).equals(securityMode.getText())
          || !nvl(meta.getUsername()).equals(username.getText().trim())
          || !nvl(meta.getPassword()).equals(password.getText())
          || meta.isPasswordVariable() != (passwordStore.getSelectionIndex() == 1)
          || meta.isUsernameAuthenticationWithoutTransportSecurity()
              != usernameAuthenticationWithoutTransportSecurity.getSelection()
          || !sameVariables(meta.getVariables(), definitions)
          || !nvl(stepname).equals(stepName.getText().trim());
      meta.setBindAddress(bindAddress.getText().trim());
      meta.setAdvertisedHost(advertisedHost.getText().trim());
      meta.setPort(port.getText().trim());
      meta.setPath(path.getText().trim());
      meta.setNamespaceUri(namespaceUri.getText().trim());
      meta.setSourceNodeIdField(sourceNodeField);
      meta.setSourceIdField(sourceIdentifierField);
      meta.setSourceStateField(sourceStateInputField);
      meta.setSourceDiagnosticsEnabled(sourceDiagnosticsEnabled.getSelection());
      meta.setSourceDiagnostics(sources);
      meta.setSecurityPolicy(securityPolicy.getText());
      meta.setSecurityMode(securityMode.getText());
      meta.setUsername(username.getText().trim());
      meta.setPassword(password.getText());
      meta.setPasswordVariable(passwordStore.getSelectionIndex() == 1);
      meta.setUsernameAuthenticationWithoutTransportSecurity(
          usernameAuthenticationWithoutTransportSecurity.getSelection());
      meta.setVariables(definitions);
      stepname = stepName.getText().trim();
      if (changed) meta.setChanged();
      result = stepname;
      shell.close();
    } catch (Exception e) {
      org.eclipse.swt.widgets.MessageBox message = new org.eclipse.swt.widgets.MessageBox(shell, SWT.ICON_ERROR | SWT.OK);
      message.setText("Ungültige OPC-UA-Server-Konfiguration");
      message.setMessage(e.getMessage());
      message.open();
    }
  }

  private List<OpcUaSourceDiagnostic> readSourceDiagnostics() {
    List<OpcUaSourceDiagnostic> sources = new ArrayList<>();
    for (TableItem item : sourceDiagnosticsTable.getItems()) {
      String sourceId = item.getText(0).trim();
      long maxAge;
      try {
        maxAge = Long.parseLong(item.getText(1).trim());
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException("Maximum age for source '" + sourceId
            + "' must be a whole number of milliseconds.");
      }
      if (maxAge < 0) throw new IllegalArgumentException("Maximum age for source '" + sourceId
          + "' must be zero or greater.");
      sources.add(new OpcUaSourceDiagnostic(sourceId, maxAge));
    }
    return sources;
  }

  private static void validateSourceMappings(String sourceField, String sourceIdField,
      List<OpcUaPublishedVariable> definitions) {
    java.util.Set<String> sources = new java.util.HashSet<>();
    boolean anySource = false;
    for (OpcUaPublishedVariable variable : definitions) {
      if (variable.getSourceNodeId().isEmpty()) continue;
      anySource = true;
      if (sourceIdField.isEmpty() && !variable.getSourceId().isEmpty()) {
        throw new IllegalArgumentException("Variable '" + variable.getBrowseName()
            + "' has a source ID, but the incoming source ID field is empty.");
      }
      if (!sourceIdField.isEmpty() && variable.getSourceId().isEmpty()) {
        throw new IllegalArgumentException("Set a source ID on every mapped variable when using an incoming source ID field.");
      }
      String key = sourceIdField.isEmpty() ? variable.getSourceNodeId()
          : variable.getSourceId() + "\u0000" + variable.getSourceNodeId();
      if (!sources.add(key)) {
        throw new IllegalArgumentException("Duplicate source mapping for '" + variable.getSourceId()
            + "' / '" + variable.getSourceNodeId() + "'.");
      }
    }
    if (anySource && sourceField.isEmpty()) {
      throw new IllegalArgumentException("Select the incoming NodeId field to use source NodeId mappings.");
    }
    if (!sourceIdField.isEmpty() && sourceField.isEmpty()) {
      throw new IllegalArgumentException("Select the incoming NodeId field when using an incoming source ID field.");
    }
    if (!sourceField.isEmpty() && sources.size() != definitions.size()) {
      throw new IllegalArgumentException("Every published variable needs a source NodeId mapping when an input NodeId field is selected.");
    }
  }

  private static boolean sameVariables(List<OpcUaPublishedVariable> left, List<OpcUaPublishedVariable> right) {
    if (left == null || left.size() != right.size()) return false;
    for (int i = 0; i < left.size(); i++) {
      OpcUaPublishedVariable a = left.get(i), b = right.get(i);
      if (!a.getNodeId().equals(b.getNodeId()) || !a.getSourceId().equals(b.getSourceId())
          || !a.getSourceNodeId().equals(b.getSourceNodeId())
          || !a.getBrowseName().equals(b.getBrowseName())
          || !a.getDataType().equals(b.getDataType()) || !a.getInputField().equals(b.getInputField())
          || !a.getInitialValue().equals(b.getInitialValue())) return false;
    }
    return true;
  }

  private static boolean sameSources(List<OpcUaSourceDiagnostic> left,
      List<OpcUaSourceDiagnostic> right) {
    if (left == null || left.size() != right.size()) return false;
    for (int i = 0; i < left.size(); i++) {
      if (!left.get(i).getSourceId().equals(right.get(i).getSourceId())
          || left.get(i).getMaxAgeMs() != right.get(i).getMaxAgeMs()) return false;
    }
    return true;
  }

  private Composite page(org.eclipse.swt.widgets.TabFolder folder, String title) {
    org.eclipse.swt.widgets.TabItem item = new org.eclipse.swt.widgets.TabItem(folder, SWT.NONE);
    item.setText(title);
    Composite composite = new Composite(folder, SWT.NONE);
    item.setControl(composite);
    return composite;
  }

  private Text addText(Composite parent, String label, String value) {
    new Label(parent, SWT.NONE).setText(label);
    Text text = new Text(parent, SWT.BORDER);
    text.setText(nvl(value));
    text.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    return text;
  }

  private static String nvl(String value) { return value == null ? "" : value; }
}
