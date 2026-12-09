package io.github.kubischraumzentriert.pdi.opcua;

import java.util.LinkedHashMap;
import java.util.Map;
import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;

final class OpcUaModelServerData extends BaseStepData implements StepDataInterface {
  OpcUaServerRuntime runtime;
  OpcUaModelNodeSet model;
  Map<String, Integer> fieldIndexes = new LinkedHashMap<>();
  Map<String, OpcUaModelBinding> bindingsBySource = new LinkedHashMap<>();
  int sourceIdIndex = -1;
  int sourceNodeIdIndex = -1;
  boolean inputFinished;
}
