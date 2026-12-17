#!/usr/bin/env python3
"""Benchmark Markov Clustering on AvantGraph, DuckDB, Umbra and Neo4j.

Loads the protein-complex dataset (complexes.csv) into all systems. DuckDB
computes the reference result, then each system runs MCL once to verify it
agrees with the reference, and `reps` more times for the benchmark. The
execution times of the benchmark runs are written to a CSV file.

The graph is a bipartite protein--complex network. All implementations
materialise the "co-membership" graph on proteins (two proteins are adjacent
if they belong to the same complex) and run 20 iterations of the MCL expand /
inflate / prune loop on it. Building the co-membership graph is a
preprocessing step whose time is reported separately from MCL, like the graph
construction in bpic_bench.py:
- AvantGraph builds the co-membership graph inside the MCL query (mcl/mcl.ipr).
  The preprocessing time is that of a query that only builds the
  co-membership graph (mcl/mcl_input.ipr).
- DuckDB and Umbra define the co-membership graph as a VIEW, so it is
  recomputed by every query that uses it. The preprocessing time is that of
  computing the view once.
- Neo4j projects the co-membership graph into the GDS graph catalog with a
  Cypher projection. The preprocessing time is that of the projection.

The AvantGraph and Umbra binaries are taken from docker-image tar.gz files
(like `snellius/avantgraph.tar.gz` and `snellius/umbra.tar.gz`), Neo4j is used
from an existing installation prefix (see util/).
"""

import argparse
from pathlib import Path

import duckdb

from util import avantgraph, bench, neo4j, umbra
from util.bench import now_millis

HERE = Path(__file__).resolve().parent


# ---------------------------------------------------------------------------
# Data loading
# ---------------------------------------------------------------------------

def load_duckdb(conn, complexes_csv):
    raw = conn.read_csv(str(complexes_csv), delimiter=',', quotechar='"',
                        header=True, ignore_errors=True)
    conn.sql("""
        SELECT DISTINCT ORF AS protein_id, Complex AS complex_id
        FROM raw
    """).to_table('IS_PART_OF')
    conn.sql("""
        SELECT DISTINCT ORF AS id
        FROM raw
    """).to_table('Protein')
    conn.sql("""
        SELECT DISTINCT Complex AS id
        FROM raw
    """).to_table('Complex')


def load_avantgraph(commands, conn, graph_dir, tmpdir):
    """Load the Protein/Complex/IS_PART_OF data into AvantGraph."""
    avantgraph.create_graph(commands, graph_dir)
    avantgraph.create_vertex_table(commands, graph_dir, 'Complex')
    avantgraph.create_vertex_table(commands, graph_dir, 'Protein')
    avantgraph.create_edge_table(commands, graph_dir, 'IS_PART_OF',
                                 'Protein', 'Complex')

    avantgraph.load_json(commands, conn, graph_dir, """
        SELECT 'node' AS "type", id AS id, ['Complex'] AS labels
        FROM Complex
    """, tmpdir / 'complex_vertices.jsonnl')
    avantgraph.load_json(commands, conn, graph_dir, """
        SELECT 'node' AS "type", id AS id, ['Protein'] AS labels
        FROM Protein
    """, tmpdir / 'protein_vertices.jsonnl')
    avantgraph.load_json(commands, conn, graph_dir, """
        SELECT
            'relationship' AS "type",
            'IS_PART_OF' AS label,
            struct_pack(id := "protein_id", labels := ['Protein']) AS "start",
            struct_pack(id := "complex_id", labels := ['Complex']) AS "end"
        FROM IS_PART_OF
    """, tmpdir / 'is_part_of.jsonnl')


# ---------------------------------------------------------------------------
# MCL implementations
# ---------------------------------------------------------------------------

# Vertices and edges of the protein co-membership graph.
GRAPH_VIEWS = [
    """
    CREATE VIEW vertices AS
    SELECT id
    FROM Protein
    """,
    """
    CREATE VIEW edges AS
    SELECT p1."protein_id" AS src, p2."protein_id" AS trg, 1 AS cnt
    FROM IS_PART_OF p1, IS_PART_OF p2
    WHERE p1."complex_id" = p2."complex_id"
    """,
]


