#!/usr/bin/env python3
"""Run the LDBC Graphalytics benchmark (Exp-2) for one system.

Extracts a Graphalytics distribution tarball into a temporary directory,
configures it from the benchmark.properties template, sets up the system
under test and copies the resulting reports to --reports.
"""
import argparse
import os
import shlex
import shutil
import socket
import subprocess
import sys
import tempfile
import time
from pathlib import Path
from string import Template

from util.avantgraph import setup_avantgraph
from util.bench import ROOT, extract_tar, pick_port, shutdown_server

SNELLIUS = ROOT / 'snellius'


def run_benchmark(graphalytics_dir):
    subprocess.run(['bin/sh/run-benchmark.sh'], cwd=graphalytics_dir)


def write_wrapper(path, command):
    """Write an executable shell script that runs `command` with the
    script's arguments appended."""
    path.write_text(
        '#!/bin/sh\n'
        f'exec {shlex.join(str(c) for c in command)} "$@"\n')
    path.chmod(0o755)


def wait_for_port(port, timeout=60):
    """Wait until a server accepts TCP connections on localhost:port."""
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            socket.create_connection(('localhost', port), timeout=1).close()
            print("server ready!")
            return
        except OSError:
            time.sleep(0.1)
    raise RuntimeError("Server did not start in time")


def run_duckdb(graphalytics_dir):
    run_benchmark(graphalytics_dir)


def run_avantgraph(tmpdir, graphalytics_dir, avantgraph_tar):
    commands = setup_avantgraph(tmpdir, avantgraph_tar)

    # Create wrapper scripts that use the image's linker and libraries
    wrappers_dir = tmpdir / 'ag-wrappers'
    wrappers_dir.mkdir()
    for binary, command in commands.items():
        write_wrapper(wrappers_dir / binary, command)

    # Point the platform configuration at the wrapper scripts
    with open(graphalytics_dir / 'config/platform.properties', 'a') as f:
        f.write('\n')
        for binary in commands:
            f.write(f'platform.avantgraph.{binary} = {wrappers_dir / binary}\n')

    run_benchmark(graphalytics_dir)


def run_umbra(tmpdir, graphalytics_dir, server_port, umbra_tar, memory=None,
              parallel=None):
    umbra_root = tmpdir / 'umbra'
    umbra_root.mkdir()
    extract_tar(umbra_tar, umbra_root)

    bin_dir = umbra_root / 'usr/local/bin'
    lib_dir = umbra_root / 'lib/x86_64-linux-gnu'
    ld_interpreter = lib_dir / 'ld-linux-x86-64.so.2'

    db_path = tmpdir / 'umbra.db'
    subprocess.run([
        ld_interpreter, '--library-path', lib_dir,
        bin_dir / 'umbra-sql', '-createdb', db_path,
        graphalytics_dir / 'bin/sql/init.sql',
    ], check=True)

    # Start Umbra server
    server_env = {}
    if memory:
        server_env['MEMORY'] = memory
    if parallel:
        server_env['PARALLEL'] = str(parallel)
    server = subprocess.Popen([
        ld_interpreter, '--library-path', lib_dir,
        bin_dir / 'umbra-server', db_path,
        '-address=localhost', f'-port={server_port}',
    ], env=server_env)

    try:
        wait_for_port(server_port)
        run_benchmark(graphalytics_dir)
    finally:
        print('stopping server')
        shutdown_server(server)


def run_flowlog(tmpdir, graphalytics_dir, flowlog_tar):
    flowlog_root = tmpdir / 'flowlog'
    flowlog_root.mkdir()
    extract_tar(flowlog_tar, flowlog_root)

    bin_dir = flowlog_root / 'usr/local/bin'
    lib_dir = flowlog_root / 'lib/x86_64-linux-gnu'
    usr_lib_dir = flowlog_root / 'usr/lib/x86_64-linux-gnu'
    ld_interpreter = lib_dir / 'ld-linux-x86-64.so.2'
    library_path = f"{lib_dir}:{usr_lib_dir}"

    # Create wrapper script that uses the image's linker and libraries.
    # benchmark.properties points at this path.
    write_wrapper(tmpdir / 'flowlog-compiler', [
        ld_interpreter, '--library-path', library_path,
        bin_dir / 'flowlog-compiler',
    ])

    run_benchmark(graphalytics_dir)


def wait_for_postgres(psql, host, port):
    for _ in range(100):
        try:
            subprocess.run([
                psql, '-h', host, f'-p{port}', '-d', 'postgres',
                '-c', 'SELECT 1;',
            ], check=True)
            print("server ready!")
            return
        except subprocess.CalledProcessError:
            # Assume server not yet ready
            time.sleep(0.1)
    raise RuntimeError("Server did not start in time")


