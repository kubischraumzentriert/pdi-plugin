package io.github.kubischraumzentriert.pdi.opcua;

import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;

final class OpcUaWriteData extends BaseStepData implements StepDataInterface {
  OpcUaConnection connection;
  int nodeIdIndex;
  int namespaceIndex;
  int valueIndex;
  int dataTypeIndex;
  boolean inputFieldsInitialized;
  boolean staticWriteCompleted;
  String staticNodeIdSpecification;
  org.eclipse.milo.opcua.stack.core.types.builtin.NodeId staticNodeId;
  Object staticValue;
  String staticDataType;
  org.pentaho.di.core.row.RowMetaInterface inputRowMeta;
  org.pentaho.di.core.row.RowMetaInterface outputRowMeta;
}
