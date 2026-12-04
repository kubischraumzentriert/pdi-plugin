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
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

/** Dialog for endpoint settings and the explicitly published variables. */
final class OpcUaServerDialog extends BaseStepDialog implements StepDialogInterface {
  private static final String[] DATA_TYPES = OpcUaWriteValueConverter.DATA_TYPES.toArray(new String[0]);
  private final OpcUaServerMeta meta;
  private Text stepName, bindAddress, advertisedHost, port, path, namespaceUri;
  private Combo sourceNodeIdField, readStepSelector;
  private Table variables;
  private String result;

  OpcUaServerDialog(Shell parent, StepMetaInterface stepMeta, TransMeta transMeta, String stepName) {
    super(parent, stepMeta, transMeta, stepName);
    meta = (OpcUaServerMeta) stepMeta;
    stepname = stepName;
  }

  @Override public String open() {
    Shell parent = getParent();
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Server v0.9.2-SNAPSHOT");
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
    buildSecurityTab(tabs);

    Composite buttons = new Composite(shell, SWT.NONE);
    buttons.setLayout(new GridLayout(2, true));
    buttons.setLayoutData(new GridData(SWT.END, SWT.CENTER, false, false));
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

    variables = new Table(page, SWT.BORDER | SWT.FULL_SELECTION | SWT.SINGLE);
    variables.setHeaderVisible(true);
    variables.setLinesVisible(true);
    variables.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    String[] headers = {"Server-NodeId", "Quell-NodeId (Zeilenwert)", "Anzeigename", "Datentyp",
        "Wertefeld (optional)", "Startwert"};
    int[] widths = {130, 180, 130, 95, 155, 120};
    for (int i = 0; i < headers.length; i++) {
      TableColumn column = new TableColumn(variables, SWT.NONE);
      column.setText(headers[i]); column.setWidth(widths[i]);
    }
    for (OpcUaPublishedVariable variable : meta.getVariables()) addVariableRow(variable);
    variables.addListener(SWT.MouseDoubleClick, event -> editSelectedCell(event.x, event.y));

    Composite controls = new Composite(page, SWT.NONE);
    controls.setLayout(new GridLayout(4, false));
    new Label(controls, SWT.NONE).setText("Variablen aus Read-Step");
    readStepSelector = new Combo(controls, SWT.DROP_DOWN | SWT.READ_ONLY);
    populateReadSteps();
    readStepSelector.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button importSelected = new Button(controls, SWT.PUSH); importSelected.setText("Auswahl importieren");
    importSelected.addListener(SWT.Selection, event -> importReadVariables());
    Button add = new Button(controls, SWT.PUSH); add.setText("Variable hinzufügen");
    Button remove = new Button(controls, SWT.PUSH); remove.setText("Ausgewählte entfernen");
    add.addListener(SWT.Selection, event -> addVariableRow(
        new OpcUaPublishedVariable("NewVariable", "NewVariable", "String", "", "")));
    remove.addListener(SWT.Selection, event -> {
      int selection = variables.getSelectionIndex();
      if (selection >= 0) variables.remove(selection);
    });
    Label note = new Label(page, SWT.WRAP);
    note.setText("Doppelklick auf eine Zelle zum Bearbeiten. Bei gefülltem Eingangs-NodeId-Feld wird jede Zeile "
        + "nur der Variablen zugeordnet, deren Quell-NodeId exakt zum Zeilenwert passt. Bei leerem Feld bleibt "
        + "die bisherige Zuordnung über Wertefeld aktiv. Der Import übernimmt die festen NodeIds eines Read-Steps "
        + "mit echtem OPC-UA-Typ und verwendet value_native. Feldvorschläge kommen vom Vorgänger-Step. "
        + "Ein leerer Startwert wird passend zum Datentyp initialisiert (z. B. 0 für Int32).");
    note.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
  }

  private void populateReadSteps() {
    for (StepMeta step : transMeta.getSteps()) {
      if (step.getStepMetaInterface() instanceof OpcUaReadMeta) readStepSelector.add(step.getName());
    }
    if (readStepSelector.getItemCount() == 1) readStepSelector.select(0);
  }

  private void importReadVariables() {
    int selected = readStepSelector.getSelectionIndex();
    if (selected < 0) {
      showImportError("Bitte wähle zuerst einen OPC-UA-Read-Step aus.");
      return;
    }
    try {
      StepMeta readStep = transMeta.findStep(readStepSelector.getItem(selected));
      OpcUaReadMeta readMeta = (OpcUaReadMeta) readStep.getStepMetaInterface();
      List<OpcUaPublishedVariable> imported = OpcUaServerVariableImporter.readVariables(readMeta,
          value -> transMeta.environmentSubstitute(value == null ? "" : value));
      mergeImportedVariables(imported);
      sourceNodeIdField.setText("node_id");
      org.eclipse.swt.widgets.MessageBox message = new org.eclipse.swt.widgets.MessageBox(shell, SWT.ICON_INFORMATION | SWT.OK);
      message.setText("OPC-UA-Variablen importiert");
      message.setMessage(imported.size() + " Variable(n) wurden aus '" + readStep.getName()
          + "' übernommen. Prüfe bei Bedarf Ziel-NodeIds, Wertefeld und Startwerte.");
      message.open();
    } catch (Exception e) {
      showImportError("Import aus '" + readStepSelector.getText() + "' fehlgeschlagen.\n\n"
          + OpcUaConnection.describeFailure(e));
    }
  }