def mcl_duckdb(conn):
    """Run MCL on DuckDB.

    Returns (execution_ms, matrix) where matrix maps (src, trg) -> float(val)
    for the final (nonzero) matrix.
    """
    start_ms = now_millis()

    M = conn.sql("""
        WITH colSum AS (
            SELECT trg, SUM(cnt) AS sum
            FROM edges
            GROUP BY trg
        )
        SELECT src, trg,
               CAST(cnt AS DOUBLE PRECISION) / CAST(sum AS DOUBLE PRECISION) AS val
        FROM edges
        JOIN colSum USING (trg)
    """).df()

    for _ in range(20):
        M = conn.sql("""
            WITH expand AS (
                SELECT m1.src, m2.trg, SUM(m1.val * m2.val) AS val
                FROM M m1, M m2
                WHERE m1.trg = m2.src
                GROUP BY 1, 2
            ), inflate AS (
                SELECT src, trg, val * val AS val
                FROM expand
            ), colSum AS (
                SELECT trg, SUM(val) AS sum
                FROM inflate
                GROUP BY trg
            )
            SELECT src, trg, val / sum AS val
            FROM inflate
            JOIN colSum USING (trg)
            WHERE (val / sum) > 0.00001
        """).df()

    end_ms = now_millis()
    matrix = {
        (str(src), str(trg)): float(val)
        for src, trg, val in zip(M['src'], M['trg'], M['val'])
    }
    return end_ms - start_ms, matrix


def mcl_avantgraph(commands, graph_dir):
    """Run the mcl.ipr AvantGraph query once.

    Returns (execution_ms, matrix). The result tuples (src, trg, val) are
    written to stdout as space-delimited CSV.
    """
    ms, stdout = avantgraph.run_query(commands, graph_dir,
                                      HERE / 'mcl' / 'mcl.ipr', capture=True)
    # The first two columns are quoted string ids; csv.reader strips the
    # quotes. The third is a real value.
    matrix = {
        (row[0], row[1]): float(row[2])
        for row in avantgraph.parse_csv_output(stdout, delimiter=' ')
    }
    return ms, matrix


def mcl_umbra(cur):
    """Run 20 iterations of the MCL expand / inflate / prune loop on Umbra.

    Returns (execution_ms, matrix) where matrix maps (src, trg) -> float(val)
    for the final (nonzero) matrix.
    """
    start_ms = now_millis()

    # Drop any leftover tables from a previous run of MCL.
    for i in range(21):
        cur.execute(f"DROP TABLE IF EXISTS M{i}")

    cur.execute("""
        CREATE TABLE M0 AS (
            WITH colSum AS (
                SELECT trg, SUM(cnt) AS sum
                FROM edges
                GROUP BY trg
            )
            SELECT src, trg,
                   CAST(cnt AS DOUBLE PRECISION) / CAST(sum AS DOUBLE PRECISION) AS val
            FROM edges
            JOIN colSum USING (trg)
        )
    """)

    cur_name = "M0"
    for i in range(20):
        nxt = f"M{i + 1}"
        cur.execute(f"""
            CREATE TABLE {nxt} AS (
                WITH expand AS (
                    SELECT m1.src, m2.trg, SUM(m1.val * m2.val) AS val
                    FROM {cur_name} m1, {cur_name} m2
                    WHERE m1.trg = m2.src
                    GROUP BY 1, 2
                ), inflate AS (
                    SELECT src, trg, val * val AS val
                    FROM expand
                ), colSum AS (
                    SELECT trg, SUM(val) AS sum
                    FROM inflate
                    GROUP BY trg
                )
                SELECT src, trg, val / sum AS val
                FROM inflate
                JOIN colSum USING (trg)
                WHERE (val / sum) > 0.00001
            )
        """)
        cur.execute(f"DROP TABLE {cur_name}")
        cur_name = nxt

    cur.execute(f"SELECT src, trg, val FROM {cur_name}")
    matrix = {
        (str(src), str(trg)): float(val)
        for src, trg, val in cur.fetchall()
    }
    end_ms = now_millis()
    return end_ms - start_ms, matrix


