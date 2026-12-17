package science.atlarge.graphalytics.neo4j;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import science.atlarge.graphalytics.neo4j.algorithms.bfs.BreadthFirstSearchJob;
import science.atlarge.graphalytics.neo4j.algorithms.cdlp.CommunityDetectionLPJob;
import science.atlarge.graphalytics.neo4j.algorithms.lcc.LocalClusteringCoefficientJob;
import science.atlarge.graphalytics.neo4j.algorithms.pr.PageRankJob;
import science.atlarge.graphalytics.neo4j.algorithms.sssp.SingleSourceShortestPathsJob;
import science.atlarge.graphalytics.neo4j.algorithms.wcc.WeaklyConnectedComponentsJob;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.domain.algorithms.Algorithm;
import science.atlarge.graphalytics.domain.benchmark.BenchmarkRun;
import science.atlarge.graphalytics.domain.graph.FormattedGraph;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.domain.graph.LoadedGraph;
import science.atlarge.graphalytics.execution.*;
import science.atlarge.graphalytics.report.result.BenchmarkMetrics;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Neo4j platform driver for the Graphalytics benchmark.
 */
public class Neo4jPlatform implements Platform {

	protected static final Logger LOG = LogManager.getLogger();

	public static final String PLATFORM_NAME = "neo4j";

	private final Neo4jConfiguration configuration = Neo4jConfiguration.parsePropertiesFile();
	private Neo4jLoader loader;
	private Process serverProcess;

	@Override
	public void verifySetup() throws Exception {

	}

	@Override
	public LoadedGraph loadGraph(FormattedGraph formattedGraph) throws Exception {
		// Stop any running Neo4j
		stopServer();

		Neo4jConfiguration platformConfig = Neo4jConfiguration.parsePropertiesFile();
		loader = new Neo4jLoader(formattedGraph, platformConfig);

		LOG.info("Loading graph " + formattedGraph.getName());
		Path loadedPath = Paths.get("./intermediate").resolve(formattedGraph.getName());

		try {

			int exitCode = loader.load(loadedPath.toString());
			if (exitCode != 0) {
				throw new PlatformExecutionException("Neo4j exited with an error code: " + exitCode);
			}
		} catch (Exception e) {
			throw new PlatformExecutionException("Failed to load a Neo4j dataset.", e);
		}
		LOG.info("Loaded graph " + formattedGraph.getName());
		return new LoadedGraph(formattedGraph, loadedPath.toString());
	}

	@Override
	public void deleteGraph(LoadedGraph loadedGraph) throws Exception {
		LOG.info("Unloading graph " + loadedGraph.getFormattedGraph().getName());
		try {

			int exitCode = loader.unload(loadedGraph.getLoadedPath());
			if (exitCode != 0) {
				throw new PlatformExecutionException("Neo4j exited with an error code: " + exitCode);
			}
		} catch (Exception e) {
			throw new PlatformExecutionException("Failed to unload a Neo4j dataset.", e);
		}
		LOG.info("Unloaded graph " +  loadedGraph.getFormattedGraph().getName());
	}

	private void stopServer() throws Exception {
		var commandLine = new CommandLine(configuration.getAdminToolPath().toFile());
		commandLine.addArgument("server");
		commandLine.addArgument("stop");

		Executor executor = new DefaultExecutor();
		executor.setStreamHandler(new PumpStreamHandler(System.out, System.err));
		executor.setExitValue(0);

		executor.execute(commandLine);
	}

	/**
	 * Updates the HTTP and Bolt listen ports in the Neo4j configuration file.
	 * Existing settings are replaced in place; missing settings are appended.
	 *
	 * @param confPath  path to the neo4j.conf file
	 * @param httpPort  the HTTP port to set
	 * @param boltPort  the Bolt port to set
	 * @throws Exception if the configuration file cannot be read or written
	 */
	private void updatePortsInConfig(Path confPath, int httpPort, int boltPort) throws Exception {
		List<String> lines = Files.readAllLines(confPath);
		boolean httpSet = false;
		boolean boltSet = false;

		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			if (line.matches("^\\s*server\\.http\\.listen_address\\s*=.*")) {
				lines.set(i, "server.http.listen_address=127.0.0.1:" + httpPort);
				httpSet = true;
			} else if (line.matches("^\\s*server\\.bolt\\.listen_address\\s*=.*")) {
				lines.set(i, "server.bolt.listen_address=127.0.0.1:" + boltPort);
				boltSet = true;
			}
		}

		if (!httpSet) {
			lines.add("server.http.listen_address=127.0.0.1:" + httpPort);
		}
		if (!boltSet) {
			lines.add("server.bolt.listen_address=127.0.0.1:" + boltPort);
		}

