"""Loading the BPIC'14 dataset, shared by bpic_bench.py and
ablation_bench.py."""

from util import avantgraph

BPIC_FILES = ['Detail Change.csv', 'Detail Incident.csv',
              'Detail Interaction.csv']


def check_bpic_files(data_dir):
    """Exit if any of the BPIC'14 CSVs is missing from data_dir."""
    for f in BPIC_FILES:
        if not (data_dir / f).exists():
            print(f"Missing BPIC'14 dataset file: {data_dir / f}")
            raise SystemExit(1)


def load_bpic_duckdb(conn, data_dir):
    """Load the raw BPIC'14 CSVs into DuckDB, and derive the CI_SC vertices
    and the relationship tables from them."""
    conn.execute(f"""
        CREATE OR REPLACE TABLE change AS
        SELECT *
        FROM read_csv('{data_dir}/Detail Change.csv');

        CREATE OR REPLACE TABLE incident AS
        SELECT *
        FROM read_csv('{data_dir}/Detail Incident.csv',
                      types={{'Urgency': 'VARCHAR'}});

        CREATE OR REPLACE TABLE interaction AS
        SELECT *
        FROM read_csv('{data_dir}/Detail Interaction.csv',
                      types={{'Urgency': 'VARCHAR'}});
    """)

    # Create CI_SC nodes
    conn.execute("""
        CREATE OR REPLACE TABLE CI_SC AS
        SELECT DISTINCT ci || '_' || sc AS id, ci, ciType, ciSubType, sc FROM (
            SELECT
                "CI Name (aff)" AS ci,
                "CI Type (aff)" AS ciType,
                "CI Subtype (aff)" AS ciSubType,
                "Service Component WBS (aff)" AS sc
            FROM change

            UNION ALL
            SELECT
                "CI Name (aff)" AS ci,
                "CI Type (aff)" AS ciType,
                "CI Subtype (aff)" AS ciSubType,
                "Service Component WBS (aff)" AS sc
            FROM incident
            WHERE ciType IS NOT NULL

            UNION ALL
            SELECT
                "CI Name (aff)" AS ci,
                "CI Type (aff)" AS ciType,
                "CI Subtype (aff)" AS ciSubType,
                "Service Comp WBS (aff)" AS sc
            FROM interaction

            UNION ALL
            SELECT
                "CI Name (CBy)" AS ci,
                "CI Type (CBy)" AS ciType,
                "CI Subtype (CBy)" AS ciSubType,
                "ServiceComp WBS (CBy)" AS sc
            FROM incident
            WHERE ciType IS NOT NULL
        )
        WHERE ci <> '#N/B' AND sc <> '#N/B';
    """)

    # Create relationships
    conn.execute("""
        CREATE OR REPLACE TABLE CISC_TO_CHANGE AS
        SELECT
            "CI Name (aff)" || '_' || "Service Component WBS (aff)" AS ci_sc,
            "Change ID" AS changeId
        FROM change;

        CREATE OR REPLACE TABLE CISC_TO_INTERACTION AS
        SELECT
            "CI Name (aff)" || '_' || "Service Comp WBS (aff)" AS ci_sc,
            "Interaction ID" AS interactionId
        FROM interaction
        WHERE "CI Name (aff)" <> '#N/B';

        CREATE OR REPLACE TABLE INTERACTION_TO_INCIDENT AS
        SELECT
            "Interaction ID" AS interactionId,
            "Incident ID" AS incidentId
        FROM interaction, incident
        WHERE interaction."Related Incident" = incident."Incident ID";

        CREATE OR REPLACE TABLE CISC_TO_INCIDENT AS
        SELECT
            "CI Name (aff)" || '_' || "Service Component WBS (aff)" AS ci_sc,
            "Incident ID" AS incidentId
        FROM incident
        WHERE "CI Name (aff)" IS NOT NULL;

        CREATE OR REPLACE TABLE CISC_CAUSES_INCIDENT AS
        SELECT
            "CI Name (CBy)" || '_' || "ServiceComp WBS (CBy)" AS ci_sc,
            "Incident ID" AS incidentId
        FROM incident
        WHERE "CI Name (CBy)" IS NOT NULL
        AND "CI Name (CBy)" <> '#N/B'
        AND "ServiceComp WBS (CBy)" <> '#N/B';
    """)


def load_bpic_avantgraph(commands, conn, graph_dir, tmpdir):
    """Load the BPIC'14 graph from DuckDB (see load_bpic_duckdb) into
    AvantGraph."""
    print("Loading BPIC'14 dataset into AvantGraph...")
    avantgraph.create_graph(commands, graph_dir)
    for label in ['CiSc', 'Change', 'Interaction', 'Incident']:
        avantgraph.create_vertex_table(commands, graph_dir, label)
    for label, src, trg in [
        ('CISC_TO_CHANGE', 'CiSc', 'Change'),
        ('CISC_TO_INTERACTION', 'CiSc', 'Interaction'),
        ('INTERACTION_TO_INCIDENT', 'Interaction', 'Incident'),
        ('CISC_TO_INCIDENT', 'CiSc', 'Incident'),
        ('CAUSES', 'CiSc', 'Incident'),
    ]:
        avantgraph.create_edge_table(commands, graph_dir, label, src, trg)

    avantgraph.load_json(commands, conn, graph_dir, """
        SELECT 'node' AS type, id, ['CiSc'] AS labels
        FROM CI_SC

        UNION ALL
        SELECT 'node' AS type, "Change ID" AS id, ['Change'] AS labels
        FROM change

        UNION ALL
        SELECT 'node' AS type, "Interaction ID" AS id, ['Interaction'] AS labels
        FROM interaction

        UNION ALL
        SELECT 'node' AS type, "Incident ID" AS id, ['Incident'] AS labels
        FROM incident
        WHERE "Incident ID" IS NOT NULL
    """, tmpdir / 'bpic14_nodes.json')

    avantgraph.load_json(commands, conn, graph_dir, """
        SELECT 'relationship' AS type, 'CISC_TO_CHANGE' AS label,
            struct_pack(id := ci_sc, labels := ['CiSc']) AS start,
            struct_pack(id := changeId, labels := ['Change']) AS end
        FROM CISC_TO_CHANGE

        UNION ALL
        SELECT 'relationship' AS type, 'CISC_TO_INTERACTION' AS label,
            struct_pack(id := ci_sc, labels := ['CiSc']) AS start,
            struct_pack(id := interactionId, labels := ['Interaction']) AS end
        FROM CISC_TO_INTERACTION

        UNION ALL
        SELECT 'relationship' AS type, 'INTERACTION_TO_INCIDENT' AS label,
            struct_pack(id := interactionId, labels := ['Interaction']) AS start,
            struct_pack(id := incidentId, labels := ['Incident']) AS end
        FROM INTERACTION_TO_INCIDENT

        UNION ALL
        SELECT 'relationship' AS type, 'CISC_TO_INCIDENT' AS label,
            struct_pack(id := ci_sc, labels := ['CiSc']) AS start,
            struct_pack(id := incidentId, labels := ['Incident']) AS end
        FROM CISC_TO_INCIDENT

        UNION ALL
        SELECT 'relationship' AS type, 'CAUSES' AS label,
            struct_pack(id := ci_sc, labels := ['CiSc']) AS start,
            struct_pack(id := incidentId, labels := ['Incident']) AS end
        FROM CISC_CAUSES_INCIDENT
    """, tmpdir / 'bpic14_edges.json')
