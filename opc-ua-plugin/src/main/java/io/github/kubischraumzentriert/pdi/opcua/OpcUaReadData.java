package io.github.kubischraumzentriert.pdi.opcua;

import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;

final class OpcUaReadData extends BaseStepData implements StepDataInterface {
  OpcUaConnection connection;
  String[] nodeIds;
  int nodeIndex;
  int completedPolls;
  boolean pollingEnabled;
  int pollCount;
  long pollingIntervalMs;
}
