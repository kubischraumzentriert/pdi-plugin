package io.github.kubischraumzentriert.pdi.opcua;

import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.core.row.RowMetaInterface;

final class OpcUaAnalyzeData extends BaseStepData implements StepDataInterface {
  OpcUaConnection connection;
  RowMetaInterface outputRowMeta;
  boolean emitted;
}
