# CLAUDE.md — Bankroll

Appli perso de gestion de bankroll paris sportifs (Betclic) pour Tony, un seul utilisateur, accessible sur téléphone en PWA.
**La référence fonctionnelle est `SPEC.md`.** Lis la section concernée avant chaque lot. En cas de contradiction ou de trou dans la spec : pose la question, n'invente pas.

## Stack
- Backend : Java 25 (21 min), Spring Boot 4.x, Maven, PostgreSQL 17, Liquibase, Spring Data JPA, Spring Security
- Frontend : Angular dernière stable — standalone, zoneless, signals, Reactive Forms, fichiers sans suffixe (conventions Angular 20+), `@angular/pwa`
- Un seul conteneur (Angular embarqué dans le jar), Docker Compose, nginx sur l'hôte, context path `/bankroll`

## Structure
```
backend/   Spring Boot (package racine fr.tclrcc.bankroll)
frontend/  Angular
infra/     docker-compose, nginx, scripts de sauvegarde
```
Backend organisé **par fonctionnalité** (`ticket`, `proposition`, `bankroll`, `stats`, `parametres`, `securite`). Dans chaque fonctionnalité, le calcul métier vit dans des classes **sans aucun import Spring/JPA** (testables seules) ; contrôleurs et repositories autour.

## Règles non négociables
- Montants et cotes en `BigDecimal`, jamais `double`. Arrondi HALF_UP, 2 décimales pour les €.
- Fuseau `Europe/Paris`. « Journée de jeu » = 06:00 → 05:59 (SPEC §3).
- Domaine en français (`Ticket`, `Selection`, `StatutTicket`), technique en anglais.
- DTO en `record`, erreurs API en `ProblemDetail` (RFC 9457).
- Toute règle de SPEC §5 et §6 a son test unitaire ; les cas de l'annexe A doivent tous exister et passer.
- Aucun secret dans le dépôt : `.env`, `secrets/`, `*.json` de compte de service exclus.
- Aucune API payante. Google Sheets : lecture seule.
- Ne pas ajouter de dépendance ou de fonctionnalité hors spec sans le signaler.

## Environnement
- Le code vit et s'exécute sur le VPS de Tony (Ubuntu 26.04, Docker, ~11 Go RAM partagés avec d'autres projets). Tests d'intégration avec Testcontainers.
- nginx est déjà installé sur l'hôte et sert d'autres applis : **ne jamais modifier la conf nginx existante**, seulement fournir `infra/nginx/bankroll.conf` à inclure.

## Fin de chaque lot
1. `mvn verify` (et `npm test` / `ng build` côté front) passent.
2. Commit en Conventional Commits.
3. Terminer par un bloc **RAPPORT** que Tony recopiera dans sa discussion de suivi :
```
RAPPORT — Lot N
Fait :
Fichiers clés :
Tests : X passent / Y
Écarts avec SPEC.md (et pourquoi) :
Questions ouvertes :
Prochaine étape suggérée :
```
