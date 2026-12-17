#!/usr/bin/env python3
"""Fully automate the ablation study described in ablation/README.md.

Two parts:

1. Main plot (KGS dataset): load the LDBC Graphalytics `kgs` graph into
   AvantGraph, then run the BFS, CDLP, PR, SSSP and WCC queries under 12
   experiment configurations (every combination of the optimizations in
   OPTIMIZATION_FLAGS disabled, skipping redundant ones). Writes one CSV with columns
   `experiment`, `algorithm`, `proc_time`, `oom`.

2. LICM plot (BPIC'14 dataset): load the raw BPIC'14 CSVs into AvantGraph,
   then run the PageRank query with varying iteration counts, both with the
   default optimizations and with `DisableLoopInvariantCodeMotion`. Writes
   another CSV with columns `experiment`, `iterations`, `proc_time`.

The AvantGraph binaries are taken from a docker-image tar.gz (like
`snellius/avantgraph.tar.gz`, see util/).
"""

import argparse
import csv
import itertools
import statistics
import subprocess
from pathlib import Path

import duckdb

from util import avantgraph, bench, bpic

HERE = Path(__file__).resolve().parent


# ---------------------------------------------------------------------------
# KGS loading
# ---------------------------------------------------------------------------

def load_kgs(commands, graph_dir, vertices_file, edges_file):
    """Load the kgs graph into AvantGraph.

    The kgs graph is weighted and undirected.
    """
    print("Initialize KGS schema")
    avantgraph.create_graph(commands, graph_dir)
    avantgraph.create_vertex_table(commands, graph_dir, 'evlp_vertex',
                                   props=['orig_id=U64'])
    avantgraph.create_edge_table(commands, graph_dir, 'evlp_edge',
                                 'evlp_vertex', 'evlp_vertex',
                                 props=['weight=F64'])

    print("Load KGS vertices")
    subprocess.run([
        *commands['ag-load-graph'], '--graph-format=evlp_vertex',
        vertices_file, graph_dir,
    ], check=True)

    print("Load KGS edges...")
    subprocess.run([
        *commands['ag-csr'], '--edge-label=evlp_edge',
        '--undirected',
        edges_file, graph_dir,
    ], check=True)


# ---------------------------------------------------------------------------
# Main ablation (KGS)
# ---------------------------------------------------------------------------

ALGORITHMS = ['bfs', 'cdlp', 'pr', 'sssp', 'wcc']

OPTIMIZATION_FLAGS = [
    'DisableSparsityAnalysis',
    'DisableLoopInvariantCodeMotion',
    'DisableLoopAggregation',
    'DisableLoopDelta',
]

# Every combination of disabled optimizations: the baseline (none disabled),
# then each single flag, each pair, and so on. DisableLoopAggregation implies
# DisableLoopDelta, so combinations containing both are redundant and skipped.
EXPERIMENTS = [
    ','.join(combo)
    for n in range(len(OPTIMIZATION_FLAGS) + 1)
    for combo in itertools.combinations(OPTIMIZATION_FLAGS, n)
    if not {'DisableLoopAggregation', 'DisableLoopDelta'} <= set(combo)
]


def run_main_ablation(commands, graph_dir, query_dir, reps):
    """Run the KGS ablation and return a list of result rows.

    Each row is (experiment, algorithm, proc_time, oom).
    """
    rows = []
    for exp in EXPERIMENTS:
        print(f"Begin experiments '{exp}'")
        for alg in ALGORITHMS:
            if alg in ['cdlp', 'pr'] and 'DisableSparsityAnalysis' in exp.split(','):
                # Stop killing the script by getting the OOM killer involved.
                print(f"assuming OOM on {alg} with experiment {exp}")
                rows.append((exp, alg, None, True))
                continue

            query_path = query_dir / f'{alg}_ablation.ipr'
            print(f"Running {alg} for {reps} repetitions...")
            try:
                times = []
                for _ in range(reps):
                    time_ms, _ = avantgraph.run_query(
                        commands, graph_dir, query_path, experiments=exp)
                    print(f"Took {time_ms} milliseconds")
                    times.append(time_ms)
                median = statistics.median(times)
                rows.append((exp, alg, median, False))
                print(f"Median {alg} time: {median}")
            except subprocess.CalledProcessError:
                print(f"OOM on {alg} with experiment {exp}")
                rows.append((exp, alg, None, True))
    return rows


