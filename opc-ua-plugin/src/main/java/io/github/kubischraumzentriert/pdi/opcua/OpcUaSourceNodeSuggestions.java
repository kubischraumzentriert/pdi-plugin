package io.github.kubischraumzentriert.pdi.opcua;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import org.pentaho.di.trans.TransHopMeta;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.steps.constant.ConstantMeta;

/** Offers configured values without connecting to a server or executing a transformation. */
final class OpcUaSourceNodeSuggestions {
  private OpcUaSourceNodeSuggestions() { }

  static Set<String> collect(TransMeta transformation, String stepName, String sourceField, Collection<String> existing) {
    Set<String> values = new LinkedHashSet<>();
    for (String value : existing) add(values, value);
    StepMeta current = transformation == null ? null : transformation.findStep(stepName);
    if (current == null) return values;
    Set<StepMeta> visited = Collections.newSetFromMap(new IdentityHashMap<>());
    ArrayDeque<StepMeta> pending = new ArrayDeque<>();
    visited.add(current);
    pending.add(current);
    while (!pending.isEmpty()) {
      StepMeta target = pending.removeFirst();
      for (TransHopMeta hop : transformation.getTransHops()) {
        if (!hop.isEnabled() || hop.getToStep() != target) continue;
        StepMeta source = hop.getFromStep();
        if (source == null || !visited.add(source)) continue;
        if (source.getStepMetaInterface() instanceof OpcUaReadMeta) {
          OpcUaReadMeta read = (OpcUaReadMeta) source.getStepMetaInterface();
          if (!read.isNodeIdsFromInput()) addConfigured(values, read.getNodeIds());
        }
        if (source.getStepMetaInterface() instanceof ConstantMeta) {
          ConstantMeta constants = (ConstantMeta) source.getStepMetaInterface();
          addMatchingConstants(values, sourceField, constants.getFieldName(), constants.getValue());
        }
        pending.addLast(source);
      }
    }
    return values;
  }

  static void addMatchingConstants(Set<String> values, String field, String[] names, String[] contents) {
    if (field == null || names == null || contents == null) return;
    for (int i = 0; i < Math.min(names.length, contents.length); i++) {
      if (field.equals(names[i])) add(values, contents[i]);
    }
  }

  static void addConfigured(Set<String> values, String specifications) {
    if (specifications == null) return;
    for (String specification : specifications.split(",")) add(values, specification);
  }

  private static void add(Set<String> values, String value) {
    if (value != null && !value.trim().isEmpty()) values.add(value.trim());
  }
}
