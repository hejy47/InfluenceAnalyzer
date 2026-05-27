package influence.agent;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Assert;
import org.junit.Test;

public class FlowReportVerifier {
    @Test
    public void reportContainsExpectedMethods() throws Exception {
        java.nio.file.Path report = Paths.get("target", "flow-report.json");
        Assert.assertTrue("run mvn verify to generate report", Files.isRegularFile(report));
        String json = new String(Files.readAllBytes(report), StandardCharsets.UTF_8);
        Assert.assertTrue(json, json.contains("influence.demo.Weight#<init>"));
        Assert.assertTrue(json, json.contains("influence.demo.Weight#getWeightMatrix"));
        Assert.assertFalse(json, json.contains("MatrixLib"));
        Assert.assertFalse(json, json.contains("tracker.lib"));
    }
}
