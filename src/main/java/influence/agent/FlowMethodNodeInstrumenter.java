package influence.agent;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Instruments via {@link MethodNode} (no AdviceAdapter) so methods with loops compile.
 */
final class FlowMethodNodeInstrumenter {
    private static final String RUNTIME = "influence/agent/InfluenceRuntime";

    private FlowMethodNodeInstrumenter() {
    }

    static void clearStackMapFrames(MethodNode methodNode) {
        for (AbstractInsnNode insn = methodNode.instructions.getFirst(); insn != null; ) {
            AbstractInsnNode next = insn.getNext();
            if (insn.getType() == AbstractInsnNode.FRAME) {
                methodNode.instructions.remove(insn);
            }
            insn = next;
        }
    }

    static void instrument(MethodNode methodNode, String className, String methodName, String methodDesc) {
        String methodKey = InfluenceConfig.methodKey(className, methodName, methodDesc);

        InsnList enter = new InsnList();
        enter.add(new LdcInsnNode(methodKey));
        addReferenceArguments(enter, methodNode.access, methodName, methodDesc);
        enter.add(new MethodInsnNode(
            Opcodes.INVOKESTATIC,
            RUNTIME,
            "onMethodEnter",
            "(Ljava/lang/String;[Ljava/lang/Object;)V",
            false
        ));
        insertMethodEnter(methodNode, methodName, enter);

        int sourceLine = -1;
        boolean constructor = "<init>".equals(methodName);
        boolean constructorInitialized = !constructor;
        for (AbstractInsnNode insn = methodNode.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof LineNumberNode) {
                sourceLine = ((LineNumberNode) insn).line;
            } else if (insn instanceof MethodInsnNode) {
                MethodInsnNode methodInsn = (MethodInsnNode) insn;
                if (constructor
                    && methodInsn.getOpcode() == Opcodes.INVOKESPECIAL
                    && "<init>".equals(methodInsn.name)) {
                    constructorInitialized = true;
                    continue;
                }
                if (constructorInitialized) {
                    insertOnAfterInvoke(methodNode, methodInsn);
                }
            } else if (constructorInitialized && insn instanceof FieldInsnNode) {
                FieldInsnNode fieldInsn = (FieldInsnNode) insn;
                if (!isReference(Type.getType(fieldInsn.desc))) {
                    continue;
                }
                if (fieldInsn.getOpcode() == Opcodes.PUTFIELD) {
                    insertOnPutField(methodNode, fieldInsn, sourceLine);
                } else if (fieldInsn.getOpcode() == Opcodes.GETFIELD) {
                    insertOnGetField(methodNode, fieldInsn, sourceLine);
                }
            } else if (isReturnOpcode(insn.getOpcode())) {
                insertOnMethodExit(methodNode, insn);
            }
        }
    }

    private static void insertMethodEnter(MethodNode methodNode, String methodName, InsnList enter) {
        if (!"<init>".equals(methodName)) {
            methodNode.instructions.insert(enter);
            return;
        }
        for (AbstractInsnNode insn = methodNode.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof MethodInsnNode) {
                MethodInsnNode methodInsn = (MethodInsnNode) insn;
                if (methodInsn.getOpcode() == Opcodes.INVOKESPECIAL && "<init>".equals(methodInsn.name)) {
                    methodNode.instructions.insert(insn, enter);
                    return;
                }
            }
        }
        methodNode.instructions.insert(enter);
    }

    private static void addReferenceArguments(InsnList insns, int access, String methodName, String methodDesc) {
        Type[] argumentTypes = Type.getArgumentTypes(methodDesc);
        int refCount = 0;
        if ((access & Opcodes.ACC_STATIC) == 0 && !"<init>".equals(methodName)) {
            refCount++;
        }
        for (Type argumentType : argumentTypes) {
            if (isReference(argumentType)) {
                refCount++;
            }
        }

        pushInt(insns, refCount);
        insns.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));

        int arrayIndex = 0;
        int localIndex = 0;
        if ((access & Opcodes.ACC_STATIC) == 0) {
            if (!"<init>".equals(methodName)) {
                addArrayStore(insns, arrayIndex++, localIndex);
            }
            localIndex++;
        }

        for (Type argumentType : argumentTypes) {
            if (isReference(argumentType)) {
                addArrayStore(insns, arrayIndex++, localIndex);
            }
            localIndex += argumentType.getSize();
        }
    }

    private static boolean isReference(Type type) {
        return type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY;
    }

    private static void addArrayStore(InsnList insns, int arrayIndex, int localIndex) {
        insns.add(new InsnNode(Opcodes.DUP));
        pushInt(insns, arrayIndex);
        insns.add(new VarInsnNode(Opcodes.ALOAD, localIndex));
        insns.add(new InsnNode(Opcodes.AASTORE));
    }

    private static void pushInt(InsnList insns, int value) {
        if (value >= -1 && value <= 5) {
            insns.add(new InsnNode(Opcodes.ICONST_0 + value));
        } else if (value <= Byte.MAX_VALUE) {
            insns.add(new IntInsnNode(Opcodes.BIPUSH, value));
        } else if (value <= Short.MAX_VALUE) {
            insns.add(new IntInsnNode(Opcodes.SIPUSH, value));
        } else {
            insns.add(new LdcInsnNode(Integer.valueOf(value)));
        }
    }

    private static void insertOnPutField(MethodNode methodNode, FieldInsnNode fieldInsn, int sourceLine) {
        InsnList insns = new InsnList();
        insns.add(new InsnNode(Opcodes.DUP2));
        insns.add(new LdcInsnNode(fieldInsn.owner));
        insns.add(new LdcInsnNode(fieldInsn.name));
        insns.add(new LdcInsnNode(Integer.valueOf(sourceLine)));
        insns.add(new MethodInsnNode(
            Opcodes.INVOKESTATIC,
            RUNTIME,
            "onPutField",
            "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;I)V",
            false
        ));
        methodNode.instructions.insertBefore(fieldInsn, insns);
    }

    /** After GETFIELD: stack is [value]. Probe leaves [value] on stack. */
    private static void insertOnGetField(MethodNode methodNode, FieldInsnNode fieldInsn, int sourceLine) {
        InsnList after = new InsnList();
        after.add(new InsnNode(Opcodes.DUP));
        after.add(new LdcInsnNode(fieldInsn.owner));
        after.add(new LdcInsnNode(fieldInsn.name));
        after.add(new LdcInsnNode(Integer.valueOf(sourceLine)));
        after.add(new MethodInsnNode(
            Opcodes.INVOKESTATIC,
            RUNTIME,
            "onGetFieldValue",
            "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;I)V",
            false
        ));
        methodNode.instructions.insert(fieldInsn, after);
    }

    private static void insertOnAfterInvoke(MethodNode methodNode, MethodInsnNode methodInsn) {
        if (methodInsn.getOpcode() == Opcodes.INVOKESPECIAL && "<init>".equals(methodInsn.name)) {
            return;
        }
        Type returnType = Type.getReturnType(methodInsn.desc);
        if (!isReference(returnType)) {
            return;
        }
        InsnList after = new InsnList();
        after.add(new InsnNode(Opcodes.DUP));
        after.add(new LdcInsnNode(methodInsn.owner));
        after.add(new LdcInsnNode(methodInsn.name));
        after.add(new MethodInsnNode(
            Opcodes.INVOKESTATIC,
            RUNTIME,
            "onAfterInvoke",
            "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;)V",
            false
        ));
        methodNode.instructions.insert(methodInsn, after);
    }

    private static void insertOnMethodExit(MethodNode methodNode, AbstractInsnNode returnInsn) {
        InsnList insns = new InsnList();
        insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RUNTIME, "onMethodExit", "()V", false));
        methodNode.instructions.insertBefore(returnInsn, insns);
    }

    private static boolean isReturnOpcode(int opcode) {
        return opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN;
    }
}
