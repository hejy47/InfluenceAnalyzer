package influence.agent;

/**
 * Public top-level shutdown hook (no inner classes) so premain works when the agent
 * JAR is also appended to the bootstrap class loader search path.
 */
public final class InfluenceShutdownHook implements Runnable {
    @Override
    public void run() {
        InfluenceRuntime.shutdown();
    }
}
