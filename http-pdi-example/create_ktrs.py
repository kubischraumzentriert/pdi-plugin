#!/usr/bin/env python3
"""Generate the versioned KTR examples from their shared step definitions."""

from __future__ import annotations

import html
import argparse
from pathlib import Path


HERE = Path(__file__).resolve().parent


def esc(text: str) -> str:
    return html.escape(text, quote=False)


def field(name: str, kind: str = "String", length: str = "-1", precision: str = "-1") -> str:
    return f"""      <field><name>{esc(name)}</name><type>{kind}</type><format/><currency/><decimal/><group/><length>{length}</length><precision>{precision}</precision><set_empty_string>N</set_empty_string></field>"""


def datagrid(name: str, fields: list[str], values: list[str], x: int = 100) -> str:
    field_xml = "\n".join(fields)
    values_xml = "".join(f"<item>{esc(value)}</item>" for value in values)
    return f"""  <step>
    <name>{esc(name)}</name><type>DataGrid</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies>
    <partitioning><method>none</method><schema_name/></partitioning><fields>
{field_xml}
    </fields><data><line>{values_xml}</line></data>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>{x}</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def json_input(source_field: str) -> str:
    specs = [
        ("aufnr", "$.head[*].aufnr", "String", "40", "-1"),
        ("gstrp", "$.head[*].gstrp", "String", "40", "-1"),
        ("pgmng", "$.head[*].pgmng", "Number", "20", "3"),
        ("wemng", "$.head[*].wemng", "Number", "20", "3"),
        ("pamng", "$.head[*].pamng", "Number", "20", "3"),
        ("optional_note", "$.head[*].optional_note", "String", "200", "-1"),
    ]
    field_xml = "\n".join(
        f"""      <field><name>{name}</name><path>{path}</path><type>{kind}</type><format/><currency/><decimal>.</decimal><group/><length>{length}</length><precision>{precision}</precision><trim_type>none</trim_type><repeat>N</repeat></field>"""
        for name, path, kind, length, precision in specs
    )
    return f"""  <step>
    <name>JSON Input</name><type>JsonInput</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies>
    <partitioning><method>none</method><schema_name/></partitioning><include>N</include><include_field/><rownum>N</rownum><addresultfile>N</addresultfile><readurl>N</readurl><removeSourceField>N</removeSourceField><IsIgnoreEmptyFile>N</IsIgnoreEmptyFile><doNotFailIfNoFile>N</doNotFailIfNoFile><ignoreMissingPath>N</ignoreMissingPath><defaultPathLeafToNull>Y</defaultPathLeafToNull><includeNulls>Y</includeNulls><rownum_field/>
    <file><name/><filemask/><exclude_filemask/><file_required>N</file_required><include_subfolders>N</include_subfolders></file><fields>
{field_xml}
    </fields><limit>0</limit><IsInFields>Y</IsInFields><IsAFile>N</IsAFile><valueField>{esc(source_field)}</valueField><shortFileFieldName/><pathFieldName/><hiddenFieldName/><lastModificationTimeFieldName/><uriNameFieldName/><rootUriNameFieldName/><extensionFieldName/><sizeFieldName/>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>400</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def validate_head_array() -> str:
    return """  <step>
    <name>Validate head array</name><type>JsonInput</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <include>N</include><include_field/><rownum>N</rownum><addresultfile>N</addresultfile><readurl>N</readurl><removeSourceField>N</removeSourceField><IsIgnoreEmptyFile>N</IsIgnoreEmptyFile><doNotFailIfNoFile>N</doNotFailIfNoFile><ignoreMissingPath>N</ignoreMissingPath><defaultPathLeafToNull>N</defaultPathLeafToNull><includeNulls>Y</includeNulls><rownum_field/><file><name/><filemask/><exclude_filemask/><file_required>N</file_required><include_subfolders>N</include_subfolders></file>
    <fields><field><name>head_json</name><path>$.head</path><type>String</type><format/><currency/><decimal/><group/><length>4000</length><precision>-1</precision><trim_type>none</trim_type><repeat>N</repeat></field></fields><limit>1</limit><IsInFields>Y</IsInFields><IsAFile>N</IsAFile><valueField>response_json</valueField><shortFileFieldName/><pathFieldName/><hiddenFieldName/><lastModificationTimeFieldName/><uriNameFieldName/><rootUriNameFieldName/><extensionFieldName/><sizeFieldName/>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>260</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def filter_head_array() -> str:
    return """  <step>
    <name>Check head is an array</name><type>FilterRows</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <send_true_to>Check empty head</send_true_to><send_false_to>Reject invalid head</send_false_to><compare><condition><negated>N</negated><leftvalue>head_json</leftvalue><function>STARTS WITH</function><rightvalue/><value><name>constant</name><type>String</type><text>[</text><length>-1</length><precision>-1</precision><isnull>N</isnull><mask/></value></condition></compare>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>420</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>
  <step><name>Reject invalid head</name><type>Abort</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning><row_threshold>0</row_threshold><message>Response field head must be a JSON array.</message><always_log_rows>Y</always_log_rows><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>420</xloc><yloc>270</yloc><draw>Y</draw></GUI></step>"""


def filter_empty_head() -> str:
    return """  <step><name>Check empty head</name><type>FilterRows</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <send_true_to>Empty head</send_true_to><send_false_to>JSON Input</send_false_to><compare><condition><negated>N</negated><leftvalue>head_json</leftvalue><function>=</function><rightvalue/><value><name>constant</name><type>String</type><text>[]</text><length>-1</length><precision>-1</precision><isnull>N</isnull><mask/></value></condition></compare>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>530</xloc><yloc>170</yloc><draw>Y</draw></GUI></step>
  <step><name>Empty head</name><type>Dummy</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>530</xloc><yloc>270</yloc><draw>Y</draw></GUI></step>"""


def require_http_200() -> str:
    return """  <step><name>Require HTTP 200</name><type>FilterRows</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <send_true_to>Validate head array</send_true_to><send_false_to>Reject HTTP response</send_false_to><compare><condition><negated>N</negated><leftvalue>http_status</leftvalue><function>=</function><rightvalue/><value><name>constant</name><type>Integer</type><text>200</text><length>-1</length><precision>0</precision><isnull>N</isnull><mask/></value></condition></compare>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>220</xloc><yloc>170</yloc><draw>Y</draw></GUI></step>
  <step><name>Reject HTTP response</name><type>Abort</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning><row_threshold>0</row_threshold><message>REST Client did not return HTTP 200. Inspect http_status and response_headers.</message><always_log_rows>Y</always_log_rows><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>220</xloc><yloc>270</yloc><draw>Y</draw></GUI></step>"""


def json_output() -> str:
    names = ("response_json", "aufnr", "gstrp", "pgmng", "wemng", "pamng", "optional_note")
    fields = "\n".join(f"      <field><name>{name}</name><element>{name}</element></field>" for name in names)
    return f"""  <step>
    <name>JSON Output</name><type>JsonOutput</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <outputValue>output_json</outputValue><jsonBloc>head</jsonBloc><nrRowsInBloc>500</nrRowsInBloc><operation_type>writetofile</operation_type><compatibility_mode>N</compatibility_mode><encoding>UTF-8</encoding><addtoresult>N</addtoresult>
    <file><name>${{OUTPUT_FILE}}</name><extention>json</extention><append>N</append><split>N</split><haspartno>N</haspartno><add_date>N</add_date><add_time>N</add_time><create_parent_folder>Y</create_parent_folder><DoNotOpenNewFileInit>N</DoNotOpenNewFileInit><servlet_output>N</servlet_output></file><fields>
{fields}
    </fields><cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>650</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""


def header(name: str, description: str, parameters: tuple[tuple[str, str], ...] = ()) -> str:
    parameters = (("OUTPUT_FILE", "target/order-headers"),) + parameters
    parameter_xml = "".join(
        f"<parameter><name>{esc(param)}</name><default_value>{esc(default)}</default_value><description/></parameter>"
        for param, default in parameters
    )
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<transformation>
  <info><name>{esc(name)}</name><description>{esc(description)}</description><extended_description/><trans_version/><trans_type>Normal</trans_type><directory>/</directory>
    <parameters>{parameter_xml}</parameters>
    <log><read/><write/><input/><output/><update/><connection/><table/><field/><log/></log><maxdate><connection/><table/><field/><offset>0.0</offset><diff>0.0</diff></maxdate>
    <size_rowset>10000</size_rowset><sleep_time_empty>50</sleep_time_empty><feedback_shown>Y</feedback_shown><use_batchid>Y</use_batchid>
    <created_user>HTTP example</created_user><created_date>2026/12/09 00:00:00.000</created_date><modified_user>HTTP example</modified_user><modified_date>2026/12/09 00:00:00.000</modified_date>
  </info>"""


def hops(pairs: list[tuple[str, str]]) -> str:
    return "  <order>" + "".join(f"<hop><from>{esc(a)}</from><to>{esc(b)}</to><enabled>Y</enabled></hop>" for a, b in pairs) + "</order>"


def footer() -> str:
    return "  <step_error_handling/><slave-step-copy-partition-distribution/><slave_transformation>N</slave_transformation><attributes/></transformation>\n"


def make_rest_ktr() -> str:
    trigger = datagrid("Request trigger", [field("request_once", length="8")], ["once"])
    rest = """  <step>
    <name>REST Client</name><type>Rest</type><description/><distribute>Y</distribute><custom_distribution/><copies>1</copies><partitioning><method>none</method><schema_name/></partitioning>
    <applicationType>application/json</applicationType><method>POST</method><url>${PPORDERHEAD_ENDPOINT}/ddk/solunio?method=READ_PPORDERHEAD&amp;SAP-CLIENT=${PPORDERHEAD_CLIENT}&amp;IV_GSTRP=${PPORDERHEAD_START}</url><urlInField>N</urlInField><dynamicMethod>N</dynamicMethod><methodFieldName/><urlField/><bodyField/>
    <httpLogin>${PPORDERHEAD_USER}</httpLogin><httpPassword>${PPORDERHEAD_PASSWORD}</httpPassword><proxyHost/><proxyPort/><preemptive>N</preemptive><trustStoreFile/><trustStorePassword/>
    <headers><header><field>accept_header</field><name>Accept</name></header></headers><parameters/><matrixParameters/><result><name>response_json</name><code>http_status</code><response_time>response_time_ms</response_time><response_header>response_headers</response_header></result>
    <cluster_schema/><remotesteps><input/><output/></remotesteps><GUI><xloc>300</xloc><yloc>170</yloc><draw>Y</draw></GUI>
  </step>"""
    # DataGrid's trigger field is not a request body. REST Client has an empty
    # bodyField and receives Accept as a constant incoming field header.
    # Add a literal header field to the single trigger row.
    trigger = datagrid("Request trigger", [field("request_once", length="8"), field("accept_header", length="64")], ["once", "application/json"])
    document = header("REST Client to JSON Input", "POST local PPORDERHEAD simulator, keep the full response_json field, then expand head into rows.", (
        ("PPORDERHEAD_ENDPOINT", "http://127.0.0.1:18761"),
        ("PPORDERHEAD_CLIENT", "501"),
        ("PPORDERHEAD_START", "2025-10-01"),
    ))
    document += trigger + rest + require_http_200() + validate_head_array() + filter_head_array() + filter_empty_head() + json_input("response_json") + json_output()
    document += hops([("Request trigger", "REST Client"), ("REST Client", "Require HTTP 200"), ("Require HTTP 200", "Validate head array"), ("Require HTTP 200", "Reject HTTP response"), ("Validate head array", "Check head is an array"), ("Check head is an array", "Reject invalid head"), ("Check head is an array", "Check empty head"), ("Check empty head", "Empty head"), ("Check empty head", "JSON Input"), ("JSON Input", "JSON Output")])
    return document + footer()


def make_json_fixture_ktr(scenario: str = "valid") -> str:
    source = (HERE / "fixtures" / f"{scenario}.json").read_text(encoding="utf-8")
    grid = datagrid("Synthetic response_json", [field("response_json", length="2000")], [source])
    document = header("JSON Input Response Fixture", "Validates full-response parsing and one-row-per-head extraction with PDI JSON Input.")
    document += grid + validate_head_array() + filter_head_array() + filter_empty_head() + json_input("response_json") + json_output()
    document += hops([("Synthetic response_json", "Validate head array"), ("Validate head array", "Check head is an array"), ("Check head is an array", "Reject invalid head"), ("Check head is an array", "Check empty head"), ("Check empty head", "Empty head"), ("Check empty head", "JSON Input"), ("JSON Input", "JSON Output")])
    return document + footer()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--scenario", choices=("valid", "empty-head", "invalid-json", "missing-head", "wrong-head"), default="valid")
    args = parser.parse_args()
    (HERE / "rest-client-to-json-input.ktr").write_text(make_rest_ktr(), encoding="utf-8")
    (HERE / "json-input-fixture.ktr").write_text(make_json_fixture_ktr(args.scenario), encoding="utf-8")
