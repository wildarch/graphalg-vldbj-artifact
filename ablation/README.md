# Ablation Study
`../ablation_bench.py` runs both parts of the ablation study on AvantGraph:

- **Main plot (KGS dataset):** the BFS, CDLP, PR, SSSP and WCC queries (`*_ablation.ipr`) under all combinations of disabled optimizations.
- **LICM plot (BPIC'14 dataset):** the PageRank query (`pr_bpic.ipr`) for a varying number of iterations, with and without loop-invariant code motion.

## Inputs
- The LDBC Graphalytics `kgs` graph (`kgs.v` and `kgs.e`, see `../graphalytics` for download instructions).
- The BPIC'14 CSVs (see `../bpic` for download instructions).
- The AvantGraph docker image as a tarball (see `../snellius/build_avantgraph.sh`).

## Running
From the repository root:

```bash
./ablation_bench.py \
    --graphs-dir ~/Downloads/graphalytics \
    --output ablation.csv \
    --output-bpic licm.csv
```

By default the BPIC'14 CSVs are read from `bpic/data/` and the AvantGraph image from `snellius/avantgraph.tar.gz`.

Run `./ablation_bench.py --help` for all options.
