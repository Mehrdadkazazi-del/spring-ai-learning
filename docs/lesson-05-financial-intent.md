# Lesson 05 · Financial intent and fictional grounding

`/intent` uses the server-owned `financial-intent.st` prompt, with English and Persian examples. It labels the user request without executing an operation. The app never sends the extracted intent to a database, tool or agent. Valid enum values and a valid combination of fields say nothing about the user's financial permissions.

For the Persian question **تعداد برداشت‌های ناموفق دیروز چقدر بوده؟**, one illustrative result is:

```json
{
  "intent": "TRANSACTION_STATISTICS",
  "operation": "WITHDRAWAL",
  "status": "FAILED",
  "timeRange": "YESTERDAY",
  "requestedMetrics": ["COUNT"],
  "clarificationRequired": false,
  "clarificationQuestion": null
}
```

`UNKNOWN` and `UNSPECIFIED` preserve uncertainty. `ALL` means the question explicitly covers all statuses. `clarificationRequired` is a boxed Boolean so a missing value cannot silently become false. When true it requires a nonblank question. When false the question must be null. The metrics are enums. The time range labels preserve phrases such as yesterday without resolving an actual calendar date. Custom ranges are outside this lesson. An ambiguous reference to last week can require clarification about calendar versus rolling time.

`/grounded` reuses Lesson 04's `PromptComposer` fixture loading and context message. The controller resolves a server-defined context selector. The service passes the fixture ID from the resulting composition into validation. `ANSWERED` requires nonblank text, the authorized ID, and an empty missing-information list. Without a fixture, an attempted claim fails validation. `INSUFFICIENT_INFORMATION` uses an empty answer and empty IDs with at least one description of what is missing.

The grounding prompt requires fictional facts to come from the supplied fixture and prohibits claims of live access. A matching source ID demonstrates that the model cited an authorized fixture. It does not prove that the answer is entailed by the fixture. A wrong amount with the right ID can pass these checks. Lesson 04's `PromptEvaluator` can test hand-selected known facts and abstention for controlled questions. Lesson 05's synthetic dataset checks the converter and validator, with no measured live-model accuracy. [Lesson 04 grounding](lesson-04-context-grounding.md) · [Lesson 04 deterministic evaluation](lesson-04-prompt-evaluation.md)
