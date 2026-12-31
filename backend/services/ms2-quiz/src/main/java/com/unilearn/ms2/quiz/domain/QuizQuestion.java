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

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "quiz_questions")
public class QuizQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @Column(nullable = false, length = 1000)
    private String prompt;

    @Column(nullable = false, length = 120)
    private String topic;

    @Column(nullable = false)
    private int points;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @OneToMany(mappedBy = "question", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<QuizOption> options = new ArrayList<>();

    protected QuizQuestion() {
    }

    public QuizQuestion(String prompt, String topic, int points, int displayOrder) {
        this.prompt = prompt;
        this.topic = topic;
        this.points = points;
        this.displayOrder = displayOrder;
    }

    public void setQuiz(Quiz quiz) {
        this.quiz = quiz;
    }

    public void addOption(QuizOption option) {
        option.setQuestion(this);
        options.add(option);
    }

    public Long getId() {
        return id;
    }

    public Quiz getQuiz() {
        return quiz;
    }

    public String getPrompt() {
        return prompt;
    }

    public String getTopic() {
        return topic;
    }

    public int getPoints() {
        return points;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public List<QuizOption> getOptions() {
        return options;
    }
}
