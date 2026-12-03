package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;

/** Browses the server's Objects folder and previews selected variable values. */
final class OpcUaBrowseDialog {
  private final Shell parent;
  private final String endpoint, policy, mode, username, password, serverCertificate;
  private final boolean trustAllServerCertificates;
  private final boolean allowMultiple;
  private static final int SEARCH_NODE_LIMIT = 10000;
  private static final int SEARCH_RESULT_LIMIT = 1000;
  private static final int SEARCH_DEPTH_LIMIT = 16;
  private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
    Thread thread = new Thread(task, "pdi-opcua-browser");
    thread.setDaemon(true);
    return thread;
  });
  private Shell shell;
  private Tree tree;
  private Text status, searchText;
  private Label preview;
  private Button useButton, searchButton, resetSearchButton;
  private volatile OpcUaConnection connection;
  private List<NodeEntry> selected = new ArrayList<>();
  private TreeItem searchResultsRoot;
  private Future<?> searchTask;
  private boolean searchRunning;
  private int searchGeneration;
  private volatile int currentSearchExamined;
  private volatile int currentSearchHits;
  private String result;

  private OpcUaBrowseDialog(Shell parent, String endpoint, String policy, String mode,
      String username, String password, String serverCertificate, boolean trustAllServerCertificates,
      boolean allowMultiple) {
    this.parent = parent;
    this.endpoint = endpoint;
    this.policy = policy; this.mode = mode; this.username = username;
    this.password = password; this.serverCertificate = serverCertificate;
    this.trustAllServerCertificates = trustAllServerCertificates;
    this.allowMultiple = allowMultiple;
  }

  static String open(Shell parent, String endpoint, String policy, String mode,
      String username, String password, String serverCertificate, boolean trustAllServerCertificates,
      boolean allowMultiple) {
    return new OpcUaBrowseDialog(parent, endpoint, policy, mode, username, password, serverCertificate,
        trustAllServerCertificates, allowMultiple).open();
  }

  private String open() {
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Knoten auswählen");
    shell.setLayout(new GridLayout(2, false));

    Composite searchBar = new Composite(shell, SWT.NONE);
    searchBar.setLayout(new GridLayout(4, false));
    GridData searchBarData = new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1);
    searchBar.setLayoutData(searchBarData);
    new Label(searchBar, SWT.NONE).setText("Suchen");
    searchText = new Text(searchBar, SWT.BORDER);
    searchText.setMessage("Name oder NodeId eingeben");
    searchText.setEnabled(false);
    GridData searchData = new GridData(SWT.FILL, SWT.CENTER, true, false);
    searchText.setLayoutData(searchData);
    searchButton = new Button(searchBar, SWT.PUSH);
    searchButton.setText("Suchen");
    searchButton.setEnabled(false);
    resetSearchButton = new Button(searchBar, SWT.PUSH);
    resetSearchButton.setText("Browse zurücksetzen");
    resetSearchButton.setEnabled(false);

    tree = new Tree(shell, SWT.BORDER | (allowMultiple ? SWT.MULTI : SWT.SINGLE)
        | SWT.V_SCROLL | SWT.H_SCROLL);
    tree.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    preview = new Label(shell, SWT.BORDER | SWT.WRAP);
    preview.setText("Wähle einen Variablenknoten, um den aktuellen Wert anzuzeigen.");
    preview.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    status = new Text(shell, SWT.BORDER | SWT.MULTI | SWT.READ_ONLY | SWT.V_SCROLL | SWT.WRAP);
    status.setText("Verbinde mit " + endpoint + " …");
    GridData statusData = new GridData(SWT.FILL, SWT.FILL, true, false, 2, 1);
    statusData.heightHint = 92;
    status.setLayoutData(statusData);

    Button use = new Button(shell, SWT.PUSH);
    use.setText(allowMultiple ? "Ausgewählte Knoten übernehmen" : "Knoten übernehmen");
    use.setEnabled(false);
    useButton = use;
    Button cancel = new Button(shell, SWT.PUSH);
    cancel.setText("Schließen");
    use.addListener(SWT.Selection, event -> applySelectedNodes());
    cancel.addListener(SWT.Selection, event -> shell.close());
    searchButton.addListener(SWT.Selection, event -> search());
    searchText.addListener(SWT.DefaultSelection, event -> search());
    resetSearchButton.addListener(SWT.Selection, event -> resetSearch());
    tree.addListener(SWT.Expand, event -> loadChildren((TreeItem) event.item));
    tree.addListener(SWT.Selection, event -> select(tree.getSelection()));
    shell.addListener(SWT.Dispose, event -> closeClient());
    shell.setSize(1050, 680);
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
        OpcUaConnection connected = OpcUaConnection.create(endpoint, policy, mode, username, password,
            serverCertificate, trustAllServerCertificates);
        connection = connected;
        connected.getClient().connect().get(15, TimeUnit.SECONDS);
        parent.getDisplay().asyncExec(() -> {
          if (shell.isDisposed()) return;
          status.setText(trustAllServerCertificates && !"None".equalsIgnoreCase(policy.trim())
              ? "WARNUNG: Serverzertifikat ungeprüft. Nur temporäre Testverbindung. Öffne Objects und wähle eine Variable."
              : "Verbunden. Öffne den Objekten-Ordner und wähle eine Variable.");
          searchText.setEnabled(true);
          searchButton.setEnabled(true);
          TreeItem root = new TreeItem(tree, SWT.NONE);
          root.setText("Objects");
          root.setData(new NodeEntry(Identifiers.ObjectsFolder, 0));
          addPlaceholder(root);
          root.setExpanded(true);
          loadChildren(root);
        });
      } catch (Exception e) {
        showError(e);
      }
    });
  }

  private void search() {
    if (searchRunning) {
      cancelSearch();
      return;
    }
    if (!searchButton.isEnabled()) return;
    String query = searchText.getText().trim();
    if (query.isEmpty()) {
      resetSearch();
      return;
    }
    int generation = ++searchGeneration;
    searchRunning = true;
    currentSearchExamined = 0;
    currentSearchHits = 0;
    searchButton.setText("Abbrechen");
    searchButton.setEnabled(true);
    resetSearchButton.setEnabled(true);
    tree.deselectAll();
    selected.clear();
    useButton.setEnabled(false);
    preview.setText("Suche läuft …");
    tree.removeAll();
    searchResultsRoot = new TreeItem(tree, SWT.NONE);
    searchResultsRoot.setText("Suchergebnisse (0; Suche läuft)");
    searchResultsRoot.setData(Boolean.TRUE);
    searchResultsRoot.setExpanded(true);
    status.setText("Suche nach '" + query + "': 0 Knoten geprüft, 0 Treffer. "
        + "Teiltextsuche ohne Beachtung der Groß-/Kleinschreibung. Abbrechen über die Suchschaltfläche.");
    searchTask = worker.submit(() -> {
      try {
        SearchOutcome outcome = searchAddressSpace(query, generation);
        parent.getDisplay().asyncExec(() -> {
          if (shell.isDisposed() || generation != searchGeneration) return;
          searchRunning = false;
          searchTask = null;
          searchResultsRoot.setText("Suchergebnisse (" + outcome.matches.size() + ")");
          status.setText(outcome.truncated
              ? "Suche begrenzt nach " + outcome.examinedNodes + " geprüften Knoten; "
                  + outcome.matches.size() + " Treffer. Grenzen: " + SEARCH_NODE_LIMIT
                  + " Knoten, " + SEARCH_RESULT_LIMIT + " Treffer, Tiefe " + SEARCH_DEPTH_LIMIT + "."
              : "Suche abgeschlossen: " + outcome.examinedNodes + " Knoten geprüft; "
                  + outcome.matches.size() + " Treffer."
                      + (allowMultiple ? " Mehrfachauswahl mit Strg oder Umschalt." : ""));
          searchButton.setText("Suchen");
          searchButton.setEnabled(true);
          resetSearchButton.setEnabled(true);
        });
      } catch (Exception e) {
        parent.getDisplay().asyncExec(() -> {
          if (shell.isDisposed() || generation != searchGeneration) return;
          searchRunning = false;
          searchTask = null;
          if (searchResultsRoot != null && !searchResultsRoot.isDisposed()) {
            searchResultsRoot.setText("Suchergebnisse (" + currentSearchHits + "; unvollständig)");
          }
          status.setText("Suche fehlgeschlagen nach " + currentSearchExamined + " geprüften Knoten; "
              + currentSearchHits + " Treffer bleiben sichtbar.\n"
              + OpcUaConnection.describeFailure(e, username, password));
          searchButton.setText("Suchen");
          searchButton.setEnabled(true);
          resetSearchButton.setEnabled(true);
        });
      }
    });
  }

  private SearchOutcome searchAddressSpace(String query, int generation) throws Exception {
    String foldedQuery = query.toLowerCase(Locale.ROOT);
    Deque<SearchNode> pending = new ArrayDeque<>();
    Set<NodeId> visited = new HashSet<>();
    Set<NodeId> matchedNodes = new HashSet<>();
    List<NodeEntry> matches = new ArrayList<>();
    int examinedNodes = 0;
    boolean limited = false;
    int lastPublishedExamined = 0;
    int lastPublishedHits = 0;
    pending.addLast(new SearchNode(Identifiers.ObjectsFolder, 0));
    visited.add(Identifiers.ObjectsFolder);

    while (!pending.isEmpty() && examinedNodes < SEARCH_NODE_LIMIT
        && matches.size() < SEARCH_RESULT_LIMIT) {
      if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Suche abgebrochen");
      SearchNode parentNode = pending.removeFirst();
      if (parentNode.depth >= SEARCH_DEPTH_LIMIT) {
        limited = true;
        continue;
      }
      List<? extends UaNode> children = connection.getClient().getAddressSpace()
          .browseNodes(parentNode.nodeId);
      List<NodeEntry> additions = new ArrayList<>();
      for (UaNode node : children) {
        if (Thread.currentThread().isInterrupted()) {
          throw new InterruptedException("Suche abgebrochen");
        }
        examinedNodes++;
        NodeEntry entry = new NodeEntry(node, parentNode.depth + 1);
        if (node.getNodeClass() == NodeClass.Variable && matches(entry, foldedQuery)
            && matchedNodes.add(node.getNodeId())) {
          matches.add(entry);
          additions.add(entry);
        }
        if (node.getNodeClass() != NodeClass.Variable) {
          if (parentNode.depth + 1 < SEARCH_DEPTH_LIMIT && visited.add(node.getNodeId())) {
            pending.addLast(new SearchNode(node.getNodeId(), parentNode.depth + 1));
          } else if (parentNode.depth + 1 >= SEARCH_DEPTH_LIMIT) {
            limited = true;
          }
        }
        if (examinedNodes >= SEARCH_NODE_LIMIT || matches.size() >= SEARCH_RESULT_LIMIT) {
          limited = true;
          break;
        }
        if (examinedNodes - lastPublishedExamined >= 25
            || matches.size() - lastPublishedHits >= 10) {
          publishSearchProgress(generation, additions, examinedNodes, matches.size(), false);
          additions.clear();
          lastPublishedExamined = examinedNodes;
          lastPublishedHits = matches.size();
        }
      }
      if (!additions.isEmpty() || examinedNodes != lastPublishedExamined) {
        publishSearchProgress(generation, additions, examinedNodes, matches.size(), false);
        lastPublishedExamined = examinedNodes;
        lastPublishedHits = matches.size();
      }
      if (limited) break;
    }
    publishSearchProgress(generation, new ArrayList<>(), examinedNodes, matches.size(), true);
    return new SearchOutcome(matches, examinedNodes, limited || !pending.isEmpty());
  }

  private static boolean matches(NodeEntry entry, String foldedQuery) {
    return entry.displayName.toLowerCase(Locale.ROOT).contains(foldedQuery)
        || entry.nodeId.toParseableString().toLowerCase(Locale.ROOT).contains(foldedQuery);
  }

  private void publishSearchProgress(int generation, List<NodeEntry> additions,
      int examinedNodes, int hitCount, boolean finalUpdate) {
    List<NodeEntry> batch = new ArrayList<>(additions);
    parent.getDisplay().asyncExec(() -> {
      if (shell.isDisposed() || generation != searchGeneration || searchResultsRoot == null
          || searchResultsRoot.isDisposed()) return;
      for (NodeEntry entry : batch) {
        TreeItem match = new TreeItem(searchResultsRoot, SWT.NONE);
        match.setText(entry.displayName + "  [" + entry.nodeId.toParseableString() + "]");
        match.setData(entry);
      }
      currentSearchExamined = examinedNodes;
      currentSearchHits = hitCount;
      searchResultsRoot.setText("Suchergebnisse (" + hitCount + ")"
          + (searchRunning ? " – Suche läuft" : ""));
      if (searchRunning || finalUpdate) {
        status.setText("Suche nach '" + searchText.getText().trim() + "': " + examinedNodes
            + " Knoten geprüft, " + hitCount + " Treffer.");
      }
    });
  }

  private void resetSearch() {
    cancelSearch();
    searchGeneration++;
    searchText.setText("");
    searchButton.setEnabled(true);
    resetSearchButton.setEnabled(false);
    selected.clear();
    tree.removeAll();
    preview.setText("Wähle einen Variablenknoten, um den aktuellen Wert anzuzeigen.");
    useButton.setEnabled(false);
    TreeItem root = new TreeItem(tree, SWT.NONE);
    root.setText("Objects");
    root.setData(new NodeEntry(Identifiers.ObjectsFolder, 0));
    addPlaceholder(root);
    root.setExpanded(true);
    loadChildren(root);
    status.setText("Browse im Objects-Ordner. Für eine adressraumweite Suche Suchtext eingeben.");
  }

  private void cancelSearch() {
    if (!searchRunning) return;
    searchGeneration++;
    Future<?> task = searchTask;
    searchTask = null;
    if (task != null) task.cancel(true);
    searchRunning = false;
    searchButton.setText("Suchen");
    searchButton.setEnabled(true);
    resetSearchButton.setEnabled(true);
    if (searchResultsRoot != null && !searchResultsRoot.isDisposed()) {
      searchResultsRoot.setText("Suchergebnisse (" + currentSearchHits + "; abgebrochen)");
    }
    status.setText("Suche abgebrochen: " + currentSearchExamined + " Knoten geprüft; "
        + currentSearchHits + " Treffer bleiben auswählbar.");
  }

  private void applySelectedNodes() {
    if (selected.isEmpty() || connection == null) return;
    List<String> addresses = new ArrayList<>();
    for (NodeEntry entry : selected) {
      String namespaceUri = connection.getClient().getNamespaceTable()
          .getUri(entry.nodeId.getNamespaceIndex());
      if (namespaceUri == null) {
        status.setText("Für den Knoten " + entry.nodeId.toParseableString()
            + " konnte keine Namespace-URI ermittelt werden.");
        return;
      }
      addresses.add(NodeIdSpec.encode(entry.nodeId, namespaceUri));
    }
    result = String.join(",", addresses);
    shell.close();
  }

  private void loadChildren(TreeItem item) {
    Object value = item.getData();
    if (!(value instanceof NodeEntry)) return;
    NodeEntry entry = (NodeEntry) value;
    if (entry.loaded || entry.depth >= 16) return;
    entry.loaded = true;
    worker.execute(() -> {
      try {
        List<? extends UaNode> nodes = connection.getClient().getAddressSpace().browseNodes(entry.nodeId);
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
          if (!shell.isDisposed()) status.setText("Knoten konnten nicht geladen werden:\n"
              + OpcUaConnection.describeFailure(e, username, password));
        });
      }
    });
  }

  private void select(TreeItem[] items) {
    selected.clear();
    for (TreeItem item : items) {
      if (item.getData() instanceof NodeEntry) {
        NodeEntry entry = (NodeEntry) item.getData();
        if (entry.nodeClass == NodeClass.Variable) selected.add(entry);
      }
    }
    useButton.setEnabled(!selected.isEmpty() && connection != null);
    if (selected.isEmpty()) {
      preview.setText("Wähle einen Variablenknoten, um den aktuellen Wert anzuzeigen.");
      return;
    }
    if (selected.size() > 1) {
      preview.setText(selected.size() + " Variablen ausgewählt."
          + (allowMultiple ? " Alle ausgewählten NodeIds werden übernommen." : ""));
      return;
    }
    NodeEntry selectedEntry = selected.get(0);
    NodeId nodeId = selectedEntry.nodeId;
    preview.setText("Lese Wert …\n" + nodeId.toParseableString());
    worker.execute(() -> {
      try {
        DataValue value = connection.getClient().readValue(0.0, TimestampsToReturn.Both, nodeId).get(10, TimeUnit.SECONDS);
        Object raw = value.getValue() == null ? null : value.getValue().getValue();
        String type = raw == null ? "null" : raw.getClass().getSimpleName();
        String text = "NodeId: " + nodeId.toParseableString()
            + "\nDatentyp: " + type
            + "\nWert: " + Const.NVL(String.valueOf(raw), "null")
            + "\nStatus: " + value.getStatusCode()
            + "\nQuellzeit: " + (value.getSourceTime() == null ? "" : value.getSourceTime());
        parent.getDisplay().asyncExec(() -> {
          if (!shell.isDisposed() && selected.size() == 1 && selected.get(0).nodeId.equals(nodeId)) {
            preview.setText(text);
          }
        });
      } catch (Exception e) {
        parent.getDisplay().asyncExec(() -> {
          if (!shell.isDisposed() && selected.size() == 1 && selected.get(0).nodeId.equals(nodeId)) {
            preview.setText("Lesen fehlgeschlagen:\n"
                + OpcUaConnection.describeFailure(e, username, password));
          }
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

  private void showError(Exception error) {
    String diagnostic = OpcUaConnection.describeConnectionFailure(error, "Browse/Verbindung",
        endpoint, policy, mode, username, password, serverCertificate, trustAllServerCertificates,
        connection);
    parent.getDisplay().asyncExec(() -> {
      if (!shell.isDisposed()) status.setText(diagnostic);
    });
  }

  private void closeClient() {
    OpcUaConnection current = connection;
    if (current != null) {
      Thread disconnect = new Thread(current::close, "pdi-opcua-browser-disconnect");
      disconnect.setDaemon(true);
      disconnect.start();
    }
  }

  private static final class NodeEntry {
    private final NodeId nodeId;
    private final NodeClass nodeClass;
    private final int depth;
    private final String displayName;
    private boolean loaded;

    private NodeEntry(NodeId nodeId, int depth) {
      this.nodeId = nodeId;
      this.nodeClass = nodeId.equals(Identifiers.ObjectsFolder) ? NodeClass.Object : null;
      this.depth = depth;
      this.displayName = nodeId.equals(Identifiers.ObjectsFolder) ? "Objects" : nodeId.toParseableString();
    }

    private NodeEntry(UaNode node, int depth) {
      this.nodeId = node.getNodeId();
      this.nodeClass = node.getNodeClass();
      this.depth = depth;
      this.displayName = nameOf(node);
    }
  }

  private static final class SearchNode {
    private final NodeId nodeId;
    private final int depth;

    private SearchNode(NodeId nodeId, int depth) {
      this.nodeId = nodeId;
      this.depth = depth;
    }
  }

  private static final class SearchOutcome {
    private final List<NodeEntry> matches;
    private final int examinedNodes;
    private final boolean truncated;

    private SearchOutcome(List<NodeEntry> matches, int examinedNodes, boolean truncated) {
      this.matches = matches;
      this.examinedNodes = examinedNodes;
      this.truncated = truncated;
    }
  }
}
