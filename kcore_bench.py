#!/usr/bin/env python3
"""Benchmark K-Core decomposition on the DBLP co-author graph across
AvantGraph, DuckDB, Umbra and Neo4j.

Reads the Person, Publication and HasAuthor tables from the DuckDB database
created by dblp/load.py. All systems store authorship as HasAuthor edges from
publications to their authors. The co-author graph has an (undirected) edge
between two persons if they authored a publication together. Building it is a
preprocessing step whose time is reported separately from the K-Core
decomposition, like the graph construction in bpic_bench.py:
- AvantGraph loads persons, publications and authorship as a property graph
  and builds the co-author graph inside the K-Core query (dblp/kcore.ipr). The
  preprocessing time is that of a query that only builds the co-author graph
  (dblp/kcore_input.ipr).
- DuckDB and Umbra define the co-author graph as a VIEW, so it is recomputed
  by every query that uses it. The preprocessing time is that of computing the
  view once.
- Neo4j projects the co-author graph into the GDS graph catalog with a Cypher
  projection. The preprocessing time is that of the projection.

DuckDB computes the reference result for each k. Each system then runs the
K-Core decomposition once per k to verify it agrees with the reference, and
`reps` more times for the benchmark. The benchmark runs are written to a CSV.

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
# DuckDB loading and K-Core
# ---------------------------------------------------------------------------

def load_duckdb(conn, dblp_db):
    """Copy the tables needed for the co-author graph from the database
    created by dblp/load.py."""
    conn.execute(f"ATTACH '{dblp_db}' AS src (READ_ONLY)")
    conn.execute("""
        CREATE OR REPLACE TABLE Person AS
        SELECT person_id
        FROM src.Person;

        CREATE OR REPLACE TABLE Publication AS
        SELECT publication_id
        FROM src.Publication;

        CREATE OR REPLACE TABLE HasAuthor AS
        SELECT publication_id, person_id
        FROM src.HasAuthor;
    """)
    conn.execute("DETACH src")


# Vertices and edges of the co-author graph, under the names used by the
# K-Core implementations. Edges are stored in both directions, and persons
# that co-authored multiple publications are connected only once.
COAUTHOR_VIEWS = [
    """
    CREATE VIEW v AS
    SELECT person_id AS id
    FROM Person
    """,
    """
    CREATE VIEW e AS
    SELECT DISTINCT a1.person_id AS source, a2.person_id AS target
    FROM HasAuthor a1
    JOIN HasAuthor a2 ON (a1.publication_id = a2.publication_id)
    WHERE a1.person_id <> a2.person_id
    """,
]


def kcore_duckdb(conn, k):
    start_ms = now_millis()

    active = conn.sql("""
        SELECT id
        FROM v
    """).df()

    while True:
        degree = conn.sql("""
            SELECT afrom.id, COUNT(*) AS active_degree
            FROM active afrom
            JOIN e ON (afrom.id = e.source)
            JOIN active ato ON (e.target = ato.id)
            GROUP BY 1
        """)

        next_active = conn.sql("""
            SELECT id
            FROM degree
            WHERE active_degree >= $k
        """, params={"k": k}).df()

        # Did we drop any previously active vertices?
        diff, = conn.execute("""
            SELECT COUNT(*)
            FROM active
            ANTI JOIN next_active USING (id)
        """).fetchall()[0]
        if diff == 0:
            break

        active = next_active

    result = active
    end_ms = now_millis()
    return end_ms - start_ms, set(result['id'])


# ---------------------------------------------------------------------------
# AvantGraph loading and K-Core
# ---------------------------------------------------------------------------

def load_avantgraph(commands, conn, graph_dir, tmpdir):
    """Load persons, publications and authorship into AvantGraph.

    Vertex ids only need to be unique per label, so publication and person ids
    are used as-is (ag-csr requires numeric ids).
    """
    avantgraph.create_graph(commands, graph_dir)
    for label in ['Person', 'Publication']:
        avantgraph.create_vertex_table(commands, graph_dir, label)
    # Edges point from publications to their authors, so that the co-author
    # join (on the shared publication) only reads forward edges.
    avantgraph.create_edge_table(commands, graph_dir, 'HAS_AUTHOR',
                                 'Publication', 'Person')

    avantgraph.load_json(commands, conn, graph_dir, """
        SELECT 'node' AS type, CAST(person_id AS TEXT) AS id,
               ['Person'] AS labels
        FROM Person

        UNION ALL
        SELECT 'node' AS type, CAST(publication_id AS TEXT) AS id,
               ['Publication'] AS labels
        FROM Publication
    """, tmpdir / 'dblp_nodes.json')
    avantgraph.load_csr(commands, conn, graph_dir, 'HAS_AUTHOR', """
        SELECT publication_id, person_id
        FROM HasAuthor
    """, tmpdir / 'dblp_edges.txt')


def kcore_avantgraph(commands, graph_dir, k):
    """Run the K-Core AvantGraph query.

    kcore.ipr has a hard-coded k = int(20), which is replaced by the requested
    k.

    Returns (execution_ms, set of vertex ids in the k-core).
    """
    ms, stdout = avantgraph.run_query(
        commands, graph_dir, HERE / 'dblp' / 'kcore.ipr',
        replace={'k = int(20)': f'k = int({int(k)})'}, capture=True)
    return ms, {int(row[0]) for row in avantgraph.parse_csv_output(stdout)}


# ---------------------------------------------------------------------------
# Umbra K-Core
# ---------------------------------------------------------------------------

def kcore_umbra(cur, k):
    """Run the K-Core decomposition on Umbra.

    Umbra has no equivalent of DuckDB's DataFrame replacement scans, so each
    iteration materialises the active vertex set into a new table
    active<i+1>, mirroring mcl_umbra in mcl_bench.py.

    Returns (execution_ms, set of vertex ids in the k-core).
    """
    start_ms = now_millis()

    # Each run drops its own tables, so active0 is free here.
    cur.execute("""
        CREATE TABLE active0 AS (
            SELECT id
            FROM v
        )
    """)

    i = 0
    while True:
        cur.execute(f"""
            CREATE TABLE active{i + 1} AS (
                SELECT afrom.id
                FROM active{i} afrom
                JOIN e ON (afrom.id = e.source)
                JOIN active{i} ato ON (e.target = ato.id)
                GROUP BY afrom.id
                HAVING COUNT(*) >= {int(k)}
            )
        """)

        # Did we drop any previously active vertices? The next active set is
        # always a subset of the current one, so comparing sizes suffices.
        cur.execute(f"""
            SELECT (SELECT COUNT(*) FROM active{i})
                 - (SELECT COUNT(*) FROM active{i + 1})
        """)
        diff, = cur.fetchone()
        cur.execute(f"DROP TABLE active{i}")
        i += 1
        if diff == 0:
            break

    cur.execute(f"SELECT id FROM active{i}")
    result = {int(id) for id, in cur.fetchall()}
    cur.execute(f"DROP TABLE active{i}")
    end_ms = now_millis()
    return end_ms - start_ms, result


# ---------------------------------------------------------------------------
# Neo4j K-Core
# ---------------------------------------------------------------------------

NEO4J_GRAPH = 'coauthors'

# Every pair of co-authors is projected once, as an undirected relationship.
# The K-Core procedure counts parallel relationships, so pairs that
# co-authored multiple publications must be deduplicated.
NEO4J_PROJECTION = f"""
    MATCH (p1:Person)<-[:HAS_AUTHOR]-(:Publication)-[:HAS_AUTHOR]->(p2:Person)
    WHERE id(p1) < id(p2)
    WITH DISTINCT p1, p2
    WITH gds.graph.project(
        '{NEO4J_GRAPH}',
        p1,
        p2,
        {{}},
        {{undirectedRelationshipTypes: ['*']}}) AS g
    RETURN g.graphName AS graph, g.nodeCount AS nodes, g.relationshipCount AS rels
