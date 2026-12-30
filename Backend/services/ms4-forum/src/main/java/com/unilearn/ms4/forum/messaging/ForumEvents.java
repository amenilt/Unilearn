package com.unilearn.ms4.forum.messaging;

/** Contrats JSON des evenements publies par MS4 sur l'exchange unilearn.events. */
public final class ForumEvents {

    private ForumEvents() {
    }

    /** forum.question.created */
    public record QuestionCreated(String questionId, Long courseId, String authorId, String title,
                                  String message, String at) {
    }

    /**
     * forum.answer.accepted (contrat defini dans GUIDE-INTEGRATION.md).
     * authorId = auteur de la REPONSE (c'est lui qui gagne le badge dans MS5).
     */
    public record AnswerAccepted(String questionId, String answerId, String authorId, String acceptedBy,
                                 Long courseId, String at) {
    }
}
