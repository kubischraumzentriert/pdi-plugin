package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;

/** Reads the configured NodeIds once and displays rows matching the step output. */
final class OpcUaPreviewDialog {
  private final Shell parent;
  private final String endpoint;
  private final String namespaceUri;
  private final String nodeIds;
  private final String policy, mode, username, password, serverCertificate;
  private final boolean trustAllServerCertificates;
  private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
    Thread thread = new Thread(task, "pdi-opcua-preview");
    thread.setDaemon(true);
    return thread;
  });
  private Shell shell;
  private Text status;
  private Table table;
  private volatile OpcUaConnection connection;

  private OpcUaPreviewDialog(Shell parent, String endpoint, String namespaceUri, String nodeIds,
      String policy, String mode, String username, String password, String serverCertificate,
      boolean trustAllServerCertificates) {
    this.parent = parent;
    this.endpoint = endpoint;
    this.namespaceUri = namespaceUri;
    this.nodeIds = nodeIds;
    this.policy = policy; this.mode = mode; this.username = username;
    this.password = password; this.serverCertificate = serverCertificate;
    this.trustAllServerCertificates = trustAllServerCertificates;
  }

  static void open(Shell parent, String endpoint, String namespaceUri, String nodeIds,
      String policy, String mode, String username, String password, String serverCertificate,
      boolean trustAllServerCertificates) {
    new OpcUaPreviewDialog(parent, endpoint, namespaceUri, nodeIds, policy, mode, username, password,
        serverCertificate, trustAllServerCertificates).open();
  }

  private void open() {
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Datenvorschau");
    shell.setLayout(new GridLayout(1, false));
    status = new Text(shell, SWT.BORDER | SWT.MULTI | SWT.READ_ONLY | SWT.V_SCROLL | SWT.WRAP);
    status.setText("Verbinde mit " + endpoint + " …");
    GridData statusData = new GridData(SWT.FILL, SWT.FILL, true, false);
    statusData.heightHint = 92;
    status.setLayoutData(statusData);

    table = new Table(shell, SWT.BORDER | SWT.FULL_SELECTION | SWT.V_SCROLL | SWT.H_SCROLL);
    table.setHeaderVisible(true);
    table.setLinesVisible(true);
    table.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    addColumn("NodeId (node_id)", 220);
    addColumn("BrowseName (browse_name)", 200);
    addColumn("Wert (value)", 240);
    addColumn("Status (status)", 250);
    addColumn("Quellzeitstempel (source_timestamp)", 290);
    addColumn("Datentyp (value_type)", 150);

    Label mappingNote = new Label(shell, SWT.WRAP);
    mappingNote.setText("Die deutschen Überschriften sind Anzeigenamen. Für nachfolgende Steps heißen die Felder "
        + "node_id, browse_name, value, value_native, value_type, status, source_timestamp, source_time und capture_id. "
        + "Für typisierte Werte im OPC UA Server ist value_native meist die passende Werte-Spalte.");
    mappingNote.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    Button close = new Button(shell, SWT.PUSH);
    close.setText("Schließen");
    close.setLayoutData(new GridData(SWT.END, SWT.CENTER, false, false));
    close.addListener(SWT.Selection, event -> shell.close());
    shell.addListener(SWT.Dispose, event -> disconnect());
    shell.setSize(1180, 520);
    shell.open();
    loadRows();

    Display display = parent.getDisplay();
    while (!shell.isDisposed()) {
      if (!display.readAndDispatch()) display.sleep();
    }
    worker.shutdownNow();
  }

  private void addColumn(String name, int width) {
    TableColumn column = new TableColumn(table, SWT.LEFT);
    column.setText(name);
    column.setWidth(width);
  }

  private void loadRows() {
    worker.execute(() -> {
      OpcUaConnection pendingConnection = null;
      try {
        String[] specs = nodeIds == null ? new String[0] : nodeIds.split(",");
        List<String> nonEmpty = new ArrayList<>();
        for (String spec : specs) if (!spec.trim().isEmpty()) nonEmpty.add(spec.trim());
        if (nonEmpty.isEmpty()) throw new IllegalArgumentException("Bitte mindestens eine NodeId eintragen.");

        pendingConnection = OpcUaConnection.create(endpoint, policy, mode, username, password,
            serverCertificate, trustAllServerCertificates);
        pendingConnection.getClient().connect().get(15, TimeUnit.SECONDS);
        connection = pendingConnection;
        pendingConnection = null;
        List<NodeId> nodeIdsToRead = new ArrayList<>();
        for (String spec : nonEmpty) {
          nodeIdsToRead.add(NodeIdSpec.resolve(spec, namespaceUri, connection.getClient()));
        }
        String[] browseNames = OpcUaBrowseNames.read(connection.getClient(),
            nodeIdsToRead.toArray(new NodeId[0]));
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < nonEmpty.size(); i++) {
          String spec = nonEmpty.get(i);
          NodeId nodeId = nodeIdsToRead.get(i);
          DataValue dataValue = connection.getClient().readValue(0.0, TimestampsToReturn.Both, nodeId)
              .get(10, TimeUnit.SECONDS);
          Object raw = dataValue.getValue() == null ? null : dataValue.getValue().getValue();
          rows.add(new String[] {
              NodeIdSpec.display(spec, nodeId),
              browseNames[i] == null ? "" : browseNames[i],
              raw == null ? "null" : String.valueOf(raw),
              dataValue.getStatusCode().toString(),
              dataValue.getSourceTime() == null ? "" : dataValue.getSourceTime().toString(),
              raw == null ? "null" : raw.getClass().getSimpleName()
          });
        }
        parent.getDisplay().asyncExec(() -> {
          if (shell.isDisposed()) return;
          for (String[] row : rows) {
            TableItem item = new TableItem(table, SWT.NONE);
            item.setText(row);
          }
          status.setText((trustAllServerCertificates && !"None".equalsIgnoreCase(policy.trim())
              ? "WARNUNG: Serverzertifikat ungeprüft. " : "")
              + "Vorschau abgeschlossen: " + rows.size() + " Datensatz/Datensätze gelesen.");
        });
      } catch (Exception e) {
        if (pendingConnection != null) pendingConnection.close();
        String details = connection == null
            ? OpcUaConnection.describeConnectionFailure(e, "Vorschau/Verbindung", endpoint,
                policy, mode, username, password, serverCertificate, trustAllServerCertificates,
                pendingConnection)
            : "Vorschau fehlgeschlagen:\n" + OpcUaConnection.describeFailure(e, username, password);
        parent.getDisplay().asyncExec(() -> {
          if (!shell.isDisposed()) status.setText(details);
        });
      }
    });
  }

  private void disconnect() {
    OpcUaConnection current = connection;
    if (current != null) {
      Thread disconnect = new Thread(current::close, "pdi-opcua-preview-disconnect");
      disconnect.setDaemon(true);
      disconnect.start();
    }
  }

}
