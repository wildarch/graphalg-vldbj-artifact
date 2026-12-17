#!/usr/bin/env python3
import duckdb
import argparse
import time

def now_millis():
    return time.time_ns() // 1_000_000

# Alternative implementation based on the non-USING KEY one
def run_using_key_replicate(graph, iterations, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    print(f"Processing starts at: {now_millis()}")

    conn.execute(f"""
        CREATE TABLE cdlp AS
        WITH RECURSIVE cdlp(id, label, i) USING KEY (id) AS (
    SELECT id, id, 0 FROM g.v
    UNION ALL
    SELECT id, label, i FROM (
        SELECT e.source AS id, x.label AS label, c.i + 1 AS i,
               row_number() OVER (PARTITION BY e.source ORDER BY count(*) DESC, x.label ASC) AS rn
        FROM cdlp AS c, g.u AS e, recurring.cdlp AS x
        WHERE e.source = c.id AND e.target = x.id AND c.i < {iterations}
        GROUP BY e.source, x.label, c.i) WHERE rn = 1
    ) SELECT id, label FROM cdlp;
    """)

    print(f"Processing ends at: {now_millis()}")

    if out:
        conn.execute(f"COPY (SELECT * FROM cdlp ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

def run_using_key(graph, iterations, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    print(f"Processing starts at: {now_millis()}")

    conn.execute(f"""
    CREATE TABLE cdlp AS
    WITH RECURSIVE cdlp(node, L, i) USING KEY (node) AS (
        SELECT n.id AS node, n.id AS L, 0 AS i
        FROM g.v AS n
        UNION
        SELECT v.node, mode(u.L ORDER BY u.L) AS freq, v.i + 1 AS i
        FROM recurring.cdlp AS v,
             g.u AS e,
             recurring.cdlp AS u
        WHERE (e.source, e.target) = (v.node, u.node)
        AND v.i < {iterations}
        GROUP BY v.node, v.i
    )
    SELECT node AS id, L AS label FROM cdlp;
    """)

    print(f"Processing ends at: {now_millis()}")

    if out:
        conn.execute(f"COPY (SELECT * FROM cdlp ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

# Delta-based variant: each iteration only recomputes labels for vertices that
# have a neighbour in the delta, i.e. the rows produced by the previous
# iteration (referenced as `cdlp`, as opposed to the full state in
# `recurring.cdlp`). All other vertices keep their label via USING KEY.
def run_using_key_delta(graph, iterations, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    print(f"Processing starts at: {now_millis()}")

    conn.execute(f"""
        CREATE TABLE cdlp AS
        WITH RECURSIVE cdlp(id, label, iter_count) USING KEY (id) AS (
            SELECT id, id AS label, 0 AS iter_count
            FROM g.v

            UNION ALL

            SELECT 
                tu.id, 
                mode(cdlp.label ORDER BY cdlp.label ASC), 
                (SELECT MAX(iter_count) + 1 FROM recurring.cdlp)
            FROM (
                -- Need to update all vertices with changed neighbours
                SELECT DISTINCT g.u.target AS id
                FROM cdlp AS changed
                JOIN g.u ON (changed.id = g.u.source)
                JOIN recurring.cdlp AS neighbour ON (g.u.target = neighbour.id)
            ) tu
            JOIN g.u ON (g.u.target = tu.id)
            JOIN recurring.cdlp cdlp ON (g.u.source = cdlp.id)
            WHERE (SELECT MAX(iter_count) FROM recurring.cdlp) < {iterations}
            GROUP BY tu.id
        )
        SELECT id, label
        FROM cdlp;
    """)

    print(f"Processing ends at: {now_millis()}")

    if out:
        conn.execute(f"COPY (SELECT * FROM cdlp ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

def run(graph, iterations, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    print(f"Processing starts at: {now_millis()}")

    conn.execute("""
        CREATE TABLE cdlp AS
        SELECT id, id AS label 
        FROM g.v
    """)

    for i in range(iterations):
        conn.execute("""
            CREATE TABLE cdlp_next AS
            SELECT id, label
            FROM (
                SELECT
                    u.source AS id,
                    cdlp.label AS label,
                    ROW_NUMBER() OVER (PARTITION BY u.source ORDER BY count(*) DESC, cdlp.label ASC) AS seqnum
                FROM g.u
                LEFT JOIN cdlp ON (cdlp.id = u.target)
                GROUP BY u.source, cdlp.label
            )
            WHERE seqnum = 1
            ORDER BY id
        """)

        conn.execute("DROP TABLE cdlp")
        conn.execute("ALTER TABLE cdlp_next RENAME TO cdlp")


    print(f"Processing ends at: {now_millis()}")

    if out:
        conn.execute(f"COPY (SELECT * FROM cdlp ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

def run_df(graph, iterations, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    print(f"Processing starts at: {now_millis()}")

    cdlp = conn.sql("""
        SELECT id, id AS label 
        FROM g.v
    """).df()

    for i in range(iterations):
        cdlp = conn.sql("""
            SELECT id, label
            FROM (
                SELECT
                    u.source AS id,
                    cdlp.label AS label,
                    ROW_NUMBER() OVER (PARTITION BY u.source ORDER BY count(*) DESC, cdlp.label ASC) AS seqnum
                FROM g.u
                LEFT JOIN cdlp ON (cdlp.id = u.target)
                GROUP BY u.source, cdlp.label
            )
            WHERE seqnum = 1
            ORDER BY id
        """).df()

    print(f"Processing ends at: {now_millis()}")

    if out:
        conn.execute(f"COPY (SELECT * FROM cdlp ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument('graph')
    parser.add_argument('--iterations', type=int, required=True)
    parser.add_argument('--out')
    parser.add_argument('--profile', action=argparse.BooleanOptionalAction)
    parser.add_argument('--using-key', action=argparse.BooleanOptionalAction)
    parser.add_argument('--alt')
    parser.add_argument('--memory-limit')
    parser.add_argument('--threads', type=int)

    args = parser.parse_args()
    if args.alt:
        print(f"===== ALT: {args.alt} =====")

    if args.alt == 'using_key_replicate':
        run_using_key_replicate(args.graph, args.iterations, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt == 'using_key_delta':
        run_using_key_delta(args.graph, args.iterations, args.out, args.profile, args.memory_limit, args.threads)
    elif args.using_key or args.alt == 'using_key':
        run_using_key(args.graph, args.iterations, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt == 'df':
        run_df(args.graph, args.iterations, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt:
        print("unknown alt version")
    else:
        run(args.graph, args.iterations, args.out, args.profile, args.memory_limit, args.threads)
