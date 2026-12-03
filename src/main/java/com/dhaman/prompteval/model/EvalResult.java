package com.dhaman.prompteval.model;

import jakarta.persistence.*;

/**
 * Per-case rubric score, pass/fail status, and justification inside an evaluation run.
 */
@Entity
@Table(name = "eval_results")
public class EvalResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "eval_run_id", nullable = false)
    private EvalRun evalRun;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "eval_case_id", nullable = false)
    private EvalCase evalCase;

    @Column(nullable = false, length = 4000)
    private String modelOutput;

    @Column(nullable = false)
    private Double score;

    @Column(nullable = false)
    private Boolean passed;

    @Column(nullable = false)
    private Boolean formatValid;

    @Column(nullable = false)
    private Long latencyMs;

    @Column(nullable = false, length = 1000)
    private String justification;

    protected EvalResult() {}

    public EvalResult(EvalCase evalCase, String modelOutput, double score, boolean passed,
                      boolean formatValid, long latencyMs, String justification) {
        this.evalCase = evalCase;
        this.modelOutput = modelOutput;
        this.score = score;
        this.passed = passed;
        this.formatValid = formatValid;
        this.latencyMs = latencyMs;
        this.justification = justification;
    }

    void setEvalRun(EvalRun evalRun) {
        this.evalRun = evalRun;
    }

    public Long getId() { return id; }
    public EvalCase getEvalCase() { return evalCase; }
    public String getModelOutput() { return modelOutput; }
    public Double getScore() { return score; }
    public Boolean getPassed() { return passed; }
    public Boolean getFormatValid() { return formatValid; }
    public Long getLatencyMs() { return latencyMs; }
    public String getJustification() { return justification; }
}
