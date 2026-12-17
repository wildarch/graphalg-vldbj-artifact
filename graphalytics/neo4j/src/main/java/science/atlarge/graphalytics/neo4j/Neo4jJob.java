package science.atlarge.graphalytics.neo4j;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import org.apache.commons.exec.util.StringUtils;
import org.apache.commons.lang.time.StopWatch;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.neo4j.driver.Session;
import org.neo4j.driver.exceptions.ServiceUnavailableException;
import science.atlarge.graphalytics.domain.benchmark.BenchmarkRun;
import science.atlarge.graphalytics.domain.graph.Graph;
import science.atlarge.graphalytics.execution.BenchmarkRunSetup;
import science.atlarge.graphalytics.execution.RunSpecification;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalUnit;
import java.util.Timer;
import java.util.concurrent.TimeUnit;


/**
 * Base class for all jobs in the platform driver. Configures and executes a platform job using the parameters
 * and executable specified by the subclass for a specific algorithm.
 */
public abstract class Neo4jJob {

	private static final Logger LOG = LogManager.getLogger();

	private static final Duration CONNECT_TIMEOUT = Duration.of(1, ChronoUnit.MINUTES);

    private final String jobId;
	private final String logPath;
	private final String inputDir;
	private final String outputFile;

	protected final RunSpecification runSpecification;
	protected final Graph benchmarkGraph;

	protected final Neo4jConfiguration platformConfig;

	/**
     * Initializes the platform job with its parameters.
	 * @param runSpecification the benchmark run specification.
	 * @param platformConfig the platform configuration.
	 * @param inputDir the file path of the input graph dataset.
	 * @param outputFile the file path of the output graph dataset.
	 */
	public Neo4jJob(RunSpecification runSpecification, Neo4jConfiguration platformConfig,
					String inputDir, String outputFile, Graph benchmarkGraph) {
		BenchmarkRun benchmarkRun = runSpecification.getBenchmarkRun();
		BenchmarkRunSetup benchmarkRunSetup = runSpecification.getBenchmarkRunSetup();

		this.jobId = benchmarkRun.getId();
		this.logPath = benchmarkRunSetup.getLogDir().resolve("platform").toString();

		this.inputDir = inputDir;
		this.outputFile = outputFile;

		this.platformConfig = platformConfig;
		this.runSpecification = runSpecification;
		this.benchmarkGraph = benchmarkGraph;
	}

	protected String execute(Session session) {
		throw new UnsupportedOperationException("TODO: make me abstract");
	}

	private Driver connectToServer() throws InterruptedException {
		var deadline = Instant.now().plus(CONNECT_TIMEOUT);
		long backoffSeconds = 1;
		while(true) {
			try {
				LOG.info("port: " + platformConfig.getBoltPort());
                var driver = GraphDatabase.driver("bolt://127.0.0.1:" + platformConfig.getBoltPort());
				driver.verifyConnectivity();
				LOG.info("connected");
				return driver;
			} catch (ServiceUnavailableException e) {
				if (Instant.now().isAfter(deadline)) {
					throw e;
				}

				LOG.warn("Failed to connect to server, retrying...");
				Thread.sleep(Duration.of(backoffSeconds, ChronoUnit.SECONDS));
				backoffSeconds *= 2;
			}
		}
    }

	/**
	 * Executes the platform job with the pre-defined parameters.
	 *
	 * @return the exit code
	 * @throws IOException if the platform failed to run
	 */
	public int execute() throws Exception {
		// Clean up export folder
		try(var files = Files.list(platformConfig.getExportPath())) {
			files.forEach(f -> {
				LOG.info("Remove stale export file: {}", f);
				try {
					Files.delete(f);
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
			});
		}

		String outputFilename;
		try (var driver = connectToServer()) {
			try (var session = driver.session()) {
				outputFilename = execute(session);

			}
		}

		var tempOutputPath = platformConfig.getExportPath().resolve(outputFilename);

		// Trim off the first line
		var tail = new ProcessBuilder("tail", "-n", "+2", tempOutputPath.toAbsolutePath().toString());
		tail.redirectOutput(new File(outputFile));
		var tailProcess = tail.start();
		tailProcess.waitFor();
		return tailProcess.exitValue();
	}

	private String getJobId() {
		return jobId;
	}

	public String getLogPath() {
		return logPath;
	}

	private String getInputDir() {
		return inputDir;
	}

	private String getOutputFile() {
		return outputFile;
	}

}
