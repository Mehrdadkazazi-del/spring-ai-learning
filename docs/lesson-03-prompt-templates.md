# Lesson 03 · Prompt templates

`PromptTemplate` reads trusted source from a `Resource` or a string and delegates substitution to a `TemplateRenderer`. `createMessage(Map<String, Object>)` returns a `UserMessage`. `SystemPromptTemplate` extends `PromptTemplate` and overrides that method to create a `SystemMessage`. The rendering methods `render()` and `render(Map)` return strings without invoking a model. [PromptTemplate Javadoc](https://docs.spring.io/spring-ai/docs/2.1.x/api/org/springframework/ai/chat/prompt/PromptTemplate.html) · [Spring AI template reference](https://docs.spring.io/spring-ai/reference/2.1-SNAPSHOT/chatclient/basics.html)

`LabPrompts` loads all three `.st` resources with `ClassPathResource`. The extension is a project convention. Spring AI receives the resource contents through the constructor. The concept template substitutes `concept`, `experience` and `language`, then packages the rendered user text with the Fiat system instruction. The system-role template substitutes a server-selected instruction. The classification resource provides a constant system instruction for the explicit few-shot messages. The templates are initialized once and each call supplies its own parameter map. The lesson does not mutate them with `PromptTemplate.add`.

`PromptTemplateTests.resourceTemplateAndFluentParametersRenderTheSameLiteralValue` uses that same concept resource through `ChatClient`:

```java
client.prompt()
      .user(user -> user.text(resource)
                        .param("concept", concept)
                        .param("experience", "advanced")
                        .param("language", "English"))
      .call()
      .chatResponse();
```

The test captures the prompt at a fake `ChatModel` and compares its user text with the explicit template path. `DefaultChatClientUtils.toChatClientRequest` invokes a template renderer for fluent system or user text with parameters. Messages already constructed by the application are passed as message objects.

## Renderer experiments

| Case | Verified behavior with Spring AI 2.1.0 |
| --- | --- |
| Default renderer | `PromptTemplate` uses `StTemplateRenderer` with `{` and `}` delimiters. |
| Required variable omitted | The default `ValidationMode.THROW` raises `IllegalStateException` listing missing variable names. MVC validates required inputs before rendering the lab resource. |
| Literal JSON in template source | A template containing `{"status":"SUCCESS"}` can be interpreted as StringTemplate syntax. The test fixture raises `IllegalArgumentException` at renderer compilation. |
| Explicit delimiters | `StTemplateRenderer.builder().startDelimiterToken('<').endDelimiterToken('>').build()` lets JSON braces remain literal while `<topic>` is substituted. |
| No-op renderer | `new NoOpTemplateRenderer()` returns the input template verbatim, including placeholders. |
| Literal braces in parameter data | The rendered JSON example stays intact. The string value is substituted as content and is not parsed as template source. |

`TemplateRenderer` is a `BiFunction` taking text and a variable map. `StTemplateRenderer.apply` creates a StringTemplate instance per render. Using trusted template sources prevents a user from supplying template expressions. Prompt injection is a separate model-behavior problem: a parameter value can still contain instructions that the model may follow. [TemplateRenderer API](https://docs.spring.io/spring-ai/docs/2.1.x/api/org/springframework/ai/template/TemplateRenderer.html) · [StTemplateRenderer API](https://docs.spring.io/spring-ai/docs/2.1.x/api/org/springframework/ai/template/st/StTemplateRenderer.html)
