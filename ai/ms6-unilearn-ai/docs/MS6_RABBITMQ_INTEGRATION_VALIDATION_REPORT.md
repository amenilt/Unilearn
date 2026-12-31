# Rapport de validation finale MS6 / RabbitMQ

> **Document historique (2026-12-11 et passes antérieures).** Les compteurs (81, 86, 91, 92 tests) et les statuts « NOT VERIFIED » ci-dessous reflètent ces passes antérieures. La validation finale du 2026-12-31 est dans `MS6_FINAL_VALIDATION_REPORT.md` : suite actuelle `94 passed, 0 failed, 0 skipped in 2.01s`, image Docker reconstruite, readiness DB/RabbitMQ `ok`, auth Keycloak/profil/Swagger via Gateway validés live ; la soumission asynchrone live reste bloquée par l'absence de MS1 (`502` avant mise en file), donc l'E2E API → RabbitMQ → PostgreSQL n'a pas été rejoué.

Date de mise à jour : 2026-12-11  
Branche : `sync/unify-main`  
Périmètre : fermeture des deux contrôles d’intégration restants, sans modification du code applicatif.

## Résultats

| Contrôle | Résultat | Preuve principale |
|---|---|---|
| Authentification Keycloak réelle et propriété des tâches | **NOT VERIFIED** | Les deux comptes étudiants de démonstration existent et ont le rôle `STUDENT`, mais leurs listes de credentials sont vides. Aucun token étudiant n’a été obtenu ni utilisé. |
| Retry RabbitMQ avec TTL et redelivery | **PASS** | Tâche synthétique livrée deux fois (`x-death` 0 puis 1), pause mesurée d’au moins 850 ms, puis succès PostgreSQL; la queue déclare un TTL de 1000 ms. |
| Épuisement des retries et routage DLQ | **PASS** | Quatre livraisons (`x-death` 0, 1, 2, 3), tâche persistée `failed`, code `processing_retries_exhausted`; un message synthétique est présent dans la DLQ isolée. |
| État des queues de production | **PASS** | Avant et après le test, les trois queues du vhost `/` ont `messages_ready=0` et `messages_unacknowledged=0`; la queue principale conserve ses deux consommateurs habituels. |

## Authentification Keycloak — NOT VERIFIED

Les lectures en direct du realm `unilearn` ont confirmé :

- le client `unilearn-ms6-demo` est public et `directAccessGrantsEnabled=true`;
- `demo-student-1` et `demo-student-2` sont activés et possèdent le rôle realm `STUDENT`;
- `GET /admin/realms/unilearn/users/{id}/credentials` renvoie `[]` pour chacun des deux comptes.

Aucun mot de passe étudiant ni token étudiant n’a été créé ou émis. Les trois routes live n’ont donc pas été appelées avec un bearer token Keycloak réel; la vérification d’autorisation avec JWT et le test de propriété entre deux identités restent **NOT VERIFIED**. Les résultats précédents ne couvraient que l’absence de bearer (401) et des appels `TestClient` avec une identité simulée.

Une tentative de préparation d’un mot de passe de test aléatoire a été rejetée par l’auto-review avant exécution. Le motif signalait que l’opération dépassait l’autorisation disponible et une incohérence apparente dans le comptage PowerShell des credentials. La vérification en lecture seule qui a suivi a confirmé que le JSON brut des deux réponses est exactement `[]` (2 octets) et que les tableaux décodés ont une longueur de zéro; le comptage antérieur à 1 provenait de l’enveloppe PowerShell autour d’un tableau vide. Aucun changement Keycloak n’a eu lieu. La création d’un credential temporaire sur les comptes fixtures attend une autorisation explicite, ou la fourniture d’un compte/token de test existant.

Les identifiants d’administration et le token admin utilisé pour ces lectures n’ont pas été affichés ni inscrits dans ce rapport. Aucun token étudiant n’a été produit.

## Retry et DLQ réels — PASS

### Isolation

L’inspection préalable du vhost de production `/` montrait les trois queues sans messages prêts ni non acquittés; la queue principale avait deux consommateurs actifs. Aucun message, queue ou donnée de production n’a été publié, consommé, acquitté, purgé ou supprimé pendant le test.

Un vhost dédié et jusque-là inexistant a été créé sur le broker partagé : `ms6-validation-1c9b440621e5`. Seul l’utilisateur RabbitMQ existant `unilearn` a reçu des permissions dans ce nouveau vhost. Celui-ci était vide avant le démarrage du broker MS6 de test. Les noms d’échanges, queues, routing keys, bindings et déclarations proviennent du code MS6 existant. Les tâches utilisaient des sujets synthétiques uniques; aucune tâche utilisateur réelle n’a été ciblée.

### Scénario retry puis succès

Le producteur et le consommateur du code MS6 ont utilisé le vrai RabbitMQ et le vrai PostgreSQL local (`localhost:5433`, base `unilearn_ms6`). Un processeur de test en mémoire a injecté une seule exception contrôlée dans le calcul de la tâche synthétique; le code applicatif réel a ensuite traité la redelivery.

- Connexion au broker et publisher confirm : **PASS**.
- Livraisons observées : 2; compteurs de retry dérivés de `x-death` : `0`, puis `1`.
- Délai entre livraisons : au moins 850 ms observés; `x-message-ttl` déclaré dans la queue retry : **1000 ms**.
- État relu dans PostgreSQL : `succeeded`, `attempt_count=2`.

### Scénario échecs répétés puis DLQ

Un deuxième processeur synthétique a échoué à chaque tentative de calcul. Le broker a rejoué les messages via la queue à TTL avant d’appliquer la limite de tentatives et le routage vers la DLQ.

- Livraisons observées : 4; compteurs de retry : `0`, `1`, `2`, `3`.
- Échecs de calcul persistés : `attempt_count=3`.
- État PostgreSQL final : `failed`, `error_code=processing_retries_exhausted`.
- État de la DLQ isolée après le test : un message prêt, zéro message non acquitté, zéro consommateur.

Le message DLQ synthétique et les deux lignes PostgreSQL synthétiques ont été laissés en place. Ils n’ont pas été lus par un consommateur supplémentaire, acquittés, purgés ou supprimés.

### État final observé des queues

Dans le vhost de validation `ms6-validation-1c9b440621e5` :

