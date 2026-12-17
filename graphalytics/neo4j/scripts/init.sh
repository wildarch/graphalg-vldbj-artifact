#!/bin/bash

set -eo pipefail

GRAPHS_DIR=${1:-~/graphs}
NEO4J_DIR=${2:-~/neo4j-community-2026.10.1}

rootdir="$( cd "$( dirname "${BASH_SOURCE[0]:-${(%):-%x}}" )" >/dev/null 2>&1 && pwd )/.."
cd ${rootdir}
. scripts/project-vars.sh

rm -rf ${PROJECT}
mvn package -Dmaven.buildNumber.doCheck=false
tar xf ${PROJECT}-bin.tar.gz
cd ${PROJECT}

cp -r config-template config
# set directories
sed -i.bkp "s|^graphs.root-directory =$|graphs.root-directory = ${GRAPHS_DIR}|g" config/benchmark.properties
sed -i.bkp "s|^graphs.validation-directory =$|graphs.validation-directory = ${GRAPHS_DIR}|g" config/benchmark.properties

sed -i.bkp "s|^# platform.neo4j.install-directory =$|platform.neo4j.install-directory = ${NEO4J_DIR}|g" config/platform.properties
