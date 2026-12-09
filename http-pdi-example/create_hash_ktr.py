#!/usr/bin/env python3
"""Generate the standard-step REST content-hash KTR from local examples."""

from __future__ import annotations

from create_ktrs import HERE, footer, header, hops, json_input, require_http_200, validate_head_array, filter_head_array, filter_empty_head


def sqlite_connection() -> str:
    return """  <connection>
    <name>HTTP Content State</name><server/><type>SQLITE</type><access>Native</access>
    <database>${STATE_DB}</database><port>-1</port><username/><password>Encrypted </password>
    <servername/><data_tablespace/><index_tablespace/>
    <attributes>
      <attribute><code>PORT_NUMBER</code><attribute>-1</attribute></attribute>
      <attribute><code>SUPPORTS_BOOLEAN_DATA_TYPE</code><attribute>Y</attribute></attribute>
      <attribute><code>SUPPORTS_TIMESTAMP_DATA_TYPE</code><attribute>Y</attribute></attribute>
    </attributes>
  </connection>"""


def request_steps() -> str:
    return """  <step>
    <name>Request trigger</name><type>DataGrid</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <fields>
      <field><name>request_once</name><type>String</type><format/><currency/><decimal/><group/><length>8</length><precision>-1</precision><set_empty_string>N</set_empty_string></field>
      <field><name>accept_header</name><type>String</type><format/><currency/><decimal/><group/><length>64</length><precision>-1</precision><set_empty_string>N</set_empty_string></field>
      <field><name>fingerprint_scope</name><type>String</type><format/><currency/><decimal/><group/><length>40</length><precision>-1</precision><set_empty_string>N</set_empty_string></field>
    </fields><data><line><item>once</item><item>application/json</item><item>READ_PPORDERHEAD</item></line></data>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>100</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>
  <step>
    <name>REST Client</name><type>Rest</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <applicationType>application/json</applicationType><method>POST</method><url>${PPORDERHEAD_ENDPOINT}/ddk/solunio?method=READ_PPORDERHEAD&amp;SAP-CLIENT=${PPORDERHEAD_CLIENT}&amp;IV_GSTRP=${PPORDERHEAD_START}</url><urlInField>N</urlInField><dynamicMethod>N</dynamicMethod><methodFieldName/><urlField/><bodyField/>
    <httpLogin>${PPORDERHEAD_USER}</httpLogin><httpPassword>${PPORDERHEAD_PASSWORD}</httpPassword><proxyHost/><proxyPort/><preemptive>N</preemptive><trustStoreFile/><trustStorePassword/>
    <headers><header><field>accept_header</field><name>Accept</name></header></headers><parameters/><matrixParameters/><result><name>response_json</name><code>http_status</code><response_time>response_time_ms</response_time><response_header>response_headers</response_header></result>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>300</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def checksum_step() -> str:
    return """  <step>
    <name>Add content SHA-256</name><type>CheckSum</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <checksumtype>SHA-256</checksumtype><resultfieldName>content_sha256</resultfieldName><resultType>hexadecimal</resultType><compatibilityMode>N</compatibilityMode><oldChecksumBehaviour>N</oldChecksumBehaviour><evaluationMethod>BYTES</evaluationMethod><fieldSeparatorString>|~|FIELD|~|</fieldSeparatorString>
    <fields>
      <field><name>fingerprint_scope</name></field><field><name>aufnr</name></field><field><name>gstrp</name></field>
      <field><name>pgmng</name></field><field><name>wemng</name></field><field><name>pamng</name></field>
    </fields><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>720</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def lookup_step() -> str:
    return """  <step>
    <name>Look up processed content</name><type>DBLookup</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <connection>HTTP Content State</connection><cache>N</cache><cache_load_all>N</cache_load_all><cache_size>0</cache_size>
    <lookup><schema/><table>processed_content</table><orderby/><fail_on_multiple>N</fail_on_multiple><eat_row_on_failure>N</eat_row_on_failure>
      <key><name>content_sha256</name><field>content_sha256</field><condition>=</condition><name2/></key>
      <value><name>content_sha256</name><rename>existing_sha256</rename><default>__NO_MATCH__</default><type>String</type></value>
    </lookup><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>850</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def filter_new_content() -> str:
    return """  <step>
    <name>Is new content?</name><type>FilterRows</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <send_true_to>Persist and forward new content</send_true_to><send_false_to>Already processed</send_false_to>
    <compare><condition><negated>N</negated><leftvalue>existing_sha256</leftvalue><function>=</function><rightvalue/><value><name>constant</name><type>String</type><text>__NO_MATCH__</text><length>-1</length><precision>-1</precision><isnull>N</isnull><mask/></value></condition></compare>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>1000</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>
  <step><name>Already processed</name><type>Dummy</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>1000</xloc><yloc>270</yloc><draw>Y</draw></GUI></step>"""


def persist_and_forward() -> str:
    return """  <step>
    <name>Persist and forward new content</name><type>TableOutput</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <connection>HTTP Content State</connection><schema/><table>processed_content</table><commit>1</commit><truncate>N</truncate><ignore_errors>N</ignore_errors><use_batch>N</use_batch><specify_fields>Y</specify_fields>
    <partitioning_enabled>N</partitioning_enabled><partitioning_field/><partitioning_daily>N</partitioning_daily><partitioning_monthly>N</partitioning_monthly><tablename_in_field>N</tablename_in_field><tablename_field/><tablename_in_table>N</tablename_in_table><return_keys>N</return_keys><return_field/>
    <fields>
      <field><column_name>content_sha256</column_name><stream_name>content_sha256</stream_name></field>
      <field><column_name>fingerprint_scope</column_name><stream_name>fingerprint_scope</stream_name></field>
      <field><column_name>aufnr</column_name><stream_name>aufnr</stream_name></field><field><column_name>gstrp</column_name><stream_name>gstrp</stream_name></field>
      <field><column_name>pgmng</column_name><stream_name>pgmng</stream_name></field><field><column_name>wemng</column_name><stream_name>wemng</stream_name></field><field><column_name>pamng</column_name><stream_name>pamng</stream_name></field><field><column_name>optional_note</column_name><stream_name>optional_note</stream_name></field>
    </fields><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>1170</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def json_output() -> str:
    names = ("content_sha256", "fingerprint_scope", "aufnr", "gstrp", "pgmng", "wemng", "pamng", "optional_note")
    fields = "\n".join(f"      <field><name>{name}</name><element>{name}</element></field>" for name in names)
    return f"""  <step>
    <name>JSON Output</name><type>JsonOutput</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <outputValue>output_json</outputValue><jsonBloc>changes</jsonBloc><nrRowsInBloc>500</nrRowsInBloc><operation_type>writetofile</operation_type><compatibility_mode>N</compatibility_mode><encoding>UTF-8</encoding><addtoresult>N</addtoresult>
    <file><name>${{OUTPUT_FILE}}</name><extention>json</extention><append>N</append><split>N</split><haspartno>N</haspartno><add_date>N</add_date><add_time>N</add_time><create_parent_folder>Y</create_parent_folder><DoNotOpenNewFileInit>N</DoNotOpenNewFileInit><servlet_output>N</servlet_output></file><fields>
{fields}
    </fields><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>1350</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def make_hash_dedup_ktr() -> str:
    document = header("REST content SHA-256 deduplication", "REST Client -> JSON Input -> Add a Checksum (SHA-256) -> SQLite lookup. New content is persisted and forwarded as JSON.", (
        ("PPORDERHEAD_ENDPOINT", "http://127.0.0.1:18761"),
        ("PPORDERHEAD_CLIENT", "501"),
        ("PPORDERHEAD_START", "2025-10-01"),
        ("STATE_DB", "target/pporderhead-content-state.sqlite"),
    ))
    document += sqlite_connection()
    document += request_steps() + require_http_200() + validate_head_array() + filter_head_array() + filter_empty_head() + json_input("response_json")
    document += checksum_step() + lookup_step() + filter_new_content() + persist_and_forward() + json_output()
    document += hops([
        ("Request trigger", "REST Client"),
        ("REST Client", "Require HTTP 200"),
        ("Require HTTP 200", "Validate head array"), ("Require HTTP 200", "Reject HTTP response"),
        ("Validate head array", "Check head is an array"),
        ("Check head is an array", "Reject invalid head"), ("Check head is an array", "Check empty head"),
        ("Check empty head", "Empty head"), ("Check empty head", "JSON Input"),
        ("JSON Input", "Add content SHA-256"), ("Add content SHA-256", "Look up processed content"),
        ("Look up processed content", "Is new content?"),
        ("Is new content?", "Persist and forward new content"), ("Is new content?", "Already processed"),
        ("Persist and forward new content", "JSON Output"),
    ])
    return document + footer()


if __name__ == "__main__":
    (HERE / "rest-content-hash-dedup.ktr").write_text(make_hash_dedup_ktr(), encoding="utf-8")
