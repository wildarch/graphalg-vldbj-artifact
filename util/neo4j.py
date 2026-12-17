"""Running Neo4j from an existing installation prefix.

The prefix must have the GDS and pregel-algorithms plugins installed (like
`snellius/install_neo4j.sh` sets up).
"""

import re
import shutil
import subprocess
import tempfile
import time
from contextlib import contextmanager
from pathlib import Path

from neo4j import GraphDatabase

from util.bench import now_millis, pick_port, shutdown_server


def export_csv(conn, select_sql, path):
    """Write the result of a DuckDB query to a CSV file for neo4j-admin
    import. Column names carry the import types, e.g. "vertexId:ID(Person)"."""
    conn.execute(f"COPY ({select_sql}) TO '{path}' (HEADER)")


def _configure(conf_path, http_port, bolt_port):
    """Add the settings needed by the benchmark and set the ports."""
    settings = [
        "dbms.security.procedures.unrestricted=gds.*,graphalytics.*",
        "initial.dbms.default_database=graphalytics",
        "dbms.security.auth_enabled=false",
    ]
    text = conf_path.read_text()
    for s in settings:
        key = s.split('=')[0]
        if key not in text:
            text += '\n' + s + '\n'

    out = []
    http_set = bolt_set = False
    for line in text.splitlines():
        if re.match(r'^\s*server\.http\.listen_address\s*=', line):
            out.append(f'server.http.listen_address=127.0.0.1:{http_port}')
            http_set = True
        elif re.match(r'^\s*server\.bolt\.listen_address\s*=', line):
            out.append(f'server.bolt.listen_address=127.0.0.1:{bolt_port}')
            bolt_set = True
        else:
            out.append(line)
    if not http_set:
        out.append(f'server.http.listen_address=127.0.0.1:{http_port}')
    if not bolt_set:
        out.append(f'server.bolt.listen_address=127.0.0.1:{bolt_port}')
    conf_path.write_text('\n'.join(out) + '\n')


def _wait_for_neo4j(uri):
    for _ in range(600):
        try:
            with GraphDatabase.driver(uri) as driver:
                driver.verify_connectivity()
                print("Neo4j server ready!")
                return
        except Exception:
            time.sleep(0.1)
    raise RuntimeError("Neo4j server did not start in time")


@contextmanager
def neo4j_session(prefix, tmpdir, nodes, rels, id_type='STRING'):
    """Copy the Neo4j prefix, import a graph and start the server.

    `nodes` maps node labels and `rels` relationship types to import CSVs
    (see export_csv). Yields a driver connected to the server, and shuts the
    server down on exit.
    """
    print("Copying Neo4j prefix and importing graph...")
    neo4j_dir = Path(tempfile.mkdtemp(prefix='neo4j-', dir=tmpdir))
    shutil.copytree(prefix, neo4j_dir, dirs_exist_ok=True)
    admin = neo4j_dir / 'bin' / 'neo4j-admin'
    subprocess.run([
        admin, 'database', 'import', 'full', 'graphalytics',
        '--overwrite-destination=true',
        f'--id-type={id_type}',
        *(f'--nodes={label}={path}' for label, path in nodes.items()),
        *(f'--relationships={rel}={path}' for rel, path in rels.items()),
    ], check=True)

    http_port = pick_port()
    bolt_port = pick_port()
    _configure(neo4j_dir / 'conf' / 'neo4j.conf', http_port, bolt_port)
    server = subprocess.Popen([admin, 'server', 'console'])
    try:
        uri = f"bolt://localhost:{bolt_port}"
        _wait_for_neo4j(uri)
        with GraphDatabase.driver(uri) as driver:
            yield driver
    finally:
        shutdown_server(server)


def time_projection(driver, name, project_cypher):
    """Drop the GDS graph `name` if it exists, then project it again with
    `project_cypher`. Returns the projection time in ms."""
    driver.execute_query(f"CALL gds.graph.drop('{name}', false) YIELD graphName")
    start_ms = now_millis()
    driver.execute_query(project_cypher)
    return now_millis() - start_ms
