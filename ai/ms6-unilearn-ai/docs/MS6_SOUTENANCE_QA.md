# Soutenance MS6 — Questions et réponses de préparation

**Statut :** préparation technique fondée sur le code local et la validation exécutée le 31 décembre 2026. Les questions et scénarios officiels du professeur restent à intégrer après accès à Blackboard et à l'email original. **Preuve détaillée :** `docs/MS6_FINAL_VALIDATION_REPORT.md`.

## Architecture

**Pourquoi MS6 est-il séparé ?**  
MS6 possède son API FastAPI, sa configuration, sa base PostgreSQL dédiée et ses tâches asynchrones RabbitMQ. Il appelle les contrats REST de MS1 (catalogue, inscriptions, chapitres/leçons) et de MS2 (`GET /api/quizzes/insights/me`) ; il ne lit jamais leurs bases. Cette séparation permet de faire évoluer le moteur pédagogique sans coupler son schéma ou son déploiement à MS1/MS2.

**Pourquoi FastAPI ?**  
Le service est en Python et expose automatiquement OpenAPI/Swagger. Pydantic valide les requêtes et réponses ; FastAPI fournit les dépendances d'authentification et de session. L'OpenAPI inclut les erreurs documentées et le schéma `HTTPBearer`.

**Pourquoi PostgreSQL ?**  
Les profils, parcours/étapes, historique d'analyses et tâches asynchrones nécessitent une persistance durable avec isolation par sujet. SQLAlchemy fournit les modèles et sessions, Alembic versionne le schéma (`0001` à `0005`). Les tests unitaires utilisent SQLite mémoire ; en live, la base PostgreSQL MS6 est à la version Alembic `0005_async_analysis_tasks` (vérifié en lecture seule, 6 tables publiques).

## API et Gateway

**Comment l'API est-elle validée ?**  
Les modèles Pydantic bornent tailles, plages numériques, dates, types et champs obligatoires. Les réponses sont typées et les erreurs documentées couvrent `401`, `403`, `404`, `422`, `502` et `503`. Les tests automatisés finaux passent tous : `94 passed, 0 failed, 0 skipped in 2.01s`.

**Comment Swagger est-il disponible via le Gateway ?**  
Le Gateway existant route `/api/ai/v1/**` vers MS6 et réécrit vers `/api/v1/**`; `/api/ai/health` et `/api/ai/health/ready` sont routés vers `/health` et `/health/ready`. MS6 expose `/api/v1/docs` et un schéma dédié `/api/v1/openapi.json` dont les chemins sont transformés sous `/v1/...` et le serveur est `/api/ai`. **Validé live** via Gateway (`http://localhost:18080` dans cette session) : `/api/ai/v1/docs` → `200` (Swagger UI, URL OpenAPI relative), `/api/ai/v1/openapi.json` → `200` (OpenAPI 3.1.0, 20 chemins, `HTTPBearer`, aucun chemin `/api/...`). Le port `18080` a été utilisé car `8080` était occupé par une autre application. L'image reconstruite expose aussi `/docs` et `/api/v1/docs` en direct ; l'ancien conteneur `unilearn-ms6-ai-1` sur `8086` n'a pas la route `/api/v1/docs` (404).

**Quels sont les codes HTTP importants ?**  
`202` et URL de statut pour une soumission asynchrone acceptée ; `422` pour validation incorrecte ; `401` sans jeton/invalide ; `403` pour rôle insuffisant, mode démo en écriture ou cours non inscrit ; `404` pour ressource absente ou appartenant à un autre étudiant ; `502` si MS1 ou MS2 est indisponible ou la vérification d'inscription échoue ; `503` si RabbitMQ n'est pas disponible à la soumission.

**Pourquoi les recommandations et tâches asynchrones renvoient-elles 502 en live ?**  
Parce que MS1 (et MS2 pour les insights) n'est pas démarré dans l'environnement actuel, hors périmètre. Vérifié live via Gateway : `GET /api/ai/v1/recommendations/courses` → `502` et `POST /api/ai/v1/analysis/tasks/performance` → `502`. Le code ne fabrique pas de réponse métier synthétique hors mode démo ; il renvoie une erreur amont explicite. Pour les tâches asynchrones, `_verify_enrollments` interroge MS1 `/api/enrollments/me` avant de persister et publier la tâche.

**MS2 est-il utilisé par MS6 ?**  
Oui, depuis l'intégration Quiz : recommandations et assistant appellent `GET /api/quizzes/insights/me` en transmettant le bearer (et `courseId` pour l'assistant). Les recommandations ajoutent `review_items` pour les cours suivis à réviser ; l'assistant ajoute `study_guidance` selon la moyenne officielle et les sujets faibles. Les tâches `course_progress` et `study_plan` dépendent aussi de MS2. L'appel MS2 est validé par les tests avec doubles (bearer, query, mapping, `study_guidance`) mais pas en live aujourd'hui car MS1 échoue avant et MS2 n'est pas démarré.

## Tests et qualité

