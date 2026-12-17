#!/usr/bin/env python3
import duckdb
import argparse
import time

def now_millis():
    return time.time_ns() // 1_000_000

# Uses a min(.) aggregator in USING KEY: a vertex's component is only replaced
# if the new one is smaller. Requires UNION (not UNION ALL) to terminate.
def run_using_key(graph, out=None, profile=False, memory_limit=None, threads=None):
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

    wcc = conn.sql("""
        WITH RECURSIVE wcc(id, comp) USING KEY (id, min(comp)) AS (
            SELECT init.id, init.id AS comp FROM g.v AS init
            UNION
            SELECT
                g.u.target AS id,
                self.comp AS comp
            FROM wcc self -- note: only the nodes that got an update in the previous iteration
            JOIN g.u ON (self.id = g.u.source)
        )
        TABLE wcc
    """).df()

    end_ms = now_millis()
    print(f"Processing ends at: {end_ms}")
    print(f"Processing time: {end_ms - start_ms}")

    if out:
        conn.execute(f"COPY (SELECT * FROM wcc ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

def run_using_key_old(graph, out=None, profile=False, memory_limit=None, threads=None):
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

    wcc = conn.sql("""
        WITH RECURSIVE wcc(id, comp) USING KEY (id) AS (
            SELECT init.id, init.id AS comp FROM g.v AS init
            UNION ALL
            SELECT
                neighbour.id,
                MIN(self.comp) AS comp
            FROM wcc self -- note: only the nodes that got an update in the previous iteration
            JOIN g.u ON (self.id = g.u.source)
            JOIN recurring.wcc neighbour ON (g.u.target = neighbour.id
                                                AND self.comp < neighbour.comp)
            GROUP BY neighbour.id
        )
        TABLE wcc
    """).df()

    end_ms = now_millis()
    print(f"Processing ends at: {end_ms}")
    print(f"Processing time: {end_ms - start_ms}")

    if out:
        conn.execute(f"COPY (SELECT * FROM wcc ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

def run(graph, out=None, profile=False, memory_limit=None, threads=None):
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

    wcc = conn.sql("""
        SELECT id, id as prev, id as curr
        FROM g.v
    """).df()

    while True:
        wcc = conn.sql("""
            SELECT
                self.id,
                any_value(self.curr) AS prev,
                coalesce(MIN(neighbour.curr), any_value(self.curr)) AS curr
            FROM wcc self
            LEFT JOIN g.u ON (self.id = g.u.source)
            LEFT JOIN wcc neighbour ON (g.u.target = neighbour.id
                                        AND neighbour.curr < self.curr)
            GROUP BY self.id
        """).df()

        (diff,) = conn.execute("""
            SELECT COUNT(*) FROM wcc WHERE curr != prev
        """).fetchall()[0]
        if diff == 0:
            break

    end_ms = now_millis()
    print(f"Processing ends at: {end_ms}")
    print(f"Processing time: {end_ms - start_ms}")

    if out:
        conn.execute(f"COPY (SELECT id, curr FROM wcc ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

def run_cte(graph, out=None, profile=False, memory_limit=None, threads=None):
    conn = duckdb.connect()

    if memory_limit is not None:
        conn.execute(f"SET memory_limit = '{memory_limit}';")

    if threads is not None:
        conn.execute(f"SET threads TO {threads};")

    conn.execute(f"ATTACH '{graph}' AS g (READ_ONLY)")

    if profile:
        conn.execute("PRAGMA enable_profiling='json'")

    print(f"Processing starts at: {now_millis()}")

    # NOTE: Taken from the PostgreSQL reference impl.
    conn.execute("""
            CREATE TABLE wcc AS
            WITH RECURSIVE paths(startVertex, endVertex, path) AS (
                SELECT -- define the path as the first e of the traversal
                    id AS startVertex,
                    id AS endVertex,
                    array[id, id] AS path
                    FROM g.v
                UNION ALL
                SELECT -- concatenate new u to the path
                    paths.startVertex AS startVertex,
                    g.u.target AS endVertex,
                    array_append(paths.path, g.u.target) AS path
                    FROM paths
                    JOIN g.u ON paths.endVertex = g.u.source
                -- Prevent adding a repeated v to the path.
                -- This ensures that no cycles occur.
                WHERE target != ALL(paths.path)
            )
            SELECT startVertex AS id, min(p) AS component
            FROM (
                SELECT startVertex, endVertex, unnest(path) AS p
                FROM paths
            ) sub
            GROUP BY startVertex
            ORDER BY startVertex
    """)

    print(f"Processing ends at: {now_millis()}")

    if out:
        conn.execute(f"COPY (SELECT id, component FROM wcc ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

def run_nodf(graph, out=None, profile=False, memory_limit=None, threads=None):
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

    conn.execute("""
        CREATE TABLE wcc AS
        SELECT id, id as prev, id as curr
        FROM g.v
    """)

    while True:
        conn.execute("""
                CREATE TABLE wcc_next AS
                SELECT
                    self.id,
                    any_value(self.curr) AS prev,
                    coalesce(MIN(neighbour.curr), any_value(self.curr)) AS curr
                FROM wcc self
                LEFT JOIN g.u ON (self.id = g.u.source)
                LEFT JOIN wcc neighbour ON (g.u.target = neighbour.id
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
    print(f"Processing ends at: {end_ms}")
    print(f"Processing time: {end_ms - start_ms}")

    if out:
        conn.execute(f"COPY (SELECT id, curr FROM wcc ORDER BY id ASC) TO '{out}' (DELIMITER ' ', HEADER false)")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument('graph')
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
        run_nodf(args.graph, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt == 'cte':
        run_cte(args.graph, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt == 'using_key_old':
        run_using_key_old(args.graph, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt == 'using_key' or args.using_key:
        run_using_key(args.graph, args.out, args.profile, args.memory_limit, args.threads)
    elif args.alt:
        print(f"unknown alt version {args.alt}")
    else:
        run(args.graph, args.out, args.profile, args.memory_limit, args.threads)
