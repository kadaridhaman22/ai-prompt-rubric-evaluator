package com.dhaman.prompteval.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class Dtos {
    private Dtos() {}

    public record CreatePromptRequest(
            @NotBlank @Size(max = 80) String taskName,
            @NotBlank @Size(max = 30) String versionLabel,
            @NotBlank @Size(max = 2000) String systemPrompt,
            @NotBlank @Size(max = 4000) String userPromptTemplate,
            @Size(max = 500) String changeNote
    ) {}

    public record CreateEvalCaseRequest(
            @NotBlank @Size(max = 80) String taskName,
            @NotBlank @Size(max = 120) String title,
            @NotBlank @Size(max = 3000) String inputText,
            @NotBlank @Pattern(regexp = "JSON|TEXT", message = "expectedFormat must be JSON or TEXT")
            String expectedFormat,
            @Size(max = 1000) String requiredKeywords,
            @Size(max = 1000) String forbiddenKeywords,
            @Min(5) @Max(2000) Integer maxWords
    ) {}

    public record RunEvalRequest(
            Long promptTemplateId,
            boolean useLiveGemini
    ) {}

    public record ScoreSingleOutputRequest(
            Long evalCaseId,
            @NotBlank @Size(max = 4000) String modelOutput
    ) {}

    public record EvalResultView(
            Long id,
            Long caseId,
            String caseTitle,
            String inputText,
            String expectedFormat,
            String modelOutput,
            double score,
            boolean passed,
            boolean formatValid,
            long latencyMs,
            String justification
    ) {}

    public record EvalRunView(
            Long id,
            Long promptTemplateId,
            String taskName,
            String versionLabel,
            String executionMode,
            int totalCases,
            int passedCases,
            double passRate,
            double averageScore,
            LocalDateTime executedAt,
            List<EvalResultView> results
    ) {}

    public record CaseDiffView(
            Long caseId,
            String caseTitle,
            double baselineScore,
            double candidateScore,
            double scoreDelta,
            boolean baselinePassed,
            boolean candidatePassed,
            String changeStatus
    ) {}

    public record RunComparisonView(
            Long baselineRunId,
            String baselineVersion,
            Long candidateRunId,
            String candidateVersion,
            String taskName,
            double baselineAverageScore,
            double candidateAverageScore,
            double averageScoreDelta,
            double baselinePassRate,
            double candidatePassRate,
            int improvedCount,
            int regressedCount,
            List<CaseDiffView> caseDiffs
    ) {}
}
