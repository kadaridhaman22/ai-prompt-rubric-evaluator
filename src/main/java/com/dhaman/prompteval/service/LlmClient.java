package com.dhaman.prompteval.service;

import com.dhaman.prompteval.model.EvalCase;
import com.dhaman.prompteval.model.PromptTemplate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Executes a prompt template either against the Gemini API or the local offline simulator.
 */
@Service
public class LlmClient {
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${prompteval.gemini.api-key:}")
    private String apiKey;

    @Value("${prompteval.gemini.model:gemini-2.5-flash}")
    private String model;

    public LlmClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public boolean isGeminiConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public GenerationOutcome generate(PromptTemplate template, EvalCase evalCase, boolean useLiveGemini) {
        long start = System.currentTimeMillis();
        if (useLiveGemini && isGeminiConfigured()) {
            try {
                String output = callGemini(template, evalCase);
                return new GenerationOutcome(output, System.currentTimeMillis() - start, "GEMINI_API");
            } catch (Exception ex) {
                String simulated = simulateOutput(template, evalCase);
                return new GenerationOutcome(simulated, System.currentTimeMillis() - start, "OFFLINE_FALLBACK");
            }
        }
        String simulated = simulateOutput(template, evalCase);
        long elapsed = Math.max(12L, System.currentTimeMillis() - start);
        return new GenerationOutcome(simulated, elapsed, "OFFLINE_SIMULATOR");
    }

    private String callGemini(PromptTemplate template, EvalCase evalCase) throws Exception {
        String renderedUser = template.getUserPromptTemplate().replace("{{input}}", evalCase.getInputText());
        String fullPrompt = template.getSystemPrompt() + "\n\n" + renderedUser;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", fullPrompt)))));
        body.put("generationConfig", Map.of("temperature", 0.1, "maxOutputTokens", 512));

        URI endpoint = URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent");
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Gemini API returned HTTP " + response.statusCode());
        }
        JsonNode root = objectMapper.readTree(response.body());
        JsonNode text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        if (!text.isTextual() || text.asText().isBlank()) {
            throw new IllegalStateException("Gemini returned empty text");
        }
        return text.asText().trim();
    }

    /**
     * Produces a repeatable response reflecting how strict and clear the prompt instructions are.
     * This lets the project run and demonstrate v1-vs-v2 prompt regressions without an external API key.
     */
    String simulateOutput(PromptTemplate template, EvalCase evalCase) {
        String combinedPrompt = (template.getSystemPrompt() + " " + template.getUserPromptTemplate())
                .toLowerCase(Locale.ROOT);
        String inputLower = evalCase.getInputText().toLowerCase(Locale.ROOT);

        boolean asksJsonOnly = combinedPrompt.contains("only valid json") || combinedPrompt.contains("raw json");
        boolean asksJson = combinedPrompt.contains("json");
        boolean forbidsFiller = combinedPrompt.contains("no markdown") || combinedPrompt.contains("no extra text")
                || combinedPrompt.contains("concise");
        boolean specifiesFields = combinedPrompt.contains("category") && combinedPrompt.contains("priority");

        String category = inferCategory(inputLower);
        String priority = inferPriority(inputLower);
        String action = inferAction(inputLower);

        if ("JSON".equalsIgnoreCase(evalCase.getExpectedFormat())) {
            if (asksJsonOnly && specifiesFields && forbidsFiller) {
                return """
                        {"category":"%s","priority":"%s","nextStep":"%s"}"""
                        .formatted(category, priority, action);
            }
            if (asksJson) {
                return """
                        Sure! Here is the ticket classification:
                        ```json
                        {"category": "%s", "priority": "%s"}
                        ```""".formatted(category, priority);
            }
            return "As an AI assistant, this looks like a " + category
                    + " issue. You should investigate the logs and reply to the user soon.";
        }

        if (forbidsFiller && specifiesFields) {
            return "Category: " + category + " | Priority: " + priority + " | Action: " + action;
        }
        return "As an AI assistant, I think this ticket is about " + category
                + " and might need attention depending on your team schedule.";
    }

    private String inferCategory(String inputLower) {
        if (inputLower.contains("invoice") || inputLower.contains("charged") || inputLower.contains("refund")) {
            return "BILLING";
        }
        if (inputLower.contains("password") || inputLower.contains("login") || inputLower.contains("2fa")) {
            return "AUTH";
        }
        if (inputLower.contains("500") || inputLower.contains("crash") || inputLower.contains("timeout")) {
            return "BUG";
        }
        return "GENERAL";
    }

    private String inferPriority(String inputLower) {
        if (inputLower.contains("500") || inputLower.contains("charged twice") || inputLower.contains("locked out")) {
            return "HIGH";
        }
        if (inputLower.contains("slow") || inputLower.contains("reset")) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private String inferAction(String inputLower) {
        if (inputLower.contains("charged twice") || inputLower.contains("refund")) {
            return "Verify payment gateway transaction ID and trigger refund";
        }
        if (inputLower.contains("500") || inputLower.contains("timeout")) {
            return "Inspect backend error logs and reproduce failing endpoint";
        }
        if (inputLower.contains("password") || inputLower.contains("locked out")) {
            return "Verify user identity and reset MFA/password token";
        }
        return "Acknowledge ticket and route to support queue";
    }

    public record GenerationOutcome(String output, long latencyMs, String executionMode) {}
}
