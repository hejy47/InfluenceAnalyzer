# InfluenceAnalyzer

Java agent for per-run variable influence analysis: at a **specific source line** in a method, reports which application methods influenced `targetVar` and which were influenced by it.

Maven coordinates (same style as `methodrecorder`):

```xml
<groupId>apr.programanalysis</groupId>
<artifactId>influenceanalyzer</artifactId>
```

## Build

```bash
mvn -q package
# target/influenceanalyzer.jar
```

## Run

```bash
java -javaagent:/abs/path/influenceanalyzer.jar=\
includes=influence/demo/,\
destfile=/tmp/flow.json,\
targetClass=influence/demo/Weight,\
targetMethod=<init>,\
targetVar=weightMatrix,\
targetLine=9 \
  -cp "target/classes:target/test-classes:..." \
  org.junit.runner.JUnitCore influence.demo.WeightTest
```

Defects4J: set `JAVA_TOOL_OPTIONS` with the same `-javaagent:...` options, then `defects4j test -t ...`. See [d4j_project/test_script](d4j_project/test_script) for Math-14.

**Common mistakes:** `includes=src/main/java` (wrong — use bytecode prefixes like `org/apache/commons/math3/optim/nonlinear/vector/`); `targetClass=src/main/java/...` (wrong — use `org/apache/commons/math3/.../Weight`). Prefer a **narrow** `includes` prefix (package of the target class) rather than all of `org/apache/commons/math3/`, which instruments thousands of classes and slows startup.

**Empty `influencers` / `influencees`:** check `diagnostics.seedFound` and `diagnostics.hint` in the JSON. If `seedFound` is false, the agent did not see a `FIELD_DEF` at `targetLine` (wrong line, test never hit that assignment, or class transform failed — see stderr for `[influence-analyzer] transform failed`).

## Parameters

| Key | Required | Description |
|-----|----------|-------------|
| `includes` | yes | **Bytecode** package prefixes (`org/apache/commons/math3/`), not `src/main/java` |
| `destfile` | yes | JSON output path |
| `targetClass` | yes | Class with the variable (`org/apache/.../Weight`, not a source path) |
| `targetMethod` | yes | Method name (`<init>` for constructors) |
| `targetVar` | yes | Field name |
| `targetLine` | yes | Source line of the **assignment** to `targetVar` (IDE line number) |

### `targetLine`

Pinpoints **one** write site when the same method name or field appears more than once:

- Same method, **multiple assignments** to `targetVar` on different lines → use the line of the assignment you care about (e.g. `weightMatrix = ...;`).
- Same **method name** (overloads) → in a single test run only the executed overload is traced; `targetLine` should be the line in **that** overload’s body (from source).

The agent matches `LineNumberTable` line numbers from compiled class files (keep sources and classes in sync).

## Output

```json
{
  "target": {
    "class": "influence.demo.Weight",
    "method": "<init>",
    "var": "weightMatrix",
    "line": 9
  },
  "influencers": ["influence.demo.Weight#<init>"],
  "influencees": ["influence.demo.Weight#getWeightMatrix"],
  "diagnostics": { "seedFound": true, "eventCount": 4, "hint": "" }
}
```

## Verify

```bash
mvn -q verify
cat target/flow-report.json
```

## GitHub repository

Suggested repo name: **`InfluenceAnalyzer`**. After renaming on GitHub:

```bash
git remote set-url origin git@github.com:hejy47/InfluenceAnalyzer.git
```
