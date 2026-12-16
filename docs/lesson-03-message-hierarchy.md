# Lesson 03 · Message hierarchy

`org.springframework.ai.chat.messages.Message` extends `org.springframework.ai.content.Content`. A message describes one item in an ordered prompt. It exposes text and metadata through `Content` and the role via `getMessageType()`. `AbstractMessage` stores the common state. Spring AI 2.1.0 reports the role values `system`, `user`, `assistant` and `tool` through `MessageType.getValue()`. Provider adapters translate these types to their protocol. Metadata is a map attached to the message. An arbitrary application metadata entry does not automatically become provider JSON. [Message sources](https://github.com/spring-projects/spring-ai/tree/v2.1.0/spring-ai-model/src/main/java/org/springframework/ai/chat/messages)

```mermaid
classDiagram
    class Content {
        <<interface>>
    }
    class MediaContent {
        <<interface>>
    }
    class Message {
        <<interface>>
        +getMessageType() MessageType
    }
    class AbstractMessage {
        <<abstract>>
    }
    class MessageType {
        <<enumeration>>
        SYSTEM
        USER
        ASSISTANT
        TOOL
    }
    Content <|-- Message
    Content <|-- MediaContent
    Message <|.. AbstractMessage
    AbstractMessage <|-- SystemMessage
    AbstractMessage <|-- UserMessage
    AbstractMessage <|-- AssistantMessage
    AbstractMessage <|-- ToolResponseMessage
    MediaContent <|.. UserMessage
    MediaContent <|.. AssistantMessage
    Message --> MessageType
    Prompt o-- Message : ordered instructions
    Generation --> AssistantMessage : output
```

| Type | Meaning in this lesson |
| --- | --- |
| `SystemMessage` | High-level behavioral instructions. The role lab selects a server-owned teaching persona. The instructions can influence the model and provide no security boundary. |
| `UserMessage` | The current question or a sample user turn in a few-shot prompt. |
| `AssistantMessage` | The generated reply when read from a `Generation`, or a plausible prior assistant turn deliberately supplied as input. |
| `ToolResponseMessage` | A message carrying results correlated to tool call identifiers. It is part of the framework hierarchy. The lab creates no tool calls or tool responses. |

`LabPrompts.classificationPrompt` sends a system instruction, two fictional user/assistant pairs and the current user message. The pairs are rebuilt for each call. There is no stored conversation history. Compare it with a zero-shot prompt containing only the classification system instruction and the final user turn. The model's output is free-form, even though the prompt requests a category name.

`POST /api/v1/ai/lab/preview` constructs a local two-message `Prompt` from the selected public role template and the current request. It returns only each message's role and text through application-owned records. The result describes this local prompt. Advisor processing, effective options and provider serialization are observable in the inference tests.
