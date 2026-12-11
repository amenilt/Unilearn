// Fonctions ASYNCHRONES de MS5 : regles de recompense appliquees a la reception des evenements RabbitMQ.
// Fonctions pures sur le store (testees dans test/rewards.test.js), sans dependance a RabbitMQ.
const { store, addPoints, award, notify } = require('./store');

const POINTS = {
  QUIZ_PARTICIPATION: 2, // terminer un quiz, meme rate
  QUIZ_PASSED: 10, // quiz reussi (passed = score >= 50 % calcule par MS2)
  QUIZ_PERFECT_BONUS: 5, // note maximale
  ANSWER_ACCEPTED: 15, // reponse acceptee sur le forum
};
const ASSIDUOUS_THRESHOLD = 5; // quiz reussis
const MENTOR_THRESHOLD = 3; // reponses acceptees

/** Idempotence : RabbitMQ garantit "au moins une fois", un meme evenement peut arriver deux fois. */
function alreadyProcessed(key) {
  if (store.processedEvents.has(key)) return true;
  store.processedEvents.add(key);
  return false;
}

function invalid(reason) {
  const err = new Error(reason);
  err.invalid = true;
  return err;
}

/**
 * quiz.completed (publie par MS2) :
 * {eventId, attemptId, quizId, courseId, studentId, score, maxScore, passed, occurredAt}
 */
function onQuizCompleted(event) {
  const { eventId, attemptId, quizId, studentId, score, maxScore, passed } = event || {};
  if (!studentId || typeof score !== 'number' || typeof maxScore !== 'number') {
    throw invalid('quiz.completed : studentId, score et maxScore obligatoires');
  }
  if (alreadyProcessed(`quiz:${eventId || attemptId}`)) return { status: 'ignored', reason: 'evenement deja traite' };

  const stats = (store.quizStats[studentId] ||= { completed: 0, passed: 0, perfect: 0 });
  stats.completed += 1;

  let points = POINTS.QUIZ_PARTICIPATION;
  const badges = [];
  const perfect = maxScore > 0 && score === maxScore;
  if (passed) {
    stats.passed += 1;
    points += POINTS.QUIZ_PASSED;
  }
  if (perfect) {
    stats.perfect += 1;
    points += POINTS.QUIZ_PERFECT_BONUS;
    if (award(studentId, 'PERFECTIONIST')) badges.push('PERFECTIONIST');
  }
  if (award(studentId, 'FIRST_QUIZ')) badges.push('FIRST_QUIZ');
  if (stats.passed >= ASSIDUOUS_THRESHOLD && award(studentId, 'ASSIDUOUS')) badges.push('ASSIDUOUS');

  addPoints(studentId, points);
  notify(studentId, `Quiz #${quizId} : ${score}/${maxScore} -> +${points} points`);
  return { status: 'applied', userId: studentId, points, badges };
}

/**
 * forum.answer.accepted (publie par MS4) :
 * {eventId, questionId, answerId, answerAuthorId, questionAuthorId, courseId, occurredAt}
 * Regle anti-triche : accepter SA PROPRE reponse ne rapporte rien.
 */
function onAnswerAccepted(event) {
  const { eventId, questionId, answerId, answerAuthorId, questionAuthorId } = event || {};
  if (!answerAuthorId || !questionId || !answerId) {
    throw invalid('forum.answer.accepted : questionId, answerId et answerAuthorId obligatoires');
  }
  if (alreadyProcessed(`forum:${eventId || `${questionId}:${answerId}`}`)) {
    return { status: 'ignored', reason: 'evenement deja traite' };
  }
  if (questionAuthorId && questionAuthorId === answerAuthorId) {
    return { status: 'ignored', reason: 'reponse acceptee par son propre auteur' };
  }

  const stats = (store.forumStats[answerAuthorId] ||= { accepted: 0 });
  stats.accepted += 1;
  const badges = [];
  if (stats.accepted >= MENTOR_THRESHOLD && award(answerAuthorId, 'MENTOR')) badges.push('MENTOR');

  addPoints(answerAuthorId, POINTS.ANSWER_ACCEPTED);
  notify(answerAuthorId, `Votre reponse a ete acceptee sur le forum -> +${POINTS.ANSWER_ACCEPTED} points`);
  return { status: 'applied', userId: answerAuthorId, points: POINTS.ANSWER_ACCEPTED, badges };
}

module.exports = { onQuizCompleted, onAnswerAccepted, POINTS, ASSIDUOUS_THRESHOLD, MENTOR_THRESHOLD };
