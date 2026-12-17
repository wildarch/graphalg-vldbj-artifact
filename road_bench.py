#!/usr/bin/env python3
"""Benchmark single-source shortest paths (SSSP) on the GAP-road graph across
AvantGraph, DuckDB, Umbra and Neo4j.

The raw GAP-road dataset (GAP-road.mtx) is assumed to be already downloaded and
extracted. It is loaded into DuckDB once (including the enrichment with 1%
extra 'bike' edges that must be ignored by the SSSP algorithm), and each system
then loads the same graph from that shared DuckDB database.

For each system the benchmark measures:
  * the input-graph construction time (building the car-roads graph; only
    recorded for Neo4j, -1 for other systems), and
  * the SSSP execution time, summed over the 64 source vertices from
    GAP-road_sources.mtx, repeated `reps` times.

The AvantGraph and Umbra binaries are taken from docker-image tar.gz files
(`snellius/avantgraph.tar.gz` and `snellius/umbra.tar.gz`), Neo4j is used from
an existing installation prefix (see util/).
"""

import argparse
from pathlib import Path

import duckdb

from util import avantgraph, bench, neo4j, umbra
from util.bench import now_millis

HERE = Path(__file__).resolve().parent


# ---------------------------------------------------------------------------
# Data loading into DuckDB
# ---------------------------------------------------------------------------

def load_duckdb(conn, mtx_path):
    """Load the GAP-road matrix into DuckDB.

    The edges get road_type 'car'; 1% of them are duplicated with road_type
    'bike' and must be ignored by the SSSP algorithm.
    """
    conn.execute(f"""
        CREATE OR REPLACE TABLE edges AS
        SELECT src, trg, dist, 'car' AS road_type
        FROM read_csv('{mtx_path}',
            skip=120,
            header = false,
            delim=' ',
            columns={{
                'src': 'INT64',
                'trg': 'INT64',
                'dist': 'DOUBLE PRECISION'}});

        CREATE OR REPLACE TABLE vertices AS
        SELECT DISTINCT src AS id
        FROM edges
        UNION
        SELECT DISTINCT trg AS id
        FROM edges;
    """)

    conn.execute("""
        INSERT INTO edges
        SELECT src, trg, dist, 'bike' AS road_type
        FROM edges
        WHERE rowid % 100 == 0; -- One in every 100 rows (1%)
    """)


def read_starts(sources_path):
    """Read the source vertices from the GAP-road_sources.mtx file.

    The file is a MatrixMarket array with a 2-line header followed by the
    number of rows/columns, then one source vertex per line. Values may be
    given in scientific notation (e.g. 6.6487e6).
    """
    starts = []
    with open(sources_path) as f:
        lines = [l for l in f if not l.startswith('%')]
    # First remaining line is the "64 1" dimension header.
    for line in lines[1:]:
        line = line.strip()
        if not line:
            continue
        starts.append(int(float(line)))
    return starts


# ---------------------------------------------------------------------------
# AvantGraph
# ---------------------------------------------------------------------------

def load_avantgraph(commands, conn, graph_dir, tmpdir):
    """Load the road graph into AvantGraph."""
    avantgraph.create_graph(commands, graph_dir)
    avantgraph.create_vertex_table(commands, graph_dir, 'Location')
    avantgraph.create_edge_table(
        commands, graph_dir, 'ROAD', 'Location', 'Location',
        props=['dist=F64', 'road_type=CHAR_STRING'])

    avantgraph.load_json(commands, conn, graph_dir, """
        SELECT 'node' AS type, CAST(id AS TEXT) AS id, ['Location'] AS labels
        FROM vertices
    """, tmpdir / 'road_nodes.json')
    avantgraph.load_csr(commands, conn, graph_dir, 'ROAD', """
        SELECT src, trg, dist, road_type
        FROM edges
    """, tmpdir / 'road_edges.txt')


def sssp_avantgraph(commands, graph_dir, start):
    """Run the SSSP AvantGraph query for one source vertex."""
    ms, _ = avantgraph.run_query(commands, graph_dir, HERE / 'road' / 'sssp.ipr',
                                 replace={'4795721': str(start)})
    return ms


# ---------------------------------------------------------------------------
# DuckDB SSSP
# ---------------------------------------------------------------------------

GRAPH_VIEW = """
    CREATE VIEW graph AS
    SELECT src, trg, dist
    FROM edges
    WHERE road_type = 'car'
"""


