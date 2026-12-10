# MS3 Reclamations - fonctionnalites synchrones et asynchrones

**Mohamed Rhouma - 4SSA16** · Synchrone : OpenFeign + Eureka · Asynchrone : RabbitMQ (exchange topic `unilearn.events`)

## Services utilises

| Service | Proprietaire | Nom Eureka | Port | Stockage |
|---|---|---|---|---|
| MS3 Reclamations | Mohamed | MS3-RECLAMATIONS | 8083 | H2 |
| MS2 Quiz (quiz-service, branche MS2-quiz) | Ameni | QUIZ-SERVICE | 8086 | PostgreSQL / H2 |
| MS4 Forum (ms4-forum, branche MS4-forum) | Akrem | MS4-FORUM | 8084 | MongoDB |
| MS1 Cours (version de test sans Keycloak) | - | MS1-COURS | 8081 | memoire |
| Annuaire etudiants (version de test) | - | MS-ETUDIANTS | 8082 | memoire |
| MS5 Duels (partage, Node.js) | equipe | MS5-DUELS | 8085 | memoire |
| RabbitMQ | docker compose | - | 5672 / 15672 | - |

## MS3 - 2 synchrones avec UN microservice

| # | Endpoint | Appel | Logique metier |
|---|---|---|---|
| S1 | `POST /api/claims/quiz-contest` | MS3 -> **MS2** | Contester une note : MS3 recupere la tentative et la note **officielles** dans MS2. 404 si quiz ou tentative inexistants ; 409 si delai de 7 jours depasse, note deja maximale ou tentative deja contestee ; priorite HIGH si note < 50 %. |
| S2 | `POST /api/claims/forum-report` | MS3 -> **MS4** | Signaler une question/reponse du forum : MS3 verifie le message et recupere son auteur. 409 si on signale son propre message ou deux fois le meme ; priorite NORMAL -> HIGH (2e signalement) -> URGENT (3e) ; harcelement toujours HIGH. |

## MS3 - 2 synchrones avec AU MOINS DEUX microservices

| # | Endpoint | Appels | Logique metier |
|---|---|---|---|
| S3 | `POST /api/claims` | MS-ETUDIANTS + **MS1** + **MS4** | Reclamation sur un cours : etudiant existe (404), cours existe (404) et ouvert (409), pas de doublon (409), date pas future (400) ; **affectation automatique** a l'enseignant du cours (MS1) ; **suggestion** d'une question deja resolue au forum sur le meme sujet (MS4, optionnel : si MS4 tombe, la reclamation est quand meme deposee). |
| S4 | `GET /api/claims/dossier?studentId&courseId` | **MS1** + **MS2** + **MS4** | Dossier pour l'enseignant : notes de quiz du cours, activite au forum, reclamations et **alertes** calculees (moyenne < 50 %, risque de decrochage, reclamations deja rejetees). Section `disponible:false` si un service est en panne. |

## MS3 - 3 asynchrones (RabbitMQ)

| # | Sens | Cle | Logique metier |
|---|---|---|---|
| A1 | MS3 -> MS5 | `claim.status.changed` | Publie apres commit (`@TransactionalEventListener`) a chaque changement de statut. MS5 notifie l'etudiant, donne le badge « Voix entendue » si RESOLVED, et **annule le duel** si un litige est confirme. |
| A2 | MS3 -> MS5 | `claim.escalated` | `@Scheduled` toutes les 30 s : une reclamation OPEN depuis plus de 2 min (demo ; 48 h en production, moitie si HIGH) passe URGENT, recoit un commentaire systeme et MS5 previent l'etudiant et le responsable. |
| A3 | MS5 -> MS3 | `duel.disputed` | `@RabbitListener` : creation automatique d'une reclamation DUEL_DISPUTE ; messages en double ignores, le gagnant ne peut pas contester, CHEATING -> HIGH, plaignant abusif (2 litiges rejetes) -> LOW. |

## Partie groupe - MS5 (Node.js) <-> services Spring (`ms5-duels/src/integration.js`)

| # | Type | Endpoint / evenement | Logique metier |
|---|---|---|---|
| G1 | Synchrone MS5 -> **MS3** | `POST /api/duels` | Avant de creer un duel, MS5 lit le fair-play des 2 joueurs dans MS3 (`/api/claims/fair-play/{id}`) : 403 si un joueur a 2 litiges confirmes. |
| G2 | Synchrone MS5 -> **MS2** | `POST /api/duels/{id}/resolve-from-quiz` | Le vainqueur est designe avec les notes **officielles** de MS2 (409 si un joueur n'a pas encore passe le quiz). |
| G3 | Asynchrone MS5 -> MS3 | `POST /api/duels/{id}/dispute` -> `duel.disputed` | Contestation d'un duel termine (perdant uniquement, delai 24 h) : 202 Accepted, traitement par MS3. |
| G4 | Asynchrone MS3 -> MS5 | consomme `claim.#` | Notifications, badges, annulation du duel et retrait des points si litige confirme, badge Fair-play si litige rejete. |

## Lancer et tester

```
docker compose up -d          # RabbitMQ (console http://localhost:15672 guest/guest), PostgreSQL, MongoDB
start-demo-async.cmd          # Eureka, MS1, MS-ETUDIANTS, MS2, MS4, MS3, MS5
powershell -ExecutionPolicy Bypass -File docs\sync-async\tests-sync-async.ps1
```

Resultats reels : `resultats-tests.txt` (tous les codes attendus obtenus : 201, 409, 404, 202, duel annule apres litige confirme, notifications et badges dans MS5).
