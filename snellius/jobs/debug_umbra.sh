#!/bin/bash
#SBATCH -J dbg-umb
#SBATCH -t 0:10:00
#SBATCH -p rome
#SBATCH -c 16
#SBATCH --mem=50G
#SBATCH --constraint=scratch-node

# We require Python >=3.10 installed:
module load 2025
module load Python/3.13.5-GCCcore-14.3.0
source graphalg-paper-artifact/venv/bin/activate

graphalg-paper-artifact/graphalytics.py \
    --system umbra \
    --graphs kgs \
    --algorithms BFS,CDLP,PR,SSSP,WCC \
    --reports graphalg-paper-artifact/reports/debug-umbra \
    --reps 1 \
    --memory 32G \
    --threads 16 \
    graphalg-paper-artifact/graphalytics/umbra/graphalytics-1.10.0-umbra-0.0.1-SNAPSHOT-bin.tar.gz
