# Lesson 04 · Token budgeting

Tokenization splits text into units defined by an encoding. Words, punctuation, numbers and Persian script can tokenize differently. `inputCharacters` counts UTF-16 code units in the message texts. `estimatedInputTokens` sums text estimates for the system, examples, context and final message. `response.usage.promptTokens` is the provider's report and can be absent or differ from the estimate. `response.usage.completionTokens` is the provider's reported output usage.

| Quantity | Meaning in the lab |
| --- | --- |
| Estimated input tokens | Sum of the estimates for each message's text |
| Reserved output tokens | Capacity reserved by the app and sent as `max_completion_tokens` on inference |
| Application budget | Local limit covering estimated input plus reserved output |
| Model context window | Model-specific runtime sequence capacity, which depends on the deployed model and provider |

`PromptBudget` uses the existing Spring AI `TokenCountEstimator` and `JTokkitTokenCountEstimator`. The no-argument constructor uses `CL100K_BASE`. No dependency was added. Message roles, separators and other protocol framing can add overhead. Encoding choices also differ across deployments. This calculation is a text estimate and does not guarantee that a provider will accept the request or bill for the same token count.

The `dev` document in `application.properties` sets 1,024 tokens for the application budget and reserves 256 for output. A prompt fits when its input estimate is at most 768. These limits are lab policy. `/budget` without `strategy` estimates a V2 assistant prompt. Including a strategy estimates the corresponding classifier prompt. Both can take a fixture. `/preview` and `/budget` return the estimate even when it exceeds the budget. Inference routes return HTTP 400 before calling the model. `/compare` validates both versions first. `omittedExamples` is always zero because the policy rejects an oversized inference request and preserves the composed prompt.

System instructions, example pairs and a large fixture each add input tokens. Additional tokens can increase cost and latency, with the size of the effect depending on provider pricing, caching and model behavior. Keep the output cap and sampling settings stable for comparisons. Use provider-reported usage when studying observed consumption and keep latency separate from quality.
