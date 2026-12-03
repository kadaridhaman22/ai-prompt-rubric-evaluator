package com.dhaman.prompteval.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Evaluation execution summary for one prompt template version across all cases in its task.
 */
@Entity
@Table(name = "eval_runs")
public class EvalRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "prompt_template_id", nullable = false)
    private PromptTemplate promptTemplate;

    @Column(nullable = false, length = 40)
    private String executionMode; // OFFLINE_SIMULATOR or GEMINI_API

    @Column(nullable = false)
    private Integer totalCases;

    @Column(nullable = false)
    private Integer passedCases;

    @Column(nullable = false)
    private Double averageScore;

    @Column(nullable = false)
    private LocalDateTime executedAt;

    @OneToMany(mappedBy = "evalRun", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("id ASC")
    private List<EvalResult> results = new ArrayList<>();

    protected EvalRun() {}

    public EvalRun(PromptTemplate promptTemplate, String executionMode,
                   int totalCases, int passedCases, double averageScore) {
        this.promptTemplate = promptTemplate;
        this.executionMode = executionMode;
        this.totalCases = totalCases;
        this.passedCases = passedCases;
        this.averageScore = averageScore;
        this.executedAt = LocalDateTime.now();
    }

    public void addResult(EvalResult result) {
        results.add(result);
        result.setEvalRun(this);
    }

    public Long getId() { return id; }
    public PromptTemplate getPromptTemplate() { return promptTemplate; }
    public String getExecutionMode() { return executionMode; }
    public Integer getTotalCases() { return totalCases; }
    public Integer getPassedCases() { return passedCases; }
    public Double getAverageScore() { return averageScore; }
    public LocalDateTime getExecutedAt() { return executedAt; }
    public List<EvalResult> getResults() { return results; }
}
