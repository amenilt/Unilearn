// Tests de la fonction synchrone n°2 (profil joueur) avec un faux fetch : node --test
const test = require('node:test');
const assert = require('node:assert/strict');
const { buildProfile, levelOf } = require('../src/profile');

const results = [
  { attemptId: 1, quizId: 1, quizTitle: 'Java', courseId: 1, score: 3, maxScore: 3, passed: true },
  { attemptId: 2, quizId: 2, quizTitle: 'Spring', courseId: 2, score: 0, maxScore: 3, passed: false },
];
const json = (status, body) => ({ status, ok: status < 400, json: async () => body });

function fakeFetch({ ms1Down = false } = {}) {
  const calls = [];
  const impl = async (url, options) => {
    calls.push({ url, options });
    if (url.includes('/api/quizzes/results')) return json(200, results);
    if (ms1Down) throw new Error('ECONNREFUSED');
    const id = url.split('/').pop();
    return json(200, { id: Number(id), title: id === '1' ? 'Programmation Java' : 'Spring Boot' });
  };
  return { impl, calls };
}

test('profil : combine MS2 (resultats) et MS1 (titres), relaie le jeton a MS2 et MS1', async () => {
  const { impl, calls } = fakeFetch();
  const p = await buildProfile('etu-p', {
    resolve: (app) => `http://${app.toLowerCase()}`, fetchImpl: impl, authorization: 'Bearer abc',
  });
  assert.equal(p.quizzes.attempts, 2);
  assert.equal(p.quizzes.averagePercent, 50);
  assert.equal(p.quizzes.byCourse[0].courseTitle, 'Programmation Java');
  assert.match(p.recommendation, /Spring Boot/);
  assert.deepEqual(p.sources, { 'ms2-quiz': 'UP', 'ms1-courses': 'UP' });
  const ms1Call = calls.find((c) => c.url.includes('/api/courses/'));
  assert.equal(ms1Call.options.headers.Authorization, 'Bearer abc');
  const ms2Call = calls.find((c) => c.url.includes('/api/quizzes/results'));
  assert.equal(ms2Call.options.headers.Authorization, 'Bearer abc');
});

test('profil degrade si MS1 est arrete (titres generiques)', async () => {
  const { impl } = fakeFetch({ ms1Down: true });
  const p = await buildProfile('etu-p', { resolve: (app) => `http://${app}`, fetchImpl: impl });
  assert.equal(p.sources['ms1-courses'], 'UNAVAILABLE');
  assert.equal(p.quizzes.byCourse[0].courseTitle, 'Cours 1');
});

test('profil : 503 si MS2 est absent d\'Eureka', async () => {
  await assert.rejects(
    buildProfile('etu-p', { resolve: () => null, fetchImpl: async () => json(200, []) }),
    (e) => e.status === 503,
  );
});

test('niveau du joueur', () => {
  assert.equal(levelOf(120, 80), 'EXPERT');
  assert.equal(levelOf(50, 30), 'CONFIRME');
  assert.equal(levelOf(5, 20), 'DEBUTANT');
});
