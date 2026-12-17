# Pregel Implementation of Graphalytics algorithms

To compile:

```bash
./gradlew shadowJar
```

You must use Java 21. 
Other versions will **NOT** satisfy requirements of this package and the Neo4j server.
For Ubuntu/Debian, use:

```bash
sudo apt install openjdk-21-jre-headless openjdk-21-jdk-headless
# If you had another version installed (default is 25, which is incompatible)
sudo apt remove default-jre default-jdk openjdk-25-jre-headless
```

Copy the resulting jar to the plugins directory of your Neo4j installation, e.g.

```bash
cp build/libs/pregel-algorithms-all.jar ~/Downloads/neo4j-community-2026.10.1/plugins/
```