#!/bin/bash
# All files keep the repository layout (-R) under graphalg-paper-artifact/, so
# that default paths in the scripts work on the cluster as well.
rsync -rzhPR \
    graphalytics/ag/graphalytics-1.10.0-avantgraph-0.1.0-SNAPSHOT-bin.tar.gz \
    graphalytics/duckdb/graphalytics-1.10.0-duckdb-0.0.1-SNAPSHOT-bin.tar.gz \
    graphalytics/postgres/graphalytics-1.10.0-postgres-0.0.1-SNAPSHOT-bin.tar.gz \
    graphalytics/umbra/graphalytics-1.10.0-umbra-0.0.1-SNAPSHOT-bin.tar.gz \
    graphalytics/neo4j/graphalytics-1.10.0-neo4j-0.1.0-SNAPSHOT-bin.tar.gz \
    graphalytics/flowlog/graphalytics-1.10.0-flowlog-0.1.0-SNAPSHOT-bin.tar.gz \
    graphalytics/neo4j/pregel-algorithms/build/libs/pregel-algorithms-all.jar \
    snellius/benchmark.properties \
    graphalytics.py \
    snellius/create_venv.sh \
    snellius/avantgraph.tar.gz \
    snellius/umbra.tar.gz \
    snellius/flowlog.tar.gz \
    snellius/install_neo4j.sh \
    snellius/clean_reports.py \
    snellius/jobs \
    ablation_bench.py \
    bpic_bench.py \
    kcore_bench.py \
    mcl_bench.py \
    road_bench.py \
    util \
    ablation/bfs_ablation.ipr \
    ablation/cdlp_ablation.ipr \
    ablation/pr_ablation.ipr \
    ablation/sssp_ablation.ipr \
    ablation/wcc_ablation.ipr \
    ablation/pr_bpic.ipr \
    mcl/mcl.ipr \
    mcl/mcl_input.ipr \
    "bpic/data/Detail Change.csv" \
    "bpic/data/Detail Incident.csv" \
    "bpic/data/Detail Interaction.csv" \
    bpic/wcc.ipr \
    bpic/wcc_input.ipr \
    proteins/complexes.csv \
    road/sssp.ipr \
    dblp/dblp.duckdb \
    dblp/kcore_input.ipr \
    dblp/kcore.ipr \
    snellius:graphalg-paper-artifact/
