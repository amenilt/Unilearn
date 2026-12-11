// Appels SYNCHRONES de MS5 vers les services Spring, retrouves par leur nom Eureka.
// Une variable d'environnement (MS2_URL, MS1_URL) peut forcer l'adresse : utile en demo sans Eureka.

function serviceError(message, status) {
  const err = new Error(message);
  err.status = status;
  return err;
}

/**
 * GET JSON sur un service : resolve(appId) donne l'URL d'une instance UP (ou null).
 * Erreurs : aucune instance / injoignable -> 503 ; 404 -> 404 ; autre -> 502.
 */
async function getJson({ appId, path, resolve, fetchImpl = fetch, headers = {}, overrideBase }) {
  const base = overrideBase || resolve(appId);
  if (!base) throw serviceError(`${appId} indisponible (aucune instance UP dans Eureka)`, 503);
  let res;
  try {
    res = await fetchImpl(`${base}${path}`, { headers: { Accept: 'application/json', ...headers } });
  } catch {
    throw serviceError(`${appId} injoignable (${base})`, 503);
  }
  if (res.status === 404) throw serviceError(`${appId} : ressource introuvable (${path})`, 404);
  if (res.status === 401 || res.status === 403) throw serviceError(`${appId} a refuse l'acces (${res.status})`, res.status);
  if (!res.ok) throw serviceError(`${appId} a repondu ${res.status}`, 502);
  return res.json();
}

module.exports = { getJson, serviceError };
