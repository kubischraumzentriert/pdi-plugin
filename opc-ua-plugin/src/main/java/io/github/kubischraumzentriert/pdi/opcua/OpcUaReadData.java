package io.github.kubischraumzentriert.pdi.opcua;

import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import java.util.ArrayList;
import java.util.List;

final class OpcUaReadData extends BaseStepData implements StepDataInterface {
  OpcUaConnection connection;
  String[] nodeIds;
  String[] namespaces;
  List<OpcUaInputRow> inputRows;
  boolean dynamicInputLoaded;
  int nodeIndex;
  int completedPolls;
  boolean pollingEnabled;
  boolean batchReadEnabled;
  int pollCount;
  long pollingIntervalMs;
  boolean triggerMode;
  boolean dynamicNodeIds;
  boolean routeBadStatusToError;
  boolean routeUncertainStatusToError;
  boolean reportCaptureGaps;
  boolean connectionEstablished;
  OpcUaTriggerReader triggerReader;
  NodeId[] resolvedNodeIds;
  String[] browseNames;
  DataValue[] currentSnapshot;
  DataValue[] currentBatchValues;
  int snapshotIndex;
  String currentCaptureId;
  long reportedDroppedTriggerEvents;
  long lastConnectivityCheckMs;
}
