// Fonction SYNCHRONE n°2 de MS5 (groupe) : profil d'un joueur.
// Appelle MS2 (resultats des quiz, obligatoire) puis MS1 (titres des cours, facultatif)
// et les combine avec les points, badges et duels de MS5.
const { store, badgesOf } = require('./store');
const { getJson } = require('./clients');

const MS2 = process.env.MS2_APP || 'MS2-QUIZ';
const MS1 = process.env.MS1_APP || 'MS1-COURSES';

/** Niveau du joueur : il faut a la fois de l'activite (points) et de la reussite (moyenne). */
function levelOf(points, averagePercent) {
  if (points >= 100 && averagePercent >= 70) return 'EXPERT';
  if (points >= 40 || averagePercent >= 50) return 'CONFIRME';
  return 'DEBUTANT';
}

const round1 = (x) => Math.round(x * 10) / 10;

/**
 * deps : { resolve(appId), fetchImpl, authorization, ms2Url, ms1Url }
 * authorization : en-tete Bearer recu par MS5, relaye a MS1 qui exige un jeton Keycloak.
 */
async function buildProfile(userId, deps) {
  const { resolve, fetchImpl = fetch, authorization, ms2Url, ms1Url } = deps;
  const sources = {};

  // le jeton est relaye a MS2 et a MS1, qui exigent tous deux un jeton Keycloak
  const headers = authorization ? { Authorization: authorization } : {};

  // 1) MS2 (obligatoire) : toutes les tentatives de l'etudiant
  const results = await getJson({
    appId: MS2, path: `/api/quizzes/results?studentId=${encodeURIComponent(userId)}`,
    resolve, fetchImpl, headers, overrideBase: ms2Url,
  });
  sources[MS2.toLowerCase()] = 'UP';

  // 2) MS1 (facultatif) : titre de chaque cours, en parallele
  const courseIds = [...new Set(results.map((r) => r.courseId).filter((id) => id != null))];
  const titles = {};
  let ms1Ok = true;
  await Promise.all(courseIds.map(async (id) => {
    try {
      const course = await getJson({ appId: MS1, path: `/api/courses/${id}`, resolve, fetchImpl, headers, overrideBase: ms1Url });
      titles[id] = course.title;
    } catch {
      ms1Ok = false;
      titles[id] = null;
    }
  }));
  if (courseIds.length) sources[MS1.toLowerCase()] = ms1Ok ? 'UP' : 'UNAVAILABLE';

  // 3) synthese par cours
  const byCourse = courseIds.map((courseId) => {
    const list = results.filter((r) => r.courseId === courseId);
    const pct = list.map((r) => (r.maxScore > 0 ? (100 * r.score) / r.maxScore : 0));
    return {
      courseId,
      courseTitle: titles[courseId] || `Cours ${courseId}`,
      attempts: list.length,
      passed: list.filter((r) => r.passed).length,
      averagePercent: round1(pct.reduce((s, x) => s + x, 0) / list.length),
    };
  });
  const allPct = results.map((r) => (r.maxScore > 0 ? (100 * r.score) / r.maxScore : 0));
  const averagePercent = allPct.length ? round1(allPct.reduce((s, x) => s + x, 0) / allPct.length) : 0;

  // 4) donnees locales de MS5
  const points = store.points[userId] || 0;
  const board = Object.entries(store.points).sort((a, b) => b[1] - a[1]);
  const rankIndex = board.findIndex(([u]) => u === userId);
  const duels = store.duels.filter((d) => d.challengerId === userId || d.opponentId === userId);
  const weakest = byCourse.filter((c) => c.averagePercent < 50).sort((a, b) => a.averagePercent - b.averagePercent)[0];

  return {
    userId,
    level: levelOf(points, averagePercent),
    points,
    rank: rankIndex >= 0 ? rankIndex + 1 : null,
    badges: badgesOf(userId).map((b) => b.code),
    quizzes: {
      attempts: results.length,
      passed: results.filter((r) => r.passed).length,
      averagePercent,
      byCourse,
    },
    duels: {
      played: duels.filter((d) => d.status === 'FINISHED').length,
      won: duels.filter((d) => d.winnerId === userId).length,
    },
    recommendation: weakest
      ? `Revoir le cours "${weakest.courseTitle}" (moyenne ${weakest.averagePercent} %) puis defier un camarade sur ses quiz`
      : results.length ? 'Bon niveau : lancez un duel pour gagner des points' : 'Passez un premier quiz pour debloquer le badge Premier quiz',
    sources,
  };
}

module.exports = { buildProfile, levelOf };