**Pourquoi la suite était-elle en échec avant correction ?**  
Le run de référence sur le checkout actuel donnait `11 failed, 83 passed in 42.41s`. Les échecs venaient de doubles de test non mis à jour après l'ajout de dépendances dans le code : trois tests async n'overrideaient pas le catalogue MS1 de vérification d'inscription (d'où `502` au lieu de `202`/`503`) ; trois tests de recommandations et trois tests d'assistant n'overrideaient pas le client MS2 insights (`502`) ; un test de contrat recommandations avec `fake_urlopen` n'acceptait que deux URLs et cassait sur `/api/quizzes/insights/me` ; un test de contrat assistant renvoyait le payload MS1 à l'appel MS2. Les corrections ont porté uniquement sur trois fichiers de test, avec des fakes qui vérifient le bearer/la query et des assertions renforcées (troisième requête MS2, `study_guidance` exact). Aucune assertion n'a été supprimée ou affaiblie, aucun code de production n'a été modifié dans cette passe.

**Quel est le résultat final ?**  
`94 passed, 0 failed, 0 skipped in 2.01s` (pytest, Python 3.12.6, `MS6_EUREKA_SERVER_URL=''`, `MS6_RABBITMQ_HOST=''`, `MS6_DEMO_MODE='false'`). Les tests utilisent SQLite mémoire, `TestClient` et des doubles : ils prouvent le comportement unitaire/API MS6, pas une intégration live complète MS1/MS2.

**Quels comportements sont couverts par les tests ?**  
Profils et isolation, recommandations explicables, assistant extractif avec citations et abstention, assistant LLM groundé, contrats HTTP MS1/MS2, découverte Eureka, JWT/rôles, health/readiness, analyses et historique, tâches asynchrones (persistance, publication, échec de publication, ownership, retry, DLQ, message de tâche invalide), OpenAPI direct et schéma Gateway.

## Docker et runtime

**L'image Docker a-t-elle été reconstruite ?**  
Oui, en toute sécurité dans un tag séparé : `docker build -t unilearn-ms6-ai:final-validation .` a réussi (exit 0, image `sha256:b56626c5...`, ~233 Mo). Le conteneur temporaire `ms6-final-validation` a été lancé sur `127.0.0.1:18086`, connecté au réseau `unilearn_default`, avec PostgreSQL/RabbitMQ/Keycloak existants, et enregistré dans Eureka comme `MS6-AI/127.0.0.1:ms6-ai:18086`. Sur ce conteneur : readiness `200 {"status":"ready","checks":{"database":"ok","rabbitmq":"ok"}}`, Swagger direct `200`, profil sans jeton `401`. Le conteneur temporaire et les processus Java de validation ont ensuite été arrêtés/supprimés ; le conteneur principal `unilearn-ms6-ai-1` (ancienne image `latest`) est resté intact et healthy.

**Pourquoi ne pas avoir remplacé le conteneur principal ?**  
La mission demandait de préserver les autres services et de valider sans risque. Reconstruire une image dans un tag séparé et tester un conteneur temporaire permet de prouver le code actuel sans arrêter/remplacer le runtime existant. Pour la démonstration finale, il faudra décider explicitement de recréer MS6 avec la nouvelle image ; sinon `8086` continuera de servir l'ancienne image sans `/api/v1/docs`.

## RabbitMQ et asynchronisme

**Quelles tâches asynchrones existent ?**  
Cinq types : `performance`, `failure_risk`, `comprehensive`, `course_progress` et `study_plan`. Les trois premières valident l'inscription MS1 puis exécutent les analyses existantes ; `course_progress` et `study_plan` utilisent en plus les insights MS2. Les routes sont `/api/v1/analysis/tasks/...`.

**Que fait le producteur ?**  
Après validation et vérification d'inscription, l'API enregistre une tâche PostgreSQL (`queued`) puis publie un message JSON versionné (id, sujet, type) avec persistance et publisher confirm. La réponse est `202` avec `task_id`, `status=queued` et `Location`/`status_url`. En cas d'échec RabbitMQ, la tâche est marquée en échec de publication et l'API renvoie `503`. Attention : le commit de la ligne précède la publication ; il n'y a pas d'outbox transactionnelle, donc une panne entre les deux peut laisser une tâche sans message.

**Que fait le consommateur ?**  
Il valide le message, charge la tâche par identifiant/sujet, exécute le traitement et enregistre le résultat. Succès → ACK ; échec transitoire → rejet vers la file de retry avec TTL ; message invalide ou tentatives épuisées → routage DLQ confirmé puis ACK du message original. Les tâches terminales ignorent les doublons. Le retry par défaut est de 1000 ms avec 3 tentatives ; les échecs sont suivis via `x-death`.

**Peut-on montrer le flux async complet en live aujourd'hui ?**  
Non, pas via l'API actuelle : la vérification d'inscription MS1 renvoie `502` avant toute persistance/publication, car MS1 est arrêté (hors périmètre). La readiness RabbitMQ est `ok` et la topologie est couverte par les tests + un rapport historique avec broker réel, mais l'E2E API → RabbitMQ → PostgreSQL n'a pas été rejoué dans cette passe. Ne pas déclarer ce flux validé live aujourd'hui.