def sssp_duckdb(conn, start):
    """Run SSSP on DuckDB for one source vertex and return the time in ms."""
    start_ms = now_millis()

    conn.execute(f"""
        CREATE TABLE d AS SELECT {start} as id, CAST(0 AS DOUBLE) AS dist
    """)

    while True:
        conn.execute("""
            CREATE TABLE d2 AS
            SELECT id, min(dist) AS dist
            FROM (
                SELECT graph.trg AS id, d.dist + graph.dist AS dist
                FROM d
                JOIN graph ON d.id = graph.src

                UNION ALL

                SELECT id, dist
                FROM d
            )
            GROUP BY id
        """)

        (diff,) = conn.execute("""
            SELECT count(id) AS numChanged FROM (
                (
                    SELECT id, dist FROM d
                    EXCEPT
                    SELECT id, dist FROM d2
                )
                UNION ALL
                (
                    SELECT id, dist FROM d2
                    EXCEPT
                    SELECT id, dist FROM d
                )
            )
        """).fetchall()[0]

        conn.execute("DROP TABLE d")
        conn.execute("ALTER TABLE d2 RENAME TO d")

        if diff == 0:
            break

    conn.execute("DROP TABLE d")
    end_ms = now_millis()
    return end_ms - start_ms

def sssp_duckdb_using_key(conn, start):
    """Run SSSP on DuckDB for one source vertex and return the time in ms."""
    start_ms = now_millis()

    d = conn.sql("""
        WITH RECURSIVE d(id, dist) USING KEY (id, min(dist)) AS (
            VALUES (CAST($start AS INT64), CAST(0 AS DOUBLE PRECISION))
            UNION (
                SELECT
                    edge.trg AS id,
                    source.dist + edge.dist AS dist
                FROM d source -- note: only vertices updated in last iter
                JOIN graph edge ON (source.id = edge.src)
            )
        )
        TABLE d
    """, params={"start": start}).df()

    end_ms = now_millis()
    return end_ms - start_ms


# ---------------------------------------------------------------------------
# Umbra SSSP
# ---------------------------------------------------------------------------

def sssp_umbra(cur, start):
    """Run SSSP on Umbra for one source vertex and return the time in ms."""
    start_ms = now_millis()

    cur.execute(f"""
        CREATE TABLE d_0 AS
        SELECT CAST({start} AS BIGINT) as id, CAST(0 AS DOUBLE PRECISION) AS dist
    """)

    i = 0
    while True:
        dcur = f"d_{i}"
        dnex = f"d_{i+1}"
        cur.execute(f"""
            CREATE TABLE {dnex} AS
            SELECT id, min(dist) AS dist
            FROM (
                SELECT graph.trg AS id, {dcur}.dist + graph.dist AS dist
                FROM {dcur}
                JOIN graph ON {dcur}.id = graph.src

                UNION ALL

                SELECT id, dist
                FROM {dcur}
            )
            GROUP BY id
        """)

        cur.execute(f"""
            SELECT count(id) AS numChanged FROM (
                (
                    SELECT id, dist FROM {dcur}
                    EXCEPT
                    SELECT id, dist FROM {dnex}
                )
                UNION ALL
                (
                    SELECT id, dist FROM {dnex}
                    EXCEPT
                    SELECT id, dist FROM {dcur}
                )
            )
        """)
        (diff,) = cur.fetchone()

        cur.execute(f"DROP TABLE {dcur}")
        i += 1

        if diff == 0:
            break

    end_ms = now_millis()

    cur.execute(f"DROP TABLE {dnex}")
    return end_ms - start_ms

def sssp_umbra_using_key(cur, start):
    """Run SSSP on Umbra for one source vertex and return the time in ms."""
    start_ms = now_millis()

    cur.execute(f"""
        CREATE TABLE d AS
        WITH RECURSIVE d(id, dist) USING KEY (id) AS (
            VALUES (CAST({start} AS BIGINT), CAST(0 AS DOUBLE PRECISION))
            UNION ALL RECURRING (
                SELECT
                    edge.trg AS id,
                    MIN(source.dist + edge.dist) AS dist
                FROM d source -- note: only vertices updated in last iter
                JOIN graph edge ON (source.id = edge.src)
                LEFT OUTER JOIN recurring target ON (target.id = edge.trg)
                WHERE target.id IS NULL
                OR source.dist + edge.dist < target.dist
                GROUP BY edge.trg
            )
        )
        TABLE d
    """)

    end_ms = now_millis()

    cur.execute(f"DROP TABLE d")
    return end_ms - start_ms


# ---------------------------------------------------------------------------
# Neo4j SSSP
# ---------------------------------------------------------------------------

NEO4J_GRAPH = 'car_roads'

NEO4J_PROJECTION = f"""
    MATCH (a)-[r:ROAD]->(b)
    WHERE r.road_type = 'car'
    WITH gds.graph.project(
        '{NEO4J_GRAPH}',
        a,
        b,
        {{ relationshipProperties: r {{ .dist }} }}) AS g
    RETURN g.graphName AS graph, g.nodeCount AS nodes, g.relationshipCount AS rels
"""


def sssp_neo4j(driver, start):
    """Run SSSP on Neo4j for one source vertex and return the time in ms."""
    start_ms = now_millis()
    records, _, _ = driver.execute_query(f"""
        CALL graphalytics.pregel.sssp.write('{NEO4J_GRAPH}', {{
            maxIterations:10000,
            startNode: {start}
        }})
        YIELD ranIterations, didConverge
    """)
    end_ms = now_millis()
    if not records[0]['didConverge']:
        raise RuntimeError(f"Neo4j SSSP did not converge after "
                           f"{records[0]['ranIterations']} iterations")
    return end_ms - start_ms


