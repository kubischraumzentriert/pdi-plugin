package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Map;
import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;

final class OpcUaServerData extends BaseStepData implements StepDataInterface {
  OpcUaServerRuntime runtime;
  Map<String, Integer> inputIndexes;
  Map<String, String> sourceToPublishedNodeIds;
  int sourceNodeIdIndex = -1;
  String sourceNodeIdField;
  boolean inputFinished;
  boolean inputIndexesInitialized;
  boolean serverStarted;
}
