package com.dhaman.prompteval.repository;

import com.dhaman.prompteval.model.PromptTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PromptTemplateRepository extends JpaRepository<PromptTemplate, Long> {
    List<PromptTemplate> findAllByOrderByTaskNameAscIdAsc();
    List<PromptTemplate> findByTaskNameOrderByIdAsc(String taskName);
    boolean existsByTaskNameAndVersionLabel(String taskName, String versionLabel);
}
