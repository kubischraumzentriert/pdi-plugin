package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.sdk.client.nodes.UaNode;
import org.eclipse.milo.opcua.stack.core.Identifiers;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.enumerated.NodeClass;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.pentaho.di.core.Const;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;

/** Browses the server's Objects folder and previews selected variable values. */
final class OpcUaBrowseDialog {
  private final Shell parent;
  private final String endpoint;
  private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
    Thread thread = new Thread(task, "pdi-opcua-browser");
    thread.setDaemon(true);
    return thread;
  });
  private Shell shell;
  private Tree tree;
  private Label status;
  private Label preview;
  private Button useButton;
  private volatile OpcUaClient client;
  private NodeEntry selected;
  private String result;

  private OpcUaBrowseDialog(Shell parent, String endpoint) {
    this.parent = parent;
    this.endpoint = endpoint;
  }

  static String open(Shell parent, String endpoint) {
    return new OpcUaBrowseDialog(parent, endpoint).open();
  }

  private String open() {
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Knoten auswählen");
    shell.setLayout(new GridLayout(2, false));

    tree = new Tree(shell, SWT.BORDER | SWT.SINGLE | SWT.V_SCROLL | SWT.H_SCROLL);
    tree.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    preview = new Label(shell, SWT.BORDER | SWT.WRAP);
    preview.setText("Wähle einen Variablenknoten, um den aktuellen Wert anzuzeigen.");
    preview.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    status = new Label(shell, SWT.NONE);
    status.setText("Verbinde mit " + endpoint + " …");
    status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));

    Button use = new Button(shell, SWT.PUSH);
    use.setText("Knoten übernehmen");
    use.setEnabled(false);
    useButton = use;
    Button cancel = new Button(shell, SWT.PUSH);
    cancel.setText("Schließen");
    use.addListener(SWT.Selection, event -> {
      if (selected != null && selected.nodeClass == NodeClass.Variable && client != null) {
        String namespaceUri = client.getNamespaceTable().getUri(selected.nodeId.getNamespaceIndex());
        if (namespaceUri == null) {
          status.setText("Für diesen Knoten konnte keine Namespace-URI ermittelt werden.");
          return;
        }
        result = NodeIdSpec.encode(selected.nodeId, namespaceUri);
        shell.close();
      }
    });
    cancel.addListener(SWT.Selection, event -> shell.close());
    tree.addListener(SWT.Expand, event -> loadChildren((TreeItem) event.item));
    tree.addListener(SWT.Selection, event -> select((TreeItem) event.item));
    shell.addListener(SWT.Dispose, event -> closeClient());
    shell.setSize(930, 560);
    shell.open();

    connect();
    Display display = parent.getDisplay();
    while (!shell.isDisposed()) {
      if (!display.readAndDispatch()) display.sleep();
    }
    worker.shutdownNow();
    return result;
  }

  private void connect() {
    worker.execute(() -> {
      try {
        OpcUaClient connected = OpcUaClient.create(endpoint);
        connected.connect().get(15, TimeUnit.SECONDS);
        client = connected;
        parent.getDisplay().asyncExec(() -> {
          if (shell.isDisposed()) return;
          status.setText("Verbunden. Öffne den Objekten-Ordner und wähle eine Variable.");
          TreeItem root = new TreeItem(tree, SWT.NONE);
          root.setText("Objects");
          root.setData(new NodeEntry(Identifiers.ObjectsFolder, 0));
          addPlaceholder(root);
          root.setExpanded(true);
          loadChildren(root);
        });
      } catch (Exception e) {
        showError("Verbindung fehlgeschlagen", e);
      }
    });
  }

  private void loadChildren(TreeItem item) {
    Object value = item.getData();
    if (!(value instanceof NodeEntry)) return;
    NodeEntry entry = (NodeEntry) value;
    if (entry.loaded || entry.depth >= 16) return;
    entry.loaded = true;
    worker.execute(() -> {
      try {
        List<? extends UaNode> nodes = client.getAddressSpace().browseNodes(entry.nodeId);
        List<UaNode> sorted = new ArrayList<>(nodes);
        sorted.sort(Comparator.comparing(OpcUaBrowseDialog::nameOf, String.CASE_INSENSITIVE_ORDER));
        parent.getDisplay().asyncExec(() -> {
          if (shell.isDisposed() || item.isDisposed()) return;
          for (TreeItem child : item.getItems()) child.dispose();
          for (UaNode node : sorted) {
            TreeItem child = new TreeItem(item, SWT.NONE);
            String name = nameOf(node);
            child.setText(name + "  [" + node.getNodeId().toParseableString() + "]");
            child.setData(new NodeEntry(node, entry.depth + 1));
            if (node.getNodeClass() != NodeClass.Variable && entry.depth < 15) addPlaceholder(child);
          }
          status.setText("Knoten geladen: " + sorted.size());
        });
      } catch (Exception e) {
        parent.getDisplay().asyncExec(() -> {
          if (!shell.isDisposed()) status.setText("Knoten konnten nicht geladen werden: " + message(e));
        });
      }
    });
  }

  private void select(TreeItem item) {
    selected = item != null && item.getData() instanceof NodeEntry ? (NodeEntry) item.getData() : null;
    boolean variable = selected != null && selected.nodeClass == NodeClass.Variable;
    useButton.setEnabled(variable && client != null);
    if (!variable) {
      preview.setText("Wähle einen Variablenknoten, um den aktuellen Wert anzuzeigen.");
      return;
    }
    NodeId nodeId = selected.nodeId;
    preview.setText("Lese Wert …\n" + nodeId.toParseableString());
    worker.execute(() -> {
      try {
        DataValue value = client.readValue(0.0, TimestampsToReturn.Both, nodeId).get(10, TimeUnit.SECONDS);
        Object raw = value.getValue() == null ? null : value.getValue().getValue();
        String type = raw == null ? "null" : raw.getClass().getSimpleName();
        String text = "NodeId: " + nodeId.toParseableString()
            + "\nDatentyp: " + type
            + "\nWert: " + Const.NVL(String.valueOf(raw), "null")
            + "\nStatus: " + value.getStatusCode()
            + "\nQuellzeit: " + (value.getSourceTime() == null ? "" : value.getSourceTime());
        parent.getDisplay().asyncExec(() -> {
          if (!shell.isDisposed() && selected != null && selected.nodeId.equals(nodeId)) preview.setText(text);
        });
      } catch (Exception e) {
        parent.getDisplay().asyncExec(() -> {
          if (!shell.isDisposed()) preview.setText("Lesen fehlgeschlagen: " + message(e));
        });
      }
    });
  }

  private static void addPlaceholder(TreeItem item) {
    TreeItem placeholder = new TreeItem(item, SWT.NONE);
    placeholder.setText("…");
  }

  private static String nameOf(UaNode node) {
    return node.getDisplayName() == null || node.getDisplayName().getText() == null
        ? node.getNodeId().toParseableString()
        : node.getDisplayName().getText();
  }

  private void showError(String title, Exception error) {
    parent.getDisplay().asyncExec(() -> {
      if (!shell.isDisposed()) status.setText(title + ": " + message(error));
    });
  }

  private void closeClient() {
    OpcUaClient current = client;
    if (current != null) {
      Thread disconnect = new Thread(() -> {
        try { current.disconnect().get(5, TimeUnit.SECONDS); }
        catch (Exception ignored) { }
      }, "pdi-opcua-browser-disconnect");
      disconnect.setDaemon(true);
      disconnect.start();
    }
  }

  private static String message(Exception error) {
    Throwable cause = error;
    while (cause.getCause() != null) cause = cause.getCause();
    return cause.getMessage() == null ? cause.toString() : cause.getMessage();
  }

  private static final class NodeEntry {
    private final NodeId nodeId;
    private final NodeClass nodeClass;
    private final int depth;
    private boolean loaded;

    private NodeEntry(NodeId nodeId, int depth) {
      this.nodeId = nodeId;
      this.nodeClass = nodeId.equals(Identifiers.ObjectsFolder) ? NodeClass.Object : null;
      this.depth = depth;
    }

    private NodeEntry(UaNode node, int depth) {
      this.nodeId = node.getNodeId();
      this.nodeClass = node.getNodeClass();
      this.depth = depth;
    }
  }
}
