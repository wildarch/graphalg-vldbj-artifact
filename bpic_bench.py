#!/usr/bin/env python3
"""Benchmark weakly connected components (WCC) on the BPIC'14 dataset across
AvantGraph, DuckDB, Umbra and Neo4j.

Loads the raw BPIC'14 CSVs (Detail Change.csv, Detail Incident.csv,
Detail Interaction.csv) into DuckDB, then loads the same graph into each
system, runs the WCC algorithm and the input-graph construction `reps` times
on each system, and writes the execution times to a CSV file with columns
`system`, `run`, `graph_construction_time` and `wcc_time`.

The AvantGraph and Umbra binaries are taken from docker-image tar.gz files
(like `snellius/avantgraph.tar.gz` and `snellius/umbra.tar.gz`), Neo4j is used
from an existing installation prefix (see util/).
"""

import argparse
from pathlib import Path

import duckdb

from util import avantgraph, bench, bpic, neo4j, umbra
from util.bench import now_millis

HERE = Path(__file__).resolve().parent


# ---------------------------------------------------------------------------
# DuckDB and Umbra WCC
# ---------------------------------------------------------------------------

# The relations below are directed, but WCC ignores edge direction. We add the
# reverse of every edge so that the WCC queries can follow edges forwards only.
GRAPH_VIEW = """
    CREATE VIEW graph AS
    WITH directed AS (
    SELECT c1.ci_sc AS source, c2.ci_sc AS target
    FROM CISC_TO_CHANGE c1, CISC_TO_CHANGE c2
    WHERE c1.changeId = c2.changeId
        AND c1.ci_sc <> c2.ci_sc

    UNION

    SELECT int.ci_sc AS source, inc.ci_sc AS target
    FROM
        CISC_TO_INTERACTION int,
        INTERACTION_TO_INCIDENT i2i,
        CISC_TO_INCIDENT inc
    WHERE int.interactionId = i2i.interactionId
        AND inc.incidentId = i2i.incidentId

    UNION

    SELECT cause.ci_sc AS source, inc.ci_sc AS target
    FROM CISC_CAUSES_INCIDENT cause, CISC_TO_INCIDENT inc
    WHERE cause.incidentId = inc.incidentId
    )
    SELECT source, target FROM directed
    UNION
    SELECT target AS source, source AS target FROM directed
"""


def wcc_duckdb(conn):
    """Run WCC on DuckDB and return the execution time in ms."""
    start_ms = now_millis()

    conn.execute("""
        CREATE TABLE wcc AS
        SELECT id, id as prev, id as curr
        FROM CI_SC
    """)

    while True:
        conn.execute("""
            CREATE TABLE wcc_next AS
            SELECT
                self.id,
                any_value(self.curr) AS prev,
                coalesce(MIN(neighbour.curr), any_value(self.curr)) AS curr
            FROM wcc self
            LEFT JOIN graph ON (self.id = graph.source)
            LEFT JOIN wcc neighbour ON (graph.target = neighbour.id
                                        AND neighbour.curr < self.curr)
            GROUP BY self.id
        """)
        conn.execute("DROP TABLE wcc")
        conn.execute("ALTER TABLE wcc_next RENAME TO wcc")

        (diff,) = conn.execute("""
            SELECT COUNT(*) FROM wcc WHERE curr != prev
        """).fetchall()[0]
        if diff == 0:
            break

    end_ms = now_millis()

    conn.execute("DROP TABLE IF EXISTS wcc")
    return end_ms - start_ms

def wcc_duckdb_using_key(conn):
    """Run WCC on DuckDB and return the execution time in ms."""
    start_ms = now_millis()

    wcc = conn.sql("""
        WITH RECURSIVE wcc(id, comp) USING KEY (id, min(comp)) AS (
            SELECT init.id, init.id AS comp FROM CI_SC AS init
            UNION
            SELECT
                graph.target AS id,
                self.comp AS comp
            FROM wcc self -- note: only the nodes that got an update in the previous iteration
            JOIN graph ON (self.id = graph.source)
        )
        TABLE wcc
    """).df()

    end_ms = now_millis()

    return end_ms - start_ms


def wcc_umbra(cur):
    """Run WCC on Umbra and return the execution time in ms."""
    start_ms = now_millis()

    cur.execute("""
        CREATE TABLE wcc0 AS
        SELECT id, id as prev, id as curr
        FROM CI_SC
    """)

    i = 0
    while True:
        cur.execute(f"""
            CREATE TABLE wcc{i+1} AS
            SELECT
                self.id,
                any_value(self.curr) AS prev,
                coalesce(MIN(neighbour.curr), any_value(self.curr)) AS curr
            FROM wcc{i} self
            LEFT JOIN graph ON (self.id = graph.source)
            LEFT JOIN wcc{i} neighbour ON (graph.target = neighbour.id
                                        AND neighbour.curr < self.curr)
            GROUP BY self.id;

            DROP TABLE wcc{i};
        """)
        i += 1

        cur.execute(f"""
            SELECT COUNT(*) FROM wcc{i} WHERE curr != prev
        """)
        (diff,) = cur.fetchone()
        if diff == 0:
            break

    end_ms = now_millis()

    cur.execute(f"DROP TABLE wcc{i}")
    return end_ms - start_ms


