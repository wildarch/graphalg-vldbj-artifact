# Graphalg Paper Artifact
This repository contains the artifacts for the paper *Algorithm Support for Graph Databases, Done Right*.

Experiments are contained in the following directories.
Each directory has a dedicated `README.md` that explains how to run that particular experiment.
- `graphalytics/` experimental setup for LDBC Graphalytics (Exp-2)
- `ablation/` Ablation study (Exp-3)
- `bpic/` WCC on BPIC (Exp-1)
- `road/` SSSP on GAP-road (Exp-1)
- `dblp/` K-core decomposition on DBLP (Exp-1)
- `mcl/` Markov Clustering (Exp-1), and the dataset under `proteins/`

`snellius/README.md` directory describes how to setup an environment on a slurm cluster that can run all of the experiments.

Experiment orchestration scripts are:
- `bpic_bench.py` (Exp-1)
- `road_bench.py` (Exp-1)
- `kcore_bench.py` (Exp-1)
- `mcl_bench.py` (Exp-1)
- `graphalytics.py` (Exp-2)
- `ablation_bench.py` (Exp-3)

The `*_bench.py` scripts share code through the `util/` package, and read their queries and datasets from the experiment directories by default.
The scripts can be used locally as well as on the cluster by setting the flags to the correct input/output paths.

# Source Code Availability
Source code for AvantGraph is currently not publicly available.
However, source code for the GraphAlg compiler (as a standalone library) is available [here](https://github.com/wildarch/graphalg).