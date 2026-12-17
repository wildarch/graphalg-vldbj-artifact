#!/bin/bash
#SBATCH -J proteins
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

graphalg-paper-artifact/mcl_bench.py \
    --output graphalg-paper-artifact/real-world/proteins.csv \
    --reps 3 \
    --umbra-tar graphalg-paper-artifact/snellius/umbra.tar.gz \
    --neo4j-prefix $HOME/neo4j-community-2026.10.1/ \
    --avantgraph-tar graphalg-paper-artifact/snellius/avantgraph.tar.gz