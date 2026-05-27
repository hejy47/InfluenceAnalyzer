package influence.agent;

final class AsmTypes {
    private AsmTypes() {
    }

    static String commonSuperClass(String type1, String type2, ClassLoader loader) {
        if (type1.equals(type2)) {
            return type1;
        }
        Class<?> class1 = loadClass(type1, loader);
        Class<?> class2 = loadClass(type2, loader);
        if (class1 == Object.class || class2 == Object.class) {
            return "java/lang/Object";
        }
        if (class1.isAssignableFrom(class2)) {
            return type1;
        }
        if (class2.isAssignableFrom(class1)) {
            return type2;
        }
        if (class1.isInterface() || class2.isInterface()) {
            return "java/lang/Object";
        }
        do {
            class1 = class1.getSuperclass();
        } while (!class1.isAssignableFrom(class2));
        return class1.getName().replace('.', '/');
    }

    private static Class<?> loadClass(String internalName, ClassLoader loader) {
        try {
            return Class.forName(internalName.replace('/', '.'), false, loader);
        } catch (ClassNotFoundException exc) {
            return Object.class;
        }
    }
}
