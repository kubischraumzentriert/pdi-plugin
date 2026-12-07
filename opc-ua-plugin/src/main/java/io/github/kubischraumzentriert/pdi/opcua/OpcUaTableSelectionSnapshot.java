package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Keeps the last table selection available when focus moves to an action button. */
final class OpcUaTableSelectionSnapshot<T> {
  private List<T> selectedItems = Collections.emptyList();

  void capture(T[] selection) {
    selectedItems = new ArrayList<>(Arrays.asList(selection));
  }

  List<T> resolve(T[] currentSelection) {
    if (currentSelection.length > 0) return new ArrayList<>(Arrays.asList(currentSelection));
    return new ArrayList<>(selectedItems);
  }

  void clear() {
    selectedItems = Collections.emptyList();
  }
}
