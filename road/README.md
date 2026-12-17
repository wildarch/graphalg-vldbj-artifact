# Shortest Paths in a Road Network

## Obtaining The Dataset
Download the original graph:

```bash
cd road/
wget https://suitesparse-collection-website.herokuapp.com/MM/GAP/GAP-road.tar.gz
tar xvf GAP-road.tar.gz
```

## Running Benchmarks
`../road_bench.py` loads the graph into DuckDB, and from there into AvantGraph, Umbra and Neo4j.
It then measures the SSSP time for the 64 source vertices in `GAP-road_sources.mtx` on each system.
From the repository root:

```bash
./road_bench.py \
    --systems avantgraph,duckdb,duckdb_using_key,umbra,umbra_using_key,neo4j \
    --neo4j-prefix ~/neo4j-community-2026.10.1 \
    --output road.csv
```

By default the graph is read from `road/GAP-road/` and the AvantGraph and Umbra images from `snellius/`.
Run `./road_bench.py --help` for all options.
