package influence.agent;

final class FlowReportWriter {
    private FlowReportWriter() {
    }

    static String toJson(InfluenceConfig config, InfluenceGraph graph) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"target\": {\n");
        sb.append("    \"class\": \"").append(escape(InfluenceConfig.toDisplayClass(config.getTargetClassInternal()))).append("\",\n");
        sb.append("    \"method\": \"").append(escape(config.getTargetMethod())).append("\",\n");
        sb.append("    \"var\": \"").append(escape(config.getTargetVar())).append("\",\n");
        sb.append("    \"line\": ").append(config.getTargetLine()).append("\n  },\n");
        sb.append("  \"influencers\": ").append(stringArray(graph.influencers)).append(",\n");
        sb.append("  \"influencees\": ").append(stringArray(graph.influencees)).append(",\n");
        sb.append("  \"diagnostics\": {\n");
        sb.append("    \"seedFound\": ").append(graph.seedFound).append(",\n");
        sb.append("    \"eventCount\": ").append(graph.eventCount).append(",\n");
        sb.append("    \"hint\": \"").append(escape(graph.hint)).append("\"\n");
        sb.append("  }\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static String stringArray(java.util.List<String> values) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append("\"").append(escape(values.get(i))).append("\"");
        }
        sb.append("]");
        return sb.toString();
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
