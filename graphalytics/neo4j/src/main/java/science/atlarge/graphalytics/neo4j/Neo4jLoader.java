package science.atlarge.graphalytics.neo4j;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import org.apache.commons.exec.util.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import science.atlarge.graphalytics.domain.graph.FormattedGraph;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;


/**
 * Base class for graph loading in the platform driver.
 */
public class Neo4jLoader {

	private static final Logger LOG = LogManager.getLogger();

	private static final String GRAPH_NAME = "graphalytics";

	protected FormattedGraph formattedGraph;
	protected Neo4jConfiguration platformConfig;


	/**
	 *	Graph loader for Neo4j.
	 * @param formattedGraph
	 * @param platformConfig
	 */
	public Neo4jLoader(FormattedGraph formattedGraph, Neo4jConfiguration platformConfig) {
		this.formattedGraph = formattedGraph;
		this.platformConfig = platformConfig;
	}

	public int load(String loadedInputPath) throws Exception {
		// Vertex CSV header
		var verticesHeader = Files.createTempFile("vertices-header", ".v");
		Files.writeString(verticesHeader, "vertexId:ID(Vertex)\n");
		// Edge CSV header
		var edgesHeader = Files.createTempFile("edges-header", ".e");
		if (formattedGraph.hasEdgeProperties()) {
			Files.writeString(edgesHeader, ":START_ID(Vertex) :END_ID(Vertex) weight:DOUBLE");
		} else {
			Files.writeString(edgesHeader, ":START_ID(Vertex) :END_ID(Vertex)");
		}

		var commandLine = new CommandLine(platformConfig.getAdminToolPath().toFile());
		commandLine.addArgument("database");
		commandLine.addArgument("import");
		commandLine.addArgument("full");

		commandLine.addArgument("--overwrite-destination=true");
		commandLine.addArgument("--id-type=INTEGER");
		commandLine.addArgument("--nodes=Vertex=" + verticesHeader.toAbsolutePath() + ',' + formattedGraph.getVertexFilePath());
		commandLine.addArgument("--relationships=EDGE=" + edgesHeader.toAbsolutePath() + ',' + formattedGraph.getEdgeFilePath());
		commandLine.addArgument("--delimiter=U+0020");
		commandLine.addArgument(GRAPH_NAME);

		String commandString = StringUtils.toString(commandLine.toStrings(), " ");
		LOG.info(String.format("Execute graph loader with command-line: [%s]", commandString));

		Executor executor = new DefaultExecutor();
		executor.setStreamHandler(new PumpStreamHandler(System.out, System.err));
		executor.setExitValue(0);

		return executor.execute(commandLine);
	}

	public int unload(String loadedInputPath) throws Exception {
		var commandLine = new CommandLine("rm");
		commandLine.addArgument("-r");
		commandLine.addArgument(platformConfig.getDatabasesPath().resolve(GRAPH_NAME).toString());

		String commandString = StringUtils.toString(commandLine.toStrings(), " ");
		LOG.info(String.format("Delete input graph with command-line: [%s]", commandString));

		Executor executor = new DefaultExecutor();
		executor.setStreamHandler(new PumpStreamHandler(System.out, System.err));
		executor.setExitValue(0);

		return executor.execute(commandLine);
	}
}
