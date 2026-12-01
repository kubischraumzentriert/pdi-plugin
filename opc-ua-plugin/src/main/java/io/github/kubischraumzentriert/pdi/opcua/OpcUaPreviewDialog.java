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

/** Reads the configured NodeIds once and displays rows matching the step output. */
final class OpcUaPreviewDialog {
  private final Shell parent;
  private final String endpoint;
  private final String namespaceUri;
  private final String nodeIds;
  private final String policy, mode, username, password, serverCertificate;
  private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
    Thread thread = new Thread(task, "pdi-opcua-preview");
    thread.setDaemon(true);
    return thread;
  });
  private Shell shell;
  private Label status;
  private Table table;
  private volatile OpcUaConnection connection;

  private OpcUaPreviewDialog(Shell parent, String endpoint, String namespaceUri, String nodeIds,
      String policy, String mode, String username, String password, String serverCertificate) {
    this.parent = parent;
    this.endpoint = endpoint;
    this.namespaceUri = namespaceUri;
    this.nodeIds = nodeIds;
    this.policy = policy; this.mode = mode; this.username = username;
    this.password = password; this.serverCertificate = serverCertificate;
  }

  static void open(Shell parent, String endpoint, String namespaceUri, String nodeIds,
      String policy, String mode, String username, String password, String serverCertificate) {
    new OpcUaPreviewDialog(parent, endpoint, namespaceUri, nodeIds, policy, mode, username, password, serverCertificate).open();
  }

  private void open() {
    shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
    shell.setText("OPC UA Datenvorschau");
    shell.setLayout(new GridLayout(1, false));
    status = new Label(shell, SWT.NONE);
    status.setText("Verbinde mit " + endpoint + " …");
    status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    table = new Table(shell, SWT.BORDER | SWT.FULL_SELECTION | SWT.V_SCROLL | SWT.H_SCROLL);
    table.setHeaderVisible(true);
    table.setLinesVisible(true);
    table.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    addColumn("NodeId", 220);
    addColumn("Wert", 240);
    addColumn("Status", 250);
    addColumn("Quellzeitstempel", 290);
    addColumn("Datentyp", 120);

    Button close = new Button(shell, SWT.PUSH);
    close.setText("Schließen");
    close.setLayoutData(new GridData(SWT.END, SWT.CENTER, false, false));
    close.addListener(SWT.Selection, event -> shell.close());
    shell.addListener(SWT.Dispose, event -> disconnect());
    shell.setSize(1180, 480);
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
      try {
        String[] specs = nodeIds == null ? new String[0] : nodeIds.split(",");
        List<String> nonEmpty = new ArrayList<>();
        for (String spec : specs) if (!spec.trim().isEmpty()) nonEmpty.add(spec.trim());
        if (nonEmpty.isEmpty()) throw new IllegalArgumentException("Bitte mindestens eine NodeId eintragen.");

        OpcUaConnection connected = OpcUaConnection.create(endpoint, policy, mode, username, password, serverCertificate);
        connected.getClient().connect().get(15, TimeUnit.SECONDS);
        connection = connected;
        List<String[]> rows = new ArrayList<>();
        for (String spec : nonEmpty) {
          NodeId nodeId = NodeIdSpec.resolve(spec, namespaceUri, connected.getClient());
          DataValue dataValue = connected.getClient().readValue(0.0, TimestampsToReturn.Both, nodeId)
              .get(10, TimeUnit.SECONDS);
          Object raw = dataValue.getValue() == null ? null : dataValue.getValue().getValue();
          rows.add(new String[] {
              NodeIdSpec.display(spec, nodeId),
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
          status.setText("Vorschau abgeschlossen: " + rows.size() + " Datensatz/Datensätze gelesen.");
        });
      } catch (Exception e) {
        parent.getDisplay().asyncExec(() -> {
          if (!shell.isDisposed()) status.setText("Vorschau fehlgeschlagen: " + message(e));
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

  private static String message(Exception error) {
    Throwable cause = error;
    while (cause.getCause() != null) cause = cause.getCause();
    return cause.getMessage() == null ? cause.toString() : cause.getMessage();
  }
}
