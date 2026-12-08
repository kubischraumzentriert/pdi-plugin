package io.github.kubischraumzentriert.pdi.opcua;

import java.util.Map;
import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;

final class OpcUaServerData extends BaseStepData implements StepDataInterface {
  OpcUaServerRuntime runtime;
  Map<String, Integer> inputIndexes;
  Map<String, String> sourceToPublishedNodeIds;
  java.util.Set<String> configuredSourceIds;
  int sourceNodeIdIndex = -1;
  int sourceIdIndex = -1;
  int sourceStateIndex = -1;
  String sourceNodeIdField;
  String sourceIdField;
  String sourceStateField;
  boolean diagnosticsEnabled;
  boolean inputFinished;
  boolean inputIndexesInitialized;
  boolean serverStarted;
}
