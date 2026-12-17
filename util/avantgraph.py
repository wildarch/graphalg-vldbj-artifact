"""Running AvantGraph from its docker image tarball.

The tar is extracted into the working directory and the binaries are invoked
through the image's own dynamic linker and libraries. Commands are lists of
arguments meant to be spread into a `subprocess.run` call.
"""

import csv
import io
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

from util.bench import extract_tar


def setup_avantgraph(tmpdir, avantgraph_tar):
    """Extract the AvantGraph docker image.

    Returns a dict mapping binary name ('ag-schema', 'ag-load-graph', 'ag-csr',
    'avantgraph') to a command prefix.
    """
    ag_root = tmpdir / 'avantgraph'
    ag_root.mkdir()
    extract_tar(avantgraph_tar, ag_root)

    bin_dir = ag_root / 'usr/bin'
    lib_dir = ag_root / 'lib/x86_64-linux-gnu'
    usr_lib_dir = ag_root / 'usr/lib/x86_64-linux-gnu'
    ld_interpreter = lib_dir / 'ld-linux-x86-64.so.2'
    library_path = f"{lib_dir}:{usr_lib_dir}"

    return {
        binary: [ld_interpreter, '--library-path', library_path,
                 bin_dir / binary]
        for binary in ['ag-schema', 'ag-load-graph', 'ag-csr', 'avantgraph']
    }


# ---------------------------------------------------------------------------
# Schema and loading
# ---------------------------------------------------------------------------

def create_graph(commands, graph_dir):
    """Create an empty graph, replacing any existing graph in graph_dir."""
    shutil.rmtree(graph_dir, ignore_errors=True)
    subprocess.run([*commands['ag-schema'], 'create-graph', graph_dir],
                   check=True)


def create_vertex_table(commands, graph_dir, label,
                        props=('id=CHAR_STRING',)):
    subprocess.run([
        *commands['ag-schema'], 'create-vertex-table', graph_dir,
        f'--vertex-label={label}',
        *(f'--vertex-property={p}' for p in props),
    ], check=True)


def create_edge_table(commands, graph_dir, label, src, trg, props=()):
    subprocess.run([
        *commands['ag-schema'], 'create-edge-table', graph_dir,
        f'--edge-label={label}',
        f'--src-labels={src}',
        f'--trg-labels={trg}',
        *(f'--edge-property={p}' for p in props),
    ], check=True)


def load_json(commands, conn, graph_dir, select_sql, path, *extra_flags):
    """Write the result of a DuckDB query to a JSON file at `path` and load it
    into the graph.

    The query must return nodes (type, id, labels) or relationships (type,
    label, start, end and optionally properties) in the AvantGraph JSON
    format.
    """
    conn.execute(f"COPY ({select_sql}) TO '{path}' (FORMAT JSON)")
    subprocess.run([
        *commands['ag-load-graph'], '--graph-format=json', *extra_flags,
        path, graph_dir,
    ], check=True)


def load_csr(commands, conn, graph_dir, edge_label, select_sql, path,
             *extra_flags):
    """Write the result of a DuckDB query to a space-separated edge list at
    `path` and load it as a CSR for `edge_label` using ag-csr.

    The query must return the original source and target vertex ids, followed
    by one column per edge property in the order of the edge table schema.
    String properties must not contain whitespace and must be at most 12 bytes
    long.
    """
    conn.execute(f"""
        COPY ({select_sql}) TO '{path}'
        (FORMAT CSV, DELIMITER ' ', HEADER false, QUOTE '')
    """)
    subprocess.run([
        *commands['ag-csr'], f'--edge-label={edge_label}', *extra_flags,
        path, graph_dir,
    ], check=True)


# ---------------------------------------------------------------------------
# Queries
# ---------------------------------------------------------------------------

def run_query(commands, graph_dir, ipr, *, replace=None, experiments=None,
              capture=False):
    """Run an AvantGraph query once.

    `replace` maps strings in the query text to their replacement, e.g. to
    change a hard-coded parameter. `experiments` is passed to
    --enable-experiments. With `capture`, the query output is written to
    stdout as CSV, otherwise it is discarded.

    Returns (execution_ms, stdout). Raises CalledProcessError if AvantGraph
    fails.
    """
    with tempfile.TemporaryDirectory(dir=Path(graph_dir).parent) as tmp:
        if replace:
            query = Path(ipr).read_text()
            for old, new in replace.items():
                query = query.replace(old, new)
            ipr = Path(tmp) / 'query.ipr'
            ipr.write_text(query)

        cmd = [*commands['avantgraph'], graph_dir, ipr,
               '--print-execution-time']
        if capture:
            cmd.append('--output-format=csv')
        else:
            cmd.append('--output-path=/dev/null')
        if experiments:
            cmd.append(f'--enable-experiments={experiments}')
        result = subprocess.run(cmd, capture_output=True, text=True)

    if result.returncode != 0:
        print("AvantGraph failed with exit code", result.returncode)
        print(result.stderr)
        result.check_returncode()

    start = re.search(r"Processing starts at (\d+)", result.stdout)
    end = re.search(r"Processing ends at (\d+)", result.stdout)
    return int(end.group(1)) - int(start.group(1)), result.stdout


def parse_csv_output(stdout, delimiter=','):
    """Parse the CSV rows written by run_query(..., capture=True)."""
    # Skip the leading/trailing marker lines and the execution-time lines.
    data = [
        line for line in stdout.splitlines()
        if line.strip()
        and not line.startswith('-----')
        and not line.startswith('Processing')
    ]
    reader = csv.reader(io.StringIO('\n'.join(data)), delimiter=delimiter)
    return [row for row in reader if row]