| Queue | Durable | Ready | Unacked | Consumers | Paramètre notable |
|---|---:|---:|---:|---:|---|
| `unilearn.ms6.analysis.tasks` | oui | 0 | 0 | 0 | dead-letter vers retry |
| `unilearn.ms6.analysis.tasks.retry` | oui | 0 | 0 | 0 | `x-message-ttl=1000` ms; dead-letter vers tasks |
| `unilearn.ms6.analysis.tasks.dlq` | oui | 1 | 0 | 0 | contient la seule tâche synthétique épuisée |

Le vhost de production `/` est resté inchangé après le test : queues principale, retry et DLQ à zéro message; deux consommateurs toujours actifs sur la queue principale.

## Contexte des validations antérieures

Ces résultats proviennent de la validation précédente et n’ont pas été relancés dans ce contrôle final :

- suite MS6 : **81 tests passés** (`pytest -q -p no:cacheprovider`);
- les trois workflows asynchrones (`performance`, `failure-risk`, `comprehensive`) ont été publiés, consommés et persistés via le vrai RabbitMQ et PostgreSQL; les tâches ont terminé `succeeded`;
- endpoints de santé : HTTP 200;
- TTL actif MS6/RabbitMQ : 1000 ms;
- les requêtes live sans bearer vers les trois routes protégées ont retourné 401.

Ces tests antérieurs n’utilisaient pas de JWT étudiant Keycloak réel. Les succès via `TestClient` remplaçaient l’identité en mémoire et ne prouvent donc pas l’authentification réelle.

## Commandes et mécanismes exécutés

Les commandes Docker ont été exécutées hors sandbox. Les inspections d’environnement et d’API ont gardé mots de passe et tokens en mémoire; aucune valeur secrète n’a été affichée ou écrite ici.

```powershell
git status --short --branch
docker ps --all --format "table {{.Names}}\t{{.Image}}\t{{.Status}}\t{{.Ports}}"
docker exec unilearn-rabbitmq-ms6-1 rabbitmqctl list_queues -p / name durable messages_ready messages_unacknowledged consumers arguments
docker exec unilearn-rabbitmq-ms6-1 rabbitmqctl add_vhost ms6-validation-1c9b440621e5
docker exec unilearn-rabbitmq-ms6-1 rabbitmqctl set_permissions -p ms6-validation-1c9b440621e5 unilearn '.*' '.*' '.*'
docker exec unilearn-rabbitmq-ms6-1 rabbitmqctl list_queues -p ms6-validation-1c9b440621e5 name durable messages_ready messages_unacknowledged consumers arguments
docker exec unilearn-rabbitmq-ms6-1 rabbitmqctl list_bindings -p ms6-validation-1c9b440621e5 source_name destination_name destination_kind routing_key
& .\.venv\Scripts\python.exe -B -   # harness d’intégration fourni sur stdin; aucune source/fichier de test ajouté
```

Le harness Python a utilisé `AsyncTaskBroker`, `AsyncAnalysisProcessor`, `AsyncAnalysisTaskService` et `AsyncAnalysisTaskRepository` du checkout. Il a reçu le mot de passe RabbitMQ actif via l’environnement du conteneur MS6, sans l’imprimer; seuls l’hôte, le port, le vhost dédié, le TTL et le nombre maximal de tentatives ont été remplacés pour ce processus.

Les contrôles Keycloak étaient en lecture seule : client, utilisateurs, rôles et listes de credentials via l’Admin API. Aucun endpoint de token étudiant n’a été appelé.

## Incidents de préparation et changements

Deux essais de broker RabbitMQ autonome, sur des ports dédiés, ont échoué au démarrage avec `Error when reading /var/lib/rabbitmq/.erlang.cookie: eacces`. Les conteneurs créés (`unilearn-ms6-rabbitmq-validation` et `unilearn-ms6-rabbitmq-validation-tmpfs`) sont arrêtés avec code 1 et ont été laissés intacts conformément à l’interdiction de supprimer des conteneurs. Le test a ensuite été mené dans le vhost isolé ci-dessus; aucun port de ces essais n’est actif.

- Aucun fichier source MS6 modifié; aucun changement MS1 ou autre microservice.
- Aucune image reconstruite; aucun conteneur de service redémarré ou supprimé.
- Aucun volume, réseau, queue ou message supprimé; aucune purge, reset PostgreSQL, `down`, prune, commit ou push.
- Les modifications Git staged, unstaged et non suivies préexistantes ont été conservées. Le rapport demeure non suivi dans `ai/ms6-unilearn-ai/docs/` avec les autres documents déjà présents.

## Conclusion

Le retry réel, le TTL de 1000 ms, les redeliveries, la persistance PostgreSQL et le routage DLQ sont **PASS**, sur une topologie séparée des queues de production. L’authentification Keycloak et la propriété réelle des tâches restent **NOT VERIFIED** uniquement parce qu’aucun credential étudiant utilisable n’existe et que l’ajout temporaire d’un credential attend une autorisation explicite.
## Final pause checkpoint

- RabbitMQ real integration: **PASS**.
- Retry queue TTL 1000 ms: **PASS**.
- Isolated retry, redelivery, and DLQ validation: **PASS**.
- Three asynchronous workflows: **PASS**.
- PostgreSQL persistence: **PASS**.
- Automated tests: **81 passed in the previous run; not rerun in this final check**.
- Keycloak authentication and cross-student task ownership: **NOT VERIFIED**.
- Reason: automatic approval blocked temporary student credentials before execution. No student credentials were changed and no student access tokens were issued.

### Safe next steps for the Keycloak check

1. Obtain explicit approval to use temporary credentials on the existing credential-less demo students, or make two valid student tokens available through local environment variables. Do not paste credentials or tokens into chat.
2. Before any credential setup, re-read both users and verify they remain enabled `STUDENT` fixtures with no existing credentials. Never overwrite an existing credential.
3. If approved, set random temporary passwords only for those fixtures, keep them and both issued tokens in process memory, and call the three live MS6 async submission routes with each appropriate bearer token.
4. Verify each owner can read their task and the other student receives 404. Remove only credentials created for this test; do not log or report secret values.
5. Record the actual HTTP results and cleanup evidence here. Keep Keycloak and ownership **NOT VERIFIED** until those checks pass; the project is not fully validated before then.
## Follow-up Keycloak attempt — current authoritative status

This section supersedes the earlier checkpoint for the attempted Keycloak route test.

