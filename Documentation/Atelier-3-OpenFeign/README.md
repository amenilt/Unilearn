# Atelier 3 - Communication synchrone avec Eureka et OpenFeign (UniLearn)

**Etudiant :** Mohamed Rhouma - 4SSA16 - MS3 Reclamations

## 1. Adaptation de l'enonce a UniLearn

| Atelier (enonce)            | UniLearn (ce projet)                     | Port | Nom Eureka         |
|-----------------------------|------------------------------------------|------|--------------------|
| Eureka Server               | eureka-server (2 pairs)                  | 8761 / 8762 | EUREKA      |
| candidat (fournisseur)      | **ms-etudiants** : un etudiant par id    | 8082 | MS-ETUDIANTS       |
| job (fournisseur)           | **ms1-cours** : un cours par id + `available` | 8081 (+8091) | MS1-COURS |
| candidature (consommateur)  | **ms3-reclamations** : appelle les 2 avec OpenFeign | 8083 (+8093) | MS3-RECLAMATIONS |
| Application (entite)        | `Claim` (reclamation)                    | | |
| motivation                  | `subject` + `description`                | | |
| applicationDate             | `incidentDate` (date du probleme)        | | |

> `ms1-cours` est une version simplifiee du MS1 d'Ayoub, et `ms-etudiants` joue le role de
> l'annuaire des etudiants (Keycloak dans la conception). Ils servent de fournisseurs pour MS3.

## 2. Ce qui a ete fait dans MS3

| Element | Fichier |
|---|---|
| Dependance `spring-cloud-starter-openfeign` | `ms3-reclamations/pom.xml` |
| `@EnableFeignClients` | `ReclamationApplication.java` |
| Client Feign vers les etudiants : `@FeignClient(name = "MS-ETUDIANTS")` | `client/StudentClient.java` |
| Client Feign vers les cours : `@FeignClient(name = "MS1-COURS")` (remplace l'ancien RestTemplate) | `client/CourseClient.java` |
| DTO distants (memes cles que le JSON, adresse imbriquee) | `dto/remote/StudentDto.java`, `dto/remote/CourseDto.java` |
| Entite sans `@ManyToOne` + contrainte d'unicite `(student_id, course_id)` | `entity/Claim.java` |
| Regles metier 1 a 5 | `service/ClaimService.java` (methode `create`) |
| Erreurs distantes 404 / 502 / 503 | `exception/GlobalExceptionHandler.java` |
| Logs Feign + delais courts | `application.properties` |

Aucune URL ni aucun port n'est ecrit en dur : Feign construit `http://MS1-COURS/api/courses/1`,
puis Spring Cloud LoadBalancer remplace `MS1-COURS` par l'adresse d'une instance lue dans le cache Eureka.

## 3. Regles metier (POST /api/claims)

| Regle | Verification | Code si violee |
|---|---|---|
| 1 | L'etudiant existe (Feign -> MS-ETUDIANTS) | 404 |
| 2 | Le cours existe (Feign -> MS1-COURS) | 404 |
| 3 | Le cours est disponible (`available = true`) | 409 |
| 4 | Une seule reclamation par etudiant et par cours | 409 |
| 5 | `incidentDate` n'est pas dans le futur | 400 |

## 4. API exposee par MS3

| Methode | URL | Description |
|---|---|---|
| GET | `/api/claims?status=&studentId=&courseId=` | Liste (filtres optionnels) |
| GET | `/api/claims/{id}` | Reclamation **enrichie** : etudiant + cours (2 appels Feign) |
| POST | `/api/claims` | Deposer (regles 1 a 5) |
| PUT | `/api/claims/{id}` | Modifier sujet, description ou date |
| DELETE | `/api/claims/{id}` | Retirer |
| GET | `/api/claims/remote/students/{id}` | Demo : appel Feign brut vers MS-ETUDIANTS |
| GET | `/api/claims/remote/courses/{id}` | Demo : appel Feign brut vers MS1-COURS (`servedBy` = instance) |

## 5. Gestion des erreurs distantes

| Situation | Exception | Reponse de MS3 |
|---|---|---|
| Etudiant ou cours introuvable | `FeignException.NotFound` | 404 Not Found |
| Service arrete (connexion refusee) | `RetryableException` | 503 Service Unavailable |
| Service absent d'Eureka (aucune instance) | `FeignException` (503 du LoadBalancer) | 503 Service Unavailable |
| JSON illisible pour le DTO | `DecodeException` | 502 Bad Gateway |

## 6. Tests realises (resultats reels : `resultats-tests.txt`, `resultats-test-503.txt`)

| N | Scenario | Attendu | Obtenu |
|---|---|---|---|
| 1 | Etudiant et cours existants | 201 | 201 |
| 2 | Meme etudiant, meme cours, 2e fois | 409 | 409 |
| 3 | Fermer le cours 2 (`PATCH /api/courses/2/availability?available=false`) puis deposer | 409 | 409 |
| 4 | Etudiant inexistant (`etu-999`) / cours inexistant (99) | 404 | 404 / 404 |
| 5 | Date dans le futur | 400 | 400 |
| 6 | Arreter MS-ETUDIANTS puis deposer (avant et apres son retrait d'Eureka) | 503 | 503 / 503 |
| 7 | Lignes `---> GET http://MS-ETUDIANTS/...` dans la console de MS3 | visibles | `logs-feign-ms3.txt` |
| Bonus | 2 instances de MS1-COURS (8081, 8091) : appels Feign repartis | round robin | 8081, 8091, 8081, 8091... |

## 7. Captures

- `eureka-atelier3.png` : dashboard Eureka avec MS-ETUDIANTS, MS1-COURS (x2) et MS3-RECLAMATIONS (x2)
- `post-201.png` : depot reussi
- `post-409.png` : 2e depot refuse (regle 4)
- `test-503.png` : MS-ETUDIANTS arrete
- `logs-feign-ms3.png` : appels Feign dans la console
- `round-robin-ms1.png` : bonus round robin

## 8. Lancer

1. `start-all.cmd` (racine du projet) : Eureka, puis MS1-COURS et MS-ETUDIANTS, puis MS3, MS5 et la Gateway.
2. Attendre que MS-ETUDIANTS et MS1-COURS apparaissent dans http://localhost:8761 (jusqu'a 30 s).
3. `powershell -ExecutionPolicy Bypass -File docs\atelier-3-openfeign\tests-atelier3.ps1`

Remarque : chaque service s'inscrit avec `eureka.instance.ip-address=127.0.0.1`. Sans ce reglage, Windows
choisissait l'adresse d'une carte VMware (169.254.x.x) et le premier appel Feign echouait (Connect timed out).
