// Communication ASYNCHRONE de MS5 avec les microservices Spring, via RabbitMQ (amqplib)
// Exchange partage par l'equipe : "unilearn.events" (type topic)
//   MS5 publie  duel.disputed                         -> consomme par MS3 (Spring)
//   MS5 consomme claim.status.changed, claim.escalated <- publies par MS3 (Spring)
//   MS5 consomme forum.answer.accepted                 <- publie par MS4 Forum (Spring)
const amqp = require('amqplib');

const EXCHANGE = 'unilearn.events';
const QUEUE = 'ms5.claim-events';
const RABBIT_URL = process.env.RABBIT_URL || 'amqp://guest:guest@localhost:5672';

let channel = null;

/** Connexion avec nouvelle tentative toutes les 5 s : MS5 demarre meme si RabbitMQ n'est pas encore pret. */
async function connect(onClaimEvent) {
  try {
    const conn = await amqp.connect(RABBIT_URL);
    conn.on('close', () => { channel = null; setTimeout(() => connect(onClaimEvent), 5000); });
    conn.on('error', () => {});
    channel = await conn.createChannel();
    await channel.assertExchange(EXCHANGE, 'topic', { durable: true });
    await channel.assertQueue(QUEUE, { durable: true });
    await channel.bindQueue(QUEUE, EXCHANGE, 'claim.#'); // tous les evenements des reclamations (MS3)
    await channel.bindQueue(QUEUE, EXCHANGE, 'forum.#'); // evenements du forum (MS4 Akrem), ex. forum.answer.accepted
    await channel.consume(QUEUE, (msg) => {
      if (!msg) return;
      try {
        onClaimEvent(msg.fields.routingKey, JSON.parse(msg.content.toString()));
        channel.ack(msg);
      } catch (e) {
        console.error('[RabbitMQ] message illisible, rejete :', e.message);
        channel.nack(msg, false, false);
      }
    });
    console.log(`[RabbitMQ] connecte, ecoute de ${QUEUE} (claim.#)`);
  } catch (e) {
    console.warn(`[RabbitMQ] indisponible (${e.message}), nouvel essai dans 5 s`);
    setTimeout(() => connect(onClaimEvent), 5000);
  }
}

/** Publie un evenement ; renvoie false si RabbitMQ est indisponible. */
function publish(routingKey, payload) {
  if (!channel) return false;
  channel.publish(EXCHANGE, routingKey, Buffer.from(JSON.stringify(payload)), {
    contentType: 'application/json',
    persistent: true,
  });
  console.log(`[RabbitMQ] publie ${routingKey}`, payload);
  return true;
}

module.exports = { connect, publish };
