# Neo4j Pregel driver for LDBC Graphalytics

Platform driver for the [LDBC Graphalytics benchmark](https://graphalytics.org) using Neo4j.

To execute the Graphalytics benchmark on Neo4j, follow the steps in the Graphalytics tutorial on [Running Benchmark](https://github.com/ldbc/ldbc_graphalytics/wiki/Manual%3A-Running-Benchmark) with the Neo4j-specific instructions listed below.

### Dependencies

On Debian/Fedora-based Linux distributions, you may install the prerequisite packages and dependencies listed below using a singe command:

```
scripts/install-dependencies.sh
```

#### Prerequisite packages

Make sure you have the following software packages installed:

* Apache Maven 3+
* Python 3.8+
* DuckDB Python package (`duckdb`)

On Linux, you may use the following script to install these dependencies:

```bash
scripts/install-prerequisites.sh
```

1. To initialize the benchmark package, run:

    ```bash
    scripts/init.sh ${GRAPHS_DIR} ${NEO4J_DIR}
    ```

    where

    * `GRAPHS_DIR` is the directory of the graphs and the validation data. The argument is optional and its default value is `~/graphs`.
    * `NEO4J_DIR` is the absolute path of the Neo4j installation directory. The argument is optional and its default value is `~/neo4j-community-2026.10.1`. Version 2026.10.1 is supported.

    This script creates a Maven package (`graphalytics-${GRAPHALYTICS_VERSION}-neo4j-${PROJECT_VERSION}.tar.gz`). Then, it decompresses the package, initializes a configuration directory `config` (based on the content of the `config-template` directory) and sets default values of the directories (see above).

2. Navigate to the directory created by the `init.sh` script:

    ```bash
    cd graphalytics-*-neo4j-*/
    ```

3. Edit the configuration files (e.g. graphs to be included in the benchmark) in the `config` directory.

    * To conduct benchmark runs, edit the `config/benchmark.properties` file and replace the `include = benchmarks/custom.properties` to select the dataset size you wish to use, e.g. `include = benchmarks/xl.properties`

4. Run the benchmark with the following command:

    ```bash
    bin/sh/run-benchmark.sh
    ```

### Neo4j Settings
To `conf/neo4j.conf` add:

```
dbms.security.procedures.unrestricted=gds.*,graphalytics.*
initial.dbms.default_database=graphalytics
dbms.security.auth_enabled=false
```

Build and copy the pregel algorithms jar to `plugins/`
Also copy `APOC` from labs to plugins.

To `conf/apoc.conf` add:

```
apoc.export.file.enabled=true
```

### Neo4j installation
Go to https://neo4j.com/graph-data-science-software/.
Download the GDS library (2026.10.1) and Neo4j database (2026.10.1).

Configure the settings as above.

Start the server:
```
./bin/neo4j-admin server console
```

