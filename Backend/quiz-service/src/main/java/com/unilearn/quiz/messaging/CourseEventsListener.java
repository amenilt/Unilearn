package com.unilearn.quiz.messaging;

import com.unilearn.quiz.service.QuizService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Fonction asynchrone n°2 : MS1 archive un cours -> MS2 ferme tous les quiz de ce cours.
 * Idempotent : recevoir deux fois le meme evenement ne change rien (les quiz sont deja fermes).
 */
@Component
public class CourseEventsListener {
    private static final Logger log = LoggerFactory.getLogger(CourseEventsListener.class);

    private final QuizService quizService;
    private final EventPayloadReader reader;

    public CourseEventsListener(QuizService quizService, EventPayloadReader reader) {
        this.quizService = quizService;
        this.reader = reader;
    }

    @RabbitListener(queues = MessagingNames.QUEUE_COURSE_ARCHIVED)
    public void onCourseArchived(Message message) {
        CourseArchivedEvent event = reader.read(message, CourseArchivedEvent.class);
        if (event.courseId() == null) {
            log.warn("[RabbitMQ] {} ignore : courseId absent", MessagingNames.COURSE_ARCHIVED);
            return;
        }
        int closed = quizService.closeQuizzesOfCourse(event.courseId());
        log.info("[RabbitMQ] {} recu pour le cours {} : {} quiz ferme(s)",
                MessagingNames.COURSE_ARCHIVED, event.courseId(), closed);
    }
}
