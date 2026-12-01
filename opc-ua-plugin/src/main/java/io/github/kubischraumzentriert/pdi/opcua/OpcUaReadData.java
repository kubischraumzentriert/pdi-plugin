package io.github.kubischraumzentriert.pdi.opcua;

import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;

final class OpcUaReadData extends BaseStepData implements StepDataInterface {
  OpcUaClient client;
  String[] nodeIds;
  int nodeIndex;
  int completedPolls;
}
