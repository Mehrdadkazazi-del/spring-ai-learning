package com.fiat.spring_ai_learning.dto.prompt;

import java.math.BigDecimal;

public record ChatOptionsRequest(String message, Double temperature, BigDecimal maxTokens, Double topP) {

    public static final int MAX_OUTPUT_TOKENS = 2_048;
}
