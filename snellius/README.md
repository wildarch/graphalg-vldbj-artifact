# Snellius Setup
Initial setup (on the login node):
```bash
# On the host
./snellius/sync.sh

cd graphalg-paper-artifact

# We require Python >=3.10 installed:
module load 2025
module load Python/3.13.5-GCCcore-14.3.0

./snellius/create_venv.sh

```

For each batch script:
```bash
source graphalg-paper-artifact/venv/bin/activate
# We require Python >=3.10 installed:
module load 2025
module load Python/3.13.5-GCCcore-14.3.0
```

## AvantGraph
Build the `avantgraph.tar.gz` locally using `build_avantgraph.sh` and push it to the remote.

## FlowLog
Requires rust to be installed:

```bash
curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh
```

Build the `flowlog.tar.gz` locally using `build_flowlog.sh` and push it to the remote.

## PostgreSQL
Build PostgreSQL from source (v15.2).

```bash
wget https://ftp.postgresql.org/pub/source/v15.2/postgresql-15.2.tar.bz2
tar xvf postgresql-15.2.tar.bz2
cd postgresql-15.2/
./configure --without-readline --prefix="$PWD/install" CFLAGS="-std=gnu17 -O2"
make
make install
```

## Graphs
Download graphs of sizes S and M from https://ldbcouncil.org/benchmarks/graphalytics/datasets/.

## Neo4j
Install Neo4j using the `./snellius/install_neo4j.sh` script.
You must have already built the pregel algorithms package.
You must install Java 21 on the host (other versions will not work).

## Umbra
Build the `umbra.tar.gz` locally using `build_umbra.sh` and push it to the remote.