#!/bin/bash
set -e

wget https://dist.neo4j.org/neo4j-community-2026.10.1-unix.tar.gz
tar xvf neo4j-community-2026.10.1-unix.tar.gz 
cd neo4j-community-2026.10.1/

cp products/neo4j-graph-data-science-2026.10.1.jar plugins/
cp labs/apoc-2026.10.1-core.jar plugins/
cp ../graphalg-paper-artifact/graphalytics/neo4j/pregel-algorithms/build/libs/pregel-algorithms-all.jar plugins/

# Append the required settings to conf/neo4j.conf
cat >> conf/neo4j.conf <<'EOF'

dbms.security.procedures.unrestricted=gds.*,graphalytics.*
initial.dbms.default_database=graphalytics
dbms.security.auth_enabled=false
EOF

# Create conf/apoc.conf with the required contents
cat > conf/apoc.conf <<'EOF'
apoc.export.file.enabled=true
EOF

./bin/neo4j-admin server validate-config