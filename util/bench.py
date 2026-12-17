"""Plumbing shared by all bench scripts: timing, ports, temporary working
directories, command-line flags and writing the results CSV."""

import argparse
import csv
import os
import subprocess
import tempfile
import time
from contextlib import contextmanager
from pathlib import Path
from socket import socket

ROOT = Path(__file__).resolve().parent.parent


def now_millis():
    return time.time_ns() // 1_000_000


def pick_port():
    with socket() as s:
        s.bind(('', 0))
        return s.getsockname()[1]


def extract_tar(tar_path, dest):
    """Extract a docker image tar.gz into dest."""
    subprocess.run(['tar', 'xf', Path(tar_path).resolve()], cwd=dest,
                   check=True)


def shutdown_server(server):
    """Gracefully terminate a server process, killing it if it hangs."""
    server.terminate()
    try:
        server.wait(timeout=10)
    except subprocess.TimeoutExpired:
        server.kill()
        server.wait()


def time_sql(cur, sql):
    """Run a query on a DuckDB connection or psycopg cursor and return the
    execution time in ms."""
    start_ms = now_millis()
    cur.execute(sql)
    cur.fetchall()
    return now_millis() - start_ms


def add_common_args(parser, output, systems=None):
    """Add the flags shared by the bench scripts.

    `systems` is the default for --systems. Without it, the script only runs
    on AvantGraph and gets no --systems, --umbra-tar or --neo4j-prefix flags.
    """
    if systems is not None:
        parser.add_argument('--systems', default=systems,
                            help='comma-separated list of systems to run '
                                 f'(default: {systems})')
    parser.add_argument('--reps', type=int, default=3,
                        help='number of benchmark repetitions (default: 3)')
    parser.add_argument('--avantgraph-tar', type=Path,
                        default=ROOT / 'snellius' / 'avantgraph.tar.gz',
                        help='path to the AvantGraph docker image tar.gz')
    if systems is not None:
        parser.add_argument('--umbra-tar', type=Path,
                            default=ROOT / 'snellius' / 'umbra.tar.gz',
                            help='path to the Umbra docker image tar.gz')
        parser.add_argument('--neo4j-prefix', type=Path,
                            default=Path.home() / 'neo4j-community-2026.10.1',
                            help='path to the Neo4j installation prefix')
    parser.add_argument('--tmpdir', type=Path,
                        default=os.getenv('TMPDIR') or '/tmp',
                        help='parent directory for the temporary working dir')
    parser.add_argument('--output', type=Path, default=output,
                        help='path of the CSV file to write results to')
    parser.add_argument('--keep-tmp', action='store_true',
                        help='keep the temporary directory after running')


@contextmanager
def working_dir(args):
    """Create the temporary working directory, removing it afterwards unless
    --keep-tmp is given."""
    if args.keep_tmp:
        tmpdir = Path(tempfile.mkdtemp(dir=args.tmpdir)).resolve()
        print(f"Keeping temporary directory at {tmpdir}")
        yield tmpdir
    else:
        with tempfile.TemporaryDirectory(dir=args.tmpdir) as tmp:
            yield Path(tmp).resolve()


def repeat(reps, fn):
    """Call fn `reps` times, returning (run, *fn()) for each run."""
    return [(run, *fn()) for run in range(1, reps + 1)]


def run_systems(args, runners, header):
    """Run the benchmark for each system in --systems and write the results.

    `runners` maps a system name to a function that returns a list of result
    rows. Each row is written to args.output with the system name prepended,
    under the column names in `header` (which excludes 'system').
    """
    rows = []
    for system in args.systems.split(','):
        if system not in runners:
            raise SystemExit(f"Unsupported system: {system}")
        print(f"Benchmarking {system}...")
        for row in runners[system]():
            print('  ' + ', '.join(f'{h}: {v}' for h, v in zip(header, row)))
            rows.append((system, *row))

    with open(args.output, 'w', newline='') as f:
        writer = csv.writer(f)
        writer.writerow(['system', *header])
        writer.writerows(rows)
    print(f"Wrote {len(rows)} rows to {args.output}")
