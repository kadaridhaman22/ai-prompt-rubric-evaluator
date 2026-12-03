package com.dhaman.prompteval.service;

import com.dhaman.prompteval.model.EvalCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic 100-point rubric grader for LLM outputs.
 */
@Service
public class RubricScorer {
    private final ObjectMapper objectMapper;

    public RubricScorer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ScoreOutcome score(EvalCase evalCase, String rawOutput) {
        String output = rawOutput == null ? "" : rawOutput.trim();
        if (output.isEmpty()) {
            return new ScoreOutcome(0.0, false, false, "Output is empty.");
        }

        boolean formatValid = checkFormat(evalCase.getExpectedFormat(), output);
        double formatPoints = formatValid ? 25.0 : 0.0;

        List<String> required = parseCsv(evalCase.getRequiredKeywords());
        List<String> missingKeywords = findMissingKeywords(output, required);
        double keywordPoints = required.isEmpty()
                ? 35.0
                : 35.0 * (required.size() - missingKeywords.size()) / required.size();

        List<String> forbidden = parseCsv(evalCase.getForbiddenKeywords());
        List<String> forbiddenHits = findMatchedKeywords(output, forbidden);
        double forbiddenPoints = forbiddenHits.isEmpty() ? 20.0 : 0.0;

        int wordCount = output.split("\\s+").length;
        int maxWords = evalCase.getMaxWords() == null ? 150 : evalCase.getMaxWords();
        boolean withinLimit = wordCount <= maxWords;
        double lengthPoints = withinLimit ? 20.0 : 0.0;

        double total = Math.round((formatPoints + keywordPoints + forbiddenPoints + lengthPoints) * 10.0) / 10.0;
        boolean passed = total >= 70.0 && formatValid && forbiddenHits.isEmpty();

        String justification = buildJustification(
                evalCase.getExpectedFormat(), formatValid, formatPoints,
                required, missingKeywords, keywordPoints,
                forbiddenHits, forbiddenPoints,
                wordCount, maxWords, lengthPoints
        );
        return new ScoreOutcome(total, passed, formatValid, justification);
    }

    private boolean checkFormat(String expectedFormat, String output) {
        if ("JSON".equalsIgnoreCase(expectedFormat)) {
            try {
                objectMapper.readTree(output);
                return output.startsWith("{") || output.startsWith("[");
            } catch (Exception ex) {
                return false;
            }
        }
        return !output.isBlank();
    }

    private List<String> parseCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
    }

    private List<String> findMissingKeywords(String output, List<String> required) {
        String lower = output.toLowerCase(Locale.ROOT);
        List<String> missing = new ArrayList<>();
        for (String kw : required) {
            if (!lower.contains(kw.toLowerCase(Locale.ROOT))) {
                missing.add(kw);
            }
        }
        return missing;
    }

    private List<String> findMatchedKeywords(String output, List<String> forbidden) {
        String lower = output.toLowerCase(Locale.ROOT);
        List<String> hits = new ArrayList<>();
        for (String kw : forbidden) {
            if (lower.contains(kw.toLowerCase(Locale.ROOT))) {
                hits.add(kw);
            }
        }
        return hits;
    }

    private String buildJustification(String expectedFormat, boolean formatValid, double formatPoints,
                                      List<String> required, List<String> missingKeywords, double keywordPoints,
                                      List<String> forbiddenHits, double forbiddenPoints,
                                      int wordCount, int maxWords, double lengthPoints) {
        StringBuilder sb = new StringBuilder();
        sb.append("Format (").append(expectedFormat).append("): ")
                .append(formatValid ? "valid" : "invalid")
                .append(" (+").append(Math.round(formatPoints)).append(") | ");

        if (required.isEmpty()) {
            sb.append("Keywords: none required (+35) | ");
        } else {
            int matched = required.size() - missingKeywords.size();
            sb.append("Keywords: ").append(matched).append("/").append(required.size())
                    .append(" (+").append(Math.round(keywordPoints)).append(")");
            if (!missingKeywords.isEmpty()) {
                sb.append(" [missing: ").append(String.join(", ", missingKeywords)).append("]");
            }
            sb.append(" | ");
        }

        if (forbiddenHits.isEmpty()) {
            sb.append("Forbidden: none (+20) | ");
        } else {
            sb.append("Forbidden hit: ").append(String.join(", ", forbiddenHits)).append(" (+0) | ");
        }

        sb.append("Length: ").append(wordCount).append("/").append(maxWords)
                .append(" words (+").append(Math.round(lengthPoints)).append(")");
        return sb.toString();
    }

    public record ScoreOutcome(double score, boolean passed, boolean formatValid, String justification) {}
}