# ---------------------------------------------------------------------------
# LICM ablation (BPIC'14)
# ---------------------------------------------------------------------------

LICM_EXPERIMENT = 'DisableLoopInvariantCodeMotion'
ITER_SETTINGS = [1, 2, 4, 8, 16, 32, 64, 128]


def run_licm_ablation(commands, graph_dir, query_path, reps):
    """Run the BPIC'14 PR ablation and return a list of result rows.

    Each row is (experiment, iterations, proc_time).
    """
    rows = []
    for exp in ['', LICM_EXPERIMENT]:
        label = 'baseline' if exp == '' else 'no_licm'
        print(f"Begin experiments '{label}'")
        for iters in ITER_SETTINGS:
            times = []
            for _ in range(reps):
                # The query has a hard-coded int(10) iteration count.
                time_ms, _ = avantgraph.run_query(
                    commands, graph_dir, query_path,
                    replace={'int(10)': f'int({iters})'}, experiments=exp)
                times.append(time_ms)
            median = statistics.median(times)
            print(f"Median {label} for {iters}: {median}")
            rows.append((label, iters, median))
    return rows


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

def main():
    parser = argparse.ArgumentParser(
        description="Automate the ablation study (KGS main plot + BPIC'14 "
                    "LICM plot) on AvantGraph")
    parser.add_argument('--graphs-dir', type=Path,
                        default=Path.home() / 'Downloads' / 'graphalytics',
                        help='directory containing the graphalytics datasets '
                             '(default: ~/Downloads/graphalytics)')
    parser.add_argument('--data-dir', type=Path, default=HERE / 'bpic' / 'data',
                        help='directory containing the BPIC\'14 CSVs '
                             '(Detail Change.csv, Detail Incident.csv, '
                             'Detail Interaction.csv)')
    parser.add_argument('--output-bpic', type=Path, default='ablation_pr_bpic.csv',
                        help='path of the CSV file for the BPIC\'14 PR results')
    bench.add_common_args(parser, output='ablation_results.csv')
    args = parser.parse_args()

    # Passed to ag-load-graph / ag-csr, so make them absolute.
    kgs_v = (args.graphs_dir / 'kgs.v').resolve()
    kgs_e = (args.graphs_dir / 'kgs.e').resolve()
    if not kgs_v.exists() or not kgs_e.exists():
        print(f"KGS graph files not found in {args.graphs_dir}")
        raise SystemExit(1)
    bpic.check_bpic_files(args.data_dir)

    with bench.working_dir(args) as tmpdir:
        commands = avantgraph.setup_avantgraph(tmpdir, args.avantgraph_tar)
        query_dir = HERE / 'ablation'

        # --- Main plot: KGS ---
        kgs_graph_dir = tmpdir / 'kgs-graph'
        load_kgs(commands, kgs_graph_dir, kgs_v, kgs_e)
        main_rows = run_main_ablation(commands, kgs_graph_dir, query_dir,
                                      args.reps)

        with open(args.output, 'w', newline='') as f:
            writer = csv.writer(f)
            writer.writerow(['experiment', 'algorithm', 'proc_time', 'oom'])
            writer.writerows(main_rows)
        print(f"Wrote {len(main_rows)} rows to {args.output}")

        # --- LICM plot: BPIC'14 ---
        bpic_graph_dir = tmpdir / 'bpic14-graph'
        with duckdb.connect(str(tmpdir / 'bpic14.duckdb')) as conn:
            print("Loading raw BPIC'14 CSVs into DuckDB...")
            bpic.load_bpic_duckdb(conn, args.data_dir)
            bpic.load_bpic_avantgraph(commands, conn, bpic_graph_dir, tmpdir)

        bpic_rows = run_licm_ablation(commands, bpic_graph_dir,
                                      query_dir / 'pr_bpic.ipr', args.reps)

        with open(args.output_bpic, 'w', newline='') as f:
            writer = csv.writer(f)
            writer.writerow(['experiment', 'iterations', 'proc_time'])
            writer.writerows(bpic_rows)
        print(f"Wrote {len(bpic_rows)} rows to {args.output_bpic}")


if __name__ == '__main__':
    main()
