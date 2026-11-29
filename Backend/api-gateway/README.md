# UniLearn API Gateway

La Gateway est le point d'entrée HTTP des microservices. Elle utilise Eureka pour découvrir les services, Spring Cloud LoadBalancer pour sélectionner les instances et Resilience4j pour protéger la route Quiz. Les services réellement présents dans le dépôt sont Cours et Quiz ; le point de diagnostic Cours permet de vérifier son routage en attendant ses API métier.

## Prérequis

- JDK 25
- Maven 3.9+
- Le serveur Eureka démarré sur `http://localhost:8761`

Les deux pairs Eureka sont configurés par défaut dans la Gateway (`eureka1:8761` et `eureka2:8762`). Pour un lancement local, ajoutez `127.0.0.1 eureka1 eureka2` au fichier Windows `C:\Windows\System32\drivers\etc\hosts`.

## Lancement dans IntelliJ IDEA

1. Ouvrir `Backend/api-gateway/pom.xml` comme projet Maven et sélectionner un JDK 25 dans **Project Structure**.
2. Ouvrir `src/main/java/com/unilearn/gateway/ApiGatewayApplication.java`.
3. Cliquer sur **Run** à côté de `main`.
4. Si le port 8080 est déjà utilisé, définir `SERVER_PORT=8085` dans **Run > Edit Configurations > Modify options > Environment variables**. L'URL devient alors `http://localhost:8085`. Sinon, le port par défaut prévu est `8080`.

### Démarrer plusieurs instances dans IntelliJ IDEA

- **Cours, stratégie par priorité** : démarrer deux configurations de `CoursServiceApplication`, l'une sur le port `8081` avec `EUREKA_INSTANCE_PRIORITY=1`, l'autre sur `8083` avec `SERVER_PORT=8083;EUREKA_INSTANCE_PRIORITY=2`. La Gateway choisit le plus petit numéro de priorité, puis le port le plus bas en cas d'égalité. Arrêter l'instance prioritaire pour démontrer le basculement.
- **Quiz, stratégie Random** : démarrer deux configurations de `QuizServiceApplication` avec le profil actif `h2`, l'une sur `8082`, l'autre avec `SERVER_PORT=8092`. La Gateway choisit aléatoirement entre les instances disponibles.

Pour une application Spring Boot démarrée dans IntelliJ, régler les variables indiquées dans **Run > Edit Configurations > Modify options > Environment variables**. Ajouter `SERVER_PORT=...` uniquement si un port non standard est nécessaire. Le service Cours utilise une base H2 mémoire pour cette démonstration ; une base réelle peut être configurée avec `COURS_DB_URL`, `COURS_DB_USERNAME` et `COURS_DB_PASSWORD`.

## Routes

| Route Gateway | Service découvert par Eureka |
|---|---|
| `/api/courses` et `/api/courses/**` | `COURS-SERVICE` |
| `/api/quizzes` et `/api/quizzes/**` | `QUIZ-SERVICE` |
| `/aggregate/cours-service/v3/api-docs` | OpenAPI de Cours |
| `/aggregate/quiz-service/v3/api-docs` | OpenAPI de Quiz |

La route Quiz possède un circuit breaker et renvoie une réponse `503 Service Unavailable` via `/fallback/quiz` si le service est indisponible. Après trois échecs consécutifs, le circuit s'ouvre. Quiz utilise l'algorithme aléatoire ; Cours utilise une sélection déterministe par priorité (plus petit nombre prioritaire).

## Vérification

- Dashboard Eureka : `http://localhost:8761`
- Santé de la Gateway : `http://localhost:8080/actuator/health` (ou le port choisi)
- Swagger centralisé : `http://localhost:8080/swagger-ui.html` (ou le port choisi)
- Appeler uniquement via le port de Gateway : `GET /api/courses/instance-info` et `GET /api/quizzes`.
- La page Swagger centralisée doit lister les API OpenAPI de Cours et Quiz.

### Tests Postman et captures demandées

Importer [`postman/UniLearn-Gateway.postman_collection.json`](postman/UniLearn-Gateway.postman_collection.json) dans Postman. La variable `baseUrl` vaut `http://localhost:8085` (la remplacer si la Gateway utilise un autre port). Toutes les requêtes de la collection passent par ce port Gateway, pas par les ports des microservices.

1. Lancer le dossier **Routage via Gateway** ; les tests vérifient l'enregistrement de la Gateway dans Eureka, l'endpoint de chaque service, les deux documents OpenAPI et Swagger. Si besoin, régler `gatewayPort` sur le port effectivement affiché dans Eureka.
2. Pour **Algorithme Random - Quiz**, lancer le dossier seul dans le Collection Runner avec 20 itérations et deux instances Quiz enregistrées (ports 8082 et 8092). Le test final exige que les deux instances aient répondu au moins une fois.
3. Pour **Algorithme par priorité - Cours**, lancer deux instances Cours (8081 priorité 1, 8083 priorité 2). La réponse doit d'abord indiquer 8081. Arrêter 8081, attendre son retrait d'Eureka, puis relancer la requête : elle doit indiquer 8083. Adapter `preferredCoursPort` lors de la seconde vérification.
4. Pour **Circuit breaker Quiz**, arrêter les deux instances Quiz dans IntelliJ, attendre leur désenregistrement d'Eureka, puis lancer le dossier du même nom dans le Collection Runner. Les appels doivent renvoyer `503` et le JSON du fallback.
5. Capturer les dashboards Eureka montrant les ports des services, le résultat vert Postman pour les endpoints Cours et Quiz, puis Swagger UI affichant les deux services. Déposer les captures dans `docs/img/` ; elles ne sont pas générées par le dépôt.

Le service MS1 Cours ne contient pas encore d'API métier : `/api/courses/instance-info` est un endpoint de démonstration pour valider l'enregistrement, le routage et la sélection d'instance. Les services MS3 et suivants ne sont pas présents dans le dépôt et ne peuvent pas encore être ajoutés au portail agrégé.

Pour observer la répartition aléatoire, démarrer au moins deux instances de Quiz sur des ports différents et vérifier leurs réponses via `/api/quizzes/instance-info`.
