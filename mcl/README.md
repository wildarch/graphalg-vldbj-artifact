# Markov Clustering on Protein Complexes
Runs 20 iterations of Markov Clustering (MCL) on a graph of proteins, where two proteins are adjacent if they belong to the same complex.

- `mcl.ipr` builds this co-membership graph and runs MCL on it in AvantGraph.
- `mcl_input.ipr` only builds the co-membership graph, to measure the graph construction time.

## Dataset
The dataset is included in this repository as `../proteins/complexes.csv`, see `../proteins/README.md` for its source.

## Running Benchmarks
`../mcl_bench.py` loads the CSV into DuckDB, and from there into AvantGraph, Umbra and Neo4j.
It then verifies each system against DuckDB and measures the graph construction and MCL times.
From the repository root:

```bash
./mcl_bench.py \
    --systems avantgraph,duckdb,umbra,neo4j \
    --neo4j-prefix ~/neo4j-community-2026.10.1 \
    --output proteins.csv
```

By default the AvantGraph and Umbra images are read from `snellius/`.
Run `./mcl_bench.py --help` for all options.
