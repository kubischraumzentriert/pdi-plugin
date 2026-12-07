package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class OpcUaTableSelectionSnapshotTest {
  @Test
  void preservesNonAdjacentSelectionWhenNativeSelectionIsLostOnFocusChange() {
    OpcUaTableSelectionSnapshot<String> selection = new OpcUaTableSelectionSnapshot<>();
    selection.capture(new String[] {"VariableA", "VariableC"});

    assertEquals(Arrays.asList("VariableA", "VariableC"), selection.resolve(new String[0]));
  }

  @Test
  void currentSelectionTakesPrecedenceAndClearDropsTheSnapshot() {
    OpcUaTableSelectionSnapshot<String> selection = new OpcUaTableSelectionSnapshot<>();
    selection.capture(new String[] {"VariableA"});

    assertEquals(Collections.singletonList("VariableB"), selection.resolve(new String[] {"VariableB"}));
    selection.clear();

    assertTrue(selection.resolve(new String[0]).isEmpty());
  }
}
