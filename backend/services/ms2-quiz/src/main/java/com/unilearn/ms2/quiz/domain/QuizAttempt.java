package com.unilearn.ms2.quiz.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "quiz_attempts")
public class QuizAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @Column(name = "student_id", nullable = false, length = 200)
    private String studentId;

    @Column(name = "score_percent", nullable = false)
    private double scorePercent;

    @Column(name = "earned_points", nullable = false)
    private int earnedPoints;

    @Column(name = "possible_points", nullable = false)
    private int possiblePoints;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt = Instant.now();

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<QuizAttemptAnswer> answers = new ArrayList<>();

    protected QuizAttempt() {
    }

    public QuizAttempt(Quiz quiz, String studentId, int earnedPoints, int possiblePoints) {
        this.quiz = quiz;
        this.studentId = studentId;
        this.earnedPoints = earnedPoints;
        this.possiblePoints = possiblePoints;
        this.scorePercent = possiblePoints == 0 ? 0 : (earnedPoints * 100.0 / possiblePoints);
        this.submittedAt = Instant.now();
    }

    public void addAnswer(QuizAttemptAnswer answer) {
        answer.setAttempt(this);
        answers.add(answer);
    }

    public Long getId() {
        return id;
    }

    public Quiz getQuiz() {
        return quiz;
    }

    public String getStudentId() {
        return studentId;
    }

    public double getScorePercent() {
        return scorePercent;
    }

    public int getEarnedPoints() {
        return earnedPoints;
    }

    public int getPossiblePoints() {
        return possiblePoints;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public List<QuizAttemptAnswer> getAnswers() {
        return answers;
    }
}