NEO4J_GRAPH = 'protein_comembership'

# Two separate MATCH clauses so that p1 = p2 (self loops) is included.
# Proteins sharing k complexes get k parallel relationships, which the
# MCL procedure counts as A[p1, p2] = k.
NEO4J_PROJECTION = f"""
    MATCH (p1:Protein)-[:IS_PART_OF]->(c:Complex)
    MATCH (p2:Protein)-[:IS_PART_OF]->(c)
    WITH gds.graph.project('{NEO4J_GRAPH}', p1, p2) AS g
    RETURN g.graphName AS graph
"""


def mcl_neo4j(driver):
    """Run the MCL Pregel procedure (graphalytics.pregel.mcl) on the projected
    co-membership graph.

    Returns (execution_ms, matrix) where matrix maps (src, trg) -> float(val)
    for the final (nonzero) matrix.
    """
    start_ms = now_millis()
    records, _, _ = driver.execute_query(f"""
        CALL graphalytics.pregel.mcl.stream('{NEO4J_GRAPH}', {{
            iterations: 20,
            pruneThreshold: 0.00001
        }})
        YIELD nodeId, values
        RETURN gds.util.asNode(nodeId).vertexId AS trg,
               [s IN values.src | gds.util.asNode(s).vertexId] AS src,
               values.val AS val
    """)
    matrix = {}
    for rec in records:
        for src, val in zip(rec['src'], rec['val']):
            matrix[(str(src), str(rec['trg']))] = float(val)

    end_ms = now_millis()
    return end_ms - start_ms, matrix


# ---------------------------------------------------------------------------
# Verification & benchmarking
# ---------------------------------------------------------------------------

TOL = 1e-6


def check_matrix(ref, other, name):
    """Raise SystemExit if `other` disagrees with the reference `ref`."""
    only_ref = set(ref) - set(other)
    only_other = set(other) - set(ref)
    mismatches = 0
    for k in set(ref) & set(other):
        rv, ov = ref[k], other[k]
        if abs(rv - ov) > TOL * max(1.0, abs(rv), abs(ov)):
            mismatches += 1

    if only_ref or only_other:
        print(f"MISMATCH {name}: {len(only_ref)} entries only in DuckDB,"
              f" {len(only_other)} only in {name}")
        print("Only in DuckDB (first 10):", sorted(only_ref)[:10])
        print(f"Only in {name} (first 10):", sorted(only_other)[:10])
        raise SystemExit(1)
    if mismatches:
        print(f"MISMATCH {name}: {mismatches} value mismatches over the threshold")
        raise SystemExit(1)


def bench_system(name, args, reference, graph_fn, mcl_fn, verify=True):
    """Verify the system against the reference, then run the benchmark.

    Runs graph construction and MCL once to verify the result (unless `verify`
    is False), then `reps` times for the benchmark. Returns a list of
    (dataset, run, nonzero_entries, graph_ms, mcl_ms) for the benchmark runs.
    """
    if verify:
        graph_ms = graph_fn()
        mcl_ms, matrix = mcl_fn()
        print(f"  verify: graph construction: {graph_ms} ms, MCL: {mcl_ms} ms")
        check_matrix(reference, matrix, name)
        print(f"  OK: {name} agrees on {len(matrix)} entries "
              f"(matrix sum {round(sum(matrix.values()), 4)})")

    results = []
    for run_i in range(args.reps):
        graph_ms = graph_fn()
        mcl_ms, matrix = mcl_fn()
        results.append((args.csv.stem, run_i + 1, len(matrix), graph_ms,
                        mcl_ms))
    return results


def run_bench_avantgraph(args, tmpdir, conn, reference):
    commands = avantgraph.setup_avantgraph(tmpdir, args.avantgraph_tar)
    graph_dir = tmpdir / 'ag-graph'
    print("Loading dataset into AvantGraph...")
    load_avantgraph(commands, conn, graph_dir, tmpdir)

    def graph_avantgraph():
        ms, _ = avantgraph.run_query(
            commands, graph_dir, HERE / 'mcl' / 'mcl_input.ipr', capture=True)
        return ms

    return bench_system('avantgraph', args, reference, graph_avantgraph,
                        lambda: mcl_avantgraph(commands, graph_dir))


