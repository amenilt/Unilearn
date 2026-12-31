package com.unilearn.ms2.quiz.repository;

import com.unilearn.ms2.quiz.domain.QuizAttempt;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    @EntityGraph(attributePaths = {"quiz", "answers", "answers.question"})
    List<QuizAttempt> findAllByStudentIdOrderBySubmittedAtAsc(String studentId);

    @EntityGraph(attributePaths = {"quiz", "answers", "answers.question"})
    List<QuizAttempt> findAllByQuizIdOrderBySubmittedAtDesc(Long quizId);
}
