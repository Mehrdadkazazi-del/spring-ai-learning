# Lesson 04 · Exercises and IntelliJ source study

## Exercises

1. Start `dev` and preview V1 and V2 on the same Persian question. Mark the role, task, constraints and output instructions in the responses.
2. Debug `PromptComposerTests.classificationHasExactlyTheSelectedExamplesInOrder`. Trace the list for zero, one and four examples. Count the extra messages.
3. Debug the fixture selection test. Search the final list for the context and the exact question, then inspect the JSON tree recovered from the context message.
4. Preview the three injection scenarios under both versions. Find the marker's position and predict which evaluator output will result from a response that quotes the marker.
5. Use `/budget` with and without a strategy and fixture. Compare estimates for English and Persian inputs. Locate the threshold at which `fits` changes and verify that preview still preserves the whole question.
6. Run the synthetic evaluator cases. Write a response that contains the right value but contradicts the fixture and determine which human review step catches it.
7. Design a regression case for a past-date question with the wrong fixture date. Define the expected behavior and identify which existing checks can observe it.
8. With explicit opt-in and valid provider configuration, repeat the maximum withdrawal question with the policy, statistics, and no fixture. Record outputs and classify the observed answers by evidence and abstention.
9. Optional live experiment. Repeat the same version comparison with fixed settings. Keep a case-by-case record of response content and transport failures.

## IntelliJ breakpoints

Reload the Maven project with JDK 21 and download dependency sources if IntelliJ has not attached them. Start with **Debug** on `PromptEngineeringEndpointsTests.comparisonOnlyChangesSystemInstructionsAndInvokesTheProviderTwice` and `PromptEngineeringEndpointsTests.fluentClassifierSendsOnlyItsOwnSystemMessageAndKeepsTheQuestionLast`. They traverse MVC, Spring AI and the SDK with the in-process fake provider. `LocalPromptEngineeringTests.previewsAndBudgetWorkWithoutCredentialsAndInferenceRoutesReturn503` is the corresponding local path.

| Step | Breakpoint | Inspect |
| --- | --- | --- |
| Receive request | `PromptEngineeringController.compare` or `preview`, first executable line | Bound record fields and the incoming question |
| Select version | `PromptEngineeringController.selection` for preview, then `PromptComposer.assistant` | Validated enum and template selected from `versions`; compare passes V1 and V2 explicitly |
| Load resources at startup | `PromptComposer` constructor at template creation and `loadFixture` at resource read | Classpath resource and fixture ID. For framework loading, step into `org.springframework.ai.chat.prompt.PromptTemplate(Resource, Map, TemplateRenderer)` at `resource.getInputStream()` |
| Render template | `PromptTemplate.render(Map)` and `org.springframework.ai.template.st.StTemplateRenderer.apply` | Template source, variable keys and the fixture JSON value. The fixed system template can reach `PromptTemplate.render()` |
| Compose message list | `PromptComposer.compose` at each `messages.add` and the final `new Prompt` | System role, optional context role, example pair roles and final user role |
| Build grounded input | `PromptEngineeringController.grounded` at `composer.assistant` | Context enum and returned `Composition.fixtureId`, followed by `Prompt.getInstructions()` |
| Estimate budget | `PromptBudget.estimate` | `system`, `context`, `examples`, `user`, `total` and `reservedOutputTokens` |
| Resolve options | `PromptEngineeringService.resolveOptions`, `org.springframework.ai.openai.OpenAiChatModel.buildRequestPrompt` | Model ID, inherited sampling parameters and completion cap. For the fluent path, inspect `org.springframework.ai.chat.client.DefaultChatClientUtils.toChatClientRequest` at `combineWith` |
| Invoke the framework | `PromptEngineeringService.invokeModel` inside the lambda and `PromptEngineeringService.classify` at `chatResponse()` | Explicit prompt and options. For classifier, step into `org.springframework.ai.chat.client.advisor.ChatModelCallAdvisor.adviseCall` at `chatModel.call` |
| Inspect provider request | `OpenAiChatModel.createRequest(Prompt, boolean)`, then `ChatEndpointsTests.ProviderStub.intercept` after `request.body().writeTo(body)` | SDK request params, URL path and serialized JSON body in the test. Avoid inspecting or sharing authorization headers |
| Extract metadata | `OpenAiChatModel.toChatResponse` and `ChatResponses.measure` after `call.get()` | Provider response model, usage, result, finish reason and elapsed time |
| Apply evaluation | `PromptEvaluator.evaluateGrounded` and `check` | Selected expectations, normalized response text and status |
| Compare versions | `PromptEngineeringController.compare` just before `requireInference`, then `PromptEngineeringService.compare` | Both budget estimates, shared options and the two answers |

## Interview questions

1. Which prompt anatomy elements map to distinct Spring AI message roles?
2. How can a system instruction distinguish a policy question from a request for live statistics?
3. What behavior can change when a prompt resource changes without Java changes?
4. How would you restore a prompt version and retain reproducibility of evaluation results?
5. What does in-context learning change during a request?
6. Why can reordering few-shot examples change an intent label?
7. How do you confirm the user's question is the final message after framework processing?
8. How do direct `ChatModel` and the configured `ChatClient` apply defaults in this lab?
9. How would you detect an extra system message in a test?
10. Why does the maximum withdrawal experiment use the same question with three context selections?
11. How would you distinguish an unsupported answer from a contradiction?
12. How can an instruction embedded in fixture data influence model output?
13. What does JSON encoding preserve when the data includes quotes, braces and closing tags?
14. How do template injection, prompt injection, SQL injection and authorization failures differ?
15. How does CL100K_BASE text estimation differ from the provider's reported usage?
16. What policy prevents the baseline call when only the engineered prompt exceeds its budget?
17. Why is absence of the marker inconclusive for overall security?
18. When should a deterministic check return inconclusive?
19. What sampling controls and repeated trials would make a version comparison easier to interpret?
20. What would you test before using an intent category in a financial workflow?
