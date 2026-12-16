package com.fiat.spring_ai_learning.structured;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.prompt.FinancialContext;
import com.fiat.spring_ai_learning.prompt.PromptComposer;
import com.fiat.spring_ai_learning.service.ChatResponses;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Comparison;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Inference;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Metadata;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Stage;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Status;
import com.fiat.spring_ai_learning.structured.model.ConceptExplanation;
import com.fiat.spring_ai_learning.structured.model.FinancialIntent;
import com.fiat.spring_ai_learning.structured.model.GroundedFinancialAnswer;
import com.openai.errors.OpenAIServiceException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.GuardrailRefusal;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.SystemPromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.converter.ListOutputConverter;
import org.springframework.ai.converter.MapOutputConverter;
import org.springframework.ai.converter.StructuredOutputConverter;
import org.springframework.ai.openai.OpenAiChatModel.ResponseFormat;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.JacksonException;

public final class StructuredOutputService {

    private static final String CONCEPT_TASK = "Explain the requested Spring AI concept with concise teaching points.";
    private static final String OPERATION = "structured_output";
    private static final ParameterizedTypeReference<List<ConceptExplanation>> CONCEPT_LIST =
            new ParameterizedTypeReference<>() {};

    private final ChatModel model;
    private final ChatClient client;
    private final StructuredOutputLab lab;
    private final StructuredOutputValidator validator;
    private final PromptComposer composer;
    private final SystemPromptTemplate intentPrompt =
            new SystemPromptTemplate(new ClassPathResource("prompts/structured/financial-intent.st"));
    private final SystemPromptTemplate groundedPrompt =
            new SystemPromptTemplate(new ClassPathResource("prompts/structured/grounded-answer.st"));

    StructuredOutputService(ChatModel model, ChatClient client, StructuredOutputLab lab,
                            StructuredOutputValidator validator, PromptComposer composer) {
        this.model = model;
        this.client = client;
        this.lab = lab;
        this.validator = validator;
        this.composer = composer;
    }

    Inference<ConceptExplanation> bean(String question) {
        var converter = new BeanOutputConverter<>(ConceptExplanation.class);
        return promptBased(StructuredOutputType.CONCEPT, converter, prompt(CONCEPT_TASK, question), null);
    }

    Inference<ConceptExplanation> entity(String question) {
        var request = conceptCall(question, defaults());
        return entityResult(StructuredOutputType.CONCEPT, StructuredOutputMode.PROMPT,
                () -> request.responseEntity(ConceptExplanation.class));
    }

    Inference<Map<String, Object>> map(String question) {
        return promptBased(StructuredOutputType.MAP, new MapOutputConverter(),
                prompt("Extract concise key-value educational attributes about the requested concept.", question), null);
    }

    Inference<List<String>> list(String question) {
        return promptBased(StructuredOutputType.LIST, new ListOutputConverter(),
                prompt("List Spring AI concepts relevant to the request. Avoid commas within individual names.", question), null);
    }

    Inference<List<ConceptExplanation>> generic(String question) {
        var request = client.prompt().system("Explain several Spring AI concepts relevant to the request.")
                .user(question).options(defaults().mutate()).call();
        return entityResult(StructuredOutputType.GENERIC, StructuredOutputMode.PROMPT,
                () -> request.responseEntity(CONCEPT_LIST));
    }

    Inference<FinancialIntent> intent(String question) {
        var converter = new BeanOutputConverter<>(FinancialIntent.class);
        var prompt = new Prompt(List.of(intentPrompt.createMessage(), new UserMessage(question)), defaults());
        return promptBased(StructuredOutputType.INTENT, converter, prompt, null);
    }

    Inference<GroundedFinancialAnswer> grounded(String question, FinancialContext context) {
        var composition = composer.grounded(new SystemMessage(groundedPrompt.render()), context, question);
        var prompt = new Prompt(composition.prompt().getInstructions(), defaults());
        var converter = new BeanOutputConverter<>(GroundedFinancialAnswer.class);
        return promptBased(StructuredOutputType.GROUNDED, converter, prompt, composition.fixtureId());
    }

    Inference<ConceptExplanation> nativeOutput(String question, StructuredOutputMode mode) {
        var options = defaults();
        if (mode == StructuredOutputMode.JSON_SCHEMA) {
            return nativeSchema(conceptCall(question, options));
        }
        var format = ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build();
        var prompt = new Prompt(List.of(new SystemMessage(CONCEPT_TASK
                + " Return one JSON object with concept, summary, difficulty and keyPoints. "
                + "Use BEGINNER, INTERMEDIATE or ADVANCED for difficulty."), new UserMessage(question)),
                options.mutate().responseFormat(format).build());
        var converter = new BeanOutputConverter<>(ConceptExplanation.class);
        return nativeRequest(() -> invoke(StructuredOutputType.CONCEPT, mode, converter, prompt, null));
    }

