package influence.agent;

final class FlowEvent {
    enum Kind {
        FIELD_DEF,
        FIELD_USE,
        FLOW_MERGE,
        LIB_RETURN
    }

    final Kind kind;
    final int order;
    final String methodKey;
    final String fieldOwner;
    final String fieldName;
    final long flowId;
    final long sourceFlowId;
    final int line;

    FlowEvent(
        Kind kind,
        int order,
        String methodKey,
        String fieldOwner,
        String fieldName,
        long flowId,
        long sourceFlowId,
        int line
    ) {
        this.kind = kind;
        this.order = order;
        this.methodKey = methodKey;
        this.fieldOwner = fieldOwner;
        this.fieldName = fieldName;
        this.flowId = flowId;
        this.sourceFlowId = sourceFlowId;
        this.line = line;
    }
}
