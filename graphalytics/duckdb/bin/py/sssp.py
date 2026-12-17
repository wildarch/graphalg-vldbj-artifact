#!/usr/bin/env python3
import duckdb
import argparse
import time

def now_millis():
    return time.time_ns() // 1_000_000

# Uses a min(.) aggregator in USING KEY: a vertex's distance is only replaced
# if the new one is shorter. Requires UNION (not UNION ALL) to terminate.
def run_using_key(graph, start, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    start_ms = now_millis()
    print(f"Processing starts at: {start_ms}")

    d = conn.sql("""
        WITH RECURSIVE d(id, dist) USING KEY (id, min(dist)) AS (
            VALUES (CAST($start AS INT64), CAST(0 AS DOUBLE PRECISION))
            UNION (
                SELECT
                    edge.target AS id,
                    source.dist + edge.weight AS dist
                FROM d source -- note: only vertices updated in last iter
                JOIN g.e edge ON (source.id = edge.source)
            )
        )
        TABLE d
    """, params={"start": start}).df()

    end_ms = now_millis()
    print(f"Processing ends at: {end_ms}")
    print(f"Processing time: {end_ms - start_ms}")

    if out:
        conn.execute(f"""
            COPY (
                SELECT v.id, coalesce(cast(d.dist AS text), 'infinity') AS dist
                FROM g.v
                LEFT JOIN d ON d.id = v.id
                ORDER BY id ASC
            ) TO '{out}' (DELIMITER ' ', HEADER false)
        """)

def run_using_key_old(graph, start, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    start_ms = now_millis()
    print(f"Processing starts at: {start_ms}")

    d = conn.sql("""
        WITH RECURSIVE d(id, dist) USING KEY (id) AS (
            VALUES (CAST($start AS INT64), CAST(0 AS DOUBLE PRECISION))
            UNION ALL (
                SELECT
                    edge.target AS id,
                    MIN(source.dist + edge.weight) AS dist
                FROM d source -- note: only vertices updated in last iter
                JOIN g.e edge ON (source.id = edge.source)
                LEFT JOIN recurring.d target ON (target.id = edge.target)
                WHERE target.id IS NULL
                   OR source.dist + edge.weight < target.dist
                GROUP BY edge.target
            )
        )
        TABLE d
    """, params={"start": start}).df()

    end_ms = now_millis()
    print(f"Processing ends at: {end_ms}")
    print(f"Processing time: {end_ms - start_ms}")

    if out:
        conn.execute(f"""
            COPY (
                SELECT v.id, coalesce(cast(d.dist AS text), 'infinity') AS dist
                FROM g.v
                LEFT JOIN d ON d.id = v.id
                ORDER BY id ASC
            ) TO '{out}' (DELIMITER ' ', HEADER false)
        """)

def run(graph, start, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    start_ms = now_millis()
    print(f"Processing starts at: {start_ms}")

    d = conn.sql(f"SELECT {start} AS id, CAST(0 AS DOUBLE) AS dist").df()

    while True:
        d2 = conn.sql("""
            SELECT id, min(dist) AS dist
            FROM (
                SELECT g.e.target AS id, d.dist + e.weight AS dist
                FROM d
                JOIN g.e ON d.id = e.source

                UNION ALL

                SELECT id, dist
                FROM d
            )
            GROUP BY id
        """).df()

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

        d = d2

        if diff == 0:
            break


    end_ms = now_millis()
    print(f"Processing ends at: {end_ms}")
    print(f"Processing time: {end_ms - start_ms}")

    if out:
        conn.execute("""
            CREATE TABLE sssp AS
            SELECT v.id, coalesce(cast(d.dist AS text), 'infinity') AS dist
            FROM g.v
            LEFT JOIN d ON d.id = v.id
        """)

        conn.execute(f"""
            COPY (SELECT * FROM sssp ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)
        """)

def run_nodf(graph, start, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    start_ms = now_millis()
    print(f"Processing starts at: {start_ms}")

    conn.execute(f"""
        CREATE TABLE d AS SELECT {start} as id, CAST(0 AS DOUBLE) AS dist
    """)

    while True:
        conn.execute("""
            CREATE TABLE d2 AS
            SELECT id, min(dist) AS dist
            FROM (
                SELECT g.e.target AS id, d.dist + e.weight AS dist
                FROM d
                JOIN g.e ON d.id = e.source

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

    end_ms = now_millis()
    print(f"Processing ends at: {end_ms}")
    print(f"Processing time: {end_ms - start_ms}")

    if out:
        conn.execute("""
            CREATE TABLE sssp AS
            SELECT v.id, coalesce(cast(d.dist AS text), 'infinity') AS dist
            FROM g.v
            LEFT JOIN d ON d.id = v.id
        """)

        conn.execute(f"""
            COPY (SELECT * FROM sssp ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)
        """)

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument('graph')
    parser.add_argument('start', type=int)
    parser.add_argument('--out')
    parser.add_argument('--profile', action=argparse.BooleanOptionalAction)
    parser.add_argument('--using-key', action=argparse.BooleanOptionalAction)
    parser.add_argument('--memory-limit')
    parser.add_argument('--threads', type=int)
    parser.add_argument('--alt')

    args = parser.parse_args()
    if args.alt:
        print(f"===== ALT: {args.alt} =====")

    if args.alt == 'nodf':
        run_nodf(args.graph, args.start, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt == 'using_key_old':
        run_using_key_old(args.graph, args.start, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt == 'using_key' or args.using_key:
        run_using_key(args.graph, args.start, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt:
        print("unknown alt version")
    else:
        run(args.graph, args.start, args.out, args.profile, args.memory_limit, args.threads)
