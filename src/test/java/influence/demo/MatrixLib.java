package influence.demo;

public final class MatrixLib {
    private MatrixLib() {
    }

    public static Object createMatrix(int dim) {
        return new Object[dim];
    }

    public static void setEntry(Object matrix, int row, int col, double value) {
        // placeholder for library-side mutation
    }
}
