#!/bin/bash
set -e

# 1. Create an avantgraph docker container (without starting it)
CONTAINER_ID=$(docker create ghcr.io/avantlab/avantgraph:2026-12)

# 2. Export the container's filesystem to a tar.gz file
docker export "$CONTAINER_ID" | gzip > ./snellius/avantgraph.tar.gz

# 3. Remove the container
docker rm "$CONTAINER_ID"