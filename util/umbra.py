"""Running Umbra from its docker image tarball.

The tar is extracted into the working directory and the binaries are invoked
through the image's own dynamic linker and libraries.
"""

import subprocess
import tempfile
import time
from contextlib import contextmanager
from pathlib import Path

import psycopg

from util.bench import extract_tar, pick_port, shutdown_server


def _wait_for_umbra(port):
    for _ in range(300):
        try:
            conn = psycopg.connect(host='localhost', port=port,
                                   user='postgres', password='postgres')
            conn.close()
            print("Umbra server ready!")
            return
        except Exception:
            time.sleep(0.1)
    raise RuntimeError("Umbra server did not start in time")


@contextmanager
def umbra_session(tmpdir, umbra_tar):
    """Extract Umbra, create a fresh database and start the server.

    Yields a psycopg connection to the server, and shuts the server down on
    exit. Each session has its own installation and database under tmpdir.
    """
    umbra_root = Path(tempfile.mkdtemp(prefix='umbra-', dir=tmpdir))
    extract_tar(umbra_tar, umbra_root)

    bin_dir = umbra_root / 'usr/local/bin'
    lib_dir = umbra_root / 'lib/x86_64-linux-gnu'
    ld_interpreter = lib_dir / 'ld-linux-x86-64.so.2'

    db_path = umbra_root / 'umbra.db'
    init_sql = umbra_root / 'init.sql'
    init_sql.write_text(
        "ALTER ROLE postgres WITH LOGIN SUPERUSER PASSWORD 'postgres';")
    subprocess.run([
        ld_interpreter, '--library-path', lib_dir,
        bin_dir / 'umbra-sql', '-createdb', db_path, init_sql,
    ], check=True)

    print("Starting Umbra server...")
    port = pick_port()
    server = subprocess.Popen([
        ld_interpreter, '--library-path', lib_dir,
        bin_dir / 'umbra-server', db_path,
        '-address=localhost', f'-port={port}',
    ])
    try:
        _wait_for_umbra(port)
        conn = psycopg.connect(host='localhost', port=port,
                               user='postgres', password='postgres',
                               prepare_threshold=None)
        try:
            yield conn
        finally:
            conn.close()
    finally:
        shutdown_server(server)


def copy_from_duckdb(duckdb_conn, umbra_conn, tmpdir, tables):
    """Copy tables from DuckDB into Umbra via CSV files in tmpdir.

    `tables` maps a table name to its column definitions in Umbra, e.g.
    {'edges': 'src BIGINT, trg BIGINT'}. The columns must be in the same
    order as in DuckDB.
    """
    cur = umbra_conn.cursor()
    for table, columns in tables.items():
        path = tmpdir / f'umbra_{table}.csv'
        duckdb_conn.execute(f"COPY {table} TO '{path}' (HEADER false)")
        cur.execute(f"CREATE TABLE {table}({columns})")
        cur.execute(f"COPY {table} FROM '{path}' "
                    "(FORMAT csv, DELIMITER ',', QUOTE '\"')")
    umbra_conn.commit()
