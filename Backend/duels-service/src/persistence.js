// Persistance de MS5 dans MongoDB (base "ms5_duels", collection "state").
// Au demarrage : on recharge les duels, badges, points et notifications.
// Apres chaque requete qui modifie quelque chose (POST/PUT/PATCH/DELETE) : on sauvegarde.
// Sans MONGO_URL (lancement local), MS5 reste en memoire comme avant.
const { MongoClient } = require('mongodb');
const { store } = require('./store');

const MONGO_URL = process.env.MONGO_URL;
let collection = null;

async function init() {
  if (!MONGO_URL) {
    console.log('[MongoDB] MONGO_URL absent : donnees en memoire');
    return;
  }
  for (let attempt = 1; attempt <= 20; attempt++) {
    try {
      const client = await MongoClient.connect(MONGO_URL, { serverSelectionTimeoutMS: 3000 });
      collection = client.db('ms5_duels').collection('state');
      const saved = await collection.findOne({ _id: 'store' });
      if (saved) {
        const { _id, ...data } = saved;
        Object.assign(store, data);
        console.log(`[MongoDB] etat recharge : ${store.duels.length} duel(s), ${store.notifications.length} notification(s)`);
      } else {
        await save();
        console.log('[MongoDB] premiere sauvegarde de l\'etat initial');
      }
      return;
    } catch (e) {
      console.warn(`[MongoDB] indisponible (essai ${attempt}/20) : ${e.message}`);
      await new Promise((r) => setTimeout(r, 3000));
    }
  }
}

async function save() {
  if (!collection) return;
  try {
    await collection.replaceOne({ _id: 'store' }, { _id: 'store', ...store }, { upsert: true });
  } catch (e) {
    console.error('[MongoDB] sauvegarde echouee :', e.message);
  }
}

/** Middleware Express : sauvegarde apres chaque requete qui modifie les donnees. */
function autoSave(req, res, next) {
  if (req.method !== 'GET') res.on('finish', () => save());
  next();
}

module.exports = { init, save, autoSave };
