package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.swt.SWT;
import org.eclipse.swt.SWTError;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.program.Program;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

/** Opens step documentation in the default browser and shows a copyable URL on failure. */
final class OpcUaStepHelp {
  static final String SERVER_DOCUMENTATION_URL =
      "https://github.com/kubischraumzentriert/pdi-plugin/blob/main/opc-ua-plugin/docs/opcua-server-step.md";
  static final String READ_DOCUMENTATION_URL =
      "https://github.com/kubischraumzentriert/pdi-plugin/blob/main/opc-ua-plugin/README.md#funktionen";
  static final String WRITE_DOCUMENTATION_URL = READ_DOCUMENTATION_URL;
  static final String ANALYZE_DOCUMENTATION_URL =
      "https://github.com/kubischraumzentriert/pdi-plugin/blob/main/opc-ua-plugin/docs/examples/opcua-analyze.md";
  static final String MODEL_SERVER_DOCUMENTATION_URL =
      "https://github.com/kubischraumzentriert/pdi-plugin/blob/main/opc-ua-plugin/docs/model-server-v1.md";

  private OpcUaStepHelp() { }

  static void open(Shell owner, String stepName, String documentationUrl) {
    if (!tryOpenInBrowser(documentationUrl, Program::launch)) {
      showCopyableUrl(owner, stepName, documentationUrl);
    }
  }

  static boolean tryOpenInBrowser(String documentationUrl, BrowserLauncher browserLauncher) {
    try {
      return browserLauncher.launch(documentationUrl);
    } catch (SWTError | RuntimeException exception) {
      return false;
    }
  }

  private static void showCopyableUrl(Shell owner, String stepName, String documentationUrl) {
    Shell helpShell = new Shell(owner, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
    helpShell.setText(stepName + " Hilfe");
    helpShell.setLayout(new GridLayout(1, false));

    Label message = new Label(helpShell, SWT.WRAP);
    message.setText("Der Standardbrowser konnte nicht geöffnet werden. "
        + "Du kannst die Anleitung über diese URL öffnen:");
    message.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    Text url = new Text(helpShell, SWT.BORDER | SWT.READ_ONLY | SWT.SINGLE);
    url.setText(documentationUrl);
    GridData urlLayout = new GridData(SWT.FILL, SWT.CENTER, true, false);
    urlLayout.widthHint = 700;
    url.setLayoutData(urlLayout);
    url.selectAll();
    url.setFocus();

    Composite actions = new Composite(helpShell, SWT.NONE);
    actions.setLayout(new GridLayout(1, false));
    actions.setLayoutData(new GridData(SWT.END, SWT.CENTER, true, false));
    Button close = new Button(actions, SWT.PUSH);
    close.setText("OK");
    close.addListener(SWT.Selection, event -> helpShell.close());
    helpShell.setDefaultButton(close);
    helpShell.pack();
    helpShell.open();
    while (!helpShell.isDisposed()) {
      if (!owner.getDisplay().readAndDispatch()) owner.getDisplay().sleep();
    }
  }

  @FunctionalInterface
  interface BrowserLauncher {
    boolean launch(String url);
  }
}
