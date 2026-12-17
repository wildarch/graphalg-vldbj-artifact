#!/bin/bash
#SBATCH -J dbg-flg
#SBATCH -t 1:00:00
#SBATCH -p rome
#SBATCH -c 16
#SBATCH --mem=50G
#SBATCH --constraint=scratch-node

# We require Python >=3.10 installed:
module load 2025
module load Python/3.13.5-GCCcore-14.3.0
source graphalg-paper-artifact/venv/bin/activate

graphalg-paper-artifact/graphalytics.py \
    --system flowlog \
    --graphs kgs \
    --algorithms BFS,SSSP,WCC \
    --reports graphalg-paper-artifact/reports/debug-flowlog \
    --reps 1 \
    --threads 16 \
    graphalg-paper-artifact/graphalytics/flowlog/graphalytics-1.10.0-flowlog-0.1.0-SNAPSHOT-bin.tar.gz
