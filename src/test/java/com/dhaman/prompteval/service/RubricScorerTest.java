package com.dhaman.prompteval.service;

import com.dhaman.prompteval.model.EvalCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RubricScorerTest {
    private final RubricScorer scorer = new RubricScorer(new ObjectMapper());

    @Test
    void awardsFullScoreWhenJsonKeywordsLengthAndForbiddenChecksPass() {
        EvalCase evalCase = new EvalCase(
                "ticket-triage",
                "Double charge",
                "Charged twice",
                "JSON",
                "BILLING, HIGH, refund",
                "As an AI, ```",
                40
        );

        String output = "{\"category\":\"BILLING\",\"priority\":\"HIGH\",\"nextStep\":\"Issue refund\"}";
        RubricScorer.ScoreOutcome result = scorer.score(evalCase, output);

        assertEquals(100.0, result.score());
        assertTrue(result.passed());
        assertTrue(result.formatValid());
    }

    @Test
    void failsWhenOutputUsesMarkdownCodeFenceOrForbiddenPhrase() {
        EvalCase evalCase = new EvalCase(
                "ticket-triage",
                "Double charge",
                "Charged twice",
                "JSON",
                "BILLING, HIGH",
                "As an AI, ```",
                40
        );

        String output = "```json\n{\"category\":\"BILLING\",\"priority\":\"HIGH\"}\n```";
        RubricScorer.ScoreOutcome result = scorer.score(evalCase, output);

        assertFalse(result.formatValid());
        assertFalse(result.passed());
        assertTrue(result.justification().contains("Forbidden hit"));
    }

    @Test
    void deductsPointsWhenWordLimitExceededOrKeywordMissing() {
        EvalCase evalCase = new EvalCase(
                "summary",
                "Concise summary",
                "Long input",
                "TEXT",
                "refund, invoice",
                "As an AI",
                5
        );

        String output = "This invoice issue requires many extra words beyond five";
        RubricScorer.ScoreOutcome result = scorer.score(evalCase, output);

        assertTrue(result.formatValid());
        assertFalse(result.passed());
        assertTrue(result.justification().contains("missing: refund"));
    }
}
