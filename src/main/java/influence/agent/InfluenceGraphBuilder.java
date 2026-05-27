package influence.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

final class InfluenceGraphBuilder {
    private InfluenceGraphBuilder() {
    }

    static InfluenceGraph build(InfluenceConfig config, List<FlowEvent> events, Set<String> runtimeInfluencees) {
        int eventCount = events.size();
        int seedIndex = -1;
        long seedFlowId = 0L;
        for (int i = 0; i < events.size(); i++) {
            FlowEvent event = events.get(i);
            if (event.kind != FlowEvent.Kind.FIELD_DEF) {
                continue;
            }
            if (!config.isTargetField(event.fieldOwner, event.fieldName)) {
                continue;
            }
            if (!config.matchesTargetMethod(event.methodKey)) {
                continue;
            }
            if (!config.matchesTargetLine(event.line)) {
                continue;
            }
            seedIndex = i;
            seedFlowId = event.flowId;
            break;
        }

        if (seedIndex < 0) {
            String hint = "no FIELD_DEF at targetClass#targetMethod + targetVar on targetLine "
                + config.getTargetLine()
                + "; check line number, test actually runs that code, and agent did not fail to transform the class";
            for (FlowEvent event : events) {
                if (event.kind == FlowEvent.Kind.FIELD_DEF
                    && config.isTargetField(event.fieldOwner, event.fieldName)
                    && config.matchesTargetMethod(event.methodKey)) {
                    hint = hint + " (nearest FIELD_DEF at line " + event.line + ")";
                    break;
                }
            }
            return new InfluenceGraph(Collections.<String>emptyList(), Collections.<String>emptyList(), false, eventCount, hint);
        }

        InfluenceRuntime.bindSeedFlow(seedFlowId);

        Set<Long> seedLineage = InfluenceRuntime.lineage(seedFlowId);
        Set<String> influencers = new TreeSet<String>();
        Set<String> influencees = new TreeSet<String>();

        for (int i = 0; i < events.size(); i++) {
            FlowEvent event = events.get(i);
            if (!isAppMethod(config, event.methodKey)) {
                continue;
            }
            if (i <= seedIndex && touchesLineage(event, seedLineage)) {
                influencers.add(toDisplayMethod(event.methodKey));
            }
            if (i >= seedIndex && isInfluencee(event, config, seedLineage)) {
                influencees.add(toDisplayMethod(event.methodKey));
            }
        }

        for (String methodKey : runtimeInfluencees) {
            if (isAppMethod(config, methodKey)) {
                influencees.add(toDisplayMethod(methodKey));
            }
        }

        return new InfluenceGraph(new ArrayList<String>(influencers), new ArrayList<String>(influencees), true, eventCount, "");
    }

    private static boolean isAppMethod(InfluenceConfig config, String methodKey) {
        if (methodKey == null || methodKey.isEmpty()) {
            return false;
        }
        int hash = methodKey.indexOf('#');
        if (hash <= 0) {
            return false;
        }
        String owner = methodKey.substring(0, hash);
        return config.isIncludedMethod(owner);
    }

    private static boolean touchesLineage(FlowEvent event, Set<Long> seedLineage) {
        return seedLineage.contains(Long.valueOf(event.flowId));
    }

    private static boolean isInfluencee(FlowEvent event, InfluenceConfig config, Set<Long> seedLineage) {
        if (config.isTargetField(event.fieldOwner, event.fieldName)) {
            return event.kind == FlowEvent.Kind.FIELD_USE && touchesLineage(event, seedLineage);
        }
        return touchesLineage(event, seedLineage)
            && (event.kind == FlowEvent.Kind.FLOW_MERGE || event.kind == FlowEvent.Kind.LIB_RETURN);
    }

    private static String toDisplayMethod(String methodKey) {
        int hash = methodKey.indexOf('#');
        if (hash < 0) {
            return methodKey;
        }
        String owner = methodKey.substring(0, hash);
        String rest = methodKey.substring(hash + 1);
        int descStart = rest.indexOf('(');
        String methodName = descStart >= 0 ? rest.substring(0, descStart) : rest;
        return InfluenceConfig.toDisplayClass(owner) + "#" + methodName;
    }
}
