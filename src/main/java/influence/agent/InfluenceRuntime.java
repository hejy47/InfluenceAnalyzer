package influence.agent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class InfluenceRuntime {
    private static final ThreadLocal<Deque<String>> METHOD_STACK = new ThreadLocal<Deque<String>>();
    private static final ThreadLocal<Set<Long>> PENDING_CALL_FLOWS = new ThreadLocal<Set<Long>>();
    private static final ThreadLocal<Long> LAST_VALUE_FLOW = new ThreadLocal<Long>();
    private static volatile InfluenceConfig config;
    private static final IdentityHashMap<Object, Long> OBJECT_FLOW = new IdentityHashMap<Object, Long>();
    private static final Map<FieldKey, Long> FIELD_FLOW = new ConcurrentHashMap<FieldKey, Long>();
    private static final Map<Long, Long> FLOW_PARENT = new ConcurrentHashMap<Long, Long>();
    private static final AtomicLong NEXT_FLOW_ID = new AtomicLong(1);
    private static final AtomicInteger EVENT_ORDER = new AtomicInteger(0);
    private static final List<FlowEvent> EVENTS = Collections.synchronizedList(new ArrayList<FlowEvent>());
    private static final Set<String> RUNTIME_INFLUENCEES = ConcurrentHashMap.newKeySet();
    private static volatile long seedFlowId = -1L;

    private InfluenceRuntime() {
    }

    public static void configure(InfluenceConfig value) {
        config = value;
        reset();
    }

    public static InfluenceConfig getConfig() {
        return config;
    }

    public static void reset() {
        synchronized (OBJECT_FLOW) {
            OBJECT_FLOW.clear();
        }
        FIELD_FLOW.clear();
        FLOW_PARENT.clear();
        EVENTS.clear();
        RUNTIME_INFLUENCEES.clear();
        seedFlowId = -1L;
        EVENT_ORDER.set(0);
        NEXT_FLOW_ID.set(1);
        METHOD_STACK.remove();
        PENDING_CALL_FLOWS.remove();
        LAST_VALUE_FLOW.remove();
    }

    public static void onMethodEnter(String methodKey, Object[] refArgs) {
        if (!isEnabled()) {
            return;
        }
        Deque<String> stack = METHOD_STACK.get();
        if (stack == null) {
            stack = new ArrayDeque<String>();
            METHOD_STACK.set(stack);
        }
        stack.addLast(methodKey);
        recordArgumentFlow(methodKey, refArgs);
    }

    public static void onMethodExit() {
        if (!isEnabled()) {
            return;
        }
        Deque<String> stack = METHOD_STACK.get();
        if (stack == null || stack.isEmpty()) {
            METHOD_STACK.remove();
            return;
        }
        stack.removeLast();
        if (stack.isEmpty()) {
            METHOD_STACK.remove();
        }
    }

    public static void onPutField(
        Object receiver,
        Object value,
        String owner,
        String fieldName,
        int sourceLine
    ) {
        if (!isEnabled() || receiver == null) {
            return;
        }
        String methodKey = currentMethodKey();
        int line = sourceLine;
        boolean target = config.isTargetField(owner, fieldName);

        if (target) {
            long flowId = NEXT_FLOW_ID.getAndIncrement();
            linkParent(flowId, collectFlows(value, receiver, owner, fieldName));
            tagObject(value, flowId);
            tagField(receiver, owner, fieldName, flowId);
            record(new FlowEvent(
                FlowEvent.Kind.FIELD_DEF,
                EVENT_ORDER.getAndIncrement(),
                methodKey,
                owner,
                fieldName,
                flowId,
                0L,
                line
            ));
            if (config.matchesTargetMethod(methodKey)
                && (config.matchesTargetLine(line) || line < 0)) {
                seedFlowId = flowId;
            }
            return;
        }

        Long incoming = mergeFlows(collectFlows(value, receiver, owner, fieldName));
        if (incoming == null) {
            return;
        }
        tagObject(value, incoming.longValue());
        tagField(receiver, owner, fieldName, incoming.longValue());
        record(new FlowEvent(
            FlowEvent.Kind.FLOW_MERGE,
            EVENT_ORDER.getAndIncrement(),
            methodKey,
            owner,
            fieldName,
            incoming.longValue(),
            0L,
            line
        ));
    }

    public static void onGetFieldValue(Object value, String owner, String fieldName, int sourceLine) {
        if (!isEnabled()) {
            return;
        }
        int line = sourceLine;
        Long fieldFlow = value != null ? getObjectFlow(value) : null;
        if (config.isTargetField(owner, fieldName) && seedFlowId > 0L) {
            String methodKey = currentMethodKey();
            int hash = methodKey.indexOf('#');
            if (!methodKey.isEmpty() && hash > 0
                && config.isIncludedMethod(methodKey.substring(0, hash))) {
                RUNTIME_INFLUENCEES.add(methodKey);
            }
            long useFlow = fieldFlow != null ? fieldFlow.longValue() : seedFlowId;
            if (value != null) {
                tagObject(value, useFlow);
            }
            LAST_VALUE_FLOW.set(Long.valueOf(useFlow));
            record(new FlowEvent(
                FlowEvent.Kind.FIELD_USE,
                EVENT_ORDER.getAndIncrement(),
                currentMethodKey(),
                owner,
                fieldName,
                useFlow,
                0L,
                line
            ));
            return;
        }
        if (fieldFlow == null) {
            return;
        }
        if (value != null) {
            tagObject(value, fieldFlow.longValue());
        }
        LAST_VALUE_FLOW.set(fieldFlow);
        record(new FlowEvent(
            FlowEvent.Kind.FIELD_USE,
            EVENT_ORDER.getAndIncrement(),
            currentMethodKey(),
            owner,
            fieldName,
            fieldFlow.longValue(),
            0L,
            line
        ));
    }

    private static boolean flowsFromSeed(Long flowId) {
        if (flowId == null || seedFlowId < 0L) {
            return false;
        }
        if (flowId.longValue() == seedFlowId) {
            return true;
        }
        return lineage(seedFlowId).contains(flowId);
    }

    public static void onBeforeInvoke(Object[] refArgs, String calleeOwner, String calleeName) {
        if (!isEnabled()) {
            return;
        }
        Set<Long> flows = new java.util.HashSet<Long>();
        if (refArgs != null) {
            for (Object arg : refArgs) {
                Long flow = getObjectFlow(arg);
                if (flow != null) {
                    flows.add(flow);
                }
            }
        }
        if (flows.isEmpty()) {
            PENDING_CALL_FLOWS.remove();
        } else {
            PENDING_CALL_FLOWS.set(flows);
        }
    }

    public static void onAfterInvoke(Object result, String calleeOwner, String calleeName) {
        if (!isEnabled() || result == null) {
            PENDING_CALL_FLOWS.remove();
            LAST_VALUE_FLOW.remove();
            return;
        }
        Set<Long> pending = PENDING_CALL_FLOWS.get();
        PENDING_CALL_FLOWS.remove();
        Long lastValueFlow = LAST_VALUE_FLOW.get();
        LAST_VALUE_FLOW.remove();
        if (pending == null || pending.isEmpty()) {
            if (lastValueFlow == null) {
                return;
            }
            pending = new java.util.HashSet<Long>();
            pending.add(lastValueFlow);
        } else if (lastValueFlow != null) {
            pending.add(lastValueFlow);
        }
        if (pending.isEmpty()) {
            return;
        }
        long merged = mergeFlowSet(pending);
        linkParent(merged, pending);
        tagObject(result, merged);
        record(new FlowEvent(
            config.isIncludedMethod(calleeOwner) ? FlowEvent.Kind.FLOW_MERGE : FlowEvent.Kind.LIB_RETURN,
            EVENT_ORDER.getAndIncrement(),
            currentMethodKey(),
            calleeOwner,
            calleeName,
            merged,
            0L,
            -1
        ));
    }

    public static void shutdown() {
        if (!isEnabled()) {
            return;
        }
        try {
            List<FlowEvent> events = snapshotEvents();
            Path path = Paths.get(config.getDestfile());
            if (events.isEmpty() && Files.exists(path)) {
                return;
            }
            InfluenceGraph graph = InfluenceGraphBuilder.build(config, events, snapshotInfluencees());
            String json = FlowReportWriter.toJson(config, graph);
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(path, json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException exc) {
            System.err.println("[influence-analyzer] failed to write report: " + exc.getMessage());
        }
    }

    static List<FlowEvent> snapshotEvents() {
        synchronized (EVENTS) {
            return new ArrayList<FlowEvent>(EVENTS);
        }
    }

    static Set<String> snapshotInfluencees() {
        return new java.util.HashSet<String>(RUNTIME_INFLUENCEES);
    }

    private static boolean isEnabled() {
        return config != null && config.isEnabled();
    }

    private static void record(FlowEvent event) {
        EVENTS.add(event);
    }

    private static String currentMethodKey() {
        Deque<String> stack = METHOD_STACK.get();
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        return stack.peekLast();
    }

    private static void recordArgumentFlow(String methodKey, Object[] refArgs) {
        if (refArgs == null || refArgs.length == 0) {
            return;
        }
        Set<Long> flows = new java.util.HashSet<Long>();
        for (Object refArg : refArgs) {
            Long flow = getObjectFlow(refArg);
            if (flow != null) {
                flows.add(flow);
            }
        }
        if (flows.isEmpty()) {
            return;
        }
        long merged = mergeFlowSet(flows);
        record(new FlowEvent(
            FlowEvent.Kind.FLOW_MERGE,
            EVENT_ORDER.getAndIncrement(),
            methodKey,
            "",
            "",
            merged,
            0L,
            -1
        ));
    }

    private static Set<Long> collectFlows(Object value, Object receiver, String owner, String fieldName) {
        Set<Long> flows = new java.util.HashSet<Long>();
        Long valueFlow = getObjectFlow(value);
        if (valueFlow != null) {
            flows.add(valueFlow);
        }
        Long receiverFieldFlow = getFieldFlow(receiver, owner, fieldName);
        if (receiverFieldFlow != null) {
            flows.add(receiverFieldFlow);
        }
        return flows;
    }

    private static Long mergeFlows(Set<Long> flows) {
        if (flows == null || flows.isEmpty()) {
            return null;
        }
        return Long.valueOf(mergeFlowSet(flows));
    }

    private static long mergeFlowSet(Set<Long> flows) {
        long max = 0L;
        for (Long flow : flows) {
            if (flow != null && flow.longValue() > max) {
                max = flow.longValue();
            }
        }
        return max;
    }

    private static void linkParent(long flowId, Set<Long> parents) {
        if (parents == null) {
            return;
        }
        for (Long parent : parents) {
            if (parent != null && parent.longValue() != flowId) {
                FLOW_PARENT.put(Long.valueOf(flowId), parent);
            }
        }
    }

    private static void linkParent(long flowId, long parent) {
        if (parent != 0L && parent != flowId) {
            FLOW_PARENT.put(Long.valueOf(flowId), Long.valueOf(parent));
        }
    }

    private static void tagObject(Object value, long flowId) {
        if (value == null) {
            return;
        }
        synchronized (OBJECT_FLOW) {
            OBJECT_FLOW.put(value, Long.valueOf(flowId));
        }
    }

    private static void tagField(Object receiver, String owner, String fieldName, long flowId) {
        FIELD_FLOW.put(new FieldKey(System.identityHashCode(receiver), owner, fieldName), Long.valueOf(flowId));
    }

    private static Long getObjectFlow(Object value) {
        if (value == null) {
            return null;
        }
        synchronized (OBJECT_FLOW) {
            return OBJECT_FLOW.get(value);
        }
    }

    private static Long getFieldFlow(Object receiver, String owner, String fieldName) {
        return FIELD_FLOW.get(new FieldKey(System.identityHashCode(receiver), owner, fieldName));
    }

    static void bindSeedFlow(long flowId) {
        if (flowId > 0L) {
            seedFlowId = flowId;
        }
    }

    static Set<Long> lineage(long flowId) {
        Set<Long> result = new java.util.HashSet<Long>();
        collectLineage(flowId, result);
        return result;
    }

    private static void collectLineage(long flowId, Set<Long> result) {
        if (!result.add(Long.valueOf(flowId))) {
            return;
        }
        Long parent = FLOW_PARENT.get(Long.valueOf(flowId));
        if (parent != null) {
            collectLineage(parent.longValue(), result);
        }
    }

    private static final class FieldKey {
        private final int receiverId;
        private final String owner;
        private final String fieldName;

        private FieldKey(int receiverId, String owner, String fieldName) {
            this.receiverId = receiverId;
            this.owner = owner;
            this.fieldName = fieldName;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof FieldKey)) {
                return false;
            }
            FieldKey key = (FieldKey) other;
            return receiverId == key.receiverId
                && owner.equals(key.owner)
                && fieldName.equals(key.fieldName);
        }

        @Override
        public int hashCode() {
            int hash = receiverId;
            hash = 31 * hash + owner.hashCode();
            return 31 * hash + fieldName.hashCode();
        }
    }
}
