package com.dhaman.prompteval.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Versioned prompt template tied to a named evaluation task.
 */
@Entity
@Table(name = "prompt_templates",
        uniqueConstraints = @UniqueConstraint(columnNames = {"task_name", "version_label"}))
public class PromptTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_name", nullable = false, length = 80)
    private String taskName;

    @Column(name = "version_label", nullable = false, length = 30)
    private String versionLabel;

    @Column(nullable = false, length = 2000)
    private String systemPrompt;

    @Column(nullable = false, length = 4000)
    private String userPromptTemplate;

    @Column(length = 500)
    private String changeNote;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected PromptTemplate() {}

    public PromptTemplate(String taskName, String versionLabel, String systemPrompt,
                          String userPromptTemplate, String changeNote) {
        this.taskName = taskName;
        this.versionLabel = versionLabel;
        this.systemPrompt = systemPrompt;
        this.userPromptTemplate = userPromptTemplate;
        this.changeNote = changeNote;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getTaskName() { return taskName; }
    public String getVersionLabel() { return versionLabel; }
    public String getSystemPrompt() { return systemPrompt; }
    public String getUserPromptTemplate() { return userPromptTemplate; }
    public String getChangeNote() { return changeNote; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
