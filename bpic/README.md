# Connected Components Analysis over BPIC'14
Rabobank manages changes of their *ConfigurationItem*s and *Service Components* (together `CI_SC`) using an ITIL process.
For each `CI_SC`, the BPIC'14 dataset tracks *interaction*, *incident* and *change* events.
Events are associated with one or more `CI_SC`.

For events that relate to multiple `CI_SC`, we observe that they often refer to the same set of `CI`s, forming clusters.
To find such clusters of `CI`s, we can apply the weakly connected components algorithm.

## Obtaining The Dataset
Go to https://ais.win.tue.nl/bpi/2014/challenge.html.

```bash
mkdir -p bpic/data
cd bpic/data

wget https://ais.win.tue.nl/bpi/2014/detail_change.zip
wget https://ais.win.tue.nl/bpi/2014/detail_incident.zip
wget https://ais.win.tue.nl/bpi/2014/detail_interaction.zip

unzip detail_change.zip
unzip detail_incident.zip
unzip detail_interaction.zip
```

## Running Benchmarks
`../bpic_bench.py` loads the CSVs into DuckDB, and from there into AvantGraph, Umbra and Neo4j.
It then measures the graph construction and WCC times on each system.
From the repository root:

```bash
./bpic_bench.py \
    --systems avantgraph,duckdb,duckdb_using_key,umbra,umbra_using_key,neo4j \
    --neo4j-prefix ~/neo4j-community-2026.10.1 \
    --output bpic.csv
```

By default the CSVs are read from `bpic/data/` and the AvantGraph and Umbra images from `snellius/`.
Run `./bpic_bench.py --help` for all options.
