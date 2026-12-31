# MS6 Live Demo Guide — Démonstration 5 minutes et scénarios

**Statut :** guide de démonstration fondé sur les capacités et les contrôles réellement exécutés le 31 décembre 2026. Les scénarios officiels du professeur restent inconnus (Blackboard et email non consultés). Une démonstration complète MS1/MS2 n'est pas possible dans l'environnement actuel sans démarrer ces services, ce qui est hors périmètre.

**Preuve détaillée :** `docs/MS6_FINAL_VALIDATION_REPORT.md`. **Q&A :** `docs/MS6_SOUTENANCE_QA.md`.

## 1. Ce qui est réellement démontrable aujourd'hui (validé)

- Swagger via Gateway : `GET http://localhost:18080/api/ai/v1/docs` → `200`.
- OpenAPI via Gateway : `GET http://localhost:18080/api/ai/v1/openapi.json` → `200`, OpenAPI 3.1.0, serveur `/api/ai`, 20 chemins, sécurité `HTTPBearer`.
- Santé : `GET /api/ai/health` → `200 {"status":"ok"}`.
- Readiness : `GET /api/ai/health/ready` → `200 {"status":"ready","checks":{"database":"ok","rabbitmq":"ok"}}`.
- Authentification Keycloak réelle : sans jeton → `401` (`WWW-Authenticate: Bearer`); jeton STUDENT réel → profil `PUT/GET` `200`; étudiant B → `404` (isolation); `DELETE` → `204`.
- Qualité : `94 passed, 0 failed, 0 skipped in 2.01s` après correction des doubles de test; image Docker `unilearn-ms6-ai:final-validation` construite avec succès.
- PostgreSQL : migration Alembic `0005_async_analysis_tasks`, 6 tables, profils persistés via Gateway.

**Important :** ces contrôles live ont été exécutés sur l'image `unilearn-ms6-ai:final-validation` dans un conteneur temporaire enregistré dans Eureka, via le Gateway existant sur le port `18080` (le port `8080` était occupé par une autre application). Le conteneur principal existant `unilearn-ms6-ai-1` sur `8086` utilise encore l'ancienne image `unilearn-ms6-ai:latest` (il répond `200` sur `/docs` mais `404` sur `/api/v1/docs`). Pour la démo, utiliser l'image reconstruite ou recréer MS6 après accord ; ne pas modifier MS1/MS2.

## 2. Déroulé minuté (5 minutes)

### 0:00–0:30 — Contexte et architecture (30 s)

- MS6 est un microservice FastAPI autonome avec API REST, PostgreSQL dédié, RabbitMQ pour les tâches longues, Keycloak pour l'authentification RS256/JWKS, et Eureka/Gateway pour l'exposition.
- MS6 appelle MS1 en REST synchrone (catalogue publié, inscriptions, chapitres/leçons) et MS2 pour les agrégats de quiz (`GET /api/quizzes/insights/me`). Il ne lit jamais leurs bases.
- Dans cette démo, MS1 et MS2 ne sont pas démarrés : les briques MS6/Gateway/Keycloak/PostgreSQL/RabbitMQ sont montrées, et les dépendances manquantes sont annoncées honnêtement.

### 0:30–1:15 — Swagger/OpenAPI via le Gateway (45 s)

1. Ouvrir `http://localhost:18080/api/ai/v1/docs` (adapter le port si Gateway tourne sur `8080` ailleurs).
2. Montrer le titre `UniLearn AI`, le bouton `Authorize` (`HTTPBearer`) et les tags : health, learning profile, recommendations, pedagogical assistant, performance analysis, asynchronous analysis, learning paths.
3. Ouvrir `http://localhost:18080/api/ai/v1/openapi.json` : 20 chemins transformés (`/v1/...`), serveur `/api/ai`, chemins santé conservés.

### 1:15–1:40 — Santé et readiness (25 s)

