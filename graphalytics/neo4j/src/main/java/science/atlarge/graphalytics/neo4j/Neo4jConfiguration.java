package science.atlarge.graphalytics.neo4j;

import org.apache.commons.configuration.Configuration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.configuration.ConfigurationUtil;
import science.atlarge.graphalytics.configuration.GraphalyticsExecutionException;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Collection of configurable platform options.
 */
public final class Neo4jConfiguration {

	protected static final Logger LOG = LogManager.getLogger();

	private static final String BENCHMARK_PROPERTIES_FILE = "benchmark.properties";
	private static final String NEO4J_INSTALL_DIRECTORY_KEY = "platform.neo4j.install-directory";
	private static final String BOLT_PORT_KEY = "platform.neo4j.bolt-port";
	private static final String HTTP_PORT_KEY = "platform.neo4j.http-port";

	private Path installDirectory;
	private int boltPort;
	private int httpPort;

	/**
	 * Creates a new Neo4jConfiguration object to capture all platform parameters that are not specific to any
	 * algorithm.
	 */
	public Neo4jConfiguration(){
	}

	public void setInstallDirectory(Path installDirectory) {
		this.installDirectory = installDirectory;
	}

	public Path getInstallDirectory() {
		return installDirectory;
	}

	public Path getAdminToolPath() {
		return installDirectory
				.resolve("bin/neo4j-admin");
	}

	public Path getDatabasesPath() {
		return installDirectory.resolve("data").resolve("databases");
	}

	/**
	 * Where Neo4j writes CSV exports.
	 */
	public Path getExportPath() {
		return installDirectory.resolve("import");
	}

	public int getBoltPort() { return boltPort; }
	public void setBoltPort(int p) { boltPort = p; }

	public int getHttpPort() { return httpPort; }
	public void setHttpPort(int p) { httpPort = p; }


	public static Neo4jConfiguration parsePropertiesFile() {

		Neo4jConfiguration platformConfig = new Neo4jConfiguration();

		Configuration configuration;
		try {
			configuration = ConfigurationUtil.loadConfiguration(BENCHMARK_PROPERTIES_FILE);
		} catch (Exception e) {
			LOG.warn(String.format("Failed to load configuration from %s", BENCHMARK_PROPERTIES_FILE));
			throw new GraphalyticsExecutionException("Failed to load configuration. Benchmark run aborted.", e);
		}

		String neo4jInstallDirectory = configuration.getString(NEO4J_INSTALL_DIRECTORY_KEY, "/opt/neo4j-install");
		platformConfig.setInstallDirectory(Paths.get(neo4jInstallDirectory));

		int boltPort = configuration.getInt(BOLT_PORT_KEY, 7687);
		platformConfig.setBoltPort(boltPort);

		int httpPort = configuration.getInt(HTTP_PORT_KEY, 7474);
		platformConfig.setHttpPort(httpPort);

		return platformConfig;
	}

}
