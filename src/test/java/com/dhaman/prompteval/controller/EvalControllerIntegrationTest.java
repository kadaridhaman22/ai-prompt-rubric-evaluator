package com.dhaman.prompteval.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EvalControllerIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void seededRunsCompareShowsImprovementFromV1ToV2() throws Exception {
        String runsBody = mockMvc.perform(get("/api/runs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode runs = objectMapper.readTree(runsBody);
        long v1RunId = -1;
        long v2RunId = -1;
        for (JsonNode run : runs) {
            if ("v1".equals(run.get("versionLabel").asText())) v1RunId = run.get("id").asLong();
            if ("v2".equals(run.get("versionLabel").asText())) v2RunId = run.get("id").asLong();
        }

        mockMvc.perform(get("/api/runs/compare")
                        .param("baselineRunId", String.valueOf(v1RunId))
                        .param("candidateRunId", String.valueOf(v2RunId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baselineVersion").value("v1"))
                .andExpect(jsonPath("$.candidateVersion").value("v2"))
                .andExpect(jsonPath("$.improvedCount").value(4))
                .andExpect(jsonPath("$.regressedCount").value(0));
    }

    @Test
    void duplicatePromptVersionReturnsConflict() throws Exception {
        String payload = """
                {
                  "taskName": "ticket-triage",
                  "versionLabel": "v1",
                  "systemPrompt": "Test",
                  "userPromptTemplate": "Classify: {{input}}"
                }
                """;

        mockMvc.perform(post("/api/prompts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict());
    }

    @Test
    void canCreatePromptVersionRunEvalAndScoreSingleOutput() throws Exception {
        String promptBody = mockMvc.perform(post("/api/prompts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "taskName": "ticket-triage",
                                  "versionLabel": "v3",
                                  "systemPrompt": "Return ONLY valid JSON with no markdown. Keys: category, priority, nextStep.",
                                  "userPromptTemplate": "Classify concisely: {{input}}",
                                  "changeNote": "Added explicit key reminder"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        long promptId = objectMapper.readTree(promptBody).get("id").asLong();

        mockMvc.perform(post("/api/runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"promptTemplateId\":" + promptId + ",\"useLiveGemini\":false}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionLabel").value("v3"))
                .andExpect(jsonPath("$.passedCases").value(4));

        String casesBody = mockMvc.perform(get("/api/cases").param("taskName", "ticket-triage"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long firstCaseId = objectMapper.readTree(casesBody).get(0).get("id").asLong();

        mockMvc.perform(post("/api/score")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "evalCaseId": %d,
                                  "modelOutput": "{\\"category\\":\\"BILLING\\",\\"priority\\":\\"HIGH\\",\\"nextStep\\":\\"Trigger refund\\"}"
                                }
                                """.formatted(firstCaseId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.score").value(100.0));
    }

    @Test
    void unknownRunReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/runs/999999"))
                .andExpect(status().isNotFound());
    }
}
