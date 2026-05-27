package influence.agent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Assert;
import org.junit.Test;

public class WeightTransformTest {
    @Test
    public void transformsMath14WeightWithBroadIncludes() throws Exception {
        Path classFile = Paths.get("d4j_project/math-14/target/classes/org/apache/commons/math3/optim/nonlinear/vector/Weight.class");
        if (!Files.isRegularFile(classFile)) {
            return;
        }
        byte[] original = Files.readAllBytes(classFile);
        InfluenceConfig config = InfluenceConfig.parse(
            "includes=org/apache/commons/math3/,"
                + "destfile=/tmp/ignore.json,"
                + "targetClass=org/apache/commons/math3/optim/nonlinear/vector/Weight,"
                + "targetMethod=<init>,"
                + "targetVar=weightMatrix,"
                + "targetLine=43"
        );
        InfluenceClassTransformer transformer = new InfluenceClassTransformer(config);
        byte[] transformed = transformer.transform(
            Thread.currentThread().getContextClassLoader(),
            "org/apache/commons/math3/optim/nonlinear/vector/Weight",
            null,
            null,
            original
        );
        Assert.assertNotNull("Weight transform must succeed", transformed);
        Assert.assertTrue("instrumented class should differ", transformed.length != original.length);
    }
}
