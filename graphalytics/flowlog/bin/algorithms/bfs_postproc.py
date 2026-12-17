#!/usr/bin/env python3
from pathlib import Path
import argparse
import duckdb
import shutil
import subprocess
import os

def run(conn, vertices_file, output_file):
    print(f'post-processing {vertices_file} {output_file}')
    output_dir = output_file.parent

    vertices = conn.sql(f"""
        SELECT id
        FROM read_csv('{vertices_file}', columns = {{'id': 'int64'}})
    """)

    input = output_dir / 'dist.csv'
    input = conn.sql(f"""
        SELECT id, dist
        FROM read_csv('{input}', delim = '\t', columns = {{'id': 'string', 'dist': 'int64'}})
    """)

    with_unreachable = conn.sql("""
        SELECT id, coalesce(dist, 9223372036854775807::int64) AS dist
        FROM vertices
        LEFT JOIN input USING (id)
    """)

    conn.execute(f"""
        COPY with_unreachable TO '{output_file}' WITH (FORMAT csv, HEADER false, DELIMITER ' ')
    """)

    # Don't need sparse csv anymore
    os.unlink(output_dir / 'dist.csv')

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument('vertices_file')
    parser.add_argument('output_file')
    args = parser.parse_args()

    vertices_file = Path(args.vertices_file)
    output_file = Path(args.output_file)

    with duckdb.connect() as conn:
        run(conn, vertices_file, output_file)
