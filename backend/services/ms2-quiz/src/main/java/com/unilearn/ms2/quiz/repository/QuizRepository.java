package com.unilearn.ms2.quiz.repository;

import com.unilearn.ms2.quiz.domain.Quiz;
import com.unilearn.ms2.quiz.domain.QuizStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    @EntityGraph(attributePaths = {"questions", "questions.options"})
    Optional<Quiz> findWithQuestionsById(Long id);

    @EntityGraph(attributePaths = {"questions"})
    List<Quiz> findAllByCourseIdAndStatusOrderByIdAsc(Long courseId, QuizStatus status);

    @EntityGraph(attributePaths = {"questions"})
    List<Quiz> findAllByCourseIdOrderByIdAsc(Long courseId);

    List<Quiz> findAllByCreatedByOrderByIdAsc(String createdBy);
}
