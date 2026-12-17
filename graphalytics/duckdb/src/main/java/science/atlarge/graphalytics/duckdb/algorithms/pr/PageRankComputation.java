package science.atlarge.graphalytics.duckdb.algorithms.pr;

import org.apache.commons.exec.CommandLine;
import org.apache.commons.exec.DefaultExecutor;
import org.apache.commons.exec.Executor;
import org.apache.commons.exec.PumpStreamHandler;
import org.apache.commons.exec.util.StringUtils;
import science.atlarge.graphalytics.duckdb.DuckDBComputation;
import science.atlarge.graphalytics.duckdb.DuckDBConfiguration;

import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

public class PageRankComputation extends DuckDBComputation {

    protected int maxIterations;
    protected double dampingFactor;
    private DuckDBConfiguration platformConfig;

    public PageRankComputation(Statement statement, String outputPath, int maxIterations, double dampingFactor, DuckDBConfiguration platformConfig) {
        super(statement, outputPath);
        this.maxIterations = maxIterations;
        this.dampingFactor = dampingFactor;
        this.platformConfig = platformConfig;
    }

    @Override
    public void cleanup() throws SQLException {
        statement.executeUpdate("DROP TABLE IF EXISTS dangling");
        statement.executeUpdate("DROP TABLE IF EXISTS e_with_source_outdegrees");
    }

    @Override
    public void compute() throws SQLException {
        CommandLine commandLine = new CommandLine("bin/py/pr.py");
        commandLine.addArgument("/tmp/graphalytics.duckdb");
        commandLine.addArgument("--iterations");
        commandLine.addArgument(String.valueOf(maxIterations));
        commandLine.addArgument("--damping");
        commandLine.addArgument(String.valueOf(dampingFactor));
        commandLine.addArgument("--out");
        commandLine.addArgument(outputPath);
        if (platformConfig.getMemoryLimit() != null) {
            commandLine.addArgument("--memory-limit");
            commandLine.addArgument(platformConfig.getMemoryLimit());
        }
        if (platformConfig.getNumThreads() != null) {
            commandLine.addArgument("--threads");
            commandLine.addArgument(String.valueOf(platformConfig.getNumThreads()));
        }

        if (platformConfig.getAlt() != null) {
            commandLine.addArgument("--alt");
            commandLine.addArgument(platformConfig.getAlt());
        }

        String commandString = StringUtils.toString(commandLine.toStrings(), " ");
        LOG.info(String.format("Execute benchmark job with command-line: [%s]", commandString));

        Executor executor = new DefaultExecutor();
        executor.setStreamHandler(new PumpStreamHandler(System.out, System.err));
        executor.setExitValue(0);
        int code = 0;
        try {
            code = executor.execute(commandLine);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        if (code != 0) {
            throw new RuntimeException("Failed to execute");
        }
    }
}
