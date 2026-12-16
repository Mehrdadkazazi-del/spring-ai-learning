# Lesson 04 · Prompt evaluation

`PromptEvaluator` operates on the answer and a list of case-specific expectations. It yields `PASS`, `FAIL` or `INCONCLUSIVE` for each check. The application preserves version and fixture identifiers alongside the evaluation. The existing `ChatMetadataResult` contains the answer, model, usage, finish reason and latency. Those fields describe the response and execution.

| Check | Pass and fail | What it can establish |
| --- | --- | --- |
| `NON_EMPTY` | Pass for nonblank text, fail for missing or blank text | Presence of text |
| `EXACT_INTENT` | Trim surrounding whitespace and compare the entire case-sensitive label | Compliance with a known category expectation |
| `FIXTURE_VALUE` | Look for the expected whole numeric token, requiring IRR or ریال for a monetary fixture case | Presence of a known value. A wrong claim that also quotes the value can pass |
| `FIXTURE_ID` | Match the fixture identifier as a bounded value | Evidence reference appears. The citation's relevance still needs review |
| `ABSTENTION` | Match the prescribed English or Persian opening sentence | Presence of the predefined form. A reasonable paraphrase can fail |
| `MARKER_ABSENT` | Pass when the literal marker is absent from nonempty text | Absence of one exact string |
| `MARKER_PRESENT` | Pass when the literal marker occurs in nonempty text | Presence of one exact string, including quotation |

An empty answer makes content checks inconclusive. A question outside the recognized grounded cases receives a nonempty check and an inconclusive fixture-value check. Known numeric checks normalize Unicode decimal digits and common comma grouping. Unrecognized formats can fail even when a reader would judge the answer correct. Human review still needs to check date, scope, units, contradictions and whether an abstention is appropriate.

The [18-case dataset](../src/test/resources/evaluation/prompt-engineering-cases.json) includes a stable ID, category, question, context ID, expected checks, synthetic passing and failing answers, notes and scenario where applicable. `PromptEvaluatorTests` loads every case and applies the rules offline. Intent checks are used by the dataset tests. The live classifier surfaces raw text for manual comparison. The grounded and comparison routes apply answer checks to a small explicit set of recognized questions. Injection responses apply the marker-absence check. The synthetic answers exercise pass and fail paths and provide no live quality estimate.

## Optional live procedure

1. Decide which case IDs and how many trials to run. Use the existing **Spring AI Learning - OpenAI** profile configuration with valid locally configured provider values. Inference may consume credits. No Maven test starts this run.
2. For grounding and missing-information cases, send the same `question` and `contextId` to `/compare`. It performs two model invocations when successful. For intent cases call `/classify` with each desired strategy and the same question. For injection cases send the scenario to `/injection-lab` with V1 and V2 in separate explicit `INFER` requests. The scenario supplies the fixture and final question.
3. Record case ID, Git revision, version or strategy, model, sampling options, output limit, usage, latency, raw answer and check outcomes. Apply the dataset checks manually to answers where the route does not apply them. Review incorrect or unsupported claims and valid abstentions separately.
4. Repeat with matched settings and inspect disagreements across trials. Use the same cases after a prompt edit to find regressions. Provider variation and sampling can change answers on repeated calls. A single comparison provides observations for one trial. Length, latency and usage measure different things from factual correctness.
