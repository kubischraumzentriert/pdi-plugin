package io.github.kubischraumzentriert.pdi.opcua;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.pentaho.di.trans.TransHopMeta;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.StepMeta;

class OpcUaSourceNodeSuggestionsTest {
  @Test
  void preservesExistingValuesAndDeduplicatesConfiguredSpecifications() {
    Set<String> values = new LinkedHashSet<>(Arrays.asList("ns=2;s=A"));
    OpcUaSourceNodeSuggestions.addConfigured(values, " ns=2;s=A, ,ns=2;s=B,nsu=urn:test|s=C ");
    OpcUaSourceNodeSuggestions.addConfigured(values, null);
    assertEquals(Arrays.asList("ns=2;s=A", "ns=2;s=B", "nsu=urn:test|s=C"),
        Arrays.asList(values.toArray(new String[0])));
  }

  @Test
  void selectsOnlyConstantsForConfiguredSourceField() {
    Set<String> values = new LinkedHashSet<>();
    OpcUaSourceNodeSuggestions.addMatchingConstants(values, "source_node_id",
        new String[] {"other", "source_node_id"}, new String[] {"ignored", "tag-1"});
    assertEquals(new LinkedHashSet<>(Arrays.asList("tag-1")), values);
  }

  @Test
  void collectsOnlyFixedReadsFromEnabledUpstreamHops() {
    TransMeta transformation = new TransMeta();
    OpcUaReadMeta read = new OpcUaReadMeta();
    read.setDefault();
    read.setNodeIds("ns=2;s=A,ns=2;s=B");
    OpcUaReadMeta dynamic = new OpcUaReadMeta();
    dynamic.setDefault();
    dynamic.setNodeIdsFromInput(true);
    dynamic.setNodeIds("ns=2;s=dynamic");
    OpcUaReadMeta disconnected = new OpcUaReadMeta();
    disconnected.setDefault();
    disconnected.setNodeIds("ns=2;s=disabled");
    StepMeta first = new StepMeta("read", read);
    StepMeta second = new StepMeta("dynamic", dynamic);
    StepMeta third = new StepMeta("disabled", disconnected);
    StepMeta target = new StepMeta("model", new OpcUaModelServerMeta());
    for (StepMeta step : Arrays.asList(first, second, third, target)) transformation.addStep(step);
    transformation.addTransHop(new TransHopMeta(first, target, true));
    transformation.addTransHop(new TransHopMeta(second, target, true));
    transformation.addTransHop(new TransHopMeta(third, target, false));
    Set<String> values = OpcUaSourceNodeSuggestions.collect(transformation, "model", "source_node_id", Arrays.asList("manual"));
    assertEquals(3, values.size());
    assertTrue(values.containsAll(Arrays.asList("manual", "ns=2;s=A", "ns=2;s=B")));
  }
}
