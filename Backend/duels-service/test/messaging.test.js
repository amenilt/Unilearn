// Traitement d'un message RabbitMQ : ack si traite, nack SANS remise en file si illisible ou invalide
const test = require('node:test');
const assert = require('node:assert/strict');
const { handleMessage } = require('../src/messaging');
const { onQuizCompleted } = require('../src/rewards');

function fakeChannel() {
  const calls = [];
  return { calls, ack: (m) => calls.push(['ack']), nack: (m, all, requeue) => calls.push(['nack', requeue]) };
}
const msg = (body) => ({ content: Buffer.from(body) });

test('message valide : ack + evenement relaye au WebSocket', () => {
  const ch = fakeChannel();
  const seen = [];
  handleMessage(ch, msg(JSON.stringify({ eventId: 'm1', attemptId: 9, quizId: 1, studentId: 'etu-w', score: 1, maxScore: 3, passed: false })),
    'quiz.completed', onQuizCompleted, (type) => seen.push(type));
  assert.deepEqual(ch.calls, [['ack']]);
  assert.deepEqual(seen, ['quiz.completed']);
});

test('JSON illisible : nack sans remise en file', () => {
  const ch = fakeChannel();
  handleMessage(ch, msg('pas du json'), 'quiz.completed', onQuizCompleted, () => {});
  assert.deepEqual(ch.calls, [['nack', false]]);
});

test('evenement invalide : nack sans remise en file', () => {
  const ch = fakeChannel();
  handleMessage(ch, msg('{"eventId":"x"}'), 'quiz.completed', onQuizCompleted, () => {});
  assert.deepEqual(ch.calls, [['nack', false]]);
});

// Propagation du jeton Keycloak dans les messages (en-tete AMQP Authorization)
const { usernameOf } = require('../src/messaging');
const fakeJwt = (claims) => `Bearer h.${Buffer.from(JSON.stringify(claims)).toString('base64url')}.s`;

test('le handler recoit le jeton du message et le nom de son utilisateur', () => {
  const ch = fakeChannel();
  let ctx;
  const handler = (event, c) => { ctx = c; return 'ok'; };
  const token = fakeJwt({ preferred_username: 'etu-001' });
  handleMessage(ch, { content: Buffer.from('{"a":1}'), properties: { headers: { Authorization: token } } },
    'quiz.completed', handler, () => {});
  assert.deepEqual(ch.calls, [['ack']]);
  assert.equal(ctx.authorization, token);
  assert.equal(ctx.user, 'etu-001');
});

test('message sans jeton : traite quand meme, sans utilisateur', () => {
  const ch = fakeChannel();
  let ctx;
  handleMessage(ch, msg('{"a":1}'), 'quiz.completed', (e, c) => { ctx = c; return 'ok'; }, () => {});
  assert.deepEqual(ch.calls, [['ack']]);
  assert.equal(ctx.user, null);
});

test('usernameOf : jeton illisible -> null', () => {
  assert.equal(usernameOf('Bearer pas-un-jwt'), null);
  assert.equal(usernameOf(undefined), null);
  assert.equal(usernameOf(fakeJwt({ sub: 'abc' })), 'abc');
});
