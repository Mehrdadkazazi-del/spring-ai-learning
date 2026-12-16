# Lesson 05 · Validation and errors

A deserialized object is an input to validation. A valid object is still untrusted model output.

| Stage | What the lesson does | Example |
| --- | --- | --- |
| Conversion | Calls the real Spring AI converter. | An invalid enum can prevent Jackson from constructing a record. |
| Structural | Reads the cleaned text and validates the original JSON tree with the generated schema using the resolved networknt validator. Checks object shape for map and nonblank comma-delimited items for list. | Jackson can ignore an unknown property or coerce a number to a String. The original JSON still fails the schema check. |
| Bean Validation | Calls `jakarta.validation.Validator.validate` explicitly. Cascades into the nested POJO with `@Valid` and validates elements of a generic collection. | A blank summary can satisfy a JSON string schema and fail `@NotBlank`. |
| Semantic | Checks intent fields and grounding against trusted application context. | A clarification question contradicts `clarificationRequired: false`. |

`/validate` reports stages as `PASS`, `FAIL`, or `SKIPPED`. Structural checks can run even when conversion fails. Bean Validation needs an instance. Semantic rules exist for financial intent and grounded answers. Map and list have no Bean Validation constraints. `valid` requires a non-null mapping, passing structure and no failing applicable checks. MVC automatically validates only designated controller inputs. It does not validate Java objects constructed later inside the service.

Errors contain codes such as `MISSING_PROPERTY`, `NOT_BLANK`, and `UNAUTHORIZED_SOURCE`. Schema diagnostics use the root path `$` and known keywords to avoid reflecting arbitrary output keys. Bean and semantic paths come from Java property names and trusted rule definitions. They do not include rejected values. The lesson keeps the framework's cleaning behavior but runs the structural check with trailing-token detection enabled.

| Status | Example |
| --- | --- |
| 200 | Local conversion and validation diagnostics include their failures in the report. |
| 400 | Malformed HTTP JSON, missing or oversized required input, or unsupported server-defined identifier. |
| 502 | Empty, incomplete or oversized model output, conversion failure, validation rejection, or upstream error. A native upstream 400/422 has code `NATIVE_REQUEST_REJECTED`. |
| 503 | Inference disabled, upstream rate limiting, or upstream unavailability. `INFERENCE_DISABLED` identifies the local case. |
| 504 | Existing upstream timeout mapping. |

Inference responses expose accepted typed fields and metadata. Provider errors and validation failures omit raw output, prompts and credentials. Explicit conversion checks the text size before calling the converter. ChatClient's class/type overloads map inside the framework, so this lesson's text size check happens after that internal mapping. Jackson's parser constraints apply during the internal mapping. Local fields have input size limits before conversion.

Spring AI 2.1.0 also offers `EntityParamSpec.validateSchema()`. It installs `StructuredOutputValidationAdvisor`, which can call the model again with schema error feedback. The lesson validates once locally and leaves the existing transport retry settings intact. Output repair and semantic retries would need explicit policies for costs, error feedback and call limits. [StructuredOutputValidationAdvisor source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-client-chat/src/main/java/org/springframework/ai/chat/client/advisor/StructuredOutputValidationAdvisor.java)