| Check | Result | Evidence |
|---|---|---|
| Initial fixture state | **PASS** | Immediately before the authorized attempt, both named students were enabled with role `STUDENT`, credential API responses were exactly `[]`, no password-history policy was configured, and direct grants were enabled on `unilearn-ms6-demo`. Each student had one existing session. |
| Temporary credential cleanup | **PASS** | A later read-only check found both credential API responses exactly `[]`; both accounts remain enabled with role `STUDENT`. No credential values were printed or written to this report. |
| Real JWT route assertions | **NOT VERIFIED** | The validation command ended with `keycloak_route_status=FAIL` and a `RuntimeException`, with no per-route result output. No PASS is claimed for any route or ownership assertion. Student token values were never emitted or recorded; the run output does not establish whether token issuance completed. |
| Existing session restoration | **FAIL** | The pre-change check recorded one session per student; the post-cleanup read-only check found zero sessions for each. The cleanup script's `temporary_credentials_and_test_sessions_restored=True` line was incorrect. Its PowerShell session-array comparison was unreliable, and the exact prior session IDs were not retained for recovery. |
| PostgreSQL / RabbitMQ isolation | **PASS** | The attempted route harness was configured for in-memory SQLite and a capture broker; no PostgreSQL or RabbitMQ operations were run in this follow-up. No MS1 or other microservice was modified. |

