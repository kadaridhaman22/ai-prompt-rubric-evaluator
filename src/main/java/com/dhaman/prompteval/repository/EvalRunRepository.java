package com.dhaman.prompteval.repository;

import com.dhaman.prompteval.model.EvalRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EvalRunRepository extends JpaRepository<EvalRun, Long> {
    List<EvalRun> findAllByOrderByExecutedAtDescIdDesc();
}
