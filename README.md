# AI Prompt Rubric Evaluator

A Java + Spring Boot tool for versioning LLM prompts, scoring outputs against deterministic rubrics, and comparing prompt versions (`v1` vs `v2`) for regressions.

- **Live Demo:** https://kadaridhaman22.github.io/kadari-dhaman-portfolio/prompt-rubric-evaluator/
- **GitHub Repo:** https://github.com/kadaridhaman22/ai-prompt-rubric-evaluator

## Features

- **Prompt Versioning:** Save prompt templates (`systemPrompt` + `userPromptTemplate` with `{{input}}`) per task with unique version labels (`v1`, `v2`, `v3`).
- **Deterministic 100-Point Rubric:** Grades model responses on format validity (`JSON` or `TEXT`, 25 pts), required keywords (35 pts), forbidden phrases (20 pts), and word limit (20 pts), generating a per-case justification.
- **Regression Comparison:** Compares any two evaluation runs side-by-side (`IMPROVED`, `REGRESSED`, `UNCHANGED_PASS`, `UNCHANGED_FAIL`), average score delta, and pass rate.
- **Offline Simulator + Optional Gemini API:** Runs out of the box using an offline prompt simulator; optionally calls Google Gemini if `GEMINI_API_KEY` is configured.
- **Quick Rubric Check:** Test and score any pasted model output against a test case directly in the UI or via `POST /api/score`.

## Tech Stack

- Java 17, Spring Boot 3.5, Spring Web, Spring Data JPA, Bean Validation
- H2 SQL database
- JUnit 5 & MockMvc
- Plain HTML, CSS, and JavaScript (served from `src/main/resources/static/`)

## Running Locally

```bash
mvn test
mvn spring-boot:run
```

Open `http://localhost:8080`. On startup, a sample `ticket-triage` suite (`v1` vs `v2`) is seeded automatically so you can inspect a regression diff right away.

To enable live Gemini evaluation:

```bash
export GEMINI_API_KEY=your_key_here
mvn spring-boot:run
```

## REST API

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/health` | Service and Gemini config status |
| `GET` / `POST` | `/api/prompts` | List or create versioned prompt templates |
| `GET` / `POST` | `/api/cases` | List or create rubric test cases |
| `DELETE` | `/api/cases/{id}` | Delete a test case |
| `POST` | `/api/runs` | Run evaluation for a prompt version |
| `GET` | `/api/runs` | List evaluation runs and results |
| `GET` | `/api/runs/compare?baselineRunId=&candidateRunId=` | Compare two runs per case |
| `POST` | `/api/score` | Score a single output against a case rubric |
