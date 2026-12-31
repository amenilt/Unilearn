package com.unilearn.quiz.messaging;

/**
 * Contrat d'echange RabbitMQ de l'equipe UniLearn.
 * Un seul exchange de type topic ; chaque evenement a sa cle de routage "domaine.action".
 */
public final class MessagingNames {
    public static final String EXCHANGE = "unilearn.events";

    // publie par MS2 (consomme par MS5 Duels & Badges)
    public static final String QUIZ_COMPLETED = "quiz.completed";

    // consommes par MS2
    public static final String COURSE_ARCHIVED = "course.archived";   // publie par MS1
    public static final String CLAIM_RESOLVED = "claim.resolved";     // contrat initial (decision finale)
    public static final String CLAIM_STATUS_CHANGED = "claim.status.changed"; // publie par MS3 (plateforme)

    public static final String QUEUE_COURSE_ARCHIVED = "ms2-quiz.course-archived";
    public static final String QUEUE_CLAIM_RESOLVED = "ms2-quiz.claim-resolved";
    // file propre a MS2 : MS5 garde sa propre file sur claim.#, chacun recoit sa copie du message
    public static final String QUEUE_CLAIM_STATUS_CHANGED = "ms2-quiz.claim-status-changed";

    private MessagingNames() {
    }
}
