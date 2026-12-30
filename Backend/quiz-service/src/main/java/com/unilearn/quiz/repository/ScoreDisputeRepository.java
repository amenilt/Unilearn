package com.unilearn.quiz.repository;

import com.unilearn.quiz.entity.DisputeStatus;
import com.unilearn.quiz.entity.ScoreDispute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ScoreDisputeRepository extends JpaRepository<ScoreDispute, Long> {
    boolean existsByAttemptId(Long attemptId);

    Optional<ScoreDispute> findByClaimId(Long claimId);

    List<ScoreDispute> findByStudentIdOrderByCreatedAtDesc(String studentId);

    long countByQuizIdAndStatus(Long quizId, DisputeStatus status);
}
