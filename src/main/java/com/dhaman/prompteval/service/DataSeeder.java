package com.dhaman.prompteval.service;

import com.dhaman.prompteval.dto.Dtos.CreateEvalCaseRequest;
import com.dhaman.prompteval.dto.Dtos.CreatePromptRequest;
import com.dhaman.prompteval.model.PromptTemplate;
import com.dhaman.prompteval.repository.PromptTemplateRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds a sample prompt-evaluation suite (v1 vs v2) on first startup.
 */
@Component
public class DataSeeder implements ApplicationRunner {
    private final PromptTemplateRepository promptRepository;
    private final EvalService evalService;

    public DataSeeder(PromptTemplateRepository promptRepository, EvalService evalService) {
        this.promptRepository = promptRepository;
        this.evalService = evalService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (promptRepository.count() > 0) {
            return;
        }

        String task = "ticket-triage";

        PromptTemplate v1 = evalService.createPrompt(new CreatePromptRequest(
                task,
                "v1",
                "You are a helpful support assistant. Read the user message and explain what happened.",
                "Classify this support ticket: {{input}}",
                "Initial unstructured prompt"
        ));

        PromptTemplate v2 = evalService.createPrompt(new CreatePromptRequest(
                task,
                "v2",
                "Return ONLY valid JSON with no markdown and no extra text. Required keys: category, priority, nextStep.",
                "Classify this ticket concisely into category, priority, and nextStep: {{input}}",
                "Enforced strict raw JSON schema and removed filler"
        ));

        evalService.createCase(new CreateEvalCaseRequest(
                task,
                "Double charge complaint",
                "My card was charged twice for invoice #4021 and I need a refund.",
                "JSON",
                "BILLING, HIGH, refund",
                "As an AI, ```",
                45
        ));

        evalService.createCase(new CreateEvalCaseRequest(
                task,
                "Production 500 error",
                "Checkout API keeps returning HTTP 500 timeout since this morning.",
                "JSON",
                "BUG, HIGH, logs",
                "As an AI, ```",
                45
        ));

        evalService.createCase(new CreateEvalCaseRequest(
                task,
                "Account locked out",
                "User is locked out after 2FA reset and cannot log in.",
                "JSON",
                "AUTH, HIGH, reset",
                "As an AI, ```",
                45
        ));

        evalService.createCase(new CreateEvalCaseRequest(
                task,
                "Slow report export",
                "Monthly CSV export is slow when downloading older records.",
                "JSON",
                "GENERAL, MEDIUM",
                "As an AI, ```",
                45
        ));

        evalService.runEvaluation(v1.getId(), false);
        evalService.runEvaluation(v2.getId(), false);
    }
}
