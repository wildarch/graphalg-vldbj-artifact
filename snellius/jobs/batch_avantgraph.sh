#!/bin/bash
#SBATCH -J e2-ag
#SBATCH -t 1:30:00
#SBATCH -p rome
#SBATCH -c 16
#SBATCH -a 0-16
#SBATCH --mem=50G
#SBATCH --constraint=scratch-node

# We require Python >=3.10 installed:
module load 2025
module load Python/3.13.5-GCCcore-14.3.0
source graphalg-paper-artifact/venv/bin/activate

graphalg-paper-artifact/graphalytics.py \
    --system avantgraph \
    --graphs wiki-Talk,cit-Patents,kgs,dota-league,graph500-22,datagen-7_5-fb,datagen-7_6-fb,datagen-7_7-zf,datagen-7_8-zf,datagen-7_9-fb,graph500-23,graph500-24,datagen-8_0-fb,datagen-8_1-fb,datagen-8_4-fb,datagen-8_2-zf,datagen-8_3-zf \
    --task-id $SLURM_ARRAY_TASK_ID \
    --algorithms BFS,CDLP,PR,SSSP,WCC \
    --reports graphalg-paper-artifact/reports/avantgraph/$SLURM_ARRAY_TASK_ID \
    --reps 3 \
    --avantgraph-tar graphalg-paper-artifact/snellius/avantgraph.tar.gz \
    graphalg-paper-artifact/graphalytics/ag/graphalytics-1.10.0-avantgraph-0.1.0-SNAPSHOT-bin.tar.gz
