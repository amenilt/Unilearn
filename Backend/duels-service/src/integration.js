// PARTIE GROUPE - MS5 (Node.js) <-> microservices Spring
//   Synchrone 1 : avant de creer un duel, MS5 demande a MS3 (Spring) le fair-play des 2 joueurs
//   Synchrone 2 : MS5 decide le vainqueur a partir des notes OFFICIELLES de MS2 Quiz (Spring)
//   Asynchrone 1 : MS5 consomme claim.status.changed / claim.escalated publies par MS3 (RabbitMQ)
//   Asynchrone 2 : MS5 publie duel.disputed quand un joueur conteste un duel -> MS3 cree une reclamation
//   Asynchrone 3 : MS5 consomme forum.answer.accepted publie par MS4 Forum -> +5 points et badge "Bon samaritain"
const { store, notify, addPoints, award } = require('./store');
const { resolveService } = require('./eureka');
const messaging = require('./messaging');

// Badges lies aux reclamations
store.badges.push(
  { id: store.seq.badge++, code: 'VOIX_ENTENDUE', name: 'Voix entendue', description: 'Une reclamation acceptee par UniLearn' },
  { id: store.seq.badge++, code: 'FAIR_PLAY', name: 'Fair-play', description: 'Un litige contre soi rejete' },
  { id: store.seq.badge++, code: 'BON_SAMARITAIN', name: 'Bon samaritain', description: 'Une reponse acceptee sur le forum (MS4)' },
);

/** Appel HTTP synchrone vers un service Spring trouve dans Eureka (503 si absent ou injoignable). */
async function callSpring(eureka, appId, path, authorization) {
  const base = resolveService(eureka, appId);
  if (!base) throw Object.assign(new Error(`${appId} indisponible (aucune instance UP dans Eureka)`), { status: 503 });
  let res;
  try {
    // le jeton de l'utilisateur est transmis : les services Spring appliquent leurs regles de roles
    const headers = authorization ? { Authorization: authorization } : {};
    res = await fetch(base + path, { headers, signal: AbortSignal.timeout(5000) });
  } catch (e) {
    throw Object.assign(new Error(`${appId} injoignable (${base})`), { status: 503 });
  }
  if (res.status === 404) throw Object.assign(new Error(`${appId} : ressource introuvable ${path}`), { status: 404 });
  if (res.status === 401 || res.status === 403) throw Object.assign(new Error(`${appId} a refuse l'acces (${res.status})`), { status: res.status });
  if (!res.ok) throw Object.assign(new Error(`${appId} a repondu ${res.status}`), { status: 502 });
  return res.json();
}

