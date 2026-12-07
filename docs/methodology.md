# Méthodologie du projet SmartHomeAI

Ce document rend explicites les pratiques Agile/Scrum et CRISP-DM retenues pour le projet. Il ne prétend pas qu'une cérémonie ou un sprint a eu lieu sans trace : les sprints ci-dessous constituent un plan de réalisation à tenir et à mettre à jour avec les dates, participants, décisions et résultats réels.

## Organisation Agile/Scrum

### Rôles proposés

- **Product Owner** : porte le besoin utilisateur, ordonne le backlog et accepte ou refuse les résultats.
- **Scrum Master** : facilite les événements, rend visibles les blocages et aide l'équipe à respecter le cadre.
- **Équipe de développement** : réalise, teste et documente les incréments web, backend, mobile et IA.

Dans un projet étudiant à petite équipe, une personne peut porter plusieurs rôles, mais les responsabilités restent distinguées.

### Cadence proposée

- Sprint de deux semaines, objectif et backlog de sprint explicités avant le démarrage.
- Planification : sélectionner des éléments prioritaires et définir un objectif vérifiable.
- Daily Scrum : point court sur le progrès vers l'objectif et les obstacles.
- Revue : démontrer un incrément fonctionnel aux parties prenantes et recueillir leurs retours.
- Rétrospective : choisir une amélioration concrète du processus pour le sprint suivant.
- Backlog refinement : clarifier et estimer les éléments futurs sans remplacer la planification.

### Product backlog priorisé

| Priorité | Élément | Critère d'acceptation | État observé |
|---|---|---|---|
| P0 | Comptes persistés dans PostgreSQL | Inscription et connexion fonctionnent avec une base PostgreSQL configurée ; mot de passe haché ; tests d'intégration isolés. | Implémenté ; tests actuels backend sur H2, validation PostgreSQL réelle restant à faire. |
| P0 | Gestion sécurisée des appareils et relevés | Un utilisateur ne lit ni ne modifie les données d'un autre compte. | Implémenté et couvert par tests backend. |
| P0 | Parcours web/mobile | Build web et Android réussis ; parcours de compte et de suivi vérifiés sur web ; essai appareil/émulateur documenté. | Builds réussis ; essai Android réel restant à faire. |
| P1 | Prévisions et recommandations personnalisées | Historique du compte courant utilisé ; modèle et horizon affichés ; cas d'historique court traités ; tests automatisés. | Profil par jour de semaine depuis au moins 14 jours ; tendance linéaire sinon ; tests IA. |
| P1 | Préparation et évaluation du jeu de données | Conversion des watts en kWh documentée ; séparation temporelle entraînement/test ; comparaison à une référence et métriques reproductibles. | Script exécuté sur House 1 ; le gain du profil hebdomadaire est faible et nécessite prudence. |
| P2 | Validation en conditions réelles | Vérifier API et persistance PostgreSQL locale, puis parcours Android sur émulateur ou appareil ; consigner les résultats et défauts. | À faire. |
| P2 | Renforcement du modèle | Comparer de nouveaux modèles sur plusieurs périodes de validation temporelle avant tout remplacement en production. | À faire. |

### Proposition de découpage en sprints

1. **Sprint 1 — Parcours applicatif fiable** : comptes, PostgreSQL, API, sécurité, interface web/mobile ; démonstration et tests d'acceptation.
2. **Sprint 2 — Données et prévision** : inspecter le CSV, préparer les observations quotidiennes, établir la référence, intégrer une prévision personnelle explicable.
3. **Sprint 3 — Validation et livraison** : essais PostgreSQL et Android, retours utilisateurs, corrections, mesure des prévisions, bilan et rétrospective.

Ces sprints sont une proposition de planification, non une déclaration de dates passées. L'équipe doit les dater et consigner chaque revue/rétrospective pour démontrer l'application effective de Scrum.

### Definition of Done

Un élément est terminé lorsque ses critères d'acceptation sont vérifiables, les tests ciblés passent, le build concerné réussit, les changements sont revus/intégrés, et la documentation utilisateur ou technique liée est à jour. Une fonctionnalité IA doit en plus préciser son jeu de données, son protocole de validation et ses limites.

## Démarche CRISP-DM appliquée à l'IA

1. **Compréhension métier** — prévoir la consommation journalière et fournir des conseils sans mélanger les logements. Les relevés d'un compte servent à sa prévision ; le jeu House 1 sert à l'expérimentation et à la comparaison.
2. **Compréhension des données** — le CSV contient des horodatages et une puissance `Aggregate` en watts, relevée environ toutes les 15 secondes, ainsi qu'un indicateur `Issues`. Le fichier brut est volumineux ; le script le lit en flux.
3. **Préparation des données** — intégrer la puissance dans le temps (`W × secondes / 3 600 000`) pour obtenir des kWh ; répartir correctement les intervalles traversant minuit ; écarter les lignes signalées/invalides et les intervalles dépassant 60 secondes ; ne conserver que les journées avec une couverture d'au moins 95 %.
4. **Modélisation** — profil moyen observé par jour de semaine, entraîné sur la première partie chronologique. Dans l'application, ce profil est recalculé à partir des relevés du compte, lorsqu'au moins 14 jours couvrent chacun des jours de semaine. Pour un historique plus court, l'application utilise une tendance linéaire explicable.
5. **Évaluation** — séparation temporelle 80/20, jamais aléatoire, comparaison MAE contre une prédiction constante égale à la moyenne d'entraînement, et calcul du RMSE. Résultat de référence obtenu sur le CSV fourni : 485 jours retenus, 388 jours d'entraînement, 97 jours de test ; profil hebdomadaire MAE = 3,2432 kWh/jour, RMSE = 4,2371 kWh/jour ; référence MAE = 3,2761 kWh/jour, soit environ 1 % de gain. Ce résultat faible ne justifie pas de présenter la prévision comme très précise.
6. **Déploiement et suivi** — le service IA reçoit les relevés agrégés du compte via l'API backend, puis l'interface affiche les valeurs, la tendance, la méthode et les recommandations. Avant une mise en production réelle, tester sur des relevés représentatifs, comparer périodiquement la prévision aux mesures futures, surveiller les erreurs et réentraîner/ajuster uniquement si l'évaluation temporelle le justifie.

### Reproduction

Depuis `smarthome-ai`, lancer la commande d'agrégation donnée dans le README, puis `python -m pytest`. Les métriques doivent être recalculées lorsque les règles de nettoyage ou le jeu de données changent.
