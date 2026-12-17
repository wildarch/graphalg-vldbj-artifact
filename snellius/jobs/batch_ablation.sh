#!/bin/bash
#SBATCH -J ablation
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

graphalg-paper-artifact/ablation_bench.py \
    --reps 3 \
    --avantgraph-tar graphalg-paper-artifact/snellius/avantgraph.tar.gz \
    --graphs-dir $HOME/graphs \
    --data-dir graphalg-paper-artifact/bpic/data \
    --output graphalg-paper-artifact/real-world/ablation.csv \
    --output-bpic graphalg-paper-artifact/real-world/ablation-licm.csv \