def run_bench_umbra(args, tmpdir, conn, reference):
    with umbra.umbra_session(tmpdir, args.umbra_tar) as umbra_conn:
        print("Loading dataset into Umbra...")
        umbra.copy_from_duckdb(conn, umbra_conn, tmpdir, {
            'IS_PART_OF': 'protein_id TEXT, complex_id TEXT',
            'Protein': 'id TEXT',
            'Complex': 'id TEXT',
        })
        cur = umbra_conn.cursor()
        for view in GRAPH_VIEWS:
            cur.execute(view)
        umbra_conn.commit()

        return bench_system(
            'umbra', args, reference,
            lambda: bench.time_sql(cur, "SELECT COUNT(*) FROM edges"),
            lambda: mcl_umbra(cur))


def run_bench_neo4j(args, tmpdir, conn, reference):
    print("Exporting Neo4j CSVs...")
    protein_csv = tmpdir / 'neo4j_protein.csv'
    complex_csv = tmpdir / 'neo4j_complex.csv'
    is_part_of_csv = tmpdir / 'neo4j_is_part_of.csv'
    neo4j.export_csv(conn, """
        SELECT id AS "vertexId:ID(Protein)"
        FROM Protein
    """, protein_csv)
    neo4j.export_csv(conn, """
        SELECT id AS "vertexId:ID(Complex)"
        FROM Complex
    """, complex_csv)
    neo4j.export_csv(conn, """
        SELECT protein_id AS ":START_ID(Protein)",
               complex_id AS ":END_ID(Complex)"
        FROM IS_PART_OF
    """, is_part_of_csv)

    with neo4j.neo4j_session(
            args.neo4j_prefix, tmpdir,
            nodes={'Protein': protein_csv, 'Complex': complex_csv},
            rels={'IS_PART_OF': is_part_of_csv}) as driver:
        return bench_system(
            'neo4j', args, reference,
            lambda: neo4j.time_projection(driver, NEO4J_GRAPH,
                                          NEO4J_PROJECTION),
            lambda: mcl_neo4j(driver))


def main():
    parser = argparse.ArgumentParser(
        description="Benchmark Markov Clustering on AvantGraph, DuckDB, "
                    "Umbra and Neo4j")
    parser.add_argument('--csv', type=Path,
                        default=HERE / 'proteins' / 'complexes.csv',
                        help='path to the complexes.csv input '
                             '(default: proteins/complexes.csv)')
    bench.add_common_args(parser, output='mcl_results.csv',
                          systems='avantgraph,duckdb,umbra,neo4j')
    args = parser.parse_args()

    if not args.csv.exists():
        print(f"Input file not found: {args.csv}")
        raise SystemExit(1)

    with bench.working_dir(args) as tmpdir, \
            duckdb.connect(str(tmpdir / 'graph.duckdb')) as conn:
        print("Loading dataset into DuckDB...")
        load_duckdb(conn, args.csv)
        for view in GRAPH_VIEWS:
            conn.execute(view)

        print("Computing reference result with DuckDB...")
        _, reference = mcl_duckdb(conn)
        print(f"  {len(reference)} entries "
              f"(matrix sum {round(sum(reference.values()), 4)})")

        bench.run_systems(args, {
            # The reference is computed by DuckDB, so there is nothing to
            # verify.
            'duckdb': lambda: bench_system(
                'duckdb', args, reference,
                lambda: bench.time_sql(conn, "SELECT COUNT(*) FROM edges"),
                lambda: mcl_duckdb(conn),
                verify=False),
            'avantgraph': lambda: run_bench_avantgraph(
                args, tmpdir, conn, reference),
            'umbra': lambda: run_bench_umbra(args, tmpdir, conn, reference),
            'neo4j': lambda: run_bench_neo4j(args, tmpdir, conn, reference),
        }, header=['dataset', 'run', 'nonzero_entries',
                   'graph_construction_time', 'mcl_time'])


if __name__ == '__main__':
    main()
