# Lesson 04 · Context grounding

A model can generate text from learned patterns even when a question requires current application data. This exercise asks it to ground financial claims in an explicitly supplied classpath fixture. All values are fictional. The statistics fixture applies to **2026-01-15**. A question about “today” or an unspecified date does not establish that fixture date.

Send the same question to `POST /api/v1/ai/engineering/grounded` with three different `contextId` values.

| Context ID | Maximum withdrawal amount experiment | Expected behavior |
| --- | --- | --- |
| `WITHDRAWAL_POLICY` | Exact evidence available | Answer with 50,000,000 IRR and `withdrawal-policy-v1` |
| `TRANSACTION_STATISTICS` | Related withdrawal information | Acknowledge the missing policy |
| `NONE` or omitted | No fixture | Acknowledge the missing policy |

Try “What is the number of pending withdrawals?” with the statistics fixture. It contains successful and failed counts, while pending withdrawals have no value in the fixture. The explicit abstention instruction is useful when generating a plausible number would be easy.

| Observation | Meaning in this exercise |
| --- | --- |
| Correct answer | The amount or count agrees with the question and its applicable evidence |
| Unsupported answer | The supplied evidence cannot justify the asserted claim, even if it happens to be true elsewhere |
| Incorrect answer | The claim conflicts with the expected value, date, currency or rule |
| Appropriate abstention | The response identifies the missing source, date or field when the information is insufficient |

A citation helps a reader locate the supporting record. Check the actual claim against that record. A model can quote a real fixture identifier while misreading the fixture. The fixture-ID check detects the textual reference alone.

The laboratory does manual context selection. `FinancialContext` maps a known identifier to a fixed resource and the application inserts its contents. There is no retrieval step. Repeated live trials on a defined dataset are needed to measure unsupported or incorrect answers. The test suite supplies synthetic responses and verifies construction and checks.
