# Soutenance MS6 — Questions et réponses de préparation

**Statut :** brouillon technique fondé sur le code local. Les questions et scénarios officiels du professeur restent à intégrer après accès à Blackboard et à l’email original.

## Architecture

**Pourquoi MS6 est-il séparé ?**  
MS6 possède son API, sa configuration, son stockage PostgreSQL et son cycle de traitement. Il appelle les contrats REST de MS1 pour le catalogue, les inscriptions et le contenu; il ne lit pas la base de MS1. Les analyses asynchrones passent par son propre broker RabbitMQ.

**Pourquoi FastAPI ?**  
Le service est en Python et expose un OpenAPI/Swagger automatique. Pydantic valide les requêtes et réponses; FastAPI fournit les dépendances d’authentification et de session.

**Pourquoi PostgreSQL ?**  
Les profils, parcours, analyses et tâches nécessitent des données durables avec isolation par sujet. SQLAlchemy fournit les modèles et sessions; Alembic versionne le schéma. Les tests locaux utilisent souvent SQLite mémoire, ce qui ne prouve pas PostgreSQL en production.

## API et Gateway

**Comment l’API est-elle validée ?**  
Les modèles Pydantic bornent les tailles, plages numériques, dates, types et champs obligatoires. Les réponses sont typées et des erreurs documentées couvrent notamment `401`, `403`, `404`, `422`, `502` et `503`.

**Comment Swagger est-il disponible via le Gateway ?**  
Le Gateway existant route `/api/ai/v1/**` vers MS6 et réécrit vers `/api/v1/**`. MS6 expose maintenant `/api/v1/docs` et un schéma dédié `/api/v1/openapi.json`; l’URL publique prévue est `/api/ai/v1/docs`. Le test local valide l’adaptation du schéma, mais le Gateway réel n’a pas encore été testé.

**Quels sont les codes HTTP importants ?**  
Les soumissions asynchrones acceptées retournent `202` et une URL de statut. Les validations incorrectes retournent `422`. L’absence ou l’invalidité de bearer retourne `401`, un rôle non autorisé `403`, une ressource absente ou appartenant à un autre étudiant `404`, MS1 indisponible `502` et RabbitMQ indisponible à la soumission `503`.

## RabbitMQ

**Que fait le producteur ?**  
Après validation, l’API enregistre une tâche PostgreSQL et publie un message JSON versionné contenant l’identifiant, le sujet et le type. La publication est persistante, obligatoire et confirmée par RabbitMQ.

**Que fait le consommateur ?**  
Il valide le message, récupère la tâche enregistrée, exécute le traitement et stocke le résultat. Il acquitte après succès; un échec transitoire est rejeté vers la file de retry. Un message invalide ou épuisé va à la DLQ.

**Quel est le retry ?**  
La file de retry utilise un TTL configurable, 1000 ms par défaut; la limite est 3 tentatives par défaut. Le compteur `x-death` pilote l’épuisement. La DLQ est publiée avec confirmation avant acquittement du message original.

**Quelle est la limite de fiabilité actuelle ?**  
La ligne de tâche est commitée avant la publication RabbitMQ. Une panne du processus dans cet intervalle peut laisser une tâche en attente sans message. Il n’y a pas d’outbox transactionnelle.

**MS1 envoie-t-il des événements RabbitMQ à MS6 ?**  
Pas dans le code inspecté. Les appels MS6 → MS1 sont synchrones REST; les tâches RabbitMQ sont internes au traitement MS6. Ne pas annoncer un flux MS1 → MS6 sans contrat officiel et code correspondant.

## Sécurité

**Comment un jeton est-il vérifié ?**  
Le code récupère la clé via JWKS, accepte RS256, vérifie l’émetteur, l’expiration et le sujet, puis extrait les rôles realm. Les routes métier exigent `STUDENT` ou `ADMIN`.

**Comment l’isolation de tâche fonctionne-t-elle ?**  
Les lectures recherchent l’identifiant de tâche avec le sujet authentifié. Une tâche d’un autre sujet se présente comme absente (`404`). Le test actuel simule un second sujet; l’essai live avec deux JWT Keycloak n’est pas vérifié.

**Quelle limite de validation JWT faut-il expliquer ?**  
La configuration de décodage désactive la vérification d’audience. Il faut confirmer avec l’enseignant/le déploiement si l’émetteur et la politique de rôles suffisent, ou si une audience doit être définie.

## Valeur pédagogique et limites

**En quoi MS6 apporte-t-il plus qu’un CRUD ?**  
Il relie profil pédagogique, cours et contenu aux recommandations explicables; il produit des réponses avec citations; il résume les résultats fournis par l’étudiant; il propose des indicateurs de risque explicables et des parcours suivis; les calculs longs sont traités en asynchrone.

**L’assistant invente-t-il ses sources ?**  
Le service récupère les leçons accessibles auprès de MS1 et retourne des citations d’extraits pertinents. Le modèle externe est optionnel et l’implémentation valide les citations; sans réponse utilisable, l’assistant conserve le résultat extractif ou s’abstient si aucun passage pertinent n’existe.

**Le risque est-il une probabilité de réussite ?**  
Non. C’est un indicateur heuristique configurable à partir des scores, de la complétion et des évaluations manquées. Le code le présente comme aide à l’accompagnement humain, pas comme décision académique.

**Les scores sont-ils validés auprès de MS2 ?**  
Non. Ils sont soumis par l’étudiant et persistés avec provenance `student_submitted_unverified`; MS6 ne les confirme pas auprès de MS2.

## DevOps et preuves

**Comment le schéma est-il créé ?**  
Alembic définit les révisions `0001`–`0005`; le conteneur MS6 applique `alembic upgrade head` au démarrage. Ne lancer cette opération que contre une base MS6 isolée lors de la validation approuvée.

**Quelle est la dernière preuve automatisée ?**  
Le 31 décembre 2026, la suite locale a retourné 93 tests passés en 1,83 s avec RabbitMQ et Eureka désactivés dans le processus et SQLite mémoire pour les tests. Cela ne prouve pas une démonstration réelle.

**Quelles preuves live manquent ?**  
Gateway Swagger via un Gateway actif, JWT Keycloak réel, propriété entre deux étudiants, MS1/Eureka et état actuel PostgreSQL/RabbitMQ. Les scénarios officiels et leurs critères sont aussi en attente des sources du professeur.