function setup(app, eureka, findDuel, broadcast) {
  // ---------------- SYNCHRONE 1 : MS5 -> MS3 (fair-play) ----------------
  // Execute AVANT la creation d'un duel : un joueur avec 2 litiges confirmes ne peut plus defier personne.
  app.post('/api/duels', async (req, res, next) => {
    const { challengerId, opponentId } = req.body || {};
    if (!challengerId || !opponentId) return next();
    try {
      for (const userId of [challengerId, opponentId]) {
        const fp = await callSpring(eureka, 'MS3-RECLAMATIONS', `/api/claims/fair-play/${encodeURIComponent(userId)}`);
        if (!fp.allowedToDuel) {
          return res.status(403).json({
            message: `${userId} ne peut pas participer a un duel : ${fp.confirmedDisputes} litiges confirmes (fair-play ${fp.fairPlayScore}/100)`,
          });
        }
      }
      next();
    } catch (e) {
      // MS3 en panne : on n'empeche pas de jouer (le fair-play est un controle, pas une fonction vitale)
      console.warn('Fair-play non verifie :', e.message);
      next();
    }
  });

  // GET /api/players/:userId/profile : profil de joueur = points (MS5) + fair-play (MS3)
  app.get('/api/players/:userId/profile', async (req, res) => {
    const userId = req.params.userId;
    let fairPlay = null;
    try { fairPlay = await callSpring(eureka, 'MS3-RECLAMATIONS', `/api/claims/fair-play/${encodeURIComponent(userId)}`); }
    catch (e) { fairPlay = { disponible: false, message: e.message }; }
    const duels = store.duels.filter((d) => d.challengerId === userId || d.opponentId === userId);
    res.json({
      userId,
      points: store.points[userId] || 0,
      duels: duels.length,
      wins: duels.filter((d) => d.winnerId === userId).length,
      fairPlay,
    });
  });

  // ---------------- SYNCHRONE 2 : MS5 -> MS2 (notes officielles) ----------------
  // POST /api/duels/:id/resolve-from-quiz : les 2 joueurs ont passe le quiz dans MS2 ;
  // MS5 recupere leurs notes officielles et designe le vainqueur (pas de triche possible cote MS5).
  app.post('/api/duels/:id/resolve-from-quiz', async (req, res) => {
    const d = findDuel(req.params.id);
    if (!d) return res.status(404).json({ message: 'Duel introuvable' });
    if (d.status === 'FINISHED' || d.status === 'CANCELLED') return res.status(409).json({ message: `Duel deja ${d.status}` });
    try {
      // GET /api/quizzes/results?studentId=... : ouvert a tout utilisateur connecte dans MS2
      // (/api/quizzes/{id}/results est reserve aux enseignants). Tentatives triees de la plus recente.
      const auth = req.headers.authorization;
      const scoreOf = async (u) => {
        const rows = await callSpring(eureka, 'MS2-QUIZ', `/api/quizzes/results?studentId=${encodeURIComponent(u)}`, auth);
        return rows.find((r) => Number(r.quizId) === Number(d.quizId));
      };
      const a = await scoreOf(d.challengerId);
      const b = await scoreOf(d.opponentId);
      if (!a || !b) {
        const missing = [!a && d.challengerId, !b && d.opponentId].filter(Boolean).join(', ');
        return res.status(409).json({ message: `Quiz ${d.quizId} pas encore passe dans MS2 par : ${missing}` });
      }
      d.status = 'FINISHED';
      d.finishedAt = new Date().toISOString();
      d.scores = { [d.challengerId]: a.score, [d.opponentId]: b.score };
      d.winnerId = a.score === b.score ? null : a.score > b.score ? d.challengerId : d.opponentId;
      d.resolvedFrom = 'MS2-QUIZ';
      for (const u of [d.challengerId, d.opponentId]) {
        addPoints(u, u === d.winnerId ? 10 : 3);
        award(u, 'FIRST_DUEL');
        notify(u, d.winnerId ? `Duel #${d.id} termine (notes MS2), vainqueur : ${d.winnerId}` : `Duel #${d.id} : egalite`);
      }
      if (d.winnerId) award(d.winnerId, 'FIRST_WIN');
      broadcast('duel.finished', d);
      res.json(d);
    } catch (e) {
      res.status(e.status || 500).json({ message: e.message });
    }
  });

  // ---------------- ASYNCHRONE 2 : MS5 -> RabbitMQ -> MS3 ----------------
  // POST /api/duels/:id/dispute {"userId":"etu-002","reason":"CHEATING","details":"..."} -> 202
  app.post('/api/duels/:id/dispute', (req, res) => {
    const d = findDuel(req.params.id);
    if (!d) return res.status(404).json({ message: 'Duel introuvable' });
    const { userId, reason, details } = req.body || {};
    if (![d.challengerId, d.opponentId].includes(userId)) return res.status(400).json({ message: 'Seul un participant peut contester' });
    if (d.status !== 'FINISHED') return res.status(409).json({ message: 'Seul un duel termine peut etre conteste' });
    if (d.winnerId === userId) return res.status(409).json({ message: 'Le gagnant ne peut pas contester le duel' });
    const ageMs = Date.now() - new Date(d.finishedAt).getTime();
    if (ageMs > 24 * 3600 * 1000) return res.status(409).json({ message: 'Delai de contestation (24 h) depasse' });
    const event = {
      duelId: d.id,
      quizId: d.quizId,
      complainantId: userId,
      opponentId: userId === d.challengerId ? d.opponentId : d.challengerId,
      winnerId: d.winnerId,
      reason: (reason || 'OTHER').toUpperCase(),
      details: details || '',
      at: new Date().toISOString().slice(0, 19),
    };
    if (!messaging.publish('duel.disputed', event)) {
      return res.status(503).json({ message: 'RabbitMQ indisponible, reessayez plus tard' });
    }
    d.disputed = true;
    notify(userId, `Votre contestation du duel #${d.id} a ete transmise au service des reclamations`);
    res.status(202).json({ message: 'Contestation envoyee (traitement asynchrone par MS3)', event });
  });

  // ---------------- ASYNCHRONE 1 : MS3 -> RabbitMQ -> MS5 ----------------
  messaging.connect((routingKey, e) => {
    handleClaimEvent(routingKey, e);
    require('./persistence').save(); // les messages recus modifient aussi les donnees -> MongoDB
  });

  function handleClaimEvent(routingKey, e) {
    console.log(`[RabbitMQ] recu ${routingKey}`, e);
    // ---------------- ASYNCHRONE 3 : MS4 Forum -> RabbitMQ -> MS5 ----------------
    // Contrat : forum.answer.accepted { questionId, answerId, authorId, acceptedBy, courseId, at }
    if (routingKey === 'forum.answer.accepted') {
      if (!e.authorId) return;
      addPoints(e.authorId, 5);
      award(e.authorId, 'BON_SAMARITAIN');
      notify(e.authorId, `Ta reponse #${e.answerId} a ete acceptee sur le forum par ${e.acceptedBy || 'l auteur'} : +5 points`);
      return;
    }
    if (routingKey === 'claim.escalated') {
      notify(e.studentId, `Votre reclamation #${e.claimId} est en attente depuis ${e.openSinceMinutes} min : elle passe en priorite URGENTE`);
      if (e.assignedTo) notify(e.assignedTo, `URGENT : la reclamation #${e.claimId} attend un traitement`);
      return;
    }
    if (routingKey !== 'claim.status.changed') return;
    notify(e.studentId, `Votre reclamation #${e.claimId} est passee de ${e.oldStatus} a ${e.newStatus}`);
    if (e.newStatus === 'RESOLVED') award(e.studentId, 'VOIX_ENTENDUE');

    // Litige de duel traite par MS3 : consequences sur le duel dans MS5
    if (e.type === 'DUEL_DISPUTE' && e.referenceId && e.referenceId.startsWith('DUEL-')) {
      const d = findDuel(e.referenceId.substring(5));
      if (!d) return;
      if (e.newStatus === 'RESOLVED' && d.status !== 'CANCELLED') {
        // litige confirme : duel annule, le vainqueur perd ses 10 points
        if (d.winnerId) addPoints(d.winnerId, -10);
        d.status = 'CANCELLED';
        d.cancelReason = `Litige confirme par MS3 (reclamation #${e.claimId})`;
        notify(e.targetUserId, `Le duel #${d.id} a ete annule suite a un litige confirme`);
        broadcast('duel.cancelled', d);
      } else if (e.newStatus === 'REJECTED' && e.targetUserId) {
        award(e.targetUserId, 'FAIR_PLAY'); // accuse a tort
        notify(e.targetUserId, `Le litige sur le duel #${d.id} a ete rejete : resultat confirme`);
      }
    }
  }
}

module.exports = { setup };
