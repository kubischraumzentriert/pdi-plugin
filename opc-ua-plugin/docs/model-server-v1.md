# OPC UA Model Server V1

The **OPC UA Model Server** publishes one local NodeSet2 instance and applies explicit PDI input bindings to its variables. It starts the endpoint in `init()` before it waits for an input row. Live variables start with `Bad_WaitingForInitialData` and a null Variant; the first matching input row changes only its bound variable to `Good`. Static identification values and unit properties remain available before input arrives.

V1 publishes the current values in the model. It does not create completed bucket or shot records, arrays of history, slot-to-position associations, part identities, or genealogy. `CurrentShot/shot_sequence_no` and `MeasurementPosition1` are separate parts of the example model. Position 1 is not treated as a part or a LoadCarrier slot. Direct part association remains unresolved.

## Included model and dependencies

The anonymized instance is [`model-server-example-v1.nodeset2.xml`](../src/main/resources/models/model-server-example-v1.nodeset2.xml). It has concrete instances for **1.035 Filling** (including Bucket Transport) and **1.040 Casting** (including the central casting vessel). All machine/component identity strings and live values are synthetic.

The workplace objects use stable numeric identifiers `i=1000` and `i=2000` in the model namespace. Their `WorkplaceId` properties hold the readable workplace numbers `1.035` and `1.040`; the independent synthetic `AssetId` properties identify example assets. The two workplace objects use the generic BrowseName `Workplace` and readable DisplayNames. In 1.040, the casting vessel and casting tower are one physical object, displayed as **Gießbehälter (Gießturm)**. Both stirrers are direct `HasComponent` children of that object; no side assignment is asserted.

Four distinguishable nozzle components belong to workplace 1.040. A `Nozzles` folder organizes them for navigation while the workplace keeps the component references. Their mechanical attachment to the casting vessel is unspecified, so none is placed below the vessel. The shared-actuation property documents that all four nozzles actuate together during a shot. It is descriptive only: there are no per-nozzle status/control signals or shot-control bindings. The live fill-height value at measurement position 1 remains a measurement, not a nozzle status.

The Machinery type references use the pinned NodeSet identities: `MachineryItemIdentificationType` (`http://opcfoundation.org/UA/Machinery/`, `i=1004`) derives directly from DI `FunctionalGroupType` (`http://opcfoundation.org/UA/DI/`, `i=1005`); `MachineIdentificationType` (`Machinery/`, `i=1012`) and `MachineryComponentIdentificationType` (`Machinery/`, `i=1005`) derive from it. The Pan acceptance runner checks these live `HasSubtype` references by namespace URI and typed NodeId.

At startup the loader disables DTDs, external entities, XInclude and entity expansion. It uses only local resources and does not resolve XML dependencies over the network. The V1 importer accepts `UAObject` and scalar `UAVariable` instance nodes, their built-in hierarchical references and supported scalar encodings. Unsupported node classes, reference types, value encodings, target types and unresolved child references fail before the endpoint starts. Only the Machinery identification types referenced by this instance and the DI `FunctionalGroupType` base are materialized by the Milo runtime; this is a focused model subset, not a claim that the entire companion specification has been imported or that the server conforms to OPC UA for Machinery.

Official NodeSet source/version pins and SHA-256 values:

| Namespace | Version | Local file | SHA-256 |
|---|---:|---|---|
| OPC UA Core | 1.05.07 | `models/opcua-machinery-1.04.2/Opc.Ua.NodeSet2.xml` | `d6972f34fe7c476cf856fbb45b11db8b042e8fb6506cc0dd21b62597f1847be1` |
| OPC UA DI | 1.04.0 | `models/opcua-machinery-1.04.2/Opc.Ua.Di.NodeSet2.xml` | `e965bb4fa8caf5a733103cd5ab5f4016a252a854c4bcf3632136a2d4fb4a58d8` |
| OPC UA IA | 1.01.4 | `models/opcua-machinery-1.04.2/Opc.Ua.IA.NodeSet2.xml` | `a8efbbb565d40f20623b457c9e0983dcd84643ddd0f20b24cc377b70d1fe09b5` |
| OPC UA for Machinery, OPC 40001-1 | 1.04.2 | `models/opcua-machinery-1.04.2/Opc.Ua.Machinery.NodeSet2.xml` | `7b0e4132b83c8c8bdbf9d1a0d09ed67adc7c8aa9e97a4beac1622664b3096376` |