    Comparison compare(String question) {
        // Prepare both requests with the same validated question and independent copies of the same defaults.
        var options = defaults();
        var promptRequest = conceptCall(question, options);
        var nativeRequest = conceptCall(question, options);
        var promptResult = entityResult(StructuredOutputType.CONCEPT, StructuredOutputMode.PROMPT,
                () -> promptRequest.responseEntity(ConceptExplanation.class));
        return new Comparison(2, promptResult, nativeSchema(nativeRequest));
    }

    private ChatClient.CallResponseSpec conceptCall(String question, OpenAiChatOptions options) {
        return client.prompt().system(CONCEPT_TASK).user(question).options(options.mutate()).call();
    }

    private Inference<ConceptExplanation> nativeSchema(ChatClient.CallResponseSpec request) {
        return nativeRequest(() -> entityResult(StructuredOutputType.CONCEPT, StructuredOutputMode.JSON_SCHEMA,
                () -> request.responseEntity(ConceptExplanation.class, ChatClient.EntityParamSpec::useProviderStructuredOutput)));
    }

    private static <T> Inference<T> nativeRequest(Supplier<Inference<T>> call) {
        try {
            return call.get();
        } catch (OpenAIServiceException ex) {
            if (ex.statusCode() == 400 || ex.statusCode() == 422) {
                throw StructuredOutputException.upstream("NATIVE_REQUEST_REJECTED", "The provider rejected the native output request.");
            }
            throw ex;
        }
    }

    private <T> Inference<T> promptBased(StructuredOutputType type, StructuredOutputConverter<T> converter,
                                         Prompt prompt, String allowedSource) {
        String format = converter.getFormat();
        var formatted = prompt.augmentUserMessage(message -> message.mutate()
                .text(message.getText() + System.lineSeparator() + format).build());
        return invoke(type, StructuredOutputMode.PROMPT, converter, formatted, allowedSource);
    }

    private <T> Inference<T> invoke(StructuredOutputType type, StructuredOutputMode mode,
                                    StructuredOutputConverter<T> converter, Prompt prompt, String allowedSource) {
        var response = ChatResponses.measure(OPERATION, () -> requireUsableResponse(model.call(prompt)));
        String raw = requireText(response.answer());
        var conversion = lab.convert(type, converter, raw);
        if (conversion.conversion().status() == Status.FAIL) {
            throw conversionFailure(conversion.conversion().violations().getFirst().code());
        }
        return validated(type, mode, response, raw, conversion.value(), allowedSource);
    }

    private <T> Inference<T> entityResult(StructuredOutputType type, StructuredOutputMode mode,
                                          Supplier<ResponseEntity<ChatResponse, T>> call) {
        long start = System.nanoTime();
        ResponseEntity<ChatResponse, T> result;
        try {
            result = call.get();
        } catch (JacksonException ex) {
            throw conversionFailure(StructuredOutputLab.conversionCode(ex));
        }
        var response = ChatResponses.describe(OPERATION, requireUsableResponse(result.response()), start);
        return validated(type, mode, response, requireText(response.answer()), result.entity(), null);
    }

    private <T> Inference<T> validated(StructuredOutputType type, StructuredOutputMode mode,
                                       ChatMetadataResult response, String raw, T value, String allowedSource) {
        var validation = validator.validate(type, raw, Stage.checked(List.of()), value, allowedSource);
        if (!validation.valid()) {
            throw StructuredOutputException.invalidOutput(validation);
        }
        var metadata = new Metadata(response.model(), response.usage(), response.finishReason(), response.latencyMs());
        return new Inference<>(mode, value, metadata);
    }

    private static ChatResponse requireUsableResponse(ChatResponse response) {
        var generation = response == null ? null : response.getResult();
        var finish = generation == null ? FinishReasonCategory.UNSPECIFIED
                : generation.getMetadata().getFinishReasonCategory();
        if ((response != null && GuardrailRefusal.isRefusal(response)) || finish == FinishReasonCategory.FILTERED
                || finish == FinishReasonCategory.TRUNCATED || finish == FinishReasonCategory.TOOL_CALL) {
            throw StructuredOutputException.upstream("OUTPUT_INCOMPLETE", "The provider did not return a complete answer.");
        }
        return response;
    }

    private static String requireText(String text) {
        if (text == null) {
            throw StructuredOutputException.upstream("EMPTY_OUTPUT", "The model returned no assistant text.");
        }
        if (text.length() > StructuredOutputLab.MAX_RAW_LENGTH) {
            throw StructuredOutputException.upstream("OUTPUT_TOO_LARGE", "The model output exceeded the lesson limit.");
        }
        return text;
    }

    private static StructuredOutputException conversionFailure(String code) {
        return StructuredOutputException.upstream(code, "The model output could not be converted.");
    }

    private Prompt prompt(String instructions, String question) {
        return new Prompt(List.of(new SystemMessage(instructions), new UserMessage(question)), defaults());
    }

    private OpenAiChatOptions defaults() {
        // Explicit options replace direct model defaults. Keep the configured sampling and model.
        return ((OpenAiChatOptions) model.getOptions()).mutate().responseFormat(null).build();
    }
}
