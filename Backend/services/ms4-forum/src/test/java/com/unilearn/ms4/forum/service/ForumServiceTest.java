package com.unilearn.ms4.forum.service;

import com.unilearn.ms4.forum.client.NotificationDtos.NotificationRequest;
import com.unilearn.ms4.forum.client.NotificationGateway;
import com.unilearn.ms4.forum.dto.ForumDtos.AnswerRequest;
import com.unilearn.ms4.forum.dto.ForumDtos.QuestionRequest;
import com.unilearn.ms4.forum.entity.Answer;
import com.unilearn.ms4.forum.entity.Question;
import com.unilearn.ms4.forum.exception.ConflictException;
import com.unilearn.ms4.forum.exception.ResourceNotFoundException;
import com.unilearn.ms4.forum.messaging.ForumEventProducer;
import com.unilearn.ms4.forum.repository.QuestionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ForumServiceTest {

    private QuestionRepository repository;
    private ForumEventProducer producer;
    private NotificationGateway notificationGateway;
    private ForumService service;

    @BeforeEach
    void setUp() {
        repository = mock(QuestionRepository.class);
        when(repository.save(any(Question.class))).thenAnswer(inv -> inv.getArgument(0));
        producer = mock(ForumEventProducer.class);
        notificationGateway = mock(NotificationGateway.class);
        service = new ForumService(repository, producer, notificationGateway);
    }

    @Test
    void createQuestionIsNotSolved() {
        Question q = service.createQuestion(new QuestionRequest(1L, "student-1", "Titre", "Corps", List.of("java")));

        assertThat(q.isSolved()).isFalse();
        assertThat(q.getCourseId()).isEqualTo(1L);
        assertThat(q.getAnswers()).isEmpty();
    }

    @Test
    void addAnswerToQuestion() {
        Question q = new Question();
        q.setId("q1");
        when(repository.findById("q1")).thenReturn(Optional.of(q));

        Answer a = service.addAnswer("q1", new AnswerRequest("teacher-1", "Reponse"));

        assertThat(q.getAnswers()).containsExactly(a);
        assertThat(a.getVotes()).isZero();
    }

    @Test
    void unknownQuestionGives404() {
        when(repository.findById("x")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getQuestion("x")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void secondVoteOfSameUserGives409() {
        Question q = questionWithAnswer();

        service.vote(q.getAnswers().get(0).getId(), "student-2");

        assertThat(q.getAnswers().get(0).getVotes()).isEqualTo(1);
        assertThatThrownBy(() -> service.vote(q.getAnswers().get(0).getId(), "student-2"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void acceptAnswerSolvesQuestion() {
        Question q = questionWithAnswer();
        String answerId = q.getAnswers().get(0).getId();

        Question result = service.accept(answerId);

        assertThat(result.isSolved()).isTrue();
        assertThat(result.getAnswers().get(0).isAccepted()).isTrue();
    }

    @Test
    void acceptAnswerPublishesAnswerAcceptedEvent() {
        Question q = questionWithAnswer();
        var answer = q.getAnswers().get(0);

        service.accept(answer.getId());

        // contrat forum.answer.accepted : authorId = auteur de la reponse (badge MS5)
        verify(producer).reponseAcceptee(argThat(x -> x == q), eq(answer), isNull());
    }

    private Question questionWithAnswer() {
        Question q = new Question();
        q.setId("q1");
        Answer a = new Answer();
        q.getAnswers().add(a);
        when(repository.findByAnswersId(a.getId())).thenReturn(Optional.of(q));
        return q;
    }

    // ===== Chapitre 7 : RabbitMQ =====

    @Test
    void createQuestionPublishesRabbitMessage() {
        service.createQuestion(new QuestionRequest(3L, "student-1", "Eureka ?", "Corps", List.of()));

        verify(producer).questionCreee(argThat(q -> "Eureka ?".equals(q.getTitle())));
    }

    // ===== Chapitre 6 : OpenFeign =====

    @Test
    void answerNotifiesQuestionAuthorThroughFeign() {
        Question q = new Question();
        q.setId("q1");
        q.setAuthorId("student-1");
        q.setTitle("Titre");
        when(repository.findById("q1")).thenReturn(Optional.of(q));

        service.addAnswer("q1", new AnswerRequest("teacher-1", "Reponse"));

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notificationGateway).notifyQuietly(captor.capture());
        assertThat(captor.getValue().recipientId()).isEqualTo("student-1");
        assertThat(captor.getValue().type()).isEqualTo("NEW_ANSWER");
        assertThat(captor.getValue().questionId()).isEqualTo("q1");
    }

    @Test
    void authorAnsweringOwnQuestionIsNotNotified() {
        Question q = new Question();
        q.setId("q1");
        q.setAuthorId("student-1");
        when(repository.findById("q1")).thenReturn(Optional.of(q));

        service.addAnswer("q1", new AnswerRequest("student-1", "Je reponds moi-meme"));

        verify(notificationGateway, never()).notifyQuietly(any());
    }
}
