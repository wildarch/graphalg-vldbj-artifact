#!/bin/bash
#SBATCH -J dbg-n4j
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
    --system neo4j \
    --graphs kgs \
    --algorithms BFS,CDLP,PR,SSSP,WCC \
    --reports graphalg-paper-artifact/reports/debug-neo4j \
    --reps 1 \
    --neo4j-prefix $HOME/neo4j-community-2026.10.1/ \
    graphalg-paper-artifact/graphalytics/neo4j/graphalytics-1.10.0-neo4j-0.1.0-SNAPSHOT-bin.tar.gz
