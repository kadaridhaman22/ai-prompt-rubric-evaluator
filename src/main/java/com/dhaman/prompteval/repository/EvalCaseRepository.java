package com.dhaman.prompteval.repository;

import com.dhaman.prompteval.model.EvalCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EvalCaseRepository extends JpaRepository<EvalCase, Long> {
    List<EvalCase> findAllByOrderByTaskNameAscIdAsc();
    List<EvalCase> findByTaskNameOrderByIdAsc(String taskName);
}
