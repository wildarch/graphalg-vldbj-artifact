package science.atlarge.graphalytics.postgres;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.SQLException;
import java.sql.Statement;

public abstract class PostgresComputation {

    protected final Statement statement;
    protected final Logger LOG = LogManager.getLogger();


    public PostgresComputation(Statement statement) {
        this.statement = statement;
    }

    public abstract void cleanup() throws SQLException;

    public abstract void compute() throws SQLException;

    public void execute() throws SQLException {
        cleanup();
        compute();
        cleanup();
    }

}
