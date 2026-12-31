# MS2 Quiz

MS2 gère les quiz, les questions/options, les tentatives et la correction automatique. Les références de cours sont des identifiants opaques ; MS2 n’accède jamais à la base de MS1.

## Lancement local

Prérequis : Java 17, Eureka sur `8761`, Keycloak sur `8180`, MS1 sur `8081` et PostgreSQL MS2 sur le port hôte `5434`.

Depuis la racine du dépôt :

```powershell
docker compose up -d postgres-ms2
mvn -f backend/pom.xml -pl services/ms2-quiz -am spring-boot:run
```

Le service s’enregistre dans Eureka sous `MS2-QUIZZES`, écoute sur `8082`, utilise la base `unilearn_ms2` et applique ses migrations Flyway au démarrage. Les paramètres de base, Eureka et Keycloak sont configurables par variables `MS2_*` et `EUREKA_SERVER_URL`.

## API principale

- `POST /api/quizzes` — un enseignant crée un quiz brouillon ; MS2 vérifie le cours auprès de MS1 avec le bearer reçu.
- `GET /api/quizzes?courseId=101` — liste les quiz du cours après vérification de celui-ci dans MS1. Un étudiant ne voit que les quiz publiés.
- `GET /api/quizzes/{id}` — détail du quiz sans exposer les bonnes réponses.
- `PATCH /api/quizzes/{id}/publish` — l’auteur ou un administrateur publie le quiz.
- `POST /api/quizzes/{id}/submit` — un étudiant inscrit répond à toutes les questions ; MS2 vérifie son inscription dans MS1 et calcule le score.
- `GET /api/quizzes/{id}/results` — résultats des tentatives, réservés à l’auteur ou à un administrateur.
- `GET /api/quizzes/insights/me?courseId=101` — agrégats propres à l’étudiant authentifié : moyenne, dernier score, meilleur score et thèmes à revoir. MS6 consomme cet endpoint.

Création d’un quiz :

```json
{
  "courseId": 101,
  "title": "Probability fundamentals",
  "description": "Check the main probability concepts.",
  "questions": [
    {
      "prompt": "What is the probability of an impossible event?",
      "topic": "probability",
      "points": 2,
      "options": [
        { "text": "0", "correct": true },
        { "text": "0.5", "correct": false },
        { "text": "1", "correct": false }
      ]
    }
  ]
}
```

Une question doit avoir au moins deux options et exactement une bonne réponse. La correction et les tentatives sont persistées dans PostgreSQL avec une migration versionnée.
