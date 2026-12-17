#!/bin/bash
rm -rf ./venv
python3 -m venv ./venv
./venv/bin/pip install duckdb==2.0.0 "psycopg[binary]" pandas numpy jproperties neo4j
