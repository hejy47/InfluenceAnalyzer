package influence.agent;

import java.io.File;
import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.util.jar.JarFile;

public final class InfluenceAnalyzer {
    private InfluenceAnalyzer() {
    }

    public static void premain(String agentArgs, Instrumentation instrumentation) {
        appendAgentJarToBootstrap(instrumentation);
        InfluenceConfig config = InfluenceConfig.parse(agentArgs);
        InfluenceRuntime.configure(config);
        if (!config.isEnabled()) {
            System.err.println(
                "[influence-analyzer] disabled: need destfile, targetClass, targetMethod, "
                    + "targetVar, targetLine (>0)"
            );
            return;
        }
        instrumentation.addTransformer(new InfluenceClassTransformer(config));
        Runtime.getRuntime().addShutdownHook(
            new Thread(new InfluenceShutdownHook(), "influence-analyzer-shutdown")
        );
    }

    private static void appendAgentJarToBootstrap(Instrumentation instrumentation) {
        try {
            URL location = InfluenceAnalyzer.class.getProtectionDomain().getCodeSource().getLocation();
            if (location == null || !"file".equals(location.getProtocol())) {
                return;
            }
            File jarFile = new File(location.toURI());
            if (jarFile.isFile()) {
                instrumentation.appendToBootstrapClassLoaderSearch(new JarFile(jarFile));
            }
        } catch (Throwable exc) {
            System.err.println("[influence-analyzer] bootstrap classpath: " + exc.getMessage());
        }
    }
}
