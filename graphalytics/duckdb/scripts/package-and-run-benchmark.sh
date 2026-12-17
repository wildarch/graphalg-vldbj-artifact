#!/bin/bash

set -eu
set -o pipefail

rootdir="$( cd "$( dirname "${BASH_SOURCE[0]:-${(%):-%x}}" )" >/dev/null 2>&1 && pwd )/.."
cd ${rootdir}
. scripts/project-vars.sh

scripts/init.sh "$@"
cd graphalytics-${GRAPHALYTICS_VERSION}-duckdb-${PROJECT_VERSION}

bin/sh/run-benchmark.sh