def run_postgres(tmpdir, graphalytics_dir, server_port, postgres_prefix):
    bin_dir = postgres_prefix / 'bin'
    psql = bin_dir / 'psql'

    pgdata_dir = tmpdir / 'pgdata'
    subprocess.run([bin_dir / 'initdb', f'-D{pgdata_dir}'])

    server = subprocess.Popen([
        bin_dir / 'postgres',
        f'-D{pgdata_dir}',
        '-c', f'unix_socket_directories={pgdata_dir}',
        f'-p{server_port}',
    ])

    try:
        wait_for_postgres(psql, pgdata_dir, server_port)
        for sql in [
            "CREATE ROLE postgres WITH LOGIN SUPERUSER PASSWORD 'postgres'",
            "CREATE DATABASE ldbcsnb",
        ]:
            subprocess.run([
                psql, '-h', pgdata_dir, f'-p{server_port}', '-d', 'postgres',
                '-c', sql,
            ], check=True)

        run_benchmark(graphalytics_dir)
    finally:
        print('stopping server')
        shutdown_server(server)


def run_neo4j(tmpdir, neo4j_prefix, graphalytics_dir):
    # benchmark.properties points at this copy.
    shutil.copytree(neo4j_prefix, tmpdir / 'neo4j')
    run_benchmark(graphalytics_dir)


def main():
    parser = argparse.ArgumentParser()
    # Paths to key resources
    parser.add_argument('graphalytics_tar', type=Path)
    parser.add_argument('--tmpdir', type=Path,
                        default=os.getenv('TMPDIR') or '/tmp')
    parser.add_argument('--benchmark', type=Path,
                        default=SNELLIUS / 'benchmark.properties')
    parser.add_argument('--graphs_dir', type=Path,
                        default=Path.home() / 'graphs')
    parser.add_argument('--reports', type=Path, default=ROOT / 'reports')
    parser.add_argument('--system', default='avantgraph')
    parser.add_argument('--postgres-prefix', type=Path,
                        default='postgresql-15.2/install')
    parser.add_argument('--avantgraph-tar', type=Path,
                        default=SNELLIUS / 'avantgraph.tar.gz')
    parser.add_argument('--umbra-tar', type=Path,
                        default=SNELLIUS / 'umbra.tar.gz')
    parser.add_argument('--flowlog-tar', type=Path,
                        default=SNELLIUS / 'flowlog.tar.gz')
    parser.add_argument('--neo4j-prefix', type=Path,
                        default=Path.home() / 'neo4j-community-2026.10.1')
    # Configure the benchmark
    parser.add_argument('--graphs', default='example-directed')
    parser.add_argument('--task-id', type=int)
    parser.add_argument('--algorithms', default='BFS,CDLP,PR,SSSP,WCC')
    parser.add_argument('--reps', type=int, default=1)
    parser.add_argument('--using-key', action=argparse.BooleanOptionalAction)
    parser.add_argument('--memory')
    parser.add_argument('--threads', type=int, default=16)
    parser.add_argument('--alt')
    args = parser.parse_args()

    benchmark_tmpl = Template(args.benchmark.read_text())

    with tempfile.TemporaryDirectory(dir=args.tmpdir) as tmpdir:
        tmpdir = Path(tmpdir)
        print(f"extract {args.graphalytics_tar} to {tmpdir}")
        extract_tar(args.graphalytics_tar, tmpdir)

        # Get the name of the folder inside the extracted tar
        graphalytics_dir = args.graphalytics_tar.name.removesuffix(
            '-bin.tar.gz')
        graphalytics_dir = tmpdir / graphalytics_dir

        print('configuring benchmark')
        shutil.copytree(graphalytics_dir / 'config-template',
                        graphalytics_dir / 'config')

        server_port = pick_port()

        flowlog_cache = tmpdir / 'flowlog-cache'
        flowlog_cache.mkdir()

        graphs = args.graphs.split(',')
        if args.task_id is not None:
            graphs = [graphs[args.task_id]]
        (graphalytics_dir / 'config/benchmark.properties').write_text(
            benchmark_tmpl.substitute(
                neo4jprefix=tmpdir / 'neo4j',
                graphs=','.join(graphs),
                algorithms=args.algorithms,
                repetitions=args.reps,
                graphs_dir=args.graphs_dir,
                portexec=pick_port(),
                portrun=pick_port(),
                portserv=server_port,
                porthttp=pick_port(),
                using_key='true' if args.using_key else 'false',
                flowlog_compiler=tmpdir / 'flowlog-compiler',
                flowlog_cache=flowlog_cache,
                threads=args.threads,
                memory=args.memory or '',
                alt=args.alt or ''))

        print('running benchmark')
        if args.system == 'duckdb':
            run_duckdb(graphalytics_dir)
        elif args.system == 'avantgraph':
            run_avantgraph(tmpdir, graphalytics_dir, args.avantgraph_tar)
        elif args.system == 'postgres':
            run_postgres(tmpdir, graphalytics_dir, server_port,
                         args.postgres_prefix)
        elif args.system == 'umbra':
            run_umbra(tmpdir, graphalytics_dir, server_port, args.umbra_tar,
                      args.memory, args.threads)
        elif args.system == 'neo4j':
            run_neo4j(tmpdir, args.neo4j_prefix, graphalytics_dir)
        elif args.system == 'flowlog':
            run_flowlog(tmpdir, graphalytics_dir, args.flowlog_tar)
        else:
            print(f"Unsupported system: {args.system}")
            sys.exit(1)

        print(f'copying reports to {args.reports}')
        shutil.copytree(graphalytics_dir / 'report', args.reports,
                        dirs_exist_ok=True)


if __name__ == '__main__':
    main()
