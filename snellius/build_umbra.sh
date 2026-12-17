#!/bin/bash
set -e

# 1. Create an umbra docker container (without starting it)
CONTAINER_ID=$(docker create umbradb/umbra:26.11)

# 2. Export the container's filesystem to a tar.gz file
docker export "$CONTAINER_ID" | gzip > ./snellius/umbra.tar.gz

# 3. Remove the container
docker rm "$CONTAINER_ID"