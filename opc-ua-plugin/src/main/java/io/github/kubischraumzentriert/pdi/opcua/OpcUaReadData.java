package io.github.kubischraumzentriert.pdi.opcua;

import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;

final class OpcUaReadData extends BaseStepData implements StepDataInterface {
  OpcUaConnection connection;
  String[] nodeIds;
  int nodeIndex;
  int completedPolls;
  boolean pollingEnabled;
  int pollCount;
  long pollingIntervalMs;
  boolean triggerMode;
  OpcUaTriggerReader triggerReader;
  NodeId[] resolvedNodeIds;
  DataValue[] currentSnapshot;
  int snapshotIndex;
  String currentCaptureId;
  long reportedDroppedTriggerEvents;
  long lastConnectivityCheckMs;
}