# ---------------------------------------------------------------------------
# Benchmarking
# ---------------------------------------------------------------------------

def run_bench_duckdb(args, conn, starts, sssp):
    return bench.repeat(args.reps, lambda: (
        -1, sum(sssp(conn, s) for s in starts)))


def run_bench_avantgraph(args, tmpdir, conn, starts):
    commands = avantgraph.setup_avantgraph(tmpdir, args.avantgraph_tar)
    graph_dir = tmpdir / 'ag-graph'
    print("Loading dataset into AvantGraph...")
    load_avantgraph(commands, conn, graph_dir, tmpdir)

    return bench.repeat(args.reps, lambda: (
        -1, sum(sssp_avantgraph(commands, graph_dir, s) for s in starts)))


def run_bench_umbra(args, tmpdir, conn, starts, sssp):
    with umbra.umbra_session(tmpdir, args.umbra_tar) as umbra_conn:
        print("Loading Umbra graph...")
        umbra.copy_from_duckdb(conn, umbra_conn, tmpdir, {
            'edges': 'src BIGINT, trg BIGINT, dist DOUBLE PRECISION, '
                     'road_type VARCHAR',
            'vertices': 'id BIGINT',
        })
        cur = umbra_conn.cursor()
        cur.execute(GRAPH_VIEW)

        return bench.repeat(args.reps, lambda: (
            -1, sum(sssp(cur, s) for s in starts)))


def run_bench_neo4j(args, tmpdir, conn, starts):
    print("Exporting Neo4j CSVs...")
    nodes_csv = tmpdir / 'road_nodes.csv'
    edges_csv = tmpdir / 'road_edges.csv'
    neo4j.export_csv(conn, """
        SELECT id AS "vertexId:ID(Location)"
        FROM vertices
    """, nodes_csv)
    neo4j.export_csv(conn, """
        SELECT
            src AS ":START_ID(Location)",
            trg AS ":END_ID(Location)",
            dist AS "dist:double",
            road_type
        FROM edges
    """, edges_csv)

    with neo4j.neo4j_session(args.neo4j_prefix, tmpdir,
                             nodes={'Location': nodes_csv},
                             rels={'ROAD': edges_csv}) as driver:
        neo4j.time_projection(driver, NEO4J_GRAPH, NEO4J_PROJECTION)
        return bench.repeat(args.reps, lambda: (
            neo4j.time_projection(driver, NEO4J_GRAPH, NEO4J_PROJECTION),
            sum(sssp_neo4j(driver, s) for s in starts)))


def main():
    parser = argparse.ArgumentParser(
        description="Benchmark SSSP on the GAP-road graph across AvantGraph, "
                    "DuckDB, Umbra and Neo4j")
    parser.add_argument('--mtx', type=Path,
                        default=HERE / 'road' / 'GAP-road' / 'GAP-road.mtx',
                        help='path to the extracted GAP-road.mtx file')
    parser.add_argument('--sources', type=Path,
                        default=HERE / 'road' / 'GAP-road' / 'GAP-road_sources.mtx',
                        help='path to the GAP-road_sources.mtx file')
    bench.add_common_args(parser, output='road_sssp_results.csv',
                          systems='avantgraph,duckdb,umbra,neo4j')
    args = parser.parse_args()

    if not args.mtx.exists():
        print(f"Dataset file not found: {args.mtx}")
        raise SystemExit(1)
    if not args.sources.exists():
        print(f"Sources file not found: {args.sources}")
        raise SystemExit(1)

    with bench.working_dir(args) as tmpdir, \
            duckdb.connect(str(tmpdir / 'road.duckdb')) as conn:
        # Load the raw GAP-road matrix into DuckDB once; each system prepares
        # its own inputs from this shared database.
        print("Loading GAP-road matrix into DuckDB...")
        load_duckdb(conn, args.mtx)
        conn.execute(GRAPH_VIEW)
        starts = read_starts(args.sources)

        bench.run_systems(args, {
            'duckdb': lambda: run_bench_duckdb(
                args, conn, starts, sssp_duckdb),
            'duckdb_using_key': lambda: run_bench_duckdb(
                args, conn, starts, sssp_duckdb_using_key),
            'avantgraph': lambda: run_bench_avantgraph(
                args, tmpdir, conn, starts),
            'umbra': lambda: run_bench_umbra(
                args, tmpdir, conn, starts, sssp_umbra),
            'umbra_using_key': lambda: run_bench_umbra(
                args, tmpdir, conn, starts, sssp_umbra_using_key),
            'neo4j': lambda: run_bench_neo4j(args, tmpdir, conn, starts),
        }, header=['run', 'graph_construction_time', 'sssp_time'])


if __name__ == '__main__':
    main()
