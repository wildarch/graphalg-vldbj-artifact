#!/usr/bin/env python3
import duckdb
import argparse
import time

def now_millis():
    return time.time_ns() // 1_000_000

def run_df(graph, iterations, damping, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    print("Running df version")
    print(f"Processing starts at: {now_millis()}")

    (prN,) = conn.execute("SELECT COUNT(*) FROM g.v").fetchall()[0]
    teleport = (1 - damping) / prN
    redistFactor = damping / prN

    dangling = conn.sql("""
        SELECT id
        FROM g.v
        ANTI JOIN g.e ON (source = id)
    """).df()

    out_degree = conn.sql("""
        SELECT source AS  id, COUNT(*) AS degree
        FROM g.e
        GROUP BY source
    """).df()

    pr = conn.sql("""
        SELECT id, 1.0/CAST($N AS DOUBLE PRECISION) AS value
        FROM g.v
    """, params={
        "N": int(prN)
    }).df()

    for i in range(1, iterations+1):
        (redist,) = conn.execute("""
            SELECT coalesce($redistFactor * SUM(pr.value), 0)
            FROM dangling
            JOIN pr USING (id)
        """, parameters={
            "redistFactor": redistFactor,
        }).fetchall()[0]

        pr = conn.sql("""
            SELECT
                g.v.id AS id,
                  ($teleport + ($damping * SUM(coalesce(pr.value / out_degree.degree, 0))) + $redist) AS value
            FROM g.v
            LEFT JOIN g.e ON (g.e.target = g.v.id)
            LEFT JOIN pr ON (pr.id = g.e.source)
            LEFT JOIN out_degree ON (pr.id = out_degree.id)
            GROUP BY g.v.id
        """, params={
            "teleport": teleport,
            "damping": damping,
            "redist": redist,
        }).df()

    print(f"Processing ends at: {now_millis()}")

    if out:
        conn.execute(f"COPY (SELECT * FROM pr ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

def run(graph, iterations, damping, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    print("Running non-df version")
    print(f"Processing starts at: {now_millis()}")

    (prN,) = conn.execute("SELECT COUNT(*) FROM g.v").fetchall()[0]
    teleport = (1 - damping) / prN
    redistFactor = damping / prN

    conn.execute("""
        CREATE TABLE dangling AS
        SELECT id
        FROM g.v
        ANTI JOIN g.e ON (source = id)
    """)

    conn.execute("""
        CREATE TABLE out_degree AS
        SELECT source AS  id, COUNT(*) AS degree
        FROM g.e
        GROUP BY source
    """)

    conn.execute("""
        CREATE TABLE pr AS
        SELECT id, 1.0/CAST($N AS DOUBLE PRECISION) AS value
        FROM g.v
    """, parameters={
        "N": int(prN)
    })

    for i in range(1, iterations+1):
        (redist,) = conn.execute("""
            SELECT coalesce($redistFactor * SUM(pr.value), 0)
            FROM dangling
            JOIN pr USING (id)
        """, parameters={
            "redistFactor": redistFactor,
        }).fetchall()[0]

        conn.execute("""
            CREATE TABLE pr_next AS
            SELECT
                g.v.id AS id,
                  ($teleport + ($damping * SUM(coalesce(pr.value / out_degree.degree, 0))) + $redist) AS value
            FROM g.v
            LEFT JOIN g.e ON (g.e.target = g.v.id)
            LEFT JOIN pr ON (pr.id = g.e.source)
            LEFT JOIN out_degree ON (pr.id = out_degree.id)
            GROUP BY g.v.id
        """, parameters={
            "teleport": teleport,
            "damping": damping,
            "redist": redist,
        })

        conn.execute("DROP TABLE pr")
        conn.execute("ALTER TABLE pr_next RENAME TO pr")

    print(f"Processing ends at: {now_millis()}")

    if out:
        conn.execute(f"COPY (SELECT * FROM pr ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument('graph')
    parser.add_argument('--iterations', type=int, required=True)
    parser.add_argument('--damping', type=float, required=True)
    parser.add_argument('--out')
    parser.add_argument('--profile', action=argparse.BooleanOptionalAction)
    parser.add_argument('--memory-limit')
    parser.add_argument('--threads', type=int)
    parser.add_argument('--alt')

    args = parser.parse_args()
    if args.alt:
        print(f"===== ALT: {args.alt} =====")

    if args.alt == 'df':
        # NOTE: This implementation is much slower
        run_df(args.graph, args.iterations, args.damping, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt:
        print("unknown alt version")
    else:
        run(args.graph, args.iterations, args.damping, args.out, args.profile, args.memory_limit, args.threads)
