package influence.demo;

import org.junit.Assert;
import org.junit.Test;

public class WeightTest {
    @Test
    public void testWeight() {
        Weight weight = new Weight(new double[] {1.0, 2.0});
        Assert.assertNotNull(weight.getWeightMatrix());
    }
}
