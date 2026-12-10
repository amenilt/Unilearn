package tn.esprit.unilearn.reclamation.entity;

/** Nature de la reclamation : chaque type a ses propres regles metier et son service source. */
public enum ClaimType {
    /** Probleme sur un cours (contenu, acces...) : MS-ETUDIANTS + MS1 + MS4. */
    COURSE,
    /** Contestation d'une note de quiz : verifiee aupres de MS2 Quiz. */
    QUIZ_GRADE,
    /** Signalement d'un message du forum : verifie aupres de MS4 Forum. */
    FORUM_REPORT,
    /** Litige sur un duel : recu de MS5 par RabbitMQ (asynchrone). */
    DUEL_DISPUTE
}