"""


def kcore_neo4j(driver, k):
    """Run the K-Core Pregel procedure on the projected co-author graph.

    Returns (execution_ms, set of vertex ids in the k-core).
    """
    start_ms = now_millis()
    records, _, _ = driver.execute_query(f"""
        CALL graphalytics.pregel.kcore_undirected.stream('{NEO4J_GRAPH}', {{k: $k}})
        YIELD nodeId, values
        WITH nodeId, values
        WHERE values.core = 1
        RETURN gds.util.asNode(nodeId).vertexId AS id
    """, k=int(k))
    result = {int(rec['id']) for rec in records}
    end_ms = now_millis()
    return end_ms - start_ms, result


# ---------------------------------------------------------------------------
# Benchmarking
# ---------------------------------------------------------------------------

def check_core(ref, other, name):
    """Raise SystemExit if `other` is not the same vertex set as the DuckDB
    reference `ref` (output order is irrelevant)."""
    if ref == other:
        return
    print(f"MISMATCH: duckdb has {len(ref)} vertices, "
          f"{name} has {len(other)}")
    print("Only in duckdb:", sorted(ref - other)[:100])
    print(f"Only in {name}:", sorted(other - ref)[:100])
    raise SystemExit(1)


def bench_system(name, args, references, graph_fn, kcore_fn, verify=True):
    """Verify the system against the references, then run the benchmark.

    For each k, runs graph construction and K-Core once to verify the result
    (unless `verify` is False), then `reps` times for the benchmark. Returns a
    list of (k, run, core_size, graph_ms, kcore_ms) for the benchmark runs.
    """
    results = []
    for k in args.k:
        if verify:
            graph_ms = graph_fn()
            kcore_ms, core = kcore_fn(k)
            print(f"  verify {k}-core: graph construction: {graph_ms} ms, "
                  f"K-Core: {kcore_ms} ms")
            check_core(references[k], core, name)
            print(f"  OK: {name} agrees on {len(core)} vertices")

        for run_i in range(args.reps):
            graph_ms = graph_fn()
            kcore_ms, core = kcore_fn(k)
            results.append((k, run_i + 1, len(core), graph_ms, kcore_ms))
    return results


def run_bench_avantgraph(args, tmpdir, conn, references):
    commands = avantgraph.setup_avantgraph(tmpdir, args.avantgraph_tar)
    graph_dir = tmpdir / 'ag-graph'
    print("Loading dataset into AvantGraph...")
    load_avantgraph(commands, conn, graph_dir, tmpdir)

    def graph_avantgraph():
        ms, _ = avantgraph.run_query(
            commands, graph_dir, HERE / 'dblp' / 'kcore_input.ipr',
            capture=True)
        return ms

    return bench_system(
        'avantgraph', args, references, graph_avantgraph,
        lambda k: kcore_avantgraph(commands, graph_dir, k))


def run_bench_umbra(args, tmpdir, conn, references):
    with umbra.umbra_session(tmpdir, args.umbra_tar) as umbra_conn:
        print("Loading tables into Umbra...")
        umbra.copy_from_duckdb(conn, umbra_conn, tmpdir, {
            'Person': 'person_id BIGINT NOT NULL',
            'HasAuthor': 'publication_id BIGINT NOT NULL, '
                         'person_id BIGINT NOT NULL',
        })
        cur = umbra_conn.cursor()
        for view in COAUTHOR_VIEWS:
            cur.execute(view)
        umbra_conn.commit()

        return bench_system(
            'umbra', args, references,
            lambda: bench.time_sql(cur, "SELECT COUNT(*) FROM e"),
            lambda k: kcore_umbra(cur, k))


def run_bench_neo4j(args, tmpdir, conn, references):
    print("Exporting Neo4j CSVs...")
    person_csv = tmpdir / 'neo4j_person.csv'
    publication_csv = tmpdir / 'neo4j_publication.csv'
    has_author_csv = tmpdir / 'neo4j_has_author.csv'
    neo4j.export_csv(conn, """
        SELECT person_id AS "vertexId:ID(Person)"
        FROM Person
    """, person_csv)
    neo4j.export_csv(conn, """
        SELECT publication_id AS "publicationId:ID(Publication)"
        FROM Publication
    """, publication_csv)
    neo4j.export_csv(conn, """
        SELECT publication_id AS ":START_ID(Publication)",
               person_id AS ":END_ID(Person)"
        FROM HasAuthor
    """, has_author_csv)

    with neo4j.neo4j_session(
            args.neo4j_prefix, tmpdir,
            nodes={'Person': person_csv, 'Publication': publication_csv},
            rels={'HAS_AUTHOR': has_author_csv},
            id_type='INTEGER') as driver:
        return bench_system(
            'neo4j', args, references,
            lambda: neo4j.time_projection(driver, NEO4J_GRAPH,
                                          NEO4J_PROJECTION),
            lambda k: kcore_neo4j(driver, k))


def main():
    parser = argparse.ArgumentParser(
        description="Benchmark K-Core decomposition on the DBLP co-author "
                    "graph across AvantGraph, DuckDB, Umbra and Neo4j")
    parser.add_argument('--db', type=Path,
                        default=HERE / 'dblp' / 'dblp.duckdb',
                        help='DuckDB database created by dblp/load.py '
                             '(default: dblp/dblp.duckdb)')
    parser.add_argument('--k', type=int, nargs='+', default=[20],
                        help='core size(s) to compute (default: 20)')
    bench.add_common_args(parser, output='dblp_kcore_results.csv',
                          systems='avantgraph,duckdb,umbra,neo4j')
    args = parser.parse_args()

    if not args.db.exists():
        print(f"DBLP database not found: {args.db}")
        raise SystemExit(1)

    with bench.working_dir(args) as tmpdir, \
            duckdb.connect(str(tmpdir / 'dblp.duckdb')) as conn:
        # Copy the DBLP tables into DuckDB once; each system prepares its own
        # inputs from this shared database.
        print("Loading DBLP tables into DuckDB...")
        load_duckdb(conn, args.db.resolve())
        for view in COAUTHOR_VIEWS:
            conn.execute(view)

        print("Computing reference results with DuckDB...")
        references = {}
        for k in args.k:
            _, references[k] = kcore_duckdb(conn, k)
            print(f"  {k}-core: {len(references[k])} vertices")

        bench.run_systems(args, {
            # The references are computed by DuckDB, so there is nothing to
            # verify.
            'duckdb': lambda: bench_system(
                'duckdb', args, references,
                lambda: bench.time_sql(conn, "SELECT COUNT(*) FROM e"),
                lambda k: kcore_duckdb(conn, k),
                verify=False),
            'avantgraph': lambda: run_bench_avantgraph(
                args, tmpdir, conn, references),
            'umbra': lambda: run_bench_umbra(args, tmpdir, conn, references),
            'neo4j': lambda: run_bench_neo4j(args, tmpdir, conn, references),
        }, header=['k', 'run', 'core_size', 'graph_construction_time',
                   'kcore_time'])


if __name__ == '__main__':
    main()
