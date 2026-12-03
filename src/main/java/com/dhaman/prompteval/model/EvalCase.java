package com.dhaman.prompteval.model;

import jakarta.persistence.*;

/**
 * Single test case and deterministic rubric rules for a task.
 */
@Entity
@Table(name = "eval_cases")
public class EvalCase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String taskName;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 3000)
    private String inputText;

    @Column(nullable = false, length = 20)
    private String expectedFormat; // JSON or TEXT

    @Column(length = 1000)
    private String requiredKeywords;

    @Column(length = 1000)
    private String forbiddenKeywords;

    @Column(nullable = false)
    private Integer maxWords = 150;

    protected EvalCase() {}

    public EvalCase(String taskName, String title, String inputText, String expectedFormat,
                    String requiredKeywords, String forbiddenKeywords, Integer maxWords) {
        this.taskName = taskName;
        this.title = title;
        this.inputText = inputText;
        this.expectedFormat = expectedFormat;
        this.requiredKeywords = requiredKeywords;
        this.forbiddenKeywords = forbiddenKeywords;
        this.maxWords = maxWords;
    }

    public Long getId() { return id; }
    public String getTaskName() { return taskName; }
    public String getTitle() { return title; }
    public String getInputText() { return inputText; }
    public String getExpectedFormat() { return expectedFormat; }
    public String getRequiredKeywords() { return requiredKeywords; }
    public String getForbiddenKeywords() { return forbiddenKeywords; }
    public Integer getMaxWords() { return maxWords; }
}
