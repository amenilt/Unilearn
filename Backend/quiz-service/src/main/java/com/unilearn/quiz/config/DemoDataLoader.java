package com.unilearn.quiz.config;

import com.unilearn.quiz.entity.Attempt;
import com.unilearn.quiz.entity.Option;
import com.unilearn.quiz.entity.Question;
import com.unilearn.quiz.entity.Quiz;
import com.unilearn.quiz.repository.QuizRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@Profile({"dev", "h2"})
public class DemoDataLoader implements CommandLineRunner {
    private final QuizRepository quizRepository;

    public DemoDataLoader(QuizRepository quizRepository) {
        this.quizRepository = quizRepository;
    }

    @Override
    public void run(String... args) {
        if (quizRepository.count() > 0) {
            return;
        }
        Quiz java = createQuiz(1L, "Quiz de démonstration - Java", 20, new String[][]{
                {"Quel mot-clé crée une classe en Java ?", "class", "function", "define", "struct"},
                {"Quel type représente vrai ou faux ?", "boolean", "String", "int", "char"},
                {"Quel mot-clé hérite d'une classe ?", "extends", "implements", "inherits", "super"}
        }, new int[]{0, 0, 0});
        // tentatives de demonstration : 1 reussite sur 4 -> le rapport enseignant leve une alerte
        addAttempt(java, "etu-002", 3, 5);
        addAttempt(java, "etu-003", 1, 4);
        addAttempt(java, "etu-004", 0, 4);
        addAttempt(java, "etu-005", 1, 3);
        quizRepository.save(java);
        Quiz spring = createQuiz(2L, "Quiz de démonstration - Spring", 15, new String[][]{
                {"Quelle annotation déclare un contrôleur REST ?", "@RestController", "@Entity", "@Bean", "@Repository"},
                {"Quel outil gère les dépendances Maven ?", "pom.xml", "build.gradle", "settings.json", "package.json"},
                {"Quel composant expose des endpoints HTTP ?", "Controller", "Repository", "Entity", "Mapper"}
        }, new int[]{0, 0, 0});
        // etu-001 (l'etudiant "connecte" du profil demo) a 1/3 il y a 2 jours : il peut contester sa note
        addAttempt(spring, "etu-001", 1, 2);
        quizRepository.save(spring);
    }

    private void addAttempt(Quiz quiz, String studentId, int score, int daysAgo) {
        Attempt attempt = new Attempt();
        attempt.setStudentId(studentId);
        attempt.setScore(score);
        attempt.setDate(LocalDateTime.now().minusDays(daysAgo));
        attempt.setQuiz(quiz);
        quiz.getAttempts().add(attempt);
    }

    private Quiz createQuiz(Long courseId, String title, int duration, String[][] data, int[] correctIndexes) {
        Quiz quiz = new Quiz();
        quiz.setCourseId(courseId);
        quiz.setTitle(title);
        quiz.setDuration(duration);
        for (int i = 0; i < data.length; i++) {
            Question question = new Question();
            question.setText(data[i][0]);
            question.setPoints(1);
            for (int optionIndex = 0; optionIndex < 4; optionIndex++) {
                Option option = new Option();
                option.setText(data[i][optionIndex + 1]);
                option.setCorrect(optionIndex == correctIndexes[i]);
                question.addOption(option);
            }
            quiz.addQuestion(question);
        }
        return quiz;
    }
}
