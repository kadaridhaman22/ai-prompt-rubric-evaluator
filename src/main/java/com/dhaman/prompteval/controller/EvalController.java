package com.dhaman.prompteval.controller;

import com.dhaman.prompteval.dto.Dtos.*;
import com.dhaman.prompteval.model.EvalCase;
import com.dhaman.prompteval.model.PromptTemplate;
import com.dhaman.prompteval.service.EvalService;
import com.dhaman.prompteval.service.LlmClient;
import com.dhaman.prompteval.service.RubricScorer;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class EvalController {
    private final EvalService evalService;
    private final LlmClient llmClient;

    public EvalController(EvalService evalService, LlmClient llmClient) {
        this.evalService = evalService;
        this.llmClient = llmClient;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "geminiConfigured", llmClient.isGeminiConfigured()
        );
    }

    @GetMapping("/prompts")
    public List<PromptTemplate> listPrompts() {
        return evalService.listPrompts();
    }

    @PostMapping("/prompts")
    public ResponseEntity<PromptTemplate> createPrompt(@Valid @RequestBody CreatePromptRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(evalService.createPrompt(request));
    }

    @GetMapping("/cases")
    public List<EvalCase> listCases(@RequestParam(required = false) String taskName) {
        return evalService.listCases(taskName);
    }

    @PostMapping("/cases")
    public ResponseEntity<EvalCase> createCase(@Valid @RequestBody CreateEvalCaseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(evalService.createCase(request));
    }

    @DeleteMapping("/cases/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCase(@PathVariable Long id) {
        evalService.deleteCase(id);
    }

    @PostMapping("/runs")
    public ResponseEntity<EvalRunView> runEvaluation(@RequestBody RunEvalRequest request) {
        if (request.promptTemplateId() == null) {
            throw new IllegalArgumentException("promptTemplateId is required.");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(evalService.runEvaluation(request.promptTemplateId(), request.useLiveGemini()));
    }

    @GetMapping("/runs")
    public List<EvalRunView> listRuns() {
        return evalService.listRuns();
    }

    @GetMapping("/runs/{id}")
    public EvalRunView getRun(@PathVariable Long id) {
        return evalService.getRun(id);
    }

    @GetMapping("/runs/compare")
    public RunComparisonView compareRuns(@RequestParam Long baselineRunId,
                                         @RequestParam Long candidateRunId) {
        return evalService.compareRuns(baselineRunId, candidateRunId);
    }

    @PostMapping("/score")
    public RubricScorer.ScoreOutcome scoreSingleOutput(@Valid @RequestBody ScoreSingleOutputRequest request) {
        if (request.evalCaseId() == null) {
            throw new IllegalArgumentException("evalCaseId is required.");
        }
        return evalService.scoreSingleOutput(request);
    }
}
