# LDBC Graphalytics Benchmarks

## Getting the datasets

```bash
# Test graphs
echo example-directed      && wget -O example-directed.tar.zst     https://datasets.ldbcouncil.org/graphalytics/example-directed.tar.zst     && tar --use-compress-program=unzstd -xvf example-directed.tar.zst
echo example-undirected    && wget -O example-undirected.tar.zst   https://datasets.ldbcouncil.org/graphalytics/example-undirected.tar.zst   && tar --use-compress-program=unzstd -xvf example-undirected.tar.zst
echo test-bfs-directed     && wget -O test-bfs-directed.tar.zst    https://datasets.ldbcouncil.org/graphalytics/test-bfs-directed.tar.zst    && tar --use-compress-program=unzstd -xvf test-bfs-directed.tar.zst
echo test-bfs-undirected   && wget -O test-bfs-undirected.tar.zst  https://datasets.ldbcouncil.org/graphalytics/test-bfs-undirected.tar.zst  && tar --use-compress-program=unzstd -xvf test-bfs-undirected.tar.zst
echo test-cdlp-directed    && wget -O test-cdlp-directed.tar.zst   https://datasets.ldbcouncil.org/graphalytics/test-cdlp-directed.tar.zst   && tar --use-compress-program=unzstd -xvf test-cdlp-directed.tar.zst
echo test-cdlp-undirected  && wget -O test-cdlp-undirected.tar.zst https://datasets.ldbcouncil.org/graphalytics/test-cdlp-undirected.tar.zst && tar --use-compress-program=unzstd -xvf test-cdlp-undirected.tar.zst
echo test-pr-directed      && wget -O test-pr-directed.tar.zst     https://datasets.ldbcouncil.org/graphalytics/test-pr-directed.tar.zst     && tar --use-compress-program=unzstd -xvf test-pr-directed.tar.zst
echo test-pr-undirected    && wget -O test-pr-undirected.tar.zst   https://datasets.ldbcouncil.org/graphalytics/test-pr-undirected.tar.zst   && tar --use-compress-program=unzstd -xvf test-pr-undirected.tar.zst
echo test-lcc-directed     && wget -O test-lcc-directed.tar.zst    https://datasets.ldbcouncil.org/graphalytics/test-lcc-directed.tar.zst    && tar --use-compress-program=unzstd -xvf test-lcc-directed.tar.zst
echo test-lcc-undirected   && wget -O test-lcc-undirected.tar.zst  https://datasets.ldbcouncil.org/graphalytics/test-lcc-undirected.tar.zst  && tar --use-compress-program=unzstd -xvf test-lcc-undirected.tar.zst
echo test-wcc-directed     && wget -O test-wcc-directed.tar.zst    https://datasets.ldbcouncil.org/graphalytics/test-wcc-directed.tar.zst    && tar --use-compress-program=unzstd -xvf test-wcc-directed.tar.zst
echo test-wcc-undirected   && wget -O test-wcc-undirected.tar.zst  https://datasets.ldbcouncil.org/graphalytics/test-wcc-undirected.tar.zst  && tar --use-compress-program=unzstd -xvf test-wcc-undirected.tar.zst
echo test-sssp-directed    && wget -O test-sssp-directed.tar.zst   https://datasets.ldbcouncil.org/graphalytics/test-sssp-directed.tar.zst   && tar --use-compress-program=unzstd -xvf test-sssp-directed.tar.zst
echo test-sssp-undirected  && wget -O test-sssp-undirected.tar.zst https://datasets.ldbcouncil.org/graphalytics/test-sssp-undirected.tar.zst && tar --use-compress-program=unzstd -xvf test-sssp-undirected.tar.zst


# Scale S
echo cit-Patents     && wget -O cit-Patents.tar.zst    https://datasets.ldbcouncil.org/graphalytics/cit-Patents.tar.zst    && tar --use-compress-program=unzstd -xvf cit-Patents.tar.zst
echo datagen-7_5-fb  && wget -O datagen-7_5-fb.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-7_5-fb.tar.zst && tar --use-compress-program=unzstd -xvf datagen-7_5-fb.tar.zst
echo datagen-7_6-fb  && wget -O datagen-7_6-fb.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-7_6-fb.tar.zst && tar --use-compress-program=unzstd -xvf datagen-7_6-fb.tar.zst
echo datagen-7_7-zf  && wget -O datagen-7_7-zf.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-7_7-zf.tar.zst && tar --use-compress-program=unzstd -xvf datagen-7_7-zf.tar.zst
echo datagen-7_8-zf  && wget -O datagen-7_8-zf.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-7_8-zf.tar.zst && tar --use-compress-program=unzstd -xvf datagen-7_8-zf.tar.zst
echo datagen-7_9-fb  && wget -O datagen-7_9-fb.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-7_9-fb.tar.zst && tar --use-compress-program=unzstd -xvf datagen-7_9-fb.tar.zst
echo dota-league     && wget -O dota-league.tar.zst    https://datasets.ldbcouncil.org/graphalytics/dota-league.tar.zst    && tar --use-compress-program=unzstd -xvf dota-league.tar.zst
echo graph500-22     && wget -O graph500-22.tar.zst    https://datasets.ldbcouncil.org/graphalytics/graph500-22.tar.zst    && tar --use-compress-program=unzstd -xvf graph500-22.tar.zst
echo kgs             && wget -O kgs.tar.zst            https://datasets.ldbcouncil.org/graphalytics/kgs.tar.zst            && tar --use-compress-program=unzstd -xvf kgs.tar.zst
echo wiki-Talk       && wget -O wiki-Talk.tar.zst      https://datasets.ldbcouncil.org/graphalytics/wiki-Talk.tar.zst      && tar --use-compress-program=unzstd -xvf wiki-Talk.tar.zst
# Scale M
echo graph500-23     && wget -O graph500-23.tar.zst    https://datasets.ldbcouncil.org/graphalytics/graph500-23.tar.zst    && tar --use-compress-program=unzstd -xvf graph500-23.tar.zst
echo graph500-24     && wget -O graph500-24.tar.zst    https://datasets.ldbcouncil.org/graphalytics/graph500-24.tar.zst    && tar --use-compress-program=unzstd -xvf graph500-24.tar.zst
echo datagen-8_0-fb  && wget -O datagen-8_0-fb.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-8_0-fb.tar.zst && tar --use-compress-program=unzstd -xvf datagen-8_0-fb.tar.zst
echo datagen-8_1-fb  && wget -O datagen-8_1-fb.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-8_1-fb.tar.zst && tar --use-compress-program=unzstd -xvf datagen-8_1-fb.tar.zst
echo datagen-8_2-zf  && wget -O datagen-8_2-zf.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-8_2-zf.tar.zst && tar --use-compress-program=unzstd -xvf datagen-8_2-zf.tar.zst
echo datagen-8_3-zf  && wget -O datagen-8_3-zf.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-8_3-zf.tar.zst && tar --use-compress-program=unzstd -xvf datagen-8_3-zf.tar.zst
echo datagen-8_4-fb  && wget -O datagen-8_4-fb.tar.zst https://datasets.ldbcouncil.org/graphalytics/datagen-8_4-fb.tar.zst && tar --use-compress-program=unzstd -xvf datagen-8_4-fb.tar.zst
```