The exact-credential deletion and exact-session deletion endpoints used in the restoration plan are documented by the [Keycloak 26.8.1 Admin REST API](https://www.keycloak.org/docs-api/26.8.1/rest-api/index.html): deleting one credential by its `credentialId` and deleting one user session by its session ID. The verification logic did not correctly prove preservation of the sessions that existed before this run, so restoration of the student session state is **not verified**. Do not infer that the earlier cleanup PASS line proves session restoration.

No further Keycloak operations were performed after the read-only post-check. No additional route tests should be attempted until the account/session state is reviewed. The two student credential lists are empty, but their prior sessions cannot be reconstructed from this run. No secrets, passwords, JWTs, credential IDs, or session IDs are recorded here.
## Validation des communications asynchrones et synchrones — 2026-12-11

Cette section est le checkpoint de statut courant pour les axes de communication. Les anciennes preuves RabbitMQ et asynchrones sont réutilisées; elles n’ont pas été rejouées inutilement.

### Matrice de statut

| Axe | Statut | Preuve et portée |
|---|---|---|
| RabbitMQ | **PASS** | Validation réelle antérieure sur broker: exchanges, queues, bindings, publisher confirm, ACK/NACK, redelivery, retry TTL 1000 ms et DLQ isolée. État et message DLQ synthétique conservés; aucune opération RabbitMQ effectuée dans ce contrôle. |
| Communication asynchrone MS6 | **PASS** | Trois workflows déjà exercés avec le vrai RabbitMQ et PostgreSQL: Performance, Risk et Combined. Publication, consommation, calcul, statut terminal et persistance ont réussi. C’était une intégration réelle via `TestClient`, pas un test réseau end-to-end avec un client externe. |
| Communication synchrone MS6 → MS1 | **FAIL** | L’intégration n’est pas opérationnelle dans l’état courant: le GET réel lancé depuis MS6 vers son URL configurée a échoué (`URLError`); aucun service n’écoute sur `8081`, et le code MS1 présent ne contient pas les routes REST attendues. Les tests contractuels MS6→MS1 mockés passent, mais ne changent pas ce constat. |
| Gateway / Eureka | **NOT VERIFIED** | Les fichiers de configuration statique existent, mais aucun runtime Eureka n’écoute sur `8761`; le Gateway attendu n’est pas dans les conteneurs Compose actifs, et ses routes live n’ont pas répondu sur `8080`. La configuration n’est donc pas validée en intégration. |

### Communication asynchrone — preuve réutilisée

L’intégration précédente a validé, pour chacune des trois opérations métier :

| Workflow | Soumission / publication | Consommation / calcul | PostgreSQL / consultation |
|---|---|---|---|
| Performance Analysis | `202 Accepted`, `Location`, publisher confirm réel | consommée par le worker réel; résultat métier réussi | tâche et résultat relus en PostgreSQL; statut `succeeded` |
| Risk Analysis | `202 Accepted`, `Location`, publisher confirm réel | consommée par le worker réel; résultat de risque réussi | tâche et résultat relus en PostgreSQL; statut `succeeded` |
| Combined Analysis | `202 Accepted`, `Location`, publisher confirm réel | consommée par le worker réel; résultat combiné réussi | tâche et résultat relus en PostgreSQL; statut `succeeded` |

Le scénario de retry/DLQ réel, le TTL déclaré à 1000 ms, les ACK/NACK, les redeliveries et la persistance des états d’échec restent documentés dans les sections précédentes. Ils n’ont pas été répétés. La suite complète de 81 tests réussis est également un résultat antérieur, non relancé ici.

### Communication synchrone MS6 → MS1 — contrat observé

Les clients synchrones présents dans MS6 effectuent des requêtes GET sans corps :

| Usage MS6 | Méthode et route MS1 | En-têtes | Timeout client |
|---|---|---|---:|
| Catalogue publié | `GET /api/courses?status=PUBLISHED` | `Accept: application/json`, bearer étudiant transmis | 5 s |
| Inscriptions de l’étudiant | `GET /api/enrollments/me` | `Accept: application/json`, même bearer transmis | 5 s |
| Contenu d’un cours | `GET /api/courses/{course_id}/chapters` | `Accept: application/json`, bearer étudiant transmis | 5 s |

Un audit de service discovery appelle `GET {EUREKA}/eureka/apps/MS1-COURSES` avec `Accept: application/json` et un timeout de 1 s; il retient les instances `UP`. `MS1Endpoint` retombe sur l’origine configurée lorsque la résolution par requête échoue. Les erreurs HTTP/transport, timeouts, JSON invalide ou réponses de forme inattendue sont convertis en erreurs amont MS6, exposées comme HTTP 502 par les routes recommandations/assistant.

### Résultats du contrôle synchrone réel et limites

- Configuration effective dans le conteneur MS6 : Eureka désactivé; `MS6_MS1_COURSES_URL` résout vers `http://localhost:8081/api/courses`.
- Le GET non mutatif depuis le conteneur MS6 vers `http://localhost:8081/api/courses?status=PUBLISHED` a échoué avec `URLError`. Dans un conteneur, `localhost` désigne le conteneur MS6 lui-même; cette valeur ne pointe donc pas vers un MS1 sur l’hôte.
- Aucun conteneur MS1 n’était actif, et aucun listener hôte n’était présent sur `8081` ou `3306`.
- L’arbre Java MS1 inspecté ne contient que le lanceur Spring Boot, un `Main.java` de démonstration et les ressources; aucun `@RestController` ou mapping `/api/courses`, `/api/enrollments/me` ou `/api/courses/{id}/chapters` n’est présent. La propriété actuelle déclare `spring.application.name=cours-service`.
- Le client MS6 et les routes Gateway ciblent le service Eureka `MS1-COURSES`, ce qui ne correspond pas au nom d’application MS1 `cours-service` sans alias ou configuration supplémentaire.
- Compose décrit MySQL, Keycloak, PostgreSQL MS6, RabbitMQ et MS6; il ne démarre pas MS1, Eureka ni Gateway. `8761` n’a aucun listener. Un probe HTTP du port `8080` a retourné 404 pour les chemins Gateway attendus; le port n’avait ensuite plus de listener.

En conséquence, les échanges synchrones réels jusqu’à une réponse MS1 ne sont pas disponibles dans cet environnement. Aucun endpoint protégé n’a été appelé, aucune donnée n’a été écrite, et aucun autre microservice n’a été modifié. Le fallback configuré et la découverte Eureka ont une couverture unitaire, mais ils n’ont pas été exécutés contre des services réels.

### Tests unitaires/mockés et intégration réelle

- **Unitaires/mockés : PASS — 15 tests ciblés.** Commande exécutée depuis MS6 :

  ```powershell
  .\.venv\Scripts\python.exe -B -m pytest -q -p no:cacheprovider tests/test_ms1_contracts.py tests/test_service_discovery.py tests/test_eureka_registration.py tests/test_profiles_recommendations.py -k 'ms1 or service_discovery or eureka or recommendations_request_published'
  ```

  Résultat : `15 passed, 21 deselected`. Les réponses MS1 et Eureka de ces tests utilisent des doubles/mocks et SQLite mémoire. Ils vérifient les chemins, le bearer/Accept, les erreurs amont, les instances `UP`, le fallback direct et l’inscription Eureka; ils ne prouvent pas la disponibilité MS1/Eureka/Gateway.
- **Intégration réelle : PASS** pour RabbitMQ/PostgreSQL et les trois workflows asynchrones, selon les preuves antérieures consignées plus haut.
- **End-to-end réseau : NOT VERIFIED** pour les workflows async via un client externe, pour MS6→MS1, et pour Gateway/Eureka. Ces services ou endpoints n’étaient pas disponibles dans le runtime observé.
- **Tests précédents :** 81 tests passés dans l’exécution précédente; suite complète non relancée.

Aucun fichier applicatif, MS1, configuration Compose, volume, queue ou donnée PostgreSQL n’a été modifié dans ce contrôle. Les changements Git staged, unstaged et untracked sont préservés; aucun commit ni push n’a été effectué.
## MS6-only communication checkpoint — 2026-12-11

This checkpoint is limited to MS6. Previous successful RabbitMQ, PostgreSQL, and workflow validations are reused; they were not repeated because no related application code changed. No MS1 or other service was modified.

| Validation area | Status | Evidence and test type |
|---|---|---|
| RabbitMQ integration in MS6 | **PASS** | Real RabbitMQ integration recorded previously: durable exchanges/queues/bindings, persistent publication, publisher confirms, real consumer and ACK/NACK behavior. The isolated test vhost remains separate from production queues. |
| Three asynchronous workflows | **PASS** | Performance, Risk, and Combined were each submitted and published, consumed by the MS6 worker, processed, persisted to real PostgreSQL, and read back with terminal status/result. This was an application integration harness using real RabbitMQ/PostgreSQL; it was not an external-client network E2E test. |
| Synchronous MS6 → MS1 | **FAIL** | The real MS6-originated `GET http://localhost:8081/api/courses?status=PUBLISHED` failed with `URLError`; no MS1 listener was available on 8081, and the inspected MS1 checkout has no REST mappings for the routes MS6 calls. MS6 contract tests with mocked upstream responses pass, but do not establish a live MS1 exchange. |
| Retry and DLQ | **PASS** | Previously verified against the real broker in the isolated vhost: retry queue TTL `1000` ms, redelivery, retry-to-success, exhausted retries and DLQ routing. The synthetic DLQ message was retained. |
| PostgreSQL task persistence | **PASS** | Real PostgreSQL readback previously verified queued/processing/terminal task data, successful results, attempt counts, and exhausted-retry failure state. |
| MS6 automated tests | **PASS** | Previous full MS6 run: `81 passed`. A later focused run covering MS1 contracts, service discovery, Eureka registration and recommendation integration reported `15 passed, 21 deselected`. Both results are reused and were not rerun in this checkpoint. The focused REST/discovery tests use mocks/fakes and in-memory SQLite; they are not live MS1/Eureka integration tests. |

### Synchronous MS6 contract recorded in the code

MS6 sends GET requests without request bodies to `GET /api/courses?status=PUBLISHED`, `GET /api/enrollments/me`, and `GET /api/courses/{course_id}/chapters`. The existing design forwards `Authorization: Bearer …` and requests JSON; the REST clients use a 5-second timeout. HTTP/transport failures, timeouts, invalid JSON/schema and unavailable upstreams map to MS6 upstream errors (HTTP 502 on the relevant routes). Eureka lookup selects an `UP` instance with a 1-second timeout when configured; request-time discovery failure falls back to the configured MS1 origin. These behaviors are covered by MS6 unit/contract tests with fake responses, not by a live MS1.

### Validation boundary

The live synchronous failure is an environment/dependency limitation confirmed by the absent MS1 listener and REST mappings in the inspected checkout. Making that exchange pass requires an available MS1 implementation/runtime, which is outside this MS6-only change boundary. No MS6 source or test files were changed; only this report was updated. No RabbitMQ, PostgreSQL, Docker, Keycloak, or other-service operations were performed during this checkpoint. Existing staged, unstaged, and untracked work was preserved; no commit or push was made.
## Synchronous investigation correction — active MS1 source and live address — 2026-12-11

This section supersedes the earlier statement that the inspected MS1 checkout had no REST mappings and that its Eureka name differed from MS6. That conclusion came from inspecting `Backend/cours-service`, which the repository documentation identifies as an archived, nonfunctional skeleton. The active, tracked MS1 module is `backend/services/ms1-courses` (root `README.md` and `Backend/cours-service/HELP.md`); its source is present in this checkout and had no Git working-tree changes during this read-only investigation. The deployed runtime artifact cannot be compared to this source because no MS1 instance is running.

### Exact MS6 → MS1 calls and contracts found

| MS6 use | Request | Expected response and compatibility |
|---|---|---|
| Published course catalog | `GET {MS6_MS1_COURSES_URL}?status=PUBLISHED` — default path `/api/courses`; no body; `Accept: application/json`; forwards the existing user bearer; 5-second timeout. | JSON array of course objects. MS1 `CourseController` returns `CourseResponse` with `id`, `title`, `description`, status and category/subject metadata. MS6 `CourseCandidate` consumes `id`, `title`, and optional `description`. |
| Student enrollments | `GET {MS6_MS1_COURSES_URL}` with `/api` substituted for `/api/courses`, producing `/api/enrollments/me`; no body; JSON Accept and forwarded bearer; 5-second timeout. | JSON array of `EnrollmentResponse`, including camel-case `courseId`. MS6 extracts `courseId`. MS1 restricts this route to `STUDENT`. |
| Course chapters/lessons | `GET {MS6_MS1_COURSES_URL}/{course_id}/chapters`; no body; JSON Accept and forwarded bearer; 5-second timeout. | JSON array of chapters with `id`, `title`, and `lessons`; lesson objects include `id`, `title`, and `content`. Those are the fields MS6 maps to lesson sources. |

All three routes exist in the active MS1 source: `GET /api/courses` (optional `status` enum query), `GET /api/enrollments/me`, and `GET /api/courses/{courseId}/chapters`. All are protected by MS1 bearer/JWT authorization. The code-level response shapes match the fields consumed by MS6. Eureka discovery, when configured, performs `GET {MS6_EUREKA_SERVER_URL}/apps/MS1-COURSES` with JSON Accept and a 1-second timeout; an unavailable lookup falls back to the configured courses URL.

### Address and service identity

- MS1 source configuration sets `server.port=8081` and `spring.application.name=ms1-courses`; its Config Server configuration enables Eureka registration. Eureka's application ID is therefore `MS1-COURSES`, matching MS6's default `MS6_MS1_SERVICE_ID`.
- The active MS6 container's inspected non-secret environment has `MS6_MS1_COURSES_URL=http://localhost:8081/api/courses` and an empty `MS6_EUREKA_SERVER_URL` (discovery disabled). The repository `.env` contains that localhost override. Root Compose has a different fallback, `http://host.docker.internal:8081/api/courses`, which the `.env` value overrides.
- In the MS6 container, `localhost` means that container's own network namespace, not the Windows host or another MS1 process. For the documented setup where MS1 runs natively on the host, the Compose-provided `host.docker.internal` address is the appropriate host bridge.

### Live read-only availability checks and exact failure

The selected Docker Desktop Linux context was queried read-only. The active list contains MS6, RabbitMQ, and PostgreSQL but no MS1, Eureka Server, or Config Server container. The host had no listener on ports `8081` or `8761`; the root Compose file also defines no MS1, Eureka, or Config Server application service.

From the running MS6 container, a bearer-free, non-mutating GET to the configured `http://localhost:8081/api/courses?status=PUBLISHED` reproduced `URLError` with `OSError`, errno `99`, `Cannot assign requested address`. The same GET through `http://host.docker.internal:8081/api/courses?status=PUBLISHED` returned `URLError` with `ConnectionRefusedError`, errno `111`, confirming that no service currently accepts connections on host port 8081. No matching MS1/8081/URLError entries were found in the last 48 hours of MS6 logs, so the exact errno for the earlier historical request is not recoverable from logs; the current failure was reproduced directly. No request body, bearer, credentials, or response content was sent or recorded.

### Current status and requirements for real integration

| Check | Status | Evidence |
|---|---|---|
| Correct active MS1 source version in this checkout | **PASS** | Repository docs identify `backend/services/ms1-courses` as active; tracked controller and DTO source implements all three MS6 routes. The legacy `Backend/cours-service` archive is not the runtime implementation. |
| MS6 endpoint/method/schema contract against active MS1 source | **PASS** | GET paths, query, auth forwarding, timeout and consumed response fields align with the controller and DTO source. This is source-level contract inspection, not a live response test. |
| MS6 configured network address | **FAIL** | Container environment points to `localhost:8081`; the host bridge probe is refused because no host listener exists. Eureka is disabled in the current MS6 container. |
| Existing MS1 process/container availability | **FAIL** | No MS1 container and no host listener on 8081. The current live HTTP probes failed as above. |
| Successful live MS6 → MS1 response | **NOT VERIFIED** | No running MS1 exists to return an authenticated response. Current probes only established transport failure; mocked MS6 tests do not establish live integration. |
| Identity of any deployed MS1 artifact versus checkout source | **NOT VERIFIED** | No MS1 process/container/image is present to inspect. |

To achieve a real synchronous integration test without changing MS1, the existing active module must be running on a network address reachable by the MS6 container, with its configured MySQL/Config Server/Eureka dependencies available as required. For the documented host-run setup, provide MS6 the `host.docker.internal:8081` base URL instead of `localhost`; alternatively use a reachable registered MS1 instance with Eureka enabled and the matching `MS1-COURSES` service ID. Then call the three existing GET routes with a valid bearer permitted by MS1 and observe real JSON responses. No such service was started and no config, source, Docker resource, queue, database, or Git state was changed in this investigation; only this report was updated because the read-only evidence corrected the prior source-tree finding.
## MS1 startup and real synchronous validation — blocked preflight — 2026-12-11

### Documented startup and dependency check

The documented active-MS1 command in the root README is:

```powershell
$mavenRepo = Join-Path (Get-Location) '.m2\repository'
mvn "-Dmaven.repo.local=$mavenRepo" -f backend/pom.xml -pl services/ms1-courses spring-boot:run
```

The README says to start MySQL, Config Server and Eureka first. MS1 imports Config Server configuration; `infra/config/ms1-courses.yml` supplies its MySQL datasource and Eureka client settings. The inspected active module also includes Config and Eureka client dependencies. The active module's existing executable artifact is present at `backend/services/ms1-courses/target/ms1-courses-1.0.0-SNAPSHOT.jar`, but its provenance against the current source was not verified. The documented Maven command can compile/build the module, which is disallowed by this task; the existing JAR was not launched because its runtime dependencies are unavailable.

Read-only checks found no listener on ports 3306 (MySQL), 8888 (Config Server), 8761 (Eureka), or 8081 (MS1). Docker inventory showed the existing MySQL container `mysql` exited with code 1 and no active MS1, Config Server, or Eureka container. No dependency or application service was started.

### MS6 URL configuration

MS6 reads `MS6_MS1_COURSES_URL` through its environment-backed settings. Root Docker Compose injects this value and defaults to `http://host.docker.internal:8081/api/courses`; the repository `.env` overrides it with `http://localhost:8081/api/courses`. The active MS6 container was confirmed to have the latter value. No MS6 configuration was changed: the host bridge was not reachable because MS1 was not listening, so a reachable destination could not be verified.

For an MS1 process running natively on the Windows host, `host.docker.internal:8081` is the intended container-to-host address. The previous read-only probe to that address was refused while no host MS1 listener existed. Root Compose has no MS1 service, so there is no existing MS1 Compose DNS name to target in the current topology.

### Real request/authentication outcome

The active MS1 process is not running, so no successful request to the three protected routes could be made and no route was represented by a mock. The earlier read-only unauthenticated GET probes failed at the transport layer; current Docker inventory and listener checks confirm the dependency remains absent. No host or MS6-container environment variable name indicating an existing bearer/access token was found. No token value was read, no Keycloak call was made, and the enrollment authorization test was not attempted.

| Check | Status | Evidence |
|---|---|---|
| Documented active-MS1 startup procedure identified | **PASS** | Root README Maven command and prerequisite order inspected. |
| Start MS1 from current state without rebuild/config changes | **NOT VERIFIED** | A target JAR exists, but its source provenance is unverified; documented Maven startup may compile. MySQL is exited and Config Server/Eureka are absent. No start was attempted. |
| MS1 listener and real route availability | **FAIL** | No process/container/listener on port 8081; no MS1 route request could reach a server. |
| MS6 URL points to a verified reachable destination | **FAIL** | Runtime env points at container-local `localhost`; host bridge request was refused while MS1 is absent. No configuration was changed without a verified destination. |
| Authenticated enrollment access | **NOT VERIFIED** | No pre-existing bearer-token environment variable was available; no credentials or token were obtained. |
| Successful real MS6 → MS1 REST response | **NOT VERIFIED** | Blocked by missing runtime dependencies and MS1 process; no mocked result is presented as live success. |

To resume: first make the existing MySQL, Config Server and Eureka dependencies available without resetting data; confirm the existing MS1 artifact is current or authorize the documented Maven build if it is not; start the active `backend/services/ms1-courses` service on port 8081; configure MS6 with a reachable host-bridge URL (or a real existing Compose service name if one is later present); then use an already-valid bearer for the protected route checks. This preflight stopped before starting any service or modifying configuration. Aside from this report update, no source, config, container, database, queue, message, volume, or Git state was changed; no tests, commits or pushes were performed.
## Reference comparison and current MS6 validation — 2026-12-11

### Reference examined

The requested branch was inspected in an isolated shallow checkout at the exact commit [`c7ecdf1d191712396a559e5db07bc473300f2940`](https://github.com/amenilt/Unilearn/commit/c7ecdf1d191712396a559e5db07bc473300f2940). No reference branch or commit was changed.

| Concern | Rhouma reference | MS6 adaptation/result |
|---|---|---|
| Synchronous client organization | Small, typed OpenFeign interfaces per remote service (`CourseClient`, `StudentClient`, `QuizClient`, `ForumClient`), addressed by Eureka service ID; remote DTOs and domain orchestration are separate. Feign config declares 2-second connect and 5-second read timeouts and basic request logs. | Keep MS6's Python `CourseCatalogClient` and `CourseContentClient`, Pydantic response models, existing `MS1Endpoint`/Eureka resolver and 5-second timeout. A small shared `http_json.py` now owns GET construction, JSON Accept, existing Bearer forwarding, timeout use, JSON decoding, and normalized HTTP/transport/timeout errors. Domain clients retain URL construction, schema validation, and their own `CourseCatalogUnavailable` / `CourseContentUnavailable` errors. No new dependency or OpenFeign analogue was added. |
| RabbitMQ topology and events | Durable topic exchange `unilearn.events`, named routing keys and a durable `ms3.duel-disputed` queue/binding; event record types are centralized and JSON conversion is explicit. | MS6 retains its existing task/retry/DLX exchanges, queues, routing keys and versioned task message. This maps well to the reference's named topology and explicit event contract. |
| Publishing/consuming reliability | Reference publishes Spring events after DB commit and has a transactional listener with a repository idempotency check. Its publisher catches/logs `AmqpException`; the inspected configuration does not enable publisher confirms or define retry TTL/DLX/DLQ behavior. | Keep MS6's stronger existing behavior: persistent messages, mandatory publisher confirms, consumer ACK/NACK, 1000 ms TTL retry, bounded attempts, confirmed DLQ routing, persisted status/result, and terminal-task duplicate-delivery guard. No Rabbit topology or consumer code was changed. |
| Validation evidence | The commit includes PowerShell demonstration scripts, captured outputs and screenshots for live calls; the reclamation module has no `src/test` tree in this commit. | MS6 keeps its unit/mock tests and separate real broker/PostgreSQL integration evidence. Mocked upstream or broker tests are not reported as live MS1/E2E success. |

Reference source links: [Feign course client](https://github.com/amenilt/Unilearn/blob/c7ecdf1d191712396a559e5db07bc473300f2940/Backend/reclamation-service/src/main/java/tn/esprit/unilearn/reclamation/client/CourseClient.java), [Rabbit topology](https://github.com/amenilt/Unilearn/blob/c7ecdf1d191712396a559e5db07bc473300f2940/Backend/reclamation-service/src/main/java/tn/esprit/unilearn/reclamation/messaging/RabbitConfig.java), [publisher](https://github.com/amenilt/Unilearn/blob/c7ecdf1d191712396a559e5db07bc473300f2940/Backend/reclamation-service/src/main/java/tn/esprit/unilearn/reclamation/messaging/ClaimEventPublisher.java), [consumer](https://github.com/amenilt/Unilearn/blob/c7ecdf1d191712396a559e5db07bc473300f2940/Backend/reclamation-service/src/main/java/tn/esprit/unilearn/reclamation/messaging/DuelDisputeListener.java), and [synchronous/asynchronous demonstration script](https://github.com/amenilt/Unilearn/blob/c7ecdf1d191712396a559e5db07bc473300f2940/Documentation/Sync-Async/tests-sync-async.ps1).

### Current status matrix

| Requirement | Status | Evidence and limits |
|---|---|---|
| RabbitMQ integration in MS6 | **PASS** | Prior real-broker evidence remains valid: durable topology, publisher confirms, consumer, persistent messages, and ACK/NACK. No Rabbit code changed and this integration was not repeated. |
| Performance, Risk, Combined async workflows | **PASS** | Prior real RabbitMQ/PostgreSQL integration evidence covers submission, publication, consumption, business calculation, terminal status, result readback and persistence for all three. Reused; not repeated. |
| Retry TTL and DLQ | **PASS** | Prior isolated real-broker cycle verified TTL 1000 ms, redelivery, retry-to-success, exhausted retries and DLQ routing. Reused; no queue/message was changed in this work. |
| PostgreSQL task persistence | **PASS** | Prior real DB readback covers task/result state and failed-attempt state. Reused; no database operation was run in this work. |
| MS6 REST client contract and failure handling | **PASS** | 20 focused mocked/unit tests passed, including GET method, no body, JSON Accept, Bearer forwarding, 5-second timeout, HTTP/transport/timeout/invalid-JSON normalization, route contracts and discovery fallback. These do not contact MS1. |
| MS6 complete automated suite | **PASS** | `86 passed in 1.92s` after the shared transport change. The suite uses unit mocks, fake upstream responses, app TestClient and test databases; it is not proof of a live MS1 response. |
| Successful live MS6 → MS1 request | **NOT VERIFIED** | The MS1 runtime and required dependencies remain unavailable. The active MS6 container's configured URL is still container-local `localhost:8081` due the root `.env` override; no reachable MS1 address was established. No source-level or mocked result is claimed as live success. |
| Authenticated enrollment request | **NOT VERIFIED** | No existing bearer token was available to this validation; no Keycloak operation, token request or credential change was made. |
| External-client end-to-end validation | **NOT VERIFIED** | The previous async harness used real RabbitMQ/PostgreSQL but FastAPI TestClient; the current sync contract tests use mocked upstream responses. No external-client E2E run was available. |

The only source-code changes in this pass are inside MS6: the shared REST transport, its two callers, and tests that patch the new transport seam. The existing RabbitMQ architecture and queue topology were intentionally left unchanged. The MS6 URL configuration was not changed because the host bridge had previously refused connections while MS1 was absent; the address is not verified as reachable. Root `.env`, root Compose, MS1 and all other services were not modified. No service was started or restarted, no Docker data was changed, and no commit or push was made.


## Final MS6 Integration Validation ? 2026-12-11

This addendum supersedes earlier summary rows where statuses differ. MS6-only changes in this pass add `MS6_MS1_REQUEST_TIMEOUT_SECONDS` (default 5 seconds), pass it to both centralized MS1 REST clients, and add malformed-response and timeout-configuration tests. The local Compose environment value `MS6_MS1_COURSES_URL` and `.env.example` now use `http://host.docker.internal:8081/api/courses` for MS6-in-Docker to MS1-on-host routing. The live MS6 container was not restarted; its current environment still points to container-local `localhost:8081` until a controlled recreation. `docker compose config` rendered successfully with a process-local parse-only placeholder for its required RabbitMQ password; the actual local environment still lacks that required variable, so no recreation was attempted.

| Check | Status | Evidence and limits |
|---|---|---|
| RabbitMQ integration | **PASS (reused)** | Prior real-broker evidence covers durable exchanges/queues/bindings, persistent publication, publisher confirms, consumer ACK/NACK and redelivery. Not repeated in this run. |
| Performance, Risk and Combined asynchronous workflows | **PASS (reused)** | Prior application integration harness used real RabbitMQ and PostgreSQL for submission, publication, consumption, processing, persistence and result readback. No external-client network E2E claim. Not repeated. |
| Retry TTL and DLQ | **PASS (reused)** | Prior isolated real-broker run verified 1000 ms TTL, redelivery, retry and exhausted-attempt DLQ routing. Not repeated. |
| PostgreSQL task persistence | **PASS (reused)** | Prior real PostgreSQL readback verified task/result persistence. Not repeated. |
| MS1 route contract and response/error handling | **PASS (unit/mocked)** | Active MS1 source has `GET /api/courses?status=PUBLISHED`, `GET /api/enrollments/me`, and `GET /api/courses/{courseId}/chapters`. MS6 forwards the already-validated caller bearer, expects JSON, validates consumed fields, applies the configured timeout and returns upstream errors as 502. Fake responses cover successful catalog/content calls, transport/HTTP/timeout/invalid JSON and malformed payload handling. No live MS1 request is implied. |
| MS6 automated suite | **PASS** | `91 passed in 3.08s`. Pytest emitted one cache warning because `.pytest_cache` is not writable; it did not affect test results. These are unit, mock, FastAPI TestClient and in-memory test-database checks, not live MS1/Eureka integration. |
| Live synchronous MS6 ? MS1 | **NOT VERIFIED** | No MS1 process, Eureka or Config Server is running. Both local MySQL images have integrity failures; the existing volumes were not started or changed. The configured host bridge was previously connection-refused because nothing listens on host port 8081. No authenticated route was exercised. |
| Live Eureka discovery | **NOT VERIFIED** | Eureka is unavailable; resolver behavior is covered with mocked registry responses. The configured URL fallback remains available, and upstream failures do not synthesize successful business data. |
| Authenticated enrollment / Keycloak | **NOT VERIFIED** | Outside this mission. No Keycloak operation or token acquisition was performed. |
| External-client end-to-end | **NOT VERIFIED** | No external client reached a running MS1 instance. |

The root `.env` endpoint correction applies to a future Compose container creation; it does not mutate the environment of the currently running MS6 container. The sole root Compose change adds `MS6_MS1_REQUEST_TIMEOUT_SECONDS` forwarding to `ms6-ai`; no other service definition changed. No MS6 container restart was performed, and no MySQL, MS1, Eureka, RabbitMQ or PostgreSQL service was started or stopped. No MS1/other-microservice source, database, queue, volume, Keycloak resource, commit or push was changed.

## Final implementation sprint checkpoint - 2026-12-11

| Area | Result | Evidence and limits |
|---|---|---|
| MS1 course catalog call | **PASS (contract/unit)** | `GET /api/courses?status=PUBLISHED`; GET-only JSON request, bearer forwarded from the authenticated caller, five-second default configurable with `MS6_MS1_REQUEST_TIMEOUT_SECONDS`, typed `CourseCandidate` validation. HTTP, transport, timeout and malformed JSON/payload failures surface as MS1-unavailable errors and API 502 responses. |
| MS1 enrollment lookup | **PASS (contract/unit)** | `GET /api/enrollments/me`, bearer forwarded; response list and `courseId` values are validated before filtering enrolled courses. |
| MS1 course content call | **PASS (contract/unit)** | `GET /api/courses/{courseId}/chapters`; bearer forwarded; chapter/lesson data is validated and converted to typed lesson sources. |
| MS1 URL and timeout configuration | **PASS (configuration inspection)** | Compose and `.env.example` use `http://host.docker.internal:8081/api/courses` for MS6 in Docker calling MS1 on the host, with five-second request timeout. The local Python default `localhost:8081` is for host-run MS6; it is overridden in the intended Compose configuration. The running MS6 container was not restarted and still has its prior environment. |
| RabbitMQ invalid-task handling | **PASS (unit regression test)** | Fixed the consumer case where a validly encoded task message referenced no matching persisted task: failure marking previously raised again and left it unacknowledged. It is now routed to the DLQ; the original is ACKed only after confirmed DLQ publication. |
| RabbitMQ topology and three async workflows | **PASS (prior real integration evidence reused)** | Existing exchanges, queues, bindings, persistent publication/confirms, consumer ACK/NACK, 1000 ms retry TTL, retry/DLQ behavior, and Performance/Risk/Combined task processing and PostgreSQL persistence were not changed or rerun in this sprint. |
| MS6 automated tests | **PASS** | `92 passed in 1.97s`, including the new invalid-task/DLQ regression. One non-fatal pytest cache warning occurred because the cache directory was not writable. Tests are unit/mock and local test-database checks; they do not prove live MS1/Eureka communication. |
| Live MS6 -> MS1 / Eureka | **NOT VERIFIED** | MS1, Eureka and Config Server are unavailable, and the known MySQL image integrity issue blocks safe startup. No live HTTP request or service restart was attempted. |

The root worktree remains on `sync/unify-main`; existing staged, unstaged and untracked work was preserved. No Keycloak operation, other-microservice edit, Docker resource operation, commit or push was performed during this sprint.

## Isolated live demo checkpoint - 2026-12-15

### Cause of the 1000/5000 ms declaration mismatch

The main MS6 container is configured with `MS6_RABBITMQ_RETRY_DELAY_MS=1000`. The exited manual validation container `unilearn-ms6-ai-runtime-validation` used the older image `unilearn-ms6-ai:runtime-validation`. Its bundled settings default `rabbitmq_retry_delay_seconds` to `5`, and neither the old seconds variable nor the current millisecond variable was set. That image therefore declared `x-message-ttl=5000`; RabbitMQ rejected it with `precondition_failed` because the existing retry queue already had TTL 1000 ms. The exited container had code 3. The separate running retry-match validation container used `MS6_RABBITMQ_RETRY_DELAY_SECONDS=1` (also 1000 ms) but was an extra consumer on the main runtime queue. After verifying the main task queue had `0` ready and `0` unacknowledged messages, that validation container alone was stopped with a 10-second grace period; Docker reports exit code 137. It was not removed or restarted.

| Check | Result | Live evidence |
|---|---|---|
| Main MS6, RabbitMQ, PostgreSQL health | **PASS** | All remain running/healthy. Main RabbitMQ task queue has `0` ready, `0` unacknowledged, and exactly `1` consumer after stopping the validation consumer. Retry TTL remains 1000 ms; retry and DLQ queues are empty. |
| Main MS6 RabbitMQ connection/config | **PASS** | Main container connects to `rabbitmq-ms6:5672`, vhost `/`; retry delay 1000 ms and max attempts 3. Password was only checked for presence, never displayed. |
| Isolated demo stack | **PASS** | New Compose project `unilearn-ms6-isolated-validation` runs its own MS6, RabbitMQ, and PostgreSQL. RabbitMQ and PostgreSQL data directories are `tmpfs`; no Docker volumes are attached. Only localhost ports 8090 (API), 5675 (AMQP), and 5434 (PostgreSQL) are published. The PostgreSQL migration ran only against this new empty tmpfs database. All three services are healthy and `/health/ready` reports database and RabbitMQ `ok`. |
| Isolated application topology | **PASS** | The isolated MS6 task queue has one consumer, zero ready/unacknowledged tasks, and the retry queue declares TTL 1000 ms. No connection or queue from this stack is shared with the main broker. |
| Isolated RabbitMQ publish/retry/DLQ | **PASS (broker-level live test)** | `Run-IsolatedRabbitRetryDlq.ps1` verified persistent publication and publisher ACK, controlled NACK, TTL 1000 ms redelivery (1.02 seconds observed in the final wrapper run), confirmed DLQ publication, then ACK. It used unique synthetic validation queues, not the application task queue. |
| PostgreSQL read-only connectivity | **PASS** | The isolated database returned `1` for `SELECT 1`; its readiness endpoint is healthy. No task API request was submitted, so no task result persistence is claimed in this run. |
| MS6 automated tests | **PASS** | `92 passed in 2.03s`, one non-fatal pytest cache permission warning. The test process set `MS6_RABBITMQ_HOST` empty so the suite did not create another consumer on the main broker. |
| Async API workflows through real API + broker + PostgreSQL | **NOT VERIFIED in this run** | No existing student bearer token was available. No task was posted. `Invoke-IsolatedAsyncWorkflows.ps1` prompts for an existing token with hidden input and targets only `localhost:8090`; it is ready for the user to run. |
| Live synchronous MS6 -> MS1 | **NOT VERIFIED** | MS1 and its required MySQL dependency remain unavailable/unsafe. The isolated MS6 config uses the verified Docker host bridge URL but no MS1 call was attempted. No MS1 source or runtime was touched. |

The first isolated retry script attempt used a non-blocking `aio-pika` `Queue.get` call and timed out before the TTL redelivery became available. It left one synthetic message ready in its own unique isolated queue (`unilearn.ms6.validation.0b5656613705.task`). That message and queue were not removed or purged. The polling was corrected; subsequent unique-namespace runs passed and left their own test queues empty. This leftover is in the isolated tmpfs broker only and cannot reach the main runtime.

### Reproduction

From `ai/ms6-unilearn-ai` in PowerShell:

```powershell
.\scripts\Start-IsolatedValidation.ps1
.\scripts\Run-IsolatedRabbitRetryDlq.ps1
.\scripts\Invoke-IsolatedAsyncWorkflows.ps1
```

The first command generates random process-only RabbitMQ/PostgreSQL credentials, validates Compose, builds a distinct MS6 image, and starts the isolated tmpfs stack. It refuses to recreate an existing project. This workspace already has that stack running. The second exercises RabbitMQ mechanics using per-run unique queues. The third prompts for an existing student token and submits only synthetic task data. No token or password is written to the report.

Git remains on `sync/unify-main`; the pre-existing staged, unstaged, and untracked work is preserved alongside the new MS6 validation files. No main queue/message/data, existing image, volume, Keycloak configuration, MS1 source, or other microservice was modified. No commit or push was made.
