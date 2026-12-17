# K-Core Decomposition on DBLP
Example application of K-Core on DBLP: https://ieeexplore.ieee.org/document/5992567

## DBLP Source Data
We use the October 2026 snapshot of DBLP: https://drops.dagstuhl.de/entities/artifact/10.4230/dblp.xml.2026-10-03.
It is saved in this directory as `dblp-2026-10-03.xml.gz`.
The schema can be retrieved from https://drops.dagstuhl.de/entities/artifact/10.4230/dblp.xml.dtd.2023-06-28.
It is saved in this directory as `dblp-2023-06-28.dtd`.

The XML is parsed with the official mmdb package (https://dblp.org/src/mmdb-2019-04-29.jar),
saved in this directory as `mmdb-2019-04-29.jar`.

## Loading into DuckDB
First export persons, publications and authorship to CSV, identified by their DBLP keys.
mmdb keeps the full dataset in memory, this needs ~15GB and takes ~5 minutes:

```bash
java -Xmx18G -DentityExpansionLimit=10000000 -cp mmdb-2019-04-29.jar DblpExport.java \
    dblp-2026-10-03.xml.gz dblp-2023-06-28.dtd export/
```

Then load the CSVs into DuckDB, assigning numeric IDs ordered by DBLP key:

```bash
python3 load.py --input-dir export/ --output dblp.duckdb
```

This creates the following schema:

```sql
CREATE TABLE Publication(publication_id BIGINT, key TEXT, title TEXT);
CREATE TABLE Person(person_id BIGINT, name TEXT, key TEXT);
CREATE TABLE HasAuthor(publication_id BIGINT, person_id BIGINT);
```

## Running Benchmarks
`../kcore_bench.py` copies these tables into its own DuckDB database, and from there loads them into AvantGraph, Umbra and Neo4j.
It then verifies each system against DuckDB and measures the co-author graph construction and K-Core times.
From the repository root:

```bash
./kcore_bench.py \
    --k 2 5 10 20 \
    --neo4j-prefix ~/neo4j-community-2026.10.1 \
    --output dblp-kcore.csv
```

By default the DBLP tables are read from `dblp/dblp.duckdb` and the AvantGraph and Umbra images from `snellius/`.
Run `./kcore_bench.py --help` for all options.