**MS1 envoie-t-il des événements RabbitMQ à MS6 ?**  
Non, aucun code de ce type n'a été trouvé. Les appels MS6 → MS1 sont synchrones REST ; RabbitMQ sert uniquement les tâches internes MS6. Ne pas annoncer un flux MS1 → MS6 sans contrat officiel et implémentation.

## Sécurité

**Comment un jeton est-il vérifié ?**  
MS6 récupère la clé publique via JWKS, accepte RS256, vérifie l'émetteur, l'expiration et le sujet (`sub`), puis extrait les rôles realm ; les routes métier exigent `STUDENT` ou `ADMIN`. En live, un jeton Keycloak réel temporaire avec `sub`, rôle `STUDENT` et émetteur `http://localhost:8180/realms/unilearn` a permis `PUT/GET` profil `200`; sans jeton, `401` avec `WWW-Authenticate: Bearer`. Les utilisateurs temporaires de validation ont été supprimés (realm revenu aux deux utilisateurs d'origine).

**Comment l'isolation est-elle garantie ?**  
Les lectures/écritures sont indexées par `sub` du jeton. En live, un second étudiant B avec un vrai jeton Keycloak a reçu `404` sur le profil de A. Pour les tâches asynchrones, le repository filtre par sujet et les tests simulent un second étudiant (`404`), mais l'isolation async live à deux jetons n'a pas pu être rejouée à cause du blocage MS1.

**Quelle limite JWT faut-il expliquer ?**  
Le décodage désactive la vérification d'audience (`verify_aud=False`). Il faut confirmer avec l'enseignant ou le déploiement si l'émetteur, la signature et les rôles suffisent, ou définir une audience. Autre limite : le realm de développement et les comptes de démo sont réservés au développement local.

## Valeur pédagogique et limites

**En quoi MS6 apporte-t-il plus qu'un CRUD ?**  
Il relie profil pédagogique, catalogue/contenu et résultats de quiz à des recommandations explicables ; l'assistant répond avec citations de leçons et s'abstient sans passage pertinent ; les analyses fournissent synthèses et indicateurs de risque explicables ; les parcours suivent la progression ; les traitements longs passent par RabbitMQ. Les recommandations et conseils de l'assistant intègrent aussi les agrégats officiels MS2 (cours à réviser, sujets faibles).

**L'assistant invente-t-il ses sources ?**  
Le service récupère les leçons via MS1, cherche les passages pertinents et retourne des citations. Le LLM externe est optionnel ; s'il est absent ou échoue, l'assistant renvoie l'extrait extractif ; s'il n'y a aucun passage pertinent, il s'abstient. En test, les citations et l'abstention sont vérifiées. En live, l'assistant est bloqué par l'absence de MS1/MS2.

**Le risque est-il une probabilité de réussite ?**  
Non. C'est un indicateur heuristique configurable (seuils `MS6_RISK_*`) à partir de scores, complétion et évaluations manquées, présenté comme aide à l'accompagnement, pas comme décision académique ni probabilité calibrée.

**Les scores sont-ils validés auprès de MS2 ?**  
Non. Les analyses soumises par l'étudiant sont persistées avec la provenance `student_submitted_unverified` et ne sont pas vérifiées auprès de MS2. Les insights MS2 utilisés pour recommandations/assistant sont, eux, des agrégats officiels récupérés via API.

## DevOps et preuves

**Comment le schéma est-il créé ?**  
Alembic définit `0001` à `0005` ; le conteneur applique `alembic upgrade head` au démarrage. La base MS6 live est en `0005_async_analysis_tasks` (6 tables). Aucun reset, rollback ou migration destructive n'a été exécuté.

**Quelle est la dernière preuve automatisée ?**  
Le 31 décembre 2026 : baseline `11 failed, 83 passed` due aux doubles obsolètes, puis après corrections de tests uniquement, `94 passed, 0 failed, 0 skipped in 2.01s`. Les tests seuls ne prouvent pas l'intégration inter-services.

**Quelles preuves live ont été obtenues ?**  
Via Gateway existant (port 18080) et image `final-validation` : health/readiness `200` (DB + RabbitMQ `ok`), Swagger/OpenAPI `200` (20 chemins), auth Keycloak réelle (`401` sans jeton, profil `PUT/GET` `200`, `DELETE` `204`), isolation second étudiant `404`, et `502` explicites pour recommandations et soumission async quand MS1 manque. Détail complet dans `docs/MS6_FINAL_VALIDATION_REPORT.md`.

**Quelles preuves manquent encore ?**  
Scénarios officiels du professeur (Blackboard/email), intégration live MS1 et MS2, soumission async live API → RabbitMQ → PostgreSQL, ownership async à deux jetons réels, décision de redéployer l'image reconstruite sur le conteneur principal, et validation de l'audience JWT si exigée.