The files are copied unmodified from the [OPC Foundation NodeSet repository](https://github.com/OPCFoundation/UA-Nodeset) and the [official Machinery NodeSet download for 1.04.2](https://reference.opcfoundation.org/specs/OPC-40001-1). They retain their upstream license headers. The runtime verifies the declared versions of the pinned local dependency files before loading the example or a user model.

The upstream XML files keep their original line endings in Git (`.gitattributes` disables text conversion for these pinned files), so the documented SHA-256 values continue to identify the exact downloaded bytes.

## Contract mapping and assumptions

The contractual source is the external V2.0 draft for each workplace, not the traceability repository's normalized internal model. Both V2.0 drafts were sent on 16 September 2026; supplier feedback remains outstanding. The 1.035 draft contains a pre-send clarification for `material_lot_number` and a distinction between `bucket_transport_id` (journey) and `bucket_transport_event_id` (one event). No newer authoritative 1.035/1.040 machine-contract version or later addendum was found during this implementation review.

| Workplace / source field path | Contract | NodeSet destination | OPC UA type / unit | Assumption and limit |
|---|---|---|---|---|
| 1.035 / `BUCKET_TRANSPORT_EVENT.payload.bucket_transport_id` | 1.035 V2.0 draft, §5.2 | `Workplace.1.035/BucketTransport/bucket_transport_id` | `String`; no unit | String is inferred from the contract example and identifier semantics. This is the transport journey ID, not `bucket_transport_event_id`. |
| 1.040 / `process_snapshot.amount_of_material.value` | 1.040 V2.0 draft, §5.2 | `Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value` | `Double`; adjacent static `unit=kg` | Numeric representation is inferred. `kg` is the contract's example unit; source confirmation is outstanding. |
| 1.040 / `shots[].fill_heights[].fill_level.value` for position 1 | 1.040 V2.0 draft, §§5.3–5.4 | `Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/fill_level` | `Double`; adjacent static `unit=mm` | Numeric representation is inferred; `mm` is the contract's example unit. Position 1 is a measurement/fill position, not a slot or part ID. V1 exposes only the current mapped sample, not a shot completion record. |

The NodeSet contains synthetic sample identification properties only. It does not copy vendor names, equipment IDs, endpoints or supplier payload examples. Contract fields without confirmed units/encoding remain assumptions in this table and are not represented as supplier-confirmed facts.

## Binding format

Every mapping stores source identifier, source NodeId, PDI value field, target namespace URI and a typed NodeId identifier (`s=...`, `i=...`, `g=...` or `b=...`). Runtime namespace indexes are resolved from URIs when the server starts. An input row must identify exactly one configured `(source_id, source_node_id)` mapping. Empty values do not change targets; unknown source pairs fail the transformation. Target variables and PDI input types are checked before the server starts.

The model tree is loaded from the local NodeSet in the Spoon dialog; opening the dialog does not connect to a server or scan a live address space. Double-clicking a variable adds it to the binding table. In the Bindungen tab, double-click the target typed NodeId cell or select a row and use Zielknoten auswählen to choose a variable from the local model. Both the namespace URI and typed NodeId are filled together. Right-click a model tree item and choose Kopieren to copy its full model path. Numeric identifiers are qualified with the namespace URI. Changes take effect only after the dialog is accepted and the transformation starts.

## Two source readers mapped into one model server

Fixture: [`opcua-model-server-v1-two-source-read.ktr`](../src/test/resources/pdi/opcua-model-server-v1-two-source-read.ktr). It demonstrates two independent Reader branches, each with a stable logical source identifier, converging into one typed mapping and one OPC UA Model Server. In this example both endpoints default to the same flat simulator at `opc.tcp://127.0.0.1:4846/model-source/`; that is deliberate for a repeatable test. The separate `source_id` values model two logical sources. For two physical OPC UA servers, set the two endpoint parameters independently.

| Reader branch | Endpoint parameter | `source_id` | Source NodeIds | Model Server input field → destination |
|---|---|---|---|---|
| `Read casting source` | `OPCUA_SOURCE_CASTING_ENDPOINT` | `casting-1040` | `C1040_K01_MAT_KG`, `C1040_SHOT_P1_FILL_MM` | `value_number` (Number) → `Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value` and `Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/fill_level` |
| `Read filling source` | `OPCUA_SOURCE_FILLING_ENDPOINT` | `filling-1035` | `F1035_BKT_TRSP_NR` | `value_string` (String) → `Workplace.1.035/BucketTransport/bucket_transport_id` |

Each `Tag ... source` Constant step adds its branch's `source_id` before the two row streams meet. `Select source fields` keeps `source_id`, `node_id` and the Reader's text field `value`; it drops `value_native`, whose PDI type is Serializable and is not accepted by the Model Server's strict typed input validation. `Map source signal to model fields` switches on the combined key `source_id|node_id` and fills one common typed field: `value_string` for String targets or `value_number` for numeric targets. All other typed fields remain null. Each binding points to the common field matching its target datatype, so adding another Number target does not require adding a new PDI output field; it needs a switch case and a model binding. The binding table resolves `(source_id, node_id)` to that typed input field and a model variable.

This split matters when sources can reuse NodeId text: `node_id` identifies a signal within a source; `source_id` identifies which configured source produced the row. The IDs are stable labels chosen in the KTR and are not inferred from the endpoint or namespace URI. If the two Readers really read the same source, using the same `source_id` is also valid; distinct IDs are used here to demonstrate the two-source routing.

To run the test source, follow [`opc-ua-server/README.md`](../../opc-ua-server/README.md#flache-testquelle-fur-den-opc-ua-model-server). In Spoon, the model server defaults to `opc.tcp://127.0.0.1:4848/model/`. In Pan, run the fixture with the installed plugin and JDK 11:

```bash
export PENTAHO_JAVA_HOME=/path/to/jdk-11
export KETTLE_HOME=/tmp/pdi-model-server-two-source
export PENTAHO_METASTORE_FOLDER="$KETTLE_HOME/metastore"
"$PDI_HOME/pan.sh" -file="$PWD/opc-ua-plugin/src/test/resources/pdi/opcua-model-server-v1-two-source-read.ktr" -level=Basic
```

A Milo client connected to the Model Server after the Linux Pan run read `91`, `43.5` and `9.25`, each with Good status, from the three targets in the table. The synthetic source had already been changed before this run, so those are observed values, not the simulator's initial defaults. The simulator at port 4846 remained running; the example KTR and flat source configuration were not changed during the Pan test. Spoon dialog/save/reopen was not tested in this run.

## Spoon example and staged Pan proof

For a single Read step that polls all three test tags and reshapes each capture into one wide row, use [`opcua-model-server-v1-read-wide.ktr`](../src/test/resources/pdi/opcua-model-server-v1-read-wide.ktr). It matches `browse_name` and groups rows by `capture_id`. The built-in PDI **Denormaliser** pivots the values into separate columns while keeping them as strings. A following **Select Values** step converts the numeric columns with an explicit dot decimal symbol; converting them inside the Denormaliser can interpret the dot as a grouping symbol under some Windows locales and silently turn `42.5` into `425`. Read emits every capture's configured nodes consecutively, so the denormaliser emits a row when the next capture begins; it does not need to hold the full stream as a batch. By default, one poll writes one CSV row under the JVM temporary directory. Set `OPCUA_MODEL_SOURCE_ENDPOINT` if the test source is not on local loopback.

This wide-row example is for downstream steps that accept a record with separate value columns. The **OPC UA Model Server V1** step in the staged fixture has a different input contract: one row contains one `source_id`/`source_node_id` pair and the value for that binding. Keep using the staged fixture for that source-mapped server workflow; the wide row is not a direct replacement for it.

The Spoon fixture [`opcua-model-server-v1-read-gated.ktr`](../src/test/resources/pdi/opcua-model-server-v1-read-gated.ktr) connects three OPC UA Read branches to the Model Server. Each branch has four steps before the common server:

| Step | What it does |
|---|---|
| `Read <tag>` (`OPC UA Read`) | Connects to the flat test source, selects one tag and subscribes to changes of that same tag as its trigger. Cyclic polling is off, so this branch emits a row when its selected tag changes. There are three Readers so a test write to one tag does not create rows for the other two. |
| `Type <field>` (`Select Values`) | Takes the Reader's `value` field and assigns the PDI type needed by the destination: String for the transport ID, Number/Double for amount and fill height. |
| `Tag <tag>` (`Constant`) | Adds `source_id=model-source` and the matching `source_node_id`. These two fields tell the Model Server exactly which binding the row represents. It also supplies the other columns needed by the shared input schema; they are not selected as destinations for this source pair. |
| `Normalize <field>` (`Select Values`) | Selects and orders the common columns (`source_id`, `source_node_id`, and the three possible value fields) the same way on every branch, so the three streams can feed one Server step. |

The three `Normalize` outputs connect directly to the same Model Server. Its explicit `(source_id, source_node_id)` mapping chooses only the one bound value for each row. This is a test arrangement; it does not change production behavior.

The Model Server dialog has a **Hilfe** button beside **OK/Abbrechen**. It opens this guide in the default browser. If SWT cannot launch a browser, a small dialog displays the complete URL for copying; the Model Server settings dialog stays open and its unsaved values remain untouched.

Start the separate flat synthetic source as described in [`opc-ua-server/README.md`](../../opc-ua-server/README.md). The source endpoint is `opc.tcp://127.0.0.1:4846/model-source/`. In Spoon, open each Read step and use **Browse** to select its one matching node from `Objects/ModelServerTestSource`. Set the Model Server endpoint to `opc.tcp://127.0.0.1:4847/model/` (or another free loopback port) and keep the three explicit bindings in the fixture. Start the KTR, then browse the model endpoint in a separate OPC-UA client. Change one source tag at a time from the test source's `model-source>` prompt (`set F1035_BKT_TRSP_NR SYNTH-BUCKET-0008`, `set C1040_K01_MAT_KG 43.5`, or `set C1040_SHOT_P1_FILL_MM 9.25`). If the server is already running in another terminal, write the selected source node through an OPC UA client instead of starting a second instance on port 4846.

Expected model paths:

| Source tag | Model target |
|---|---|
| `F1035_BKT_TRSP_NR` | `Workplace.1.035/BucketTransport/bucket_transport_id` |
| `C1040_K01_MAT_KG` | `Workplace.1.040/CastingVessel/process_snapshot/amount_of_material/value` |
| `C1040_SHOT_P1_FILL_MM` | `Workplace.1.040/CastingVessel/CurrentShot/MeasurementPosition1/fill_level` |

For Spoon, copy the versioned KTR to a writable test directory if desired; the plugin model resource and the separate source must remain available. Spoon is not counted as verified unless the dialog has actually been opened and the KTR saved/reopened there.

The staged Pan runner [`test-pan-model-server-staged.py`](../scripts/test-pan-model-server-staged.py) starts this KTR on an available loopback port. An independent asyncua client first verifies both workplace roots, the Machinery type relation, static manufacturer, `Double` target types, units `kg`/`mm`, and that all three live targets are null with `Bad_WaitingForInitialData`. It then changes each source tag individually and checks the Good value/status of its target plus unchanged value/status on the other two targets before proceeding.

Observed Linux Pan result with the installed `0.11.0-SNAPSHOT` ZIP: all three stages passed. Before input, the targets were `[Bad_WaitingForInitialData, null]`; the bucket update changed only the bucket target to `SYNTH-BUCKET-0008`, the amount update changed only amount to `43.5`, and the fill-height update changed only height to `9.25`. The independently read values after each step matched the expectations. The source remained a flat folder of three tags and was not modified in the simulator implementation.

Run the staged test against an isolated PDI overlay that already contains the matching plugin ZIP, JDK 11, and the repository's asyncua environment:

```bash
PDI_HOME=/path/to/isolated/data-integration \
PDI_JAVA_HOME=/path/to/jdk-11 \
OPCUA_TEST_PYTHON=/path/to/asyncua-venv/bin/python \
python3 opc-ua-plugin/scripts/test-pan-model-server-staged.py
```

## CSV Pan fixture

Fixture: [`opcua-model-server-v1.ktr`](../src/test/resources/pdi/opcua-model-server-v1.ktr). It publishes synthetic values `SYNTH-BUCKET-0007`, `42.5 kg` and `8.25 mm` at an isolated test endpoint (port is controlled by `OPCUA_MODEL_SERVER_TEST_PORT`). Use an isolated `PDI_HOME`/`KETTLE_HOME` when running Pan. The `None` security mode in this fixture is limited to loopback testing.

For the checked end-to-end run, use [`test-pan-model-server.py`](../scripts/test-pan-model-server.py). It installs no files into a shared PDI runtime; point `PDI_HOME` at the isolated PDI overlay that already contains the matching plugin ZIP, and `PDI_JAVA_HOME` at JDK 11:

```bash
PDI_HOME=/path/to/isolated/data-integration \
PDI_JAVA_HOME=/path/to/jdk-11 \
OPCUA_TEST_PYTHON=/path/to/asyncua-venv/bin/python \
python3 opc-ua-plugin/scripts/test-pan-model-server.py
```

Observed Linux Pan result for `0.11.0-SNAPSHOT`: the independent asyncua client browsed both workplace roots, read the synthetic Machinery manufacturer as `LocalizedText`, checked static units `kg`/`mm`, and read `SYNTH-BUCKET-0007`, `42.5` and `8.25` with Good status. This is the finite-CSV smoke fixture; the separate gated fixture above covers staged per-row release and readback.

```bash
export OPCUA_MODEL_SERVER_TEST_PORT=4845
export KETTLE_HOME=/tmp/pdi-model-server-test-home
"$PDI_HOME/pan.sh" -file="$PWD/opc-ua-plugin/src/test/resources/pdi/opcua-model-server-v1.ktr" -level=Basic
```

The transformation remains active as an OPC UA server after the three input rows have been consumed. Read the values with a separate OPC UA client and stop Pan explicitly when finished. Spoon save/reopen and Windows runtime behavior are separate checks from a successful Pan run.

## Source NodeId suggestions

Click the Source NodeId cell in Bindungen to choose an existing binding value or a configured NodeId from an upstream OPC UA Read step. You can also type any value. Suggestions are collected without executing the transformation or connecting to a server. Values from upstream Constant steps matching the configured source NodeId field are also offered. Other dynamic input values and changes made by intermediate steps cannot be inferred. For namespace-URI Read specifications the runtime output can use a resolved namespace index; verify the exact incoming source_node_id.

Windows-Spoon validation was confirmed by the user for the target browser, model-path copy and editable Source NodeId selection in 0.12.1/0.12.2. Linux UI validation remains open.
