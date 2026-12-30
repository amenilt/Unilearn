# UniLearn — MS5 Duels & Badges (microservice partagé, Node.js)

Microservice commun à toute l'équipe, écrit dans une **technologie différente** des services Spring : **Node.js 18+ / Express**, client Eureka (`eureka-js-client`), WebSocket (`ws`) et RabbitMQ (`amqplib`). Il s'enregistre dans Eureka sous le nom **`MS5-DUELS`** (port 8085).

## Fonctions de communication (partie groupe du homework)

| # | Type | Fonction | Échange | Logique métier |
|---|---|---|---|---|
| S1 | Synchrone | **Lancer un duel** `POST /api/duels` | MS5 → MS2 `GET /api/quizzes/{id}/questions` (via Eureka) | récupère les questions **avec** le corrigé, le garde côté serveur et envoie aux joueurs les questions sans réponse (anti-triche) |
| S2 | Synchrone | **Profil d'un joueur** `GET /api/players/{userId}/profile` | MS5 → MS2 `GET /api/quizzes/results?studentId=` + MS5 → MS1 `GET /api/courses/{id}` | moyenne par cours, niveau (DEBUTANT, CONFIRME, EXPERT), rang, badges, duels, recommandation sur le cours le plus faible ; MS1 indisponible → profil dégradé ; MS2 indisponible → 503 |
| A1 | Asynchrone (consommation) | **Récompenser un quiz** | `quiz.completed` publié par MS2 → file `ms5-duels.quiz-completed` | +2 points de participation, +10 si réussi, +5 si note maximale ; badges Premier quiz, Perfectionniste, Assidu (5 quiz réussis) |
| A2 | Asynchrone (consommation) | **Récompenser l'entraide** | `forum.answer.accepted` publié par MS4 → file `ms5-duels.forum-answer-accepted` | +15 points pour l'auteur de la réponse ; badge Mentor à la 3e ; rien si on accepte sa propre réponse (anti-triche) |
| A3 | Asynchrone (publication, bonus) | **Fin d'un duel** | MS5 publie `duel.finished` | scores et vainqueur, sans le corrigé |

Les consommateurs sont **idempotents** : un événement déjà traité (même `eventId`) est ignoré, puisque RabbitMQ livre « au moins une fois ». Un message illisible ou invalide est rejeté **sans être remis en file**, pour éviter une boucle infinie. Chaque événement traité est aussi relayé en direct aux clients WebSocket (`ws://localhost:8085/ws`).

## Contrat RabbitMQ (identique aux services Spring)

Exchange **`unilearn.events`** (topic, durable), corps JSON.

| Clé | Producteur | Corps |
|---|---|---|
| `quiz.completed` | MS2 | `{eventId, attemptId, quizId, courseId, studentId, score, maxScore, passed, occurredAt}` |
| `forum.answer.accepted` | MS4 | `{eventId, questionId, answerId, answerAuthorId, questionAuthorId, courseId, occurredAt}` |
| `duel.finished` | MS5 | `{eventId, duelId, quizId, challengerId, opponentId, scores, winnerId, occurredAt}` |

## Lancement

```powershell
cd Backend\duels-service
npm install
npm test          # 15 tests (récompenses, profil, traitement des messages)
npm start         # MS5 sur le port 8085, enregistré dans Eureka
```

Variables d'environnement :

| Variable | Défaut | Rôle |
|---|---|---|
| `PORT` | `8085` | port HTTP (2e instance : `8095`) |
| `EUREKA_URLS` | `http://localhost:8761/eureka,http://localhost:8762/eureka` | serveurs Eureka |
| `RABBITMQ_URL` | `amqp://guest:guest@localhost:5672` | broker (MS5 démarre même s'il est arrêté et se reconnecte tout seul) |
| `EUREKA_DISABLED` | – | `true` pour une démo sans Eureka |
| `MS2_URL`, `MS1_URL` | – | adresse forcée de MS2 / MS1 (démo sans Eureka) |

### Démo complète sans les services des coéquipiers

1. RabbitMQ, PostgreSQL et Keycloak : `docker compose up -d` dans `Backend`.
2. MS2 avec son profil démo : `-Dspring.profiles.active=h2,demo` (port 8082).
3. MS5 pointé sur MS2 et sur l'imitation de MS1 fournie par MS2 :

```powershell
$env:EUREKA_DISABLED="true"; $env:MS2_URL="http://localhost:8082"; $env:MS1_URL="http://localhost:8082/demo-stubs/ms1"; npm start
```

MS2 exige maintenant un jeton Keycloak : MS5 **relaie** l'en-tête `Authorization` qu'il reçoit (vers MS2 et MS1).
Ajouter donc `Authorization: Bearer <jeton de etu-001>` aux appels S1 et S2 (jeton obtenu avec `requests.http` ou `Backend/keycloak/get-token.ps1`). Sans jeton : 401.

| Test | Action | Attendu |
|---|---|---|
| S1 | `POST http://localhost:8085/api/duels` `{"challengerId":"etu-001","opponentId":"etu-002","quizId":2}` | 201, questions **sans** `correct` |
| S2 | `GET http://localhost:8085/api/players/etu-001/profile` | profil avec la moyenne par cours, les titres des cours (MS1) et `sources` |
| A1 | passer un quiz dans MS2 (`POST /api/quizzes/1/submit`) **ou** `npm run publish:quiz` | dans la console MS5 : `quiz.completed recu`, puis points et badges dans `GET /api/badges/etu-001` |
| A2 | `npm run publish:forum` (à la place de MS4) | +15 points ; badge Mentor au 3e envoi |
| A3 | terminer un duel (`accept` puis `answer` des deux joueurs, avec un jeton) | `duel.finished publie avec le jeton de etu-001` dans la console |
| A4 | passer un quiz dans MS2 **avec un jeton** | console MS5 : `quiz.completed recu (jeton de etu-001)` : le jeton a voyagé dans le message |

## Ce que les autres services doivent fournir

- **MS2 (Ameni)** : `GET /api/quizzes/{id}/questions` (corrigé, bloqué par la gateway) et `GET /api/quizzes/results?studentId=`. Publie `quiz.completed`. ✅
- **MS4 (Akrem)** : publier `forum.answer.accepted` sur `unilearn.events` quand une réponse est acceptée (`PATCH /api/answers/{id}/accept`).
- **MS1 (Ayoub)** : `GET /api/courses/{id}` (jeton Keycloak relayé par MS5 via l'en-tête `Authorization`).