		Files.write(confPath, lines);
	}

	@Override
	public void prepare(RunSpecification runSpecification) throws Exception {
		// Start neo4j
		ProcessBuilder server = new ProcessBuilder(configuration.getAdminToolPath().toString(), "server", "console");
		var platformLogDir = runSpecification.getBenchmarkRunSetup().getLogDir().resolve("platform");
		Files.createDirectories(platformLogDir);
		server.redirectOutput(platformLogDir.resolve("neo4j-stdout.log").toFile());
		server.redirectError(platformLogDir.resolve("neo4j-stderr.log").toFile());

		Path confPath = configuration.getInstallDirectory().resolve("conf/neo4j.conf");
		int boltPort = configuration.getBoltPort();
		int httpPort = configuration.getHttpPort();
		updatePortsInConfig(confPath, httpPort, boltPort);

		this.serverProcess = server.start();
	}

	@Override
	public void startup(RunSpecification runSpecification) throws Exception {
		BenchmarkRunSetup benchmarkRunSetup = runSpecification.getBenchmarkRunSetup();
		Path logDir = benchmarkRunSetup.getLogDir().resolve("platform").resolve("runner.logs");
		Neo4jCollector.startPlatformLogging(logDir);
	}

	@Override
	public void run(RunSpecification runSpecification) throws PlatformExecutionException {
		BenchmarkRun benchmarkRun = runSpecification.getBenchmarkRun();
		BenchmarkRunSetup benchmarkRunSetup = runSpecification.getBenchmarkRunSetup();
		RuntimeSetup runtimeSetup = runSpecification.getRuntimeSetup();

		Algorithm algorithm = benchmarkRun.getAlgorithm();
		Neo4jConfiguration platformConfig = Neo4jConfiguration.parsePropertiesFile();
		String inputDir = runtimeSetup.getLoadedGraph().getLoadedPath();
		String outputFile = benchmarkRunSetup.getOutputDir().resolve(benchmarkRun.getName()).toAbsolutePath().toString();
		Graph benchmarkGraph = benchmarkRun.getGraph();

		Neo4jJob job;
		switch (algorithm) {
			case BFS:
				job = new BreadthFirstSearchJob(runSpecification, platformConfig, inputDir, outputFile, benchmarkGraph);
				break;
			case CDLP:
				job = new CommunityDetectionLPJob(runSpecification, platformConfig, inputDir, outputFile, benchmarkGraph);
				break;
			case LCC:
				job = new LocalClusteringCoefficientJob(runSpecification, platformConfig, inputDir, outputFile, benchmarkGraph);
				break;
			case PR:
				job = new PageRankJob(runSpecification, platformConfig, inputDir, outputFile, benchmarkGraph);
				break;
			case SSSP:
				job = new SingleSourceShortestPathsJob(runSpecification, platformConfig, inputDir, outputFile, benchmarkGraph);
				break;
			case WCC:
				job = new WeaklyConnectedComponentsJob(runSpecification, platformConfig, inputDir, outputFile, benchmarkGraph);
				break;
			default:
				throw new PlatformExecutionException("Failed to load algorithm implementation.");
		}

		LOG.info("Executing benchmark with algorithm \"{}\" on graph \"{}\".",
				benchmarkRun.getAlgorithm().getName(),
				benchmarkRun.getFormattedGraph().getName());

		try {

			int exitCode = job.execute();
			if (exitCode != 0) {
				throw new PlatformExecutionException("AvantGraph exited with an error code: " + exitCode);
			}
		} catch (Exception e) {
			throw new PlatformExecutionException("Failed to execute an AvantGraph job.", e);
		}

		LOG.info("Executed benchmark with algorithm \"{}\" on graph \"{}\".",
				benchmarkRun.getAlgorithm().getName(),
				benchmarkRun.getFormattedGraph().getName());

	}

	@Override
	public BenchmarkMetrics finalize(RunSpecification runSpecification) throws Exception {
		Neo4jCollector.stopPlatformLogging();
		BenchmarkRunSetup benchmarkRunSetup = runSpecification.getBenchmarkRunSetup();
		Path logDir = benchmarkRunSetup.getLogDir().resolve("platform");

		BenchmarkMetrics metrics = new BenchmarkMetrics();
		metrics.setProcessingTime(Neo4jCollector.collectProcessingTime(logDir));
		return metrics;
	}

	@Override
	public void terminate(RunSpecification runSpecification) throws Exception {
		if (serverProcess != null && serverProcess.isAlive()) {
			LOG.info("terminating server");
			serverProcess.destroy();
			serverProcess.waitFor(5, TimeUnit.SECONDS);
			if (!serverProcess.isAlive()) {
				LOG.warn("killing server because it is refusing to terminate");
				serverProcess.destroyForcibly();
			}
		}

		Neo4jCollector.stopPlatformLogging();
		BenchmarkRunner.terminatePlatform(runSpecification);
	}

	@Override
	public String getPlatformName() {
		return PLATFORM_NAME;
	}
}
