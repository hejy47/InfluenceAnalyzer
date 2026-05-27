package influence.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.IllegalClassFormatException;
import java.security.ProtectionDomain;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodNode;

public final class InfluenceClassTransformer implements ClassFileTransformer {
    private final InfluenceConfig config;

    public InfluenceClassTransformer(InfluenceConfig config) {
        this.config = config;
    }

    @Override
    public byte[] transform(
        ClassLoader loader,
        String className,
        Class<?> classBeingRedefined,
        ProtectionDomain protectionDomain,
        byte[] classfileBuffer
    ) throws IllegalClassFormatException {
        if (!config.shouldInstrument(className)) {
            return null;
        }
        try {
            ClassReader reader = new ClassReader(classfileBuffer);
            final ClassLoader transformLoader = loader != null ? loader : ClassLoader.getSystemClassLoader();
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
                @Override
                protected String getCommonSuperClass(String type1, String type2) {
                    return AsmTypes.commonSuperClass(type1, type2, transformLoader);
                }
            };
            ClassVisitor visitor = new ClassVisitor(Opcodes.ASM9, writer) {
                private String currentClassName;

                @Override
                public void visit(
                    int version,
                    int access,
                    String name,
                    String signature,
                    String superName,
                    String[] interfaces
                ) {
                    currentClassName = name;
                    super.visit(version, access, name, signature, superName, interfaces);
                }

                @Override
                public MethodVisitor visitMethod(
                    int access,
                    String name,
                    String descriptor,
                    String signature,
                    String[] exceptions
                ) {
                    MethodVisitor downstream = super.visitMethod(access, name, descriptor, signature, exceptions);
                    if (downstream == null) {
                        return null;
                    }
                    if ((access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_BRIDGE)) != 0) {
                        return downstream;
                    }
                    if ("<clinit>".equals(name)) {
                        return downstream;
                    }
                    final String owner = currentClassName;
                    final MethodNode methodNode = new MethodNode(
                        Opcodes.ASM9,
                        access,
                        name,
                        descriptor,
                        signature,
                        exceptions
                    );
                    return new MethodVisitor(Opcodes.ASM9, methodNode) {
                        @Override
                        public void visitEnd() {
                            FlowMethodNodeInstrumenter.clearStackMapFrames(methodNode);
                            FlowMethodNodeInstrumenter.instrument(methodNode, owner, name, descriptor);
                            methodNode.accept(downstream);
                        }
                    };
                }
            };
            reader.accept(visitor, ClassReader.EXPAND_FRAMES);
            return writer.toByteArray();
        } catch (Throwable exc) {
            System.err.println("[influence-analyzer] transform failed " + className + ": " + exc);
            return null;
        }
    }
}
