package com.dhaman.prompteval.service;

import com.dhaman.prompteval.common.ConflictException;
import com.dhaman.prompteval.common.NotFoundException;
import com.dhaman.prompteval.dto.Dtos.*;
import com.dhaman.prompteval.model.EvalCase;
import com.dhaman.prompteval.model.EvalResult;
import com.dhaman.prompteval.model.EvalRun;
import com.dhaman.prompteval.model.PromptTemplate;
import com.dhaman.prompteval.repository.EvalCaseRepository;
import com.dhaman.prompteval.repository.EvalRunRepository;
import com.dhaman.prompteval.repository.PromptTemplateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class EvalService {
    private final PromptTemplateRepository promptRepository;
    private final EvalCaseRepository caseRepository;
    private final EvalRunRepository runRepository;
    private final RubricScorer rubricScorer;
    private final LlmClient llmClient;

    public EvalService(PromptTemplateRepository promptRepository,
                       EvalCaseRepository caseRepository,
                       EvalRunRepository runRepository,
                       RubricScorer rubricScorer,
                       LlmClient llmClient) {
        this.promptRepository = promptRepository;
        this.caseRepository = caseRepository;
        this.runRepository = runRepository;
        this.rubricScorer = rubricScorer;
        this.llmClient = llmClient;
    }

    @Transactional(readOnly = true)
    public List<PromptTemplate> listPrompts() {
        return promptRepository.findAllByOrderByTaskNameAscIdAsc();
    }

    @Transactional
    public PromptTemplate createPrompt(CreatePromptRequest request) {
        String task = request.taskName().trim();
        String version = request.versionLabel().trim();
        if (promptRepository.existsByTaskNameAndVersionLabel(task, version)) {
            throw new ConflictException("Version '" + version + "' already exists for task '" + task + "'.");
        }
        PromptTemplate template = new PromptTemplate(
                task,
                version,
                request.systemPrompt().trim(),
                request.userPromptTemplate().trim(),
                request.changeNote() == null ? "" : request.changeNote().trim()
        );
        return promptRepository.save(template);
    }

    @Transactional(readOnly = true)
    public List<EvalCase> listCases(String taskName) {
        if (taskName != null && !taskName.isBlank()) {
            return caseRepository.findByTaskNameOrderByIdAsc(taskName.trim());
        }
        return caseRepository.findAllByOrderByTaskNameAscIdAsc();
    }

    @Transactional
    public EvalCase createCase(CreateEvalCaseRequest request) {
        EvalCase evalCase = new EvalCase(
                request.taskName().trim(),
                request.title().trim(),
                request.inputText().trim(),
                request.expectedFormat().trim().toUpperCase(),
                request.requiredKeywords() == null ? "" : request.requiredKeywords().trim(),
                request.forbiddenKeywords() == null ? "" : request.forbiddenKeywords().trim(),
                request.maxWords() == null ? 150 : request.maxWords()
        );
        return caseRepository.save(evalCase);
    }

    @Transactional
    public void deleteCase(Long id) {
        if (!caseRepository.existsById(id)) {
            throw new NotFoundException("Eval case " + id + " not found.");
        }
        caseRepository.deleteById(id);
    }

    @Transactional
    public EvalRunView runEvaluation(Long promptTemplateId, boolean useLiveGemini) {
        PromptTemplate template = promptRepository.findById(promptTemplateId)
                .orElseThrow(() -> new NotFoundException("Prompt template " + promptTemplateId + " not found."));

        List<EvalCase> cases = caseRepository.findByTaskNameOrderByIdAsc(template.getTaskName());
        if (cases.isEmpty()) {
            throw new IllegalArgumentException("Add at least one test case for task '" + template.getTaskName() + "' first.");
        }

        List<EvalResult> builtResults = new ArrayList<>();
        int passedCount = 0;
        double totalScore = 0.0;
        String executionMode = "OFFLINE_SIMULATOR";

        for (EvalCase evalCase : cases) {
            LlmClient.GenerationOutcome generation = llmClient.generate(template, evalCase, useLiveGemini);
            executionMode = generation.executionMode();
            RubricScorer.ScoreOutcome scored = rubricScorer.score(evalCase, generation.output());
            if (scored.passed()) {
                passedCount++;
            }
            totalScore += scored.score();
            builtResults.add(new EvalResult(
                    evalCase,
                    generation.output(),
                    scored.score(),
                    scored.passed(),
                    scored.formatValid(),
                    generation.latencyMs(),
                    scored.justification()
            ));
        }

        double avg = Math.round((totalScore / cases.size()) * 10.0) / 10.0;
        EvalRun run = new EvalRun(template, executionMode, cases.size(), passedCount, avg);
        builtResults.forEach(run::addResult);
        return toRunView(runRepository.save(run));
    }

    @Transactional(readOnly = true)
    public List<EvalRunView> listRuns() {
        return runRepository.findAllByOrderByExecutedAtDescIdDesc().stream()
                .map(this::toRunView)
                .toList();
    }

    @Transactional(readOnly = true)
    public EvalRunView getRun(Long runId) {
        EvalRun run = runRepository.findById(runId)
                .orElseThrow(() -> new NotFoundException("Eval run " + runId + " not found."));
        return toRunView(run);
    }

    @Transactional(readOnly = true)
    public RubricScorer.ScoreOutcome scoreSingleOutput(ScoreSingleOutputRequest request) {
        EvalCase evalCase = caseRepository.findById(request.evalCaseId())
                .orElseThrow(() -> new NotFoundException("Eval case " + request.evalCaseId() + " not found."));
        return rubricScorer.score(evalCase, request.modelOutput());
    }

    @Transactional(readOnly = true)
    public RunComparisonView compareRuns(Long baselineRunId, Long candidateRunId) {
        EvalRun baseline = runRepository.findById(baselineRunId)
                .orElseThrow(() -> new NotFoundException("Baseline run " + baselineRunId + " not found."));
        EvalRun candidate = runRepository.findById(candidateRunId)
                .orElseThrow(() -> new NotFoundException("Candidate run " + candidateRunId + " not found."));

        String baselineTask = baseline.getPromptTemplate().getTaskName();
        String candidateTask = candidate.getPromptTemplate().getTaskName();
        if (!baselineTask.equals(candidateTask)) {
            throw new IllegalArgumentException("Both runs must belong to the same task to compare.");
        }

        Map<Long, EvalResult> candidateByCase = candidate.getResults().stream()
                .collect(Collectors.toMap(r -> r.getEvalCase().getId(), Function.identity(), (a, b) -> b));

        List<CaseDiffView> diffs = new ArrayList<>();
        int improved = 0;
        int regressed = 0;

        for (EvalResult baseResult : baseline.getResults()) {
            EvalResult candResult = candidateByCase.get(baseResult.getEvalCase().getId());
            if (candResult == null) {
                continue;
            }
            double delta = Math.round((candResult.getScore() - baseResult.getScore()) * 10.0) / 10.0;
            String status;
            if (delta > 0.0 || (!baseResult.getPassed() && candResult.getPassed())) {
                status = "IMPROVED";
                improved++;
            } else if (delta < 0.0 || (baseResult.getPassed() && !candResult.getPassed())) {
                status = "REGRESSED";
                regressed++;
            } else if (candResult.getPassed()) {
                status = "UNCHANGED_PASS";
            } else {
                status = "UNCHANGED_FAIL";
            }
            diffs.add(new CaseDiffView(
                    baseResult.getEvalCase().getId(),
                    baseResult.getEvalCase().getTitle(),
                    baseResult.getScore(),
                    candResult.getScore(),
                    delta,
                    baseResult.getPassed(),
                    candResult.getPassed(),
                    status
            ));
        }

        double basePassRate = passRate(baseline.getPassedCases(), baseline.getTotalCases());
        double candPassRate = passRate(candidate.getPassedCases(), candidate.getTotalCases());
        double avgDelta = Math.round((candidate.getAverageScore() - baseline.getAverageScore()) * 10.0) / 10.0;

        return new RunComparisonView(
                baseline.getId(),
                baseline.getPromptTemplate().getVersionLabel(),
                candidate.getId(),
                candidate.getPromptTemplate().getVersionLabel(),
                baselineTask,
                baseline.getAverageScore(),
                candidate.getAverageScore(),
                avgDelta,
                basePassRate,
                candPassRate,
                improved,
                regressed,
                diffs
        );
    }

    private EvalRunView toRunView(EvalRun run) {
        List<EvalResultView> results = run.getResults().stream()
                .map(r -> new EvalResultView(
                        r.getId(),
                        r.getEvalCase().getId(),
                        r.getEvalCase().getTitle(),
                        r.getEvalCase().getInputText(),
                        r.getEvalCase().getExpectedFormat(),
                        r.getModelOutput(),
                        r.getScore(),
                        r.getPassed(),
                        r.getFormatValid(),
                        r.getLatencyMs(),
                        r.getJustification()
                ))
                .toList();

        return new EvalRunView(
                run.getId(),
                run.getPromptTemplate().getId(),
                run.getPromptTemplate().getTaskName(),
                run.getPromptTemplate().getVersionLabel(),
                run.getExecutionMode(),
                run.getTotalCases(),
                run.getPassedCases(),
                passRate(run.getPassedCases(), run.getTotalCases()),
                run.getAverageScore(),
                run.getExecutedAt(),
                results
        );
    }

    private double passRate(int passed, int total) {
        if (total == 0) return 0.0;
        return Math.round((passed * 1000.0 / total)) / 10.0;
    }
}
