package influence.demo;

import influence.demo.MatrixLib;

public class Weight {
    private Object weightMatrix;

    public Weight(double[] weight) {
        weightMatrix = MatrixLib.createMatrix(weight.length);
        MatrixLib.setEntry(weightMatrix, 0, 0, weight[0]);
    }

    public Object getWeightMatrix() {
        return weightMatrix;
    }
}
