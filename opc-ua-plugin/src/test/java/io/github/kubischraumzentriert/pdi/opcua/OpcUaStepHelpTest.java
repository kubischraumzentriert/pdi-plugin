package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.eclipse.swt.SWT;
import org.eclipse.swt.SWTError;
import org.junit.jupiter.api.Test;

class OpcUaStepHelpTest {
  @Test
  void eachStepUsesItsFormattedGitHubDocumentationUrl() {
    assertFormattedBlobUrl(OpcUaStepHelp.SERVER_DOCUMENTATION_URL,
        "opc-ua-plugin/docs/opcua-server-step.md");
    assertFormattedBlobUrl(OpcUaStepHelp.READ_DOCUMENTATION_URL,
        "opc-ua-plugin/README.md#funktionen");
    assertFormattedBlobUrl(OpcUaStepHelp.WRITE_DOCUMENTATION_URL,
        "opc-ua-plugin/README.md#funktionen");
    assertFormattedBlobUrl(OpcUaStepHelp.ANALYZE_DOCUMENTATION_URL,
        "opc-ua-plugin/docs/examples/opcua-analyze.md");
    assertFormattedBlobUrl(OpcUaStepHelp.MODEL_SERVER_DOCUMENTATION_URL,
        "opc-ua-plugin/docs/model-server-v1.md");
  }

  @Test
  void launchesTheRequestedDocumentationUrl() {
    String url = OpcUaStepHelp.ANALYZE_DOCUMENTATION_URL;
    String[] launchedUrl = new String[1];

    boolean opened = OpcUaStepHelp.tryOpenInBrowser(url, value -> {
      launchedUrl[0] = value;
      return true;
    });

    assertTrue(opened);
    assertEquals(url, launchedUrl[0]);
  }

  @Test
  void reportsBrowserFailureSoDialogCanShowCopyableUrl() {
    assertFalse(OpcUaStepHelp.tryOpenInBrowser(OpcUaStepHelp.SERVER_DOCUMENTATION_URL, url -> false));
    assertFalse(OpcUaStepHelp.tryOpenInBrowser(OpcUaStepHelp.READ_DOCUMENTATION_URL, url -> {
      throw new SWTError(SWT.ERROR_NO_HANDLES);
    }));
    assertFalse(OpcUaStepHelp.tryOpenInBrowser(OpcUaStepHelp.WRITE_DOCUMENTATION_URL, url -> {
      throw new IllegalStateException("browser unavailable");
    }));
  }

  private static void assertFormattedBlobUrl(String actualUrl, String pagePath) {
    assertEquals("https://github.com/kubischraumzentriert/pdi-plugin/blob/main/" + pagePath, actualUrl);
    assertFalse(actualUrl.contains("/raw/"));
  }
}
