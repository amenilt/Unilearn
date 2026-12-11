// Tests des fonctions asynchrones de MS5 (regles de recompense) : node --test
const test = require('node:test');
const assert = require('node:assert/strict');
const { store, badgesOf } = require('../src/store');
const { onQuizCompleted, onAnswerAccepted } = require('../src/rewards');

const codes = (u) => badgesOf(u).map((b) => b.code).sort();
const quiz = (over) => ({ eventId: `e-${Math.random()}`, attemptId: 1, quizId: 1, courseId: 1, studentId: 'etu-q', score: 2, maxScore: 3, passed: true, ...over });

test('quiz.completed reussi : 2 + 10 points et badge Premier quiz', () => {
  const r = onQuizCompleted(quiz({ studentId: 'etu-a' }));
  assert.equal(r.points, 12);
  assert.equal(store.points['etu-a'], 12);
  assert.deepEqual(codes('etu-a'), ['FIRST_QUIZ']);
});

test('quiz.completed note maximale : bonus de 5 et badge Perfectionniste', () => {
  const r = onQuizCompleted(quiz({ studentId: 'etu-b', score: 3, maxScore: 3 }));
  assert.equal(r.points, 17);
  assert.deepEqual(codes('etu-b'), ['FIRST_QUIZ', 'PERFECTIONIST']);
});

test('quiz.completed rate : seulement les 2 points de participation', () => {
  const r = onQuizCompleted(quiz({ studentId: 'etu-c', score: 0, passed: false }));
  assert.equal(r.points, 2);
});

test('quiz.completed recu deux fois (meme eventId) : traite une seule fois', () => {
  const e = quiz({ studentId: 'etu-d', eventId: 'dup-1' });
  onQuizCompleted(e);
  assert.equal(onQuizCompleted(e).status, 'ignored');
  assert.equal(store.points['etu-d'], 12);
});

test('5 quiz reussis : badge Assidu', () => {
  for (let i = 0; i < 5; i++) onQuizCompleted(quiz({ studentId: 'etu-e', attemptId: 100 + i }));
  assert.ok(codes('etu-e').includes('ASSIDUOUS'));
});

test('quiz.completed invalide : exception (le message sera rejete sans remise en file)', () => {
  assert.throws(() => onQuizCompleted({ eventId: 'x' }), /obligatoires/);
});

const accepted = (over) => ({ eventId: `f-${Math.random()}`, questionId: 'q1', answerId: `a-${Math.random()}`, answerAuthorId: 'etu-m', questionAuthorId: 'etu-z', courseId: 1, ...over });

test('forum.answer.accepted : +15 points ; Mentor a la 3e reponse acceptee', () => {
  onAnswerAccepted(accepted());
  onAnswerAccepted(accepted());
  assert.ok(!codes('etu-m').includes('MENTOR'));
  const r = onAnswerAccepted(accepted());
  assert.deepEqual(r.badges, ['MENTOR']);
  assert.equal(store.points['etu-m'], 45);
});

test('forum.answer.accepted sur sa propre question : ignore (anti-triche)', () => {
  const r = onAnswerAccepted(accepted({ answerAuthorId: 'etu-s', questionAuthorId: 'etu-s' }));
  assert.equal(r.status, 'ignored');
  assert.equal(store.points['etu-s'], undefined);
});