```powershell
Invoke-RestMethod http://localhost:18080/api/ai/health
# status=ok
Invoke-RestMethod http://localhost:18080/api/ai/health/ready
# status=ready ; checks.database=ok ; checks.rabbitmq=ok
```

Expliquer : `/health` est une vivacité simple ; `/health/ready` vérifie PostgreSQL (`SELECT 1`) et RabbitMQ configuré.

### 1:40–3:20 — Authentification réelle, profil et isolation (1 min 40)

Utiliser un jeton étudiant Keycloak existant dans la variable locale `$env:MS6_ACCESS_TOKEN` (ne jamais l'afficher, le coller dans une capture ou le mettre dans un fichier).

1. Sans jeton : `GET /api/ai/v1/profile/me` → `401`.
2. Avec le jeton étudiant A : `GET /api/ai/v1/profile/me` → `404` si le profil n'existe pas encore.
3. `PUT /api/ai/v1/profile/me` avec :

```json
{"interests":["statistics","python"],"goals":["prepare-exam"],"preferences":["practice"]}
```

   → `200` avec les valeurs enregistrées.
4. `GET /api/ai/v1/profile/me` avec A → `200`.
5. Avec un second jeton étudiant B sur la même route → `404` : le profil est bien indexé par le sujet du JWT (`sub`), pas par un identifiant fourni par le client.
6. `DELETE /api/ai/v1/profile/me` avec A → `204`, puis `GET` → `404` (nettoyage).
7. Expliquer : la validation JWT vérifie signature RS256 via JWKS, émetteur, expiration et `sub`; les routes métier exigent `STUDENT` ou `ADMIN`. L'audience JWT n'est pas vérifiée dans le code actuel (limite à connaître).

### 3:20–4:00 — Surface fonctionnelle et blocages MS1/MS2 (40 s)

- Montrer dans Swagger les routes recommandations, assistant, analyses, tâches asynchrones et parcours.
- Tester avec le jeton A : `GET /api/ai/v1/recommendations/courses` → `502` (`Course catalog is unavailable`) et `POST /api/ai/v1/analysis/tasks/performance` → `502` (`Could not verify course enrollment with MS1`) car MS1 est arrêté.
- Expliquer les dépendances exactes :
  - Recommandations : MS1 cours publiés + inscriptions, puis MS2 `/api/quizzes/insights/me` pour les `review_items`.
  - Assistant : MS1 chapitres/leçons, puis MS2 insights pour `study_guidance`; LLM externe optionnel.
  - Tâches asynchrones `performance`, `failure_risk`, `comprehensive`, `course_progress`, `study_plan` : vérification d'inscription MS1 avant persistance/publication; `course_progress` et `study_plan` exigent aussi MS2.
  - Parcours : catalogue publié MS1 pour la génération/aperçu.
- Dire explicitement qu'aucune réponse métier synthétique n'est inventée en cas d'erreur amont : MS6 renvoie `502`. Les tests avec doubles prouvent le câblage, pas une intégration live MS1/MS2.

### 4:00–4:35 — Tests, image Docker et persistance (35 s)

- Suite finale : `94 passed, 0 failed, 0 skipped in 2.01s` (tests unitaires/TestClient SQLite mémoire). Mentionner honnêtement le point de départ : `11 failed / 83 passed` uniquement parce que les doubles de test n'avaient pas suivi l'ajout des appels MS1/MS2 ; seuls les tests MS6 ont été corrigés, sans affaiblir d'assertions.
- Image reconstruite : `unilearn-ms6-ai:final-validation` (shell `docker build` réussi), readiness DB + RabbitMQ `ok`, migration `0005_async_analysis_tasks`.
- Les tests couvrent notamment : JWT/rôles, isolation, recommandations explicables, assistant avec citations/abstention, contrats MS1/MS2, producteur/consommateur RabbitMQ, retry TTL, DLQ.
- Rappeler que l'E2E asynchrone live n'a pas été rejoué aujourd'hui à cause du blocage MS1 ; le rapport RabbitMQ historique contient des preuves broker réelles mais historiques.

### 4:35–5:00 — Limites et prochaines étapes (25 s)

- Blocages actuels : MS1 et MS2 non démarrés (hors périmètre) ; scénarios officiels inconnus (Blackboard/email non consultés).
- Limites d'architecture à annoncer : pas d'outbox transactionnelle entre commit PostgreSQL et publication RabbitMQ ; pas de flux RabbitMQ MS1 → MS6 ; scores soumis par l'étudiant marqués `student_submitted_unverified`, non vérifiés auprès de MS2 ; risque heuristique non calibré.
- Prochaine étape : autoriser/valider MS1 et MS2, puis rejouer recommandations, assistant et les cinq tâches asynchrones (avec vérification d'inscription et insights quiz) avant de les présenter comme démos live.

## 3. Commandes prêtes pour la démo (PowerShell)

```powershell
$gw = "http://localhost:18080"
$headers = @{ Authorization = "Bearer $env:MS6_ACCESS_TOKEN" }

# Santé / readiness
Invoke-RestMethod "$gw/api/ai/health"
Invoke-RestMethod "$gw/api/ai/health/ready"

# Profil (jeton existant fourni localement, jamais affiché)
Invoke-RestMethod "$gw/api/ai/v1/profile/me" -Headers $headers
$body = @{ interests = @("statistics","python"); goals = @("prepare-exam"); preferences = @("practice") } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "$gw/api/ai/v1/profile/me" -Headers $headers -ContentType "application/json" -Body $body
Invoke-RestMethod -Method Delete -Uri "$gw/api/ai/v1/profile/me" -Headers $headers
```

Pour montrer un `401` ou un `502`, utiliser `curl.exe`/Postman sans imprimer le jeton, ou observer le code HTTP dans Swagger. Ne jamais copier de jeton dans un document, un terminal partagé ou une capture d'écran.

## 4. Prérequis d'environnement et pièges connus

- Le Gateway doit avoir reçu l'instance `MS6-AI` depuis Eureka ; juste après le démarrage, un délai de rafraîchissement (~30–60 s) peut produire des `503 No servers available for service: MS6-AI`.
- L'image `unilearn-ms6-ai:latest` actuellement dans le conteneur `unilearn-ms6-ai-1` est ancienne : elle n'expose pas `/api/v1/docs`. La validation de cette passe a utilisé l'image reconstruite `unilearn-ms6-ai:final-validation` dans un conteneur temporaire enregistré dans Eureka.
- Le port `8080` de la machine peut être occupé par une autre application ; le Gateway de validation a été démarré sur `18080` via `SERVER_PORT=18080`.
- Keycloak local : realm `unilearn`, utilisateurs de démo sans mot de passe dans le dépôt. Pour la validation, des utilisateurs temporaires ont été créés puis supprimés ; le realm est revenu à ses deux utilisateurs d'origine. Pour la démonstration réelle, utiliser un jeton existant fourni localement.

## 5. Scénarios étendus (à valider seulement si MS1/MS2 sont disponibles)

Ces scénarios ne sont **pas** validés live aujourd'hui et ne doivent pas être présentés comme tels :

- Recommandations : `GET /api/ai/v1/recommendations/courses?limit=5` après création du profil ; nécessite MS1 (cours `PUBLISHED` + inscriptions) et MS2 (`insights/me`).
- Assistant : `POST /api/ai/v1/assistant/chat` avec `course_id`, `question`, `history` ; nécessite MS1 (chapitres/leçons) et MS2 pour les conseils de révision.
- Tâches asynchrones : `POST /api/ai/v1/analysis/tasks/performance|failure-risk|comprehensive|course-progress|study-plan` avec des cours réellement inscrits dans MS1; `course-progress` et `study-plan` nécessitent aussi MS2. Attendre `202`, puis interroger l'URL de statut avec le même jeton propriétaire.
- Isolation asynchrone : le même jeton B doit recevoir `404` sur la tâche de A.

Avant toute démonstration étendue, rejouer ces appels dans l'environnement cible et consigner les résultats réels.
