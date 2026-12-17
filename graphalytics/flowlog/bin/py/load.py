#!/usr/bin/env python3
from pathlib import Path
import argparse
import duckdb
import shutil
import subprocess
import os

def run(conn, vertices_path, edges_path, weighted=False, undirected=False):
    conn.execute("DROP TABLE IF EXISTS v")
    conn.execute("DROP TABLE IF EXISTS e")
    conn.execute("DROP TABLE IF EXISTS u")

    # Create vertices table
    conn.execute("CREATE TABLE v(id INT64)")
    conn.execute(f"COPY v (id) FROM '{vertices_path}'")

    # Create edges table
    loader_conf = "(DELIMITER ' ', FORMAT csv)"
    if weighted:
        conn.execute("CREATE TABLE e(source INT64, target INT64, weight DOUBLE)")
        conn.execute(f"COPY e (source, target, weight) FROM '{edges_path}' {loader_conf}")
        if undirected:
            # For undirected graphs only one way is stored.
            # Also copy the reverse direction.
            conn.execute(f"COPY e (target, source, weight) FROM '{edges_path}' {loader_conf}")
    else:
        conn.execute("CREATE TABLE e(source INT64, target INT64)")
        conn.execute(f"COPY e (source, target) FROM '{edges_path}' {loader_conf}")
        if undirected:
            # For undirected graphs only one way is stored.
            # Also copy the reverse direction.
            conn.execute(f"COPY e (target, source) FROM '{edges_path}' {loader_conf}")

    # Create undirected table
    conn.execute("CREATE TABLE u(source INT64, target INT64, freq INT64)")
    if undirected:
        # Just a copy of e
        conn.execute("INSERT INTO u SELECT source, target, 1 FROM e")
    else:
        # Also needs a reverse copy
        conn.execute("""
            INSERT INTO u
            SELECT source, target, COUNT(*)
            FROM (
                SELECT source, target 
                FROM e
                UNION ALL
                SELECT target, source
                FROM e
            )
            GROUP BY 1, 2
        """)

    conn.execute(f"COPY v TO '{output_dir / 'Vertices.csv'}' (FORMAT csv, HEADER false)")
    conn.execute(f"COPY e TO '{output_dir / 'Edges.csv'}' (FORMAT csv, HEADER false)")
    conn.execute(f"COPY u TO '{output_dir / 'Undirected.csv'}' (FORMAT csv, HEADER false)")

    conn.execute("DROP TABLE v")
    conn.execute("DROP TABLE e")
    conn.execute("DROP TABLE u")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument('output_dir')
    parser.add_argument('--vertices', required=True)
    parser.add_argument('--edges', required=True)
    parser.add_argument('--weighted', action=argparse.BooleanOptionalAction)
    parser.add_argument('--undirected', action=argparse.BooleanOptionalAction)

    args = parser.parse_args()

    output_dir = Path(args.output_dir)
    vertices_file = Path(args.vertices)
    edges_file = Path(args.edges)

    output_dir.mkdir(parents=True, exist_ok=True)
    dbfile = output_dir / 'scratch.duckdb'
    with duckdb.connect(dbfile) as conn:
        run(conn, args.vertices, args.edges, args.weighted, args.undirected)

    os.remove(dbfile)
