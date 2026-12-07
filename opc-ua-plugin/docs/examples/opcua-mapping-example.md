# OPC UA Read-to-Server Mapping Example

This example uses the existing local simulator and the existing OPC UA Read and OPC UA Server steps. It does not change the simulator or the plugin implementation.

## Mapping

The Read step emits one row per selected source node. The server step matches that row by `node_id`, takes `value_native`, and writes it to a separately configured target NodeId. Inspection of `OpcUaServerMeta` and `OpcUaServerDialog` confirmed that source NodeId and published target NodeId are independent settings; no upstream rename is needed.

| Simulator source node | PDI value field at server input | Published target node |
| --- | --- | --- |
| `Sequence` | `value_native` | `SequenceMirror` (`UInt64`) |
| `AccelX` | `value_native` | `AccelXMirror` (`Double`) |
| `AccelY` | `value_native` | `AccelYMirror` (`Double`) |

The source NodeId also arrives in `node_id`; that field is used only to select which target variable receives each row. Target NodeIds use deliberately similar names so the mapping is easy to inspect.

## Run with Pan

Prerequisites: the existing anonymous simulator is running at `opc.tcp://127.0.0.1:4841/wii/`, the plugin is installed in the selected PDI runtime, and port `4846` is free. The fixture binds its example server to loopback only. Its `None` security mode is for local demonstration and must not be exposed to an untrusted network.

From the PDI `data-integration` directory:

```bash
export PENTAHO_JAVA_HOME=/path/to/jdk-11
export KETTLE_HOME=/tmp/pdi-mapping-example
mkdir -p "$KETTLE_HOME/.kettle" "$KETTLE_HOME/metastore"
export PENTAHO_METASTORE_FOLDER="$KETTLE_HOME/metastore"
export PENTAHO_DI_JAVA_OPTIONS="-Xms256m -Xmx1024m -Duser.home=$KETTLE_HOME"
./pan.sh -file=/path/to/pdi-plugin/opc-ua-plugin/src/test/resources/pdi/opcua-mapping-example.ktr -level=Basic
```

The fixture intentionally contains the local simulator endpoint and port `4846` directly, so the example starts without relying on OS environment variables being imported as PDI variables. Adjust those two values in a copy of the KTR if your local simulator endpoint or free server port differs.

Pan keeps running because the read step polls continuously and the server stays available. In a second terminal, read the example server's namespace (`urn:pentaho:pdi:opcua:mapping-example`) and the three browse names. For an `asyncua` client:

```python
import asyncio
from asyncua import Client

async def main():
    async with Client(url="opc.tcp://127.0.0.1:4846/mapping/") as client:
        ns = await client.get_namespace_index("urn:pentaho:pdi:opcua:mapping-example")
        for name in ("SequenceMirror", "AccelXMirror", "AccelYMirror"):
            value = await client.get_node(f"ns={ns};s={name}").read_value()
            print(f"{name}={value!r}")

asyncio.run(main())
```

`SequenceMirror` should advance between reads; the simulator's acceleration values feed the two `Double` targets. Stop Pan with Ctrl+C. Leave the source simulator running.

## Expected limitation

The sample copies the three configured source nodes to three configured destination nodes. It demonstrates mapping within the existing steps, not an automatic server address-space mirror or dynamic creation of target nodes.
