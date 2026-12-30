// Communication ASYNCHRONE de MS5 avec RabbitMQ (amqplib).
// Meme contrat que les services Spring : exchange topic "unilearn.events", corps JSON.
//   consomme : quiz.completed (MS2)          -> file ms5-duels.quiz-completed
//   consomme : forum.answer.accepted (MS4)   -> file ms5-duels.forum-answer-accepted
//   publie   : duel.finished                 -> pour qui veut s'y abonner (ex. MS2, notifications)
// Securite : le jeton Keycloak voyage dans l'en-tete AMQP "Authorization" (comme pour les services Spring) :
//   - a la publication, MS5 y met le jeton de l'utilisateur qui a declenche l'evenement ;
//   - a la reception, le handler recoit ce jeton (ctx.authorization) et sait pour qui il traite le message.
const amqp = require('amqplib');
const { onQuizCompleted, onAnswerAccepted } = require('./rewards');

const EXCHANGE = 'unilearn.events';
const SUBSCRIPTIONS = [
  { queue: 'ms5-duels.quiz-completed', routingKey: 'quiz.completed', handler: onQuizCompleted },
  { queue: 'ms5-duels.forum-answer-accepted', routingKey: 'forum.answer.accepted', handler: onAnswerAccepted },
];
const RETRY_MS = 5000;

let channel = null;
let status = 'DOWN';

/**
 * Connexion avec reprise automatique : MS5 demarre meme si RabbitMQ n'est pas encore lance,
 * et se reconnecte s'il redemarre. onEvent(type, payload) est appele apres chaque traitement
 * (MS5 le relaie aux clients WebSocket).
 */
async function startMessaging({ url, onEvent = () => {} }) {
  try {
    const connection = await amqp.connect(url);
    connection.on('close', () => {
      channel = null;
      status = 'DOWN';
      console.warn(`[RabbitMQ] connexion perdue, nouvelle tentative dans ${RETRY_MS / 1000} s`);
      setTimeout(() => startMessaging({ url, onEvent }), RETRY_MS);
    });
    connection.on('error', (e) => console.warn('[RabbitMQ] erreur :', e.message));

    const ch = await connection.createChannel();
    await ch.assertExchange(EXCHANGE, 'topic', { durable: true });
    await ch.prefetch(10);
    for (const { queue, routingKey, handler } of SUBSCRIPTIONS) {
      await ch.assertQueue(queue, { durable: true });
      await ch.bindQueue(queue, EXCHANGE, routingKey);
      await ch.consume(queue, (msg) => handleMessage(ch, msg, routingKey, handler, onEvent));
    }
    channel = ch;
    status = 'UP';
    console.log(`[RabbitMQ] connecte, ecoute de ${SUBSCRIPTIONS.map((s) => s.routingKey).join(', ')}`);
  } catch (e) {
    status = 'DOWN';
    console.warn(`[RabbitMQ] indisponible (${e.message}), nouvelle tentative dans ${RETRY_MS / 1000} s`);
    setTimeout(() => startMessaging({ url, onEvent }), RETRY_MS);
  }
}

/** ack si traite ; nack SANS remise en file si le message est illisible ou invalide (pas de boucle infinie). */
function handleMessage(ch, msg, routingKey, handler, onEvent) {
  if (!msg) return;
  let event;
  try {
    event = JSON.parse(msg.content.toString());
  } catch {
    console.warn(`[RabbitMQ] ${routingKey} rejete : JSON illisible`);
    ch.nack(msg, false, false);
    return;
  }
  const authorization = msg.properties?.headers?.Authorization;
  const user = usernameOf(authorization);
  try {
    const result = handler(event, { authorization, user });
    ch.ack(msg);
    console.log(`[RabbitMQ] ${routingKey} recu ${user ? `(jeton de ${user})` : '(sans jeton)'} -> ${JSON.stringify(result)}`);
    onEvent(routingKey, { event, result });
  } catch (e) {
    console.warn(`[RabbitMQ] ${routingKey} rejete : ${e.message}`);
    ch.nack(msg, false, false);
  }
}

/**
 * Nom de l'utilisateur (preferred_username) lu dans le jeton, pour les journaux seulement.
 * La signature n'est PAS verifiee ici : le jeton a deja ete verifie par la gateway / le service emetteur,
 * et MS5 ne s'en sert pas pour decider d'un droit.
 */
function usernameOf(authorization) {
  if (typeof authorization !== 'string' || !authorization.startsWith('Bearer ')) return null;
  try {
    const payload = authorization.slice(7).split('.')[1];
    const claims = JSON.parse(Buffer.from(payload, 'base64url').toString('utf8'));
    return claims.preferred_username || claims.sub || null;
  } catch {
    return null;
  }
}

/**
 * Publie un evenement ; renvoie false (sans planter le duel) si RabbitMQ est indisponible.
 * authorization : en-tete "Bearer ..." de la requete HTTP a l'origine de l'evenement (propage dans le message).
 */
function publish(routingKey, payload, { authorization } = {}) {
  if (!channel) {
    console.warn(`[RabbitMQ] indisponible, ${routingKey} non publie`);
    return false;
  }
  channel.publish(EXCHANGE, routingKey, Buffer.from(JSON.stringify(payload)), {
    contentType: 'application/json',
    persistent: true,
    headers: authorization ? { Authorization: authorization } : {},
  });
  const user = usernameOf(authorization);
  console.log(`[RabbitMQ] ${routingKey} publie ${user ? `avec le jeton de ${user}` : 'sans jeton'}`);
  return true;
}

const messagingStatus = () => status;

module.exports = { startMessaging, publish, messagingStatus, handleMessage, usernameOf, EXCHANGE, SUBSCRIPTIONS };