  private void mergeImportedVariables(List<OpcUaPublishedVariable> imported) {
    java.util.Map<String, TableItem> bySource = new java.util.HashMap<>();
    for (TableItem item : variables.getItems()) {
      if (!item.getText(1).isEmpty()) bySource.put(item.getText(1), item);
    }
    for (OpcUaPublishedVariable variable : imported) {
      TableItem existing = bySource.get(variable.getSourceNodeId());
      if (existing == null) {
        addVariableRow(variable);
        bySource.put(variable.getSourceNodeId(), variables.getItem(variables.getItemCount() - 1));
      } else {
        existing.setText(2, variable.getBrowseName());
        existing.setText(3, variable.getDataType());
        existing.setText(4, variable.getInputField());
      }
    }
  }

  private void showImportError(String text) {
    org.eclipse.swt.widgets.MessageBox message = new org.eclipse.swt.widgets.MessageBox(shell, SWT.ICON_ERROR | SWT.OK);
    message.setText("OPC-UA-Variablenimport");
    message.setMessage(text);
    message.open();
  }

  private void buildSecurityTab(org.eclipse.swt.widgets.TabFolder tabs) {
    Composite page = page(tabs, "Sicherheit");
    page.setLayout(new GridLayout(1, false));
    Label warning = new Label(page, SWT.WRAP);
    warning.setText("Dieser erste Server-Step verwendet SecurityPolicy None und anonymen Zugriff. "
        + "Standardmäßig bindet er nur an 127.0.0.1. Eine Bind-Adresse im LAN macht Werte unverschlüsselt "
        + "und ohne Anmeldung erreichbar und ist nur für ein isoliertes Testnetz geeignet. "
        + "Zertifikate, Benutzer und sichere Endpoints kommen in einem folgenden Ausbauschritt.");
    warning.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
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
    if (cell == 3) {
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
    } else if (cell == 4) {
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
    item.setText(new String[] {variable.getNodeId(), variable.getSourceNodeId(), variable.getBrowseName(),
        variable.getDataType(), variable.getInputField(), variable.getInitialValue()});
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
        OpcUaPublishedVariable variable = new OpcUaPublishedVariable(item.getText(0), item.getText(2),
            item.getText(3), item.getText(4), item.getText(5), item.getText(1));
        if (variable.getNodeId().isEmpty() || variable.getBrowseName().isEmpty()) {
          throw new IllegalArgumentException("Every variable needs a NodeId and browse name.");
        }
        OpcUaWriteValueConverter.canonicalType(variable.getDataType());
        OpcUaServerValueConverter.convertInitialValue(variable.getInitialValue(), variable.getDataType());
        definitions.add(variable);
      }
      if (definitions.isEmpty()) throw new IllegalArgumentException("Configure at least one variable.");
      validateSourceMappings(sourceNodeIdField.getText().trim(), definitions);
      boolean changed = !nvl(meta.getBindAddress()).equals(bindAddress.getText().trim())
          || !nvl(meta.getAdvertisedHost()).equals(advertisedHost.getText().trim())
          || !nvl(meta.getPort()).equals(port.getText().trim())
          || !nvl(meta.getPath()).equals(path.getText().trim())
          || !nvl(meta.getNamespaceUri()).equals(namespaceUri.getText().trim())
          || !nvl(meta.getSourceNodeIdField()).equals(sourceNodeIdField.getText().trim())
          || !sameVariables(meta.getVariables(), definitions)
          || !nvl(stepname).equals(stepName.getText().trim());
      meta.setBindAddress(bindAddress.getText().trim());
      meta.setAdvertisedHost(advertisedHost.getText().trim());
      meta.setPort(port.getText().trim());
      meta.setPath(path.getText().trim());
      meta.setNamespaceUri(namespaceUri.getText().trim());
      meta.setSourceNodeIdField(sourceNodeIdField.getText().trim());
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

  private static void validateSourceMappings(String sourceField, List<OpcUaPublishedVariable> definitions) {
    java.util.Set<String> sources = new java.util.HashSet<>();
    boolean anySource = false;
    for (OpcUaPublishedVariable variable : definitions) {
      if (variable.getSourceNodeId().isEmpty()) continue;
      anySource = true;
      if (!sources.add(variable.getSourceNodeId())) {
        throw new IllegalArgumentException("Duplicate source NodeId mapping '" + variable.getSourceNodeId() + "'.");
      }
    }
    if (anySource && sourceField.isEmpty()) {
      throw new IllegalArgumentException("Select the incoming NodeId field to use source NodeId mappings.");
    }
    if (!sourceField.isEmpty() && sources.size() != definitions.size()) {
      throw new IllegalArgumentException("Every published variable needs a source NodeId mapping when an input NodeId field is selected.");
    }
  }

  private static boolean sameVariables(List<OpcUaPublishedVariable> left, List<OpcUaPublishedVariable> right) {
    if (left == null || left.size() != right.size()) return false;
    for (int i = 0; i < left.size(); i++) {
      OpcUaPublishedVariable a = left.get(i), b = right.get(i);
      if (!a.getNodeId().equals(b.getNodeId()) || !a.getSourceNodeId().equals(b.getSourceNodeId())
          || !a.getBrowseName().equals(b.getBrowseName())
          || !a.getDataType().equals(b.getDataType()) || !a.getInputField().equals(b.getInputField())
          || !a.getInitialValue().equals(b.getInitialValue())) return false;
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
