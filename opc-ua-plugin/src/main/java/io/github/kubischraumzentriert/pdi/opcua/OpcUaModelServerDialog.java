package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.TableEditor;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

/** Step dialog for a validated NodeSet2 model and explicit one-to-one mappings. */
public final class OpcUaModelServerDialog extends BaseStepDialog implements StepDialogInterface {
  private static final String[] POLICIES = {"Basic256Sha256", "Aes128_Sha256_RsaOaep", "Aes256_Sha256_RsaPss", "None"};
  private static final String[] MODES = {"SignAndEncrypt", "Sign", "None"};
  private final OpcUaModelServerMeta meta;
  private Text stepName, bind, host, port, path, modelFile, sourceId, sourceNode, username, password;
  private Combo policy, mode;
  private Button usernameWithoutSecurity;
  private Tree modelTree;
  private Table mappings;
  private final List<TableEditor> editors = new ArrayList<>();
  private String result;

  OpcUaModelServerDialog(Shell parent, StepMetaInterface stepMeta, TransMeta transMeta, String stepName) {
    super(parent, stepMeta, transMeta, stepName); this.meta = (OpcUaModelServerMeta) stepMeta; this.stepname = stepName;
  }

  @Override public String open() {
    shell = new Shell(getParent(), SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Model Server v0.11.2-SNAPSHOT"); shell.setLayout(new GridLayout(1, false));
    Composite heading = new Composite(shell, SWT.NONE); heading.setLayout(new GridLayout(2, false));
    heading.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    new Label(heading, SWT.NONE).setText("Step name"); stepName = new Text(heading, SWT.BORDER);
    stepName.setText(nvl(stepname)); stepName.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    org.eclipse.swt.widgets.TabFolder tabs = new org.eclipse.swt.widgets.TabFolder(shell, SWT.NONE);
    tabs.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    buildModelTab(tabs); buildBindingsTab(tabs); buildSecurityTab(tabs);
    Composite buttons = new Composite(shell, SWT.NONE); buttons.setLayout(new GridLayout(4, false));
    buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button help = new Button(buttons, SWT.PUSH); help.setText("Hilfe");
    help.addListener(SWT.Selection, e -> OpcUaStepHelp.open(
        shell, "OPC UA Model Server", OpcUaStepHelp.MODEL_SERVER_DOCUMENTATION_URL));
    Label spacer = new Label(buttons, SWT.NONE); spacer.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Button ok = new Button(buttons, SWT.PUSH); ok.setText("OK"); Button cancel = new Button(buttons, SWT.PUSH); cancel.setText("Abbrechen");
    ok.addListener(SWT.Selection, e -> save()); cancel.addListener(SWT.Selection, e -> { result = null; shell.close(); });
    shell.setDefaultButton(ok); shell.setSize(1000, 760); shell.open();
    while (!shell.isDisposed()) if (!getParent().getDisplay().readAndDispatch()) getParent().getDisplay().sleep();
    return result;
  }

  private void buildModelTab(org.eclipse.swt.widgets.TabFolder tabs) {
    Composite page = page(tabs, "Modell"); page.setLayout(new GridLayout(3, false));
    modelFile = addText(page, "NodeSet2-Datei", meta.getModelFile());
    Button browse = new Button(page, SWT.PUSH); browse.setText("Durchsuchen…");
    browse.addListener(SWT.Selection, e -> chooseModel());
    Button load = new Button(page, SWT.PUSH); load.setText("Modell laden"); load.addListener(SWT.Selection, e -> loadModelTree());
    new Label(page, SWT.NONE).setText("Modellhierarchie"); modelTree = new Tree(page, SWT.BORDER | SWT.V_SCROLL | SWT.H_SCROLL);
    modelTree.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 3, 1));
    Label hint = new Label(page, SWT.WRAP); hint.setText("Der Baum wird ausschließlich aus der lokalen NodeSet2-Datei geladen. Der Dialog startet keinen OPC-UA-Scan.");
    hint.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1)); loadModelTree();
  }

  private void buildBindingsTab(org.eclipse.swt.widgets.TabFolder tabs) {
    Composite page = page(tabs, "Bindungen"); page.setLayout(new GridLayout(2, false));
    sourceId = addText(page, "Quellkennung Feld", meta.getSourceIdField());
    sourceNode = addText(page, "Quell-NodeId Feld", meta.getSourceNodeIdField());
    mappings = new Table(page, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI);
    mappings.setHeaderVisible(true); mappings.setLinesVisible(true);
    String[] titles = {"Source ID", "Source NodeId", "PDI-Wertfeld", "Ziel Namespace URI", "Ziel typed NodeId"};
    for (String title : titles) { TableColumn column = new TableColumn(mappings, SWT.NONE); column.setText(title); column.setWidth(title.contains("URI") ? 255 : 170); }
    mappings.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1));
    for (OpcUaModelBinding binding : meta.getBindings()) addBindingRow(binding);
    mappings.addListener(SWT.MouseDoubleClick, e -> editCell(e.x, e.y));
    Composite actions = new Composite(page, SWT.NONE); actions.setLayout(new GridLayout(2, false)); actions.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
    Button add = new Button(actions, SWT.PUSH); add.setText("Bindung hinzufügen"); add.addListener(SWT.Selection, e -> addBindingRow(new OpcUaModelBinding("", "", "", "", "")));
    Button remove = new Button(actions, SWT.PUSH); remove.setText("Ausgewählte entfernen"); remove.addListener(SWT.Selection, e -> { for (TableItem item : mappings.getSelection()) item.dispose(); });
  }

  private void buildSecurityTab(org.eclipse.swt.widgets.TabFolder tabs) {
    Composite page = page(tabs, "Sicherheit"); page.setLayout(new GridLayout(2, false));
    bind = addText(page, "Bind-Adresse", meta.getBindAddress()); host = addText(page, "Angekündigter Host", meta.getAdvertisedHost());
    port = addText(page, "Port", meta.getPort()); path = addText(page, "Endpoint-Pfad", meta.getPath());
    policy = addCombo(page, "Security Policy", POLICIES, meta.getSecurityPolicy());
    mode = addCombo(page, "Message security mode", MODES, meta.getSecurityMode());
    username = addText(page, "Username", meta.getUsername());
    new Label(page, SWT.NONE).setText("Passwort"); password = new Text(page, SWT.BORDER | SWT.PASSWORD);
    password.setText(nvl(meta.getPassword())); password.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    usernameWithoutSecurity = new Button(page, SWT.CHECK); usernameWithoutSecurity.setText("Username/Passwort bei Policy None aktivieren");
    usernameWithoutSecurity.setSelection(meta.isUsernameAuthenticationWithoutTransportSecurity());
    usernameWithoutSecurity.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
  }

  private void chooseModel() {
    FileDialog dialog = new FileDialog(shell, SWT.OPEN); dialog.setFilterExtensions(new String[] {"*.xml", "*.*"});
    String selected = dialog.open(); if (selected != null) { modelFile.setText(selected); loadModelTree(); }
  }

  private void loadModelTree() {
    modelTree.removeAll();
    try {
      OpcUaModelNodeSet model = OpcUaModelNodeSet.load(modelFile.getText());
      TreeItem root = new TreeItem(modelTree, SWT.NONE); root.setText("NodeSet2 · " + model.getNodes().size() + " nodes");
      for (OpcUaModelNodeSet.ModelNode node : model.getNodes()) {
        String uri = OpcUaModelNodeSet.namespaceUriFor(node.nodeId, model.getNamespaceUris());
        TreeItem ns = findOrCreate(root, uri);
        String browse = node.browseName.contains(":") ? node.browseName.substring(node.browseName.indexOf(':') + 1) : node.browseName;
        String identifier = OpcUaModelNodeSet.identifier(node.nodeId);
        String modelPath = identifier.startsWith("s=") ? identifier.substring(2) : identifier;
        String[] parts = modelPath.split("/");
        TreeItem parent = ns; StringBuilder prefix = new StringBuilder(uri);
        for (int i = 0; i < parts.length; i++) {
          prefix.append('/').append(parts[i]);
          TreeItem item = findOrCreate(parent, parts[i]);
          if (i == parts.length - 1) {
            item.setText(browse + "  [" + ("UAVariable".equals(node.kind)
                ? OpcUaModelNodeSet.dataTypeName(node.dataType) : "Object") + "]");
            item.setData("targetNs", uri); item.setData("targetNodeId", OpcUaModelNodeSet.identifier(node.nodeId));
            item.setData("isVariable", "UAVariable".equals(node.kind));
          }
          parent = item;
        }
      }
      modelTree.addListener(SWT.MouseDoubleClick, event -> {
        org.eclipse.swt.widgets.TreeItem[] selection = modelTree.getSelection();
        if (selection.length == 1 && Boolean.TRUE.equals(selection[0].getData("isVariable"))) {
          addBindingRow(new OpcUaModelBinding("", "", "", (String) selection[0].getData("targetNs"),
              (String) selection[0].getData("targetNodeId")));
        }
      });
      root.setExpanded(true); for (TreeItem item : root.getItems()) item.setExpanded(true);
    } catch (Exception e) { showError("NodeSet2 konnte nicht geladen werden: " + e.getMessage()); }
  }

  private TreeItem findOrCreate(TreeItem parent, String text) {
    for (TreeItem item : parent.getItems()) if (text.equals(item.getText())) return item;
    TreeItem item = new TreeItem(parent, SWT.NONE); item.setText(text); return item;
  }

  private void addBindingRow(OpcUaModelBinding binding) {
    TableItem item = new TableItem(mappings, SWT.NONE);
    item.setText(new String[] {binding.getSourceId(), binding.getSourceNodeId(), binding.getInputField(),
        binding.getTargetNamespaceUri(), binding.getTargetNodeId()});
  }

  private void editCell(int x, int y) {
    TableItem item = mappings.getItem(new org.eclipse.swt.graphics.Point(x, y)); if (item == null) return;
    org.eclipse.swt.graphics.Rectangle bounds = item.getBounds(0);
    for (int col = 0; col < mappings.getColumnCount(); col++) {
      bounds = item.getBounds(col); if (bounds.contains(x, y)) {
        final int selectedColumn = col;
        TableEditor editor = new TableEditor(mappings); Text text = new Text(mappings, SWT.NONE);
        text.setText(item.getText(selectedColumn)); editor.grabHorizontal = true; editor.setEditor(text, item, selectedColumn);
        editor.layout(); editors.add(editor);
        text.addListener(SWT.FocusOut, e -> { item.setText(selectedColumn, text.getText().trim()); text.dispose(); editor.dispose(); editors.remove(editor); });
        text.addListener(SWT.Traverse, e -> { if (e.detail == SWT.TRAVERSE_RETURN) { item.setText(selectedColumn, text.getText().trim()); text.dispose(); editor.dispose(); editors.remove(editor); } });
        text.setFocus(); return;
      }
    }
  }

  private void save() {
    try {
      List<OpcUaModelBinding> bindings = new ArrayList<>();
      for (TableItem item : mappings.getItems()) bindings.add(new OpcUaModelBinding(item.getText(0), item.getText(1),
          item.getText(2), item.getText(3), item.getText(4)));
      OpcUaModelNodeSet model = OpcUaModelNodeSet.load(modelFile.getText());
      OpcUaModelServerStep.validateBindings(model, bindings);
      meta.setBindAddress(bind.getText().trim()); meta.setAdvertisedHost(host.getText().trim());
      meta.setPort(port.getText().trim()); meta.setPath(path.getText().trim()); meta.setModelFile(modelFile.getText().trim());
      meta.setSourceIdField(sourceId.getText().trim()); meta.setSourceNodeIdField(sourceNode.getText().trim());
      meta.setSecurityPolicy(policy.getText()); meta.setSecurityMode(mode.getText());
      meta.setUsername(username.getText()); meta.setPassword(password.getText());
      meta.setUsernameAuthenticationWithoutTransportSecurity(usernameWithoutSecurity.getSelection());
      meta.setBindings(bindings); stepname = stepName.getText(); meta.setChanged(); result = stepname; shell.close();
    } catch (Exception e) { showError("Konfiguration ungültig: " + e.getMessage()); }
  }

  private void showError(String message) {
    MessageBox box = new MessageBox(shell, SWT.ICON_ERROR | SWT.OK); box.setText("OPC UA Model Server"); box.setMessage(message); box.open();
  }
  private static Composite page(org.eclipse.swt.widgets.TabFolder tabs, String title) {
    org.eclipse.swt.widgets.TabItem item = new org.eclipse.swt.widgets.TabItem(tabs, SWT.NONE); item.setText(title);
    Composite page = new Composite(tabs, SWT.NONE); item.setControl(page); return page;
  }
  private static Text addText(Composite parent, String title, String value) {
    new Label(parent, SWT.NONE).setText(title); Text text = new Text(parent, SWT.BORDER);
    text.setText(value == null ? "" : value); text.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false)); return text;
  }
  private static Combo addCombo(Composite parent, String title, String[] choices, String value) {
    new Label(parent, SWT.NONE).setText(title); Combo combo = new Combo(parent, SWT.DROP_DOWN | SWT.READ_ONLY);
    combo.setItems(choices); int selected = combo.indexOf(Objects.toString(value, "")); if (selected < 0) selected = 0;
    combo.select(selected); combo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false)); return combo;
  }
  private static String nvl(String value) { return value == null ? "" : value; }
}
