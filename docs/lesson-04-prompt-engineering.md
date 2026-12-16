# Lesson 04 · Advanced prompt engineering

Lesson 04 uses an educational financial assistant with fictional withdrawal data. Start the shared **Spring AI Learning - Local** configuration and open **Lesson 04 - Advanced Prompt Engineering** in Postman. Compare the local previews before enabling inference.

## Prompt anatomy

| Component | Purpose | Where to inspect it |
| --- | --- | --- |
| Role | Establishes the assistant's scope | The `ROLE` section of `assistant-v2.st` |
| Objective | Explains what the user should gain | `OBJECTIVE` limits the exercise to fictional policies and statistics |
| Task instructions | Defines how to handle the question | `TASK` calls for fixture evidence and distinguishes dated data |
| Context | Supplies evidence for this request | The optional JSON fixture message |
| Constraints | Sets rules for unsupported information and embedded instructions | `CONSTRAINTS` in V2 |
| Output | Makes desired answers observable | `OUTPUT` asks for concision, language matching, citation and a known abstention phrase |
| Examples | Demonstrates desired input/output pairs | The server-authored classification examples |
| Question | Supplies the current task input | The final `UserMessage` |

These are conceptual components. Spring AI exposes roles such as system, user and assistant. Several components share a single `SystemMessage`. The user role carries both the separate fixture data record and the final question. The assistant role represents example responses in the classifier.

V1 says “You are a financial assistant. Answer the user's question.” That leaves unspecified what to do when a user asks for today's withdrawal counts. V2 defines the evidence, what to do with a dated fixture, and how to acknowledge missing information. This makes the desired behavior easier to observe. Ask for a conclusion and supporting evidence when needed.

## Classification and in-context learning

All strategies reuse the Lesson 03 classification instruction file. `ZERO_SHOT` supplies zero examples, `ONE_SHOT` supplies the first example, and `FEW_SHOT` supplies four examples. Each example is a user question followed by the expected assistant category. The current question comes last. Compare the sent messages in `PromptEngineeringEndpointsTests.fluentClassifierSendsOnlyItsOwnSystemMessageAndKeepsTheQuestionLast`.

In-context learning describes behavior influenced by information in the current request while the model weights stay fixed. Examples can clarify ambiguous boundaries such as a question about a withdrawal rule versus a count. Examples can also bias the model through phrasing, category frequency or order. Each example consumes input tokens and classification errors remain possible. A category string is an experimental observation and carries no business routing authority.

## Maintain prompts as application assets

`PromptVersion` maps `V1` and `V2` to separate classpath resources. Clients select an identifier and the server selects the file. The same Java code can produce different behavior after a sentence changes, so review prompt diffs like code diffs and rerun the same dataset before rollout. Keep the question, fixture and sampling settings fixed where possible. Record the version in the result so observations can be traced to the instructions. Record a Git revision for reproducibility if editing an existing resource during an exercise. Select V1 explicitly in preview, comparison or the injection lab to revisit the earlier instructions. The grounded route deliberately uses V2.

Spring AI builds and sends messages and renders templates. Role design, examples and abstention instructions are prompt engineering techniques. Version selection, fixture lookup, budget enforcement and rule-based checks are application code. [Spring AI reference](https://docs.spring.io/spring-ai/reference/)
