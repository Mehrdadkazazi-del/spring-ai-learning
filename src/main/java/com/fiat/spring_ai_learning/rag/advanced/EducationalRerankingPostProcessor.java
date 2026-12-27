package com.fiat.spring_ai_learning.rag.advanced;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;

final class EducationalRerankingPostProcessor implements DocumentPostProcessor {

    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");

    @Override
    public List<Document> process(Query query, List<Document> documents) {
        return rank(query, documents).stream().map(ScoredDocument::document).toList();
    }

    List<ScoredDocument> rank(Query query, List<Document> documents) {
        Set<String> queryTokens = tokens(query.text());
        return documents.stream()
                .map(document -> new ScoredDocument(document, relevance(queryTokens, document)))
                .sorted(Comparator.comparingDouble(ScoredDocument::rerankingScore).reversed())
                .toList();
    }

    private static double relevance(Set<String> queryTokens, Document document) {
        var documentTokens = tokens(document.getText());
        long matches = queryTokens.stream().filter(documentTokens::contains).count();
        double coverage = queryTokens.isEmpty() ? 0 : (double) matches / queryTokens.size();
        Double score = document.getScore();
        double similarity = score == null || !Double.isFinite(score) ? 0 : Math.clamp(score, 0, 1);
        return 0.7 * coverage + 0.3 * similarity;
    }

    private static Set<String> tokens(String text) {
        if (text == null) {
            return Set.of();
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replace('ي', 'ی').replace('ك', 'ک');
        return TOKEN.matcher(normalized).results().map(match -> match.group()).collect(Collectors.toSet());
    }

    record ScoredDocument(Document document, double rerankingScore) {
    }
}