def wcc_umbra_using_key(cur):
    start_ms = now_millis()

    cur.execute("""
        CREATE TABLE wcc AS
        WITH RECURSIVE wcc(id, comp) USING KEY (id) AS (
            SELECT init.id, init.id AS comp FROM CI_SC AS init
            UNION ALL RECURRING
            SELECT
                neighbour.id,
                MIN(self.comp) AS comp
            FROM wcc self -- note: only the nodes that got an update in the previous iteration
            JOIN graph ON (self.id = graph.source)
            JOIN recurring neighbour ON (graph.target = neighbour.id
                                         AND self.comp < neighbour.comp)
            GROUP BY neighbour.id
        )
        TABLE wcc
    """)

    end_ms = now_millis()

    cur.execute(f"DROP TABLE wcc")
    return end_ms - start_ms


# ---------------------------------------------------------------------------
# Neo4j WCC
# ---------------------------------------------------------------------------

NEO4J_GRAPH = 'related_cisc'

NEO4J_PROJECTION = f"""
    CALL () {{
        MATCH (cisc1)-[:CISC_TO_CHANGE]->(change),
              (cisc2)-[:CISC_TO_CHANGE]->(change)
        WHERE cisc1 <> cisc2
        RETURN cisc1, cisc2

        UNION ALL
        MATCH (cisc1)-[:CISC_TO_INTERACTION]->()-[:INTERACTION_TO_INCIDENT]->()<-[:CISC_TO_INCIDENT]-(cisc2)
        RETURN cisc1, cisc2

        UNION ALL
        MATCH (cisc1)-[:CAUSES]->(:Incident)<-[:CISC_TO_INCIDENT]-(cisc2)
        RETURN cisc1, cisc2
    }}
    WITH gds.graph.project(
        '{NEO4J_GRAPH}',
        cisc1,
        cisc2,
        {{
            sourceNodeProperties: cisc1 {{ vertexId: id(cisc1) }},
            targetNodeProperties: cisc2 {{ vertexId: id(cisc2) }}
        }}) AS g
    RETURN g.graphName AS graph, g.nodeCount AS nodes, g.relationshipCount AS rels
"""


def wcc_neo4j(driver):
    """Run WCC on Neo4j and return the execution time in ms."""
    start_ms = now_millis()
    records, _, _ = driver.execute_query(f"""
        CALL graphalytics.pregel.wcc.write('{NEO4J_GRAPH}', {{
            maxIterations: 10000,
            initialLabelProperty: 'vertexId'
        }})
        YIELD ranIterations, didConverge
    """)
    end_ms = now_millis()
    if not records[0]['didConverge']:
        raise RuntimeError(f"Neo4j WCC did not converge after "
                           f"{records[0]['ranIterations']} iterations")
    return end_ms - start_ms


# ---------------------------------------------------------------------------
# Benchmarking
# ---------------------------------------------------------------------------

def run_bench_avantgraph(args, tmpdir, conn):
    commands = avantgraph.setup_avantgraph(tmpdir, args.avantgraph_tar)
    graph_dir = tmpdir / 'ag-graph'
    bpic.load_bpic_avantgraph(commands, conn, graph_dir, tmpdir)

    def wcc_avantgraph(ipr_name):
        ms, _ = avantgraph.run_query(commands, graph_dir,
                                     HERE / 'bpic' / ipr_name)
        return ms

    return bench.repeat(args.reps, lambda: (
        wcc_avantgraph('wcc_input.ipr'), wcc_avantgraph('wcc.ipr')))


def run_bench_umbra(args, tmpdir, conn, using_key):
    with umbra.umbra_session(tmpdir, args.umbra_tar) as umbra_conn:
        print("Loading Umbra graph...")
        umbra.copy_from_duckdb(conn, umbra_conn, tmpdir, {
            'CI_SC': 'id VARCHAR, ci VARCHAR, ciType VARCHAR, '
                     'ciSubType VARCHAR, sc VARCHAR',
            'CISC_CAUSES_INCIDENT': 'ci_sc VARCHAR, incidentId VARCHAR',
            'CISC_TO_CHANGE': 'ci_sc VARCHAR, changeId VARCHAR',
            'CISC_TO_INCIDENT': 'ci_sc VARCHAR, incidentId VARCHAR',
            'CISC_TO_INTERACTION': 'ci_sc VARCHAR, interactionId VARCHAR',
            'INTERACTION_TO_INCIDENT': 'interactionId VARCHAR, '
                                       'incidentId VARCHAR',
        })
        cur = umbra_conn.cursor()
        cur.execute(GRAPH_VIEW)

        if using_key:
            return bench.repeat(args.reps, lambda: (
                -1, wcc_umbra_using_key(cur)))
        return bench.repeat(args.reps, lambda: (
            bench.time_sql(cur, "SELECT COUNT(*) FROM graph"),
            wcc_umbra(cur)))


