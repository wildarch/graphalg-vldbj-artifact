#!/bin/bash

set -eu
set -o pipefail

cd "$( cd "$( dirname "${BASH_SOURCE[0]:-${(%):-%x}}" )" >/dev/null 2>&1 && pwd )"
cd ..

. scripts/vars.sh

mkdir -p ${POSTGRES_OUTPUT_DATA_DIR}

docker run \
    --rm \
    --publish=${POSTGRES_PORT}:5432 \
    --name ${POSTGRES_CONTAINER_NAME} \
    --ulimit nofile=1048576:1048576 \
    --ulimit memlock=8388608:8388608 \
    --volume=${POSTGRES_INPUT_DATA_DIR}:/input-data:z \
    --volume=${POSTGRES_OUTPUT_DATA_DIR}:/output-data:z \
    umbra-graphalytics
