package com.fiat.spring_ai_learning.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class AiConfigTests {

    private final AiConfig config = new AiConfig();

    @Test
    void preservesTheProviderApiPrefix() {
        var connection = config.providerConnection("https://example.invalid/gateway/v1/", "test-key", "test-model");

        assertThat(connection.getBaseUrl()).isEqualTo("https://example.invalid/gateway/v1/");
    }

    @Test
    void rejectsDuplicateVersionAndFullCompletionEndpoint() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> config.providerConnection("https://example.invalid/v1/v1", "test-key", "test-model"))
                .withMessageContaining("at most one /v1");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> config.providerConnection(
                        "https://example.invalid/v1/chat/completions", "test-key", "test-model"))
                .withMessageContaining("no /chat/completions suffix");
    }

    @Test
    void rejectsMissingCredentialsAndModel() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> config.providerConnection("https://example.invalid/v1", "", "test-model"))
                .withMessageContaining("LLM_API_KEY");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> config.providerConnection("https://example.invalid/v1", "test-key", " "))
                .withMessageContaining("LLM_MODEL");
    }

    @Test
    void malformedUrlDoesNotRevealTheSuppliedValue() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> config.providerConnection("invalid private URL", "test-key", "test-model"))
                .withMessage("LLM_BASE_URL must be a valid HTTP(S) API base URL.")
                .withNoCause();
    }
}