All commands below assume that the graphs are extracted to `$GRAPHS_DIR`.
Use an absolute path:

```bash
export GRAPHS_DIR=~/graphs
```

## Running with `graphalytics.py`
This is how the experiments in the paper are run.
`../graphalytics.py` takes the distribution tarball of a driver, configures it, starts the system under test if needed, runs the benchmark and copies the reports to `--reports`.

First build the tarball of the driver (requires Maven and Java), for example for AvantGraph:

```bash
cd ag/
./scripts/init.sh $GRAPHS_DIR
```

Then, from the repository root, in a Python environment with the packages listed in `snellius/create_venv.sh`:

```bash
./graphalytics.py \
    --system avantgraph \
    --graphs_dir $GRAPHS_DIR \
    --graphs kgs \
    --algorithms BFS,CDLP,PR,SSSP,WCC \
    --reports reports/avantgraph \
    graphalytics/ag/graphalytics-1.10.0-avantgraph-0.1.0-SNAPSHOT-bin.tar.gz
```

Each system needs the following:

| `--system` | Driver directory | System under test |
|---|---|---|
| `avantgraph` | `ag/` | `--avantgraph-tar`, built with `snellius/build_avantgraph.sh` |
| `duckdb` | `duckdb/` | DuckDB Python package |
| `umbra` | `umbra/` | `--umbra-tar`, built with `snellius/build_umbra.sh` |
| `postgres` | `postgres/` | `--postgres-prefix`, see `snellius/README.md` |
| `neo4j` | `neo4j/` | `--neo4j-prefix`, see [Neo4j](#neo4j) |
| `flowlog` | `flowlog/` | `--flowlog-tar`, built with `snellius/build_flowlog.sh`, and Rust |

FlowLog only supports `BFS`, `SSSP` and `WCC`.
The jobs in `snellius/jobs/` contain the exact flags used for each system.

The remaining sections describe how to run each driver by hand, without `graphalytics.py`.
Paths are relative to this directory.

## AvantGraph
Initialize the benchmark setup:

```bash
cd ag/
./scripts/init.sh $GRAPHS_DIR
cd graphalytics-1.10.0-avantgraph-0.1.0-SNAPSHOT/
```

The driver looks for the AvantGraph binaries on the `PATH`.
If they are elsewhere, set `platform.avantgraph.ag-schema`, `platform.avantgraph.ag-load-graph`, `platform.avantgraph.ag-csr` and `platform.avantgraph.avantgraph` in `config/platform.properties`.

Then modify `config/benchmarks/custom.properties` to select the desired datasets and algorithms to evaluate.
For example:

```bash
benchmark.custom.graphs = kgs
benchmark.custom.algorithms = \
    BFS, \
    CDLP, \
    PR, \
    WCC, \
    SSSP
```

To configure the benchmark for all algorithms on the `kgs` graph.
Now execute the benchmark:

```bash
./bin/sh/run-benchmark.sh
```

Logs will be printed to the console and to `report/*/log/benchmark-full.log`.
A json version is written to `report/*/json/results.json`.

## DuckDB
Initialize the benchmark setup:

```bash
cd duckdb/
./scripts/init.sh $GRAPHS_DIR
cd graphalytics-1.10.0-duckdb-0.0.1-SNAPSHOT/
```

Then proceed as with AvantGraph.

## Umbra
Build the docker image for Umbra and initialize the benchmark setup:

```bash
cd umbra/
docker build -t umbra-graphalytics .
./scripts/init.sh $GRAPHS_DIR
cd graphalytics-1.10.0-umbra-0.0.1-SNAPSHOT/
```

Then start the server, which keeps running in the foreground:

```bash
POSTGRES_INPUT_DATA_DIR=$GRAPHS_DIR ./bin/scripts/start-umbra.sh
```

Now proceed as with AvantGraph in another terminal.

## PostgreSQL
Initialize the benchmark setup:

```bash
cd postgres/
./scripts/init.sh $GRAPHS_DIR
cd graphalytics-1.10.0-postgres-0.0.1-SNAPSHOT/
```

Then start the server:

```bash
POSTGRES_INPUT_DATA_DIR=$GRAPHS_DIR ./bin/scripts/start-postgres.sh

# To stop it later:
./bin/scripts/stop-postgres.sh
```

Now proceed as with AvantGraph.

## FlowLog
Requires Rust and the FlowLog compiler (see `snellius/flowlog.Dockerfile` for the version used).
Initialize the benchmark setup:

```bash
cd flowlog/
./scripts/init.sh $GRAPHS_DIR
cd graphalytics-1.10.0-flowlog-0.1.0-SNAPSHOT/
```

The driver looks for `flowlog-compiler` on the `PATH`.
If it is elsewhere, set `platform.flowlog.compiler` in `config/platform.properties`.

Now proceed as with AvantGraph, selecting only the `BFS`, `SSSP` and `WCC` algorithms.

## Neo4j
Neo4j must be installed manually, and requires Java 21.
Download and extract it to the home directory:

```bash
cd ~
wget https://dist.neo4j.org/neo4j-community-2026.10.1-unix.tar.gz
tar xvf neo4j-community-2026.10.1-unix.tar.gz
```

Copy the GDS plugin that ships with Neo4j into the plugins directory:

```bash
cp ~/neo4j-community-2026.10.1/products/neo4j-graph-data-science-2026.10.1.jar ~/neo4j-community-2026.10.1/plugins/
```

Also copy the apoc plugins:

```bash
cp ~/neo4j-community-2026.10.1/labs/apoc-2026.10.1-core.jar ~/neo4j-community-2026.10.1/plugins/
```

Build the pregel algorithms:

```bash
cd neo4j/pregel-algorithms/
./gradlew shadowJar
```

Copy the resulting jar to the plugins directory, e.g.

```bash
cp build/libs/pregel-algorithms-all.jar ~/neo4j-community-2026.10.1/plugins/
```

To `~/neo4j-community-2026.10.1/conf/neo4j.conf` add:

```
dbms.security.procedures.unrestricted=gds.*,graphalytics.*
initial.dbms.default_database=graphalytics
dbms.security.auth_enabled=false
```

To `~/neo4j-community-2026.10.1/conf/apoc.conf` add:

```
apoc.export.file.enabled=true
```

Initialize the benchmark setup:

```bash
cd neo4j/
./scripts/init.sh $GRAPHS_DIR ~/neo4j-community-2026.10.1
cd graphalytics-1.10.0-neo4j-0.1.0-SNAPSHOT/
```

Now proceed as with AvantGraph.
The benchmarking setup automatically starts and stops Neo4j.