def run_bench_neo4j(args, tmpdir, conn):
    print("Exporting Neo4j CSVs...")
    nodes = {
        'CiSc': 'SELECT id AS "vertexId:ID(CiSc)" FROM CI_SC',
        'Change': 'SELECT DISTINCT "Change ID" AS "vertexId:ID(Change)" '
                  'FROM change',
        'Interaction': 'SELECT DISTINCT "Interaction ID" '
                       'AS "vertexId:ID(Interaction)" FROM interaction',
        'Incident': 'SELECT DISTINCT "Incident ID" AS "vertexId:ID(Incident)" '
                    'FROM incident',
    }
    rels = {
        'CISC_TO_CHANGE': """
            SELECT ci_sc AS ":START_ID(CiSc)", changeId AS ":END_ID(Change)"
            FROM CISC_TO_CHANGE""",
        'CISC_TO_INTERACTION': """
            SELECT ci_sc AS ":START_ID(CiSc)",
                   interactionId AS ":END_ID(Interaction)"
            FROM CISC_TO_INTERACTION""",
        'INTERACTION_TO_INCIDENT': """
            SELECT interactionId AS ":START_ID(Interaction)",
                   incidentId AS ":END_ID(Incident)"
            FROM INTERACTION_TO_INCIDENT""",
        'CISC_TO_INCIDENT': """
            SELECT ci_sc AS ":START_ID(CiSc)", incidentId AS ":END_ID(Incident)"
            FROM CISC_TO_INCIDENT""",
        'CAUSES': """
            SELECT ci_sc AS ":START_ID(CiSc)", incidentId AS ":END_ID(Incident)"
            FROM CISC_CAUSES_INCIDENT""",
    }
    csvs = {}
    for name, sql in {**nodes, **rels}.items():
        csvs[name] = tmpdir / f'bpic14_{name.lower()}.csv'
        neo4j.export_csv(conn, sql, csvs[name])

    with neo4j.neo4j_session(args.neo4j_prefix, tmpdir,
                             nodes={l: csvs[l] for l in nodes},
                             rels={r: csvs[r] for r in rels}) as driver:
        neo4j.time_projection(driver, NEO4J_GRAPH, NEO4J_PROJECTION)
        return bench.repeat(args.reps, lambda: (
            neo4j.time_projection(driver, NEO4J_GRAPH, NEO4J_PROJECTION),
            wcc_neo4j(driver)))


def main():
    parser = argparse.ArgumentParser(
        description="Benchmark WCC on the BPIC'14 dataset across AvantGraph, "
                    "DuckDB, Umbra and Neo4j")
    parser.add_argument('--data-dir', type=Path, default=HERE / 'bpic' / 'data',
                        help='directory containing the extracted BPIC\'14 CSVs '
                             '(Detail Change.csv, Detail Incident.csv, '
                             'Detail Interaction.csv)')
    bench.add_common_args(parser, output='bpic14_wcc_results.csv',
                          systems='avantgraph,duckdb,umbra,neo4j')
    args = parser.parse_args()
    bpic.check_bpic_files(args.data_dir)

    with bench.working_dir(args) as tmpdir, \
            duckdb.connect(str(tmpdir / 'bpic14.duckdb')) as conn:
        # Load the raw CSVs into DuckDB once; each system prepares its own
        # inputs from this shared database.
        print("Loading raw BPIC'14 CSVs into DuckDB...")
        bpic.load_bpic_duckdb(conn, args.data_dir)
        conn.execute(GRAPH_VIEW)

        bench.run_systems(args, {
            'duckdb': lambda: bench.repeat(args.reps, lambda: (
                bench.time_sql(conn, "SELECT COUNT(*) FROM graph"),
                wcc_duckdb(conn))),
            'duckdb_using_key': lambda: bench.repeat(args.reps, lambda: (
                -1, wcc_duckdb_using_key(conn))),
            'avantgraph': lambda: run_bench_avantgraph(args, tmpdir, conn),
            'umbra': lambda: run_bench_umbra(
                args, tmpdir, conn, using_key=False),
            'umbra_using_key': lambda: run_bench_umbra(
                args, tmpdir, conn, using_key=True),
            'neo4j': lambda: run_bench_neo4j(args, tmpdir, conn),
        }, header=['run', 'graph_construction_time', 'wcc_time'])


if __name__ == '__main__':
    main()
