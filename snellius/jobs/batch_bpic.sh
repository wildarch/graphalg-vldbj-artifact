#!/bin/bash
#SBATCH -J bpic
#SBATCH -t 0:30:00
#SBATCH -p rome
#SBATCH -c 16
#SBATCH --mem=50G
#SBATCH --constraint=scratch-node

# We require Python >=3.10 installed:
module load 2025
module load Python/3.13.5-GCCcore-14.3.0
source graphalg-paper-artifact/venv/bin/activate
mkdir -p graphalg-paper-artifact/real-world

graphalg-paper-artifact/bpic_bench.py \
    --data-dir graphalg-paper-artifact/bpic/data \
    --system avantgraph,neo4j,duckdb,duckdb_using_key,umbra,umbra_using_key \
    --reps 3 \
    --avantgraph-tar graphalg-paper-artifact/snellius/avantgraph.tar.gz \
    --umbra-tar graphalg-paper-artifact/snellius/umbra.tar.gz \
    --neo4j-prefix $HOME/neo4j-community-2026.10.1/ \
    --output graphalg-paper-artifact/real-world/bpic.csv \