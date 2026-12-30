# MS1 Cours (Ayoub)

Catalogue de cours : catégories, matières, cours, chapitres, leçons et inscriptions.
Spring Boot 3.5, MySQL + Flyway, Keycloak (JWT), Eureka (`ms1-cours`), port **8081**.
Le service fonctionne seul ; son intégration avec les autres microservices viendra ensuite.

## Lancer

**Application** (MySQL de XAMPP démarré) : `mvn spring-boot:run "-Dspring-boot.run.profiles=local"`,
puis http://localhost:8081/swagger-ui.html. Les endpoints `/api/**` demandent un jeton Keycloak.

**Tests** : `mvn clean verify` (H2 en mémoire ; le test MySQL est ignoré si Docker n'est pas lancé).

**Avec Eureka** (serveur Eureka démarré sur le port 8761) : `mvn spring-boot:run`, sans le profil `local`.
Deuxième instance : `mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8091"`.

## Observabilité (Actuator)

| URL | Accès | Contenu |
| --- | --- | --- |
| `/actuator/health` | public | état global, base `db`, indicateur `catalog` ; 503 si MySQL est arrêté |
| `/actuator/info` | public | nom, version, description, équipe |
| `/actuator/metrics`, `/actuator/prometheus` | public | mémoire, threads, requêtes HTTP |
| `/actuator/loggers` | ADMIN | lire et changer le niveau des logs sans redémarrer |

L'état de santé est transmis à Eureka : si MySQL s'arrête, MS1 passe `DOWN` dans le dashboard.

## API

| Méthode | URL | Rôle |
| --- | --- | --- |
| GET | `/api/courses/hello` | public : port de l'instance qui répond |
| GET | `/api/courses?categoryId=&subjectId=&status=` , `/api/courses/{id}` | connecté |
| POST, PUT, DELETE | `/api/courses`, `/api/courses/{id}` | TEACHER (propriétaire), ADMIN |
| GET / POST | `/api/courses/{id}/chapters` | connecté / TEACHER, ADMIN |
| POST | `/api/chapters/{id}/lessons` | TEACHER, ADMIN |
| POST / DELETE | `/api/courses/{id}/enrollments` / `.../enrollments/me` | STUDENT |
| GET | `/api/enrollments/me` | STUDENT |
| GET | `/api/courses/{id}/enrollments` | TEACHER (propriétaire), ADMIN |
| GET ; POST, PUT, DELETE | `/api/categories`, `/api/subjects` | connecté ; TEACHER, ADMIN |

Un étudiant voit les cours publiés, un enseignant voit ses propres cours, un admin voit tout.
Erreurs au format Problem Details : 400, 403, 404, 409. Sans jeton : 401.

## Contrat prévu avec les autres services

- MS3 lit `id`, `title`, `teacherId` et `available` dans `GET /api/courses/{id}`.
  `available` vaut `true` seulement si le cours est `PUBLISHED`.
- L'identifiant d'un utilisateur est son nom Keycloak (`preferred_username` : `etu-001`, `ens-010`).
- Un cours archivé renvoie **404** à un étudiant : MS3 répond donc 404, et non 409 « cours fermé ».
- MS1 est toujours sécurisé : un appel Feign doit transmettre le jeton de l'utilisateur.

## Variables d'environnement

`SERVER_PORT`, `MS1_DB_HOST`, `MS1_DB_PORT`, `MS1_DB_NAME`, `MS1_DB_USER`, `MS1_DB_PASSWORD`,
`EUREKA_SERVER_URL`,
`MS1_DEMO_DATA` (`true` : crée les cours 1, 2 et 3 si la base est vide).
