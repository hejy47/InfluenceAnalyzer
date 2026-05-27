package influence.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class InfluenceConfig {
    private final List<String> includePrefixes;
    private final String destfile;
    private final String targetClassInternal;
    private final String targetMethod;
    private final String targetVar;
    private final int targetLine;

    private InfluenceConfig(
        List<String> includePrefixes,
        String destfile,
        String targetClassInternal,
        String targetMethod,
        String targetVar,
        int targetLine
    ) {
        this.includePrefixes = includePrefixes;
        this.destfile = destfile;
        this.targetClassInternal = targetClassInternal;
        this.targetMethod = targetMethod;
        this.targetVar = targetVar;
        this.targetLine = targetLine;
    }

    public static InfluenceConfig parse(String agentArgs) {
        String includes = "";
        String destfile = "";
        String targetClass = "";
        String targetMethod = "";
        String targetVar = "";
        int targetLine = -1;

        if (agentArgs != null) {
            for (String pair : agentArgs.split(",")) {
                String trimmed = pair.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                int eq = trimmed.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = trimmed.substring(0, eq).trim();
                String value = trimmed.substring(eq + 1).trim();
                if ("includes".equals(key)) {
                    includes = value;
                } else if ("destfile".equals(key)) {
                    destfile = value;
                } else if ("targetClass".equals(key)) {
                    targetClass = value;
                } else if ("targetMethod".equals(key)) {
                    targetMethod = value;
                } else if ("targetVar".equals(key)) {
                    targetVar = value;
                } else if ("targetLine".equals(key)) {
                    try {
                        targetLine = Integer.parseInt(value);
                    } catch (NumberFormatException ignored) {
                        targetLine = -1;
                    }
                }
            }
        }

        List<String> prefixes = new ArrayList<String>();
        if (!includes.isEmpty()) {
            for (String part : includes.split(":")) {
                String normalized = normalizeClassName(part);
                if (!normalized.isEmpty()) {
                    prefixes.add(normalized);
                }
            }
        }

        return new InfluenceConfig(
            Collections.unmodifiableList(prefixes),
            destfile,
            normalizeClassName(targetClass),
            targetMethod,
            targetVar,
            targetLine
        );
    }

    public List<String> getIncludePrefixes() {
        return includePrefixes;
    }

    public String getDestfile() {
        return destfile;
    }

    public String getTargetClassInternal() {
        return targetClassInternal;
    }

    public String getTargetMethod() {
        return targetMethod;
    }

    public String getTargetVar() {
        return targetVar;
    }

    public int getTargetLine() {
        return targetLine;
    }

    public boolean isEnabled() {
        return destfile != null
            && !destfile.trim().isEmpty()
            && !targetClassInternal.isEmpty()
            && !targetMethod.isEmpty()
            && !targetVar.isEmpty()
            && targetLine > 0;
    }

    public boolean matchesTargetMethod(String methodKey) {
        if (methodKey == null || methodKey.isEmpty()) {
            return false;
        }
        return methodKey.startsWith(targetClassInternal + "#" + targetMethod);
    }

    public boolean matchesTargetLine(int line) {
        return line == targetLine;
    }

    public boolean shouldInstrument(String className) {
        if (className == null || className.isEmpty()) {
            return false;
        }
        if (className.startsWith("influence/agent/")) {
            return false;
        }
        if (includePrefixes.isEmpty()) {
            return false;
        }
        for (String prefix : includePrefixes) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    public boolean isIncludedMethod(String ownerInternal) {
        return shouldInstrument(ownerInternal);
    }

    public boolean isTargetField(String ownerInternal, String fieldName) {
        return targetClassInternal.equals(ownerInternal) && targetVar.equals(fieldName);
    }

    public static String normalizeClassName(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().replace('.', '/').replace('\\', '/');
    }

    public static String toDisplayClass(String internalName) {
        return internalName == null ? "" : internalName.replace('/', '.');
    }

    public static String methodKey(String ownerInternal, String methodName, String methodDesc) {
        return ownerInternal + "#" + methodName + methodDesc;
    }
}
