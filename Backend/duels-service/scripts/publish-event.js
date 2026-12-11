// Publie un evenement de demonstration sur RabbitMQ (a la place de MS2 ou MS4 s'ils ne sont pas lances).
//   node scripts/publish-event.js quiz etu-001          -> quiz.completed (quiz reussi, note max)
//   node scripts/publish-event.js forum etu-001         -> forum.answer.accepted (reponse de etu-001 acceptee)
const amqp = require('amqplib');

const [kind = 'quiz', userId = 'etu-001'] = process.argv.slice(2);
const url = process.env.RABBITMQ_URL || 'amqp://guest:guest@localhost:5672';
const now = new Date().toISOString();
const id = `demo-${Date.now()}`;

const events = {
  quiz: ['quiz.completed', { eventId: id, attemptId: Date.now(), quizId: 1, courseId: 1, studentId: userId, score: 3, maxScore: 3, passed: true, occurredAt: now }],
  forum: ['forum.answer.accepted', { eventId: id, questionId: 'q-demo', answerId: id, answerAuthorId: userId, questionAuthorId: 'etu-autre', courseId: 1, occurredAt: now }],
};

(async () => {
  const [routingKey, payload] = events[kind] || events.quiz;
  const connection = await amqp.connect(url);
  const ch = await connection.createChannel();
  await ch.assertExchange('unilearn.events', 'topic', { durable: true });
  ch.publish('unilearn.events', routingKey, Buffer.from(JSON.stringify(payload)), { contentType: 'application/json', persistent: true });
  console.log(`publie ${routingKey} :`, payload);
  await ch.close();
  await connection.close();
})().catch((e) => {
  console.error('RabbitMQ injoignable :', e.message);
  process.exit(1);
});
