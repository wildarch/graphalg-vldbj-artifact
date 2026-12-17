#!/bin/bash
set -e

# 1. Build the base image
docker build -f snellius/flowlog.Dockerfile -t flowlog .

# 2. Create a docker container (without starting it)
CONTAINER_ID=$(docker create flowlog)

# 3. Export the container's filesystem to a tar.gz file
docker export "$CONTAINER_ID" | gzip > ./snellius/flowlog.tar.gz

# 4. Remove the container
docker rm "$CONTAINER_ID"