# Bankroll

Appli perso de gestion de bankroll paris sportifs (Betclic), PWA mobile. Référence fonctionnelle : [SPEC.md](SPEC.md).

| Brique | Version |
|---|---|
| Backend | Java 25, Spring Boot 4.2.0, Maven (wrapper), PostgreSQL 17, Liquibase |
| Frontend | Angular 22.3 (standalone, zoneless, signals), `@angular/pwa` |
| Exploitation | Une image Docker (Angular embarqué dans le jar), Docker Compose, nginx sur l'hôte |

```
backend/    Spring Boot (fr.tclrcc.bankroll), context path /bankroll, API sous /bankroll/api
frontend/   Angular, base href /bankroll/
infra/      docker-compose.yml, .env.example, nginx/bankroll.conf, hash-password.sh
Dockerfile  build multi-étapes : Angular → jar Spring Boot → image unique
```

## Lancement local (sur le VPS) avec Docker Compose

1. Créer le fichier de variables (jamais commité) :
   ```bash
   cp infra/.env.example infra/.env && chmod 600 infra/.env
   ```
2. Générer le hash BCrypt du mot de passe (saisie masquée, rien dans l'historique) et le coller dans `infra/.env` :
   ```bash
   infra/hash-password.sh
   ```
3. Générer la clé remember-me et le mot de passe de la base, à coller dans `infra/.env` :
   ```bash
   openssl rand -base64 48
   ```
   ```bash
   openssl rand -base64 24
   ```
4. Construire et démarrer :
   ```bash
   docker compose -f infra/docker-compose.yml up -d --build
   ```
5. Vérifier :
   ```bash
   curl -s http://127.0.0.1:8095/bankroll/api/health
   ```
   L'appli est sur <http://127.0.0.1:8095/bankroll/> (lié à `127.0.0.1` uniquement). Depuis un poste distant, passer par un tunnel SSH : `ssh -L 8095:127.0.0.1:8095 <vps>` puis ouvrir <http://localhost:8095/bankroll/>.

Logs et arrêt :
```bash
docker compose -f infra/docker-compose.yml logs -f bankroll-app
```
```bash
docker compose -f infra/docker-compose.yml down
```
Les données restent dans le volume `bankroll_bankroll-db-data` (`down -v` les supprime).

## Variables d'environnement (`infra/.env`)

| Variable | Obligatoire | Rôle |
|---|---|---|
| `POSTGRES_PASSWORD` | oui | Mot de passe de la base `bankroll` (utilisé par `bankroll-db` et `bankroll-app`) |
| `APP_USER` | oui | Identifiant de l'utilisateur unique |
| `APP_PASSWORD_HASH` | oui | Hash BCrypt du mot de passe (`infra/hash-password.sh`). **Entre guillemets simples** : sinon Compose interprète les `$` |
| `APP_REMEMBER_ME_KEY` | oui | Clé de signature du cookie « rester connecté » (≥ 32 caractères). La changer déconnecte tous les appareils |
| `APP_COOKIE_SECURE` | non (`true`) | Cookies `Secure`. Laisser `true` derrière nginx HTTPS ; `false` seulement pour un test HTTP local si le navigateur refuse les cookies `Secure` |

| `JOURNAL_SHEET_ID` | pour l'import | ID du Sheets « Journal de paris » (segment entre `/d/` et `/edit` de son URL) |
| `JOURNAL_SHEET_TAB` | non (`Journal`) | Nom exact de l'onglet (la plage lue est `A2:AE`) |
| `JOURNAL_SYNC_ENABLED` | non (`true`) | `false` désactive la tâche planifiée (le bouton « Synchroniser » reste actif) |
| `JOURNAL_SYNC_CRON` | non (`0 0,30 * * * *`) | Cron Spring (6 champs) de la tâche planifiée, fuseau Europe/Paris : toutes les 30 min |
| `JOURNAL_SYNC_DEBUT` / `JOURNAL_SYNC_FIN` | non (`10:00` / `01:00`) | Fenêtre horaire de la tâche planifiée, bornes incluses, peut passer minuit |

La clé du compte de service Google n'est **pas** une variable : c'est le fichier `secrets/google-sa.json` (`chmod 600`, ignoré par Git), monté en lecture seule dans le conteneur sous `/run/secrets/google-sa.json` par `docker-compose.yml`. Le fichier doit exister avant `docker compose up`.

L'appli refuse de démarrer si une variable obligatoire manque ou si le hash n'est pas au format BCrypt (le message ne recopie jamais la valeur).

## Import du journal Google Sheets (SPEC §7)

Lecture seule de `Journal!A2:AE` avec un compte de service. Prérequis : `secrets/google-sa.json` en place, Sheets partagé en **Lecteur** avec l'e-mail du compte de service, `JOURNAL_SHEET_ID` dans `infra/.env`.

- Tâche planifiée : toutes les 30 min de 10:00 à 01:00 (Europe/Paris), configurable (voir variables ci-dessus).
- Import manuel (session connectée + jeton CSRF) : `POST /bankroll/api/import/journal` → rapport (lignes lues, créées, mises à jour, inchangées, ignorées + raisons, résultats reportés).
- Dernier rapport : `GET /bankroll/api/import/dernier` (204 si aucun import). Les 100 derniers rapports sont conservés.
- Journal non configuré : l'import manuel répond 409 `import-non-configure`, la tâche planifiée ne fait rien. Échec Google : 502 et rapport d'échec enregistré.

## Développement

**Java 25 obligatoire** (le build échoue explicitement en dessous, via `maven-enforcer-plugin`). Sur le VPS, le `java` par défaut est le 21 : positionner `JAVA_HOME`.

```bash
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
```

Backend (tests unitaires + intégration Testcontainers ; Docker doit tourner) :
```bash
cd backend && ./mvnw verify
```
Backend seul avec un Postgres jetable (Testcontainers), sur <http://localhost:8080/bankroll/> :
```bash
cd backend && APP_USER=tony APP_PASSWORD_HASH='<hash>' APP_REMEMBER_ME_KEY='<clé>' APP_COOKIE_SECURE=false ./mvnw spring-boot:test-run
```
Frontend (Node 24) :
```bash
cd frontend && npm ci && npm test && npx ng build
```
Serveur de dev Angular (proxy `/bankroll/api` → `localhost:8080`), sur <http://localhost:4200/bankroll/> :
```bash
cd frontend && npm start
```

## Écrans (lots 5 à 7)

Accueil (`/`), Nouveau ticket (`/nouveau-ticket`, étape 2 via `?etape=2`), À régler (`/a-regler`), Historique (`/historique`, détail `/historique/:id`, modification `/historique/:id/modifier`), Stats (`/stats`), Mouvements (`/mouvements`), Paramètres (`/parametres`). Au premier lancement (`GET /api/parametres` → `configure: false`), tout écran métier renvoie vers Paramètres.

- **Paramètres** : capital initial, date de début, mode et valeur de l'unité, puis le cadre de mise (SPEC §6) : budget dépôts mensuel, plafond par soirée, stop-loss hebdomadaire et mensuel. Une limite vide n'est pas appliquée ; les freebets ne comptent ni dans le plafond ni dans les stop-loss. Dessous : gestion des catégories (renommer, réordonner, désactiver, ajouter) et état du dernier import (date, compteurs, lignes ignorées par raison) avec le bouton « Synchroniser ».
- **Accueil** : un bandeau rouge par stop-loss atteint, tant que la période (semaine lundi → dimanche, ou mois civil) n'est pas finie ; compteur « n dépassements de limite ce mois-ci » (tickets et dépôts acceptés au-delà d'une limite).
- **Nouveau ticket, étape 2** : la mise par défaut est la dernière mise de la catégorie choisie (sinon 1 u) et suit la catégorie tant qu'elle n'a pas été modifiée à la main. Revenir à l'étape 1 conserve la saisie ; seule la cote pré-remplie est recalculée si les sélections ont changé et qu'elle n'a pas été saisie à la main.
- **Nouveau ticket, alerte préventive** : `GET /api/bankroll/resume` renvoie `resteSoiree` (plafond − mises non freebet non annulées de la journée de jeu courante, `null` sans plafond). L'étape 2 affiche « Reste ce soir : X € » (en rouge si la mise le dépasse) et les stop-loss déjà atteints ; le 409 du serveur reste le contrôle final. La mise par défaut ignore les tickets freebet (`GET /api/tickets?freebet=false`).
- **Historique** : liste filtrable (période en journées de jeu, catégorie, statut, sport, origine), détail (résultats corrigeables, cash out, gain crédité), modification avec les mêmes composants que « Nouveau ticket » (409 de dépassement et avertissements compris) et suppression avec confirmation.
- **Stats** (`GET /api/stats?du=&au=`, tout est calculé côté serveur) : sur les tickets **réglés, hors freebet et hors annulés** de la période (journée de jeu, bornes incluses) — ROI = Σ gain net / Σ mises, taux de réussite = gagnés / (gagnés + perdus + cash out). Courbe de bankroll (freebets et mouvements compris), tableaux par catégorie, nombre de sélections (1, 2, 3, 4, 5+), origine, ressenti, puis par famille, sport, version de skill et niveau de pari (taux de réussite des sélections ; le bilan en € ne porte que sur les tickets simples, un combiné ne se répartit pas), « sélections fatales seules » par famille, marché et statut de proposition, et comparaison théorique « propositions Principal en simple à 1 unité » (unité du mois de la proposition) contre le réel. Les freebets sont présentés à part.
- **Mouvements** : dépôts, retraits, freebets reçus, ajustements (montant signé). Un dépôt qui dépasse le budget du mois affiche le bandeau rouge, la case « Je dépasse volontairement ma limite » et le motif.

## Tester depuis un PC par tunnel SSH

L'appli n'écoute que sur `127.0.0.1:8095` du VPS. Tunnel (MobaXterm : *Tunneling → New SSH tunnel → Local port forwarding*, port local `8095`, hôte distant `127.0.0.1`, port distant `8095`), ou en ligne de commande : `ssh -L 8095:127.0.0.1:8095 <vps>`. Puis ouvrir <http://localhost:8095/bankroll/>. Chrome, Edge et Firefox acceptent les cookies `Secure` sur `http://localhost` : `APP_COOKIE_SECURE=true` peut rester tel quel. Si la connexion boucle (cookie refusé), passer `APP_COOKIE_SECURE=false` dans `infra/.env`, relancer `docker compose -f infra/docker-compose.yml up -d`, puis le remettre à `true` après le test.

## Sécurité (SPEC §9)

- Tout `/bankroll/api/**` exige une session, sauf `GET /api/health` et `POST /api/auth/login`. Sans session : `401` (ProblemDetail).
- Connexion : `POST /api/auth/login` (form-urlencoded `username`, `password`, `remember-me`), réponse JSON. Déconnexion : `POST /api/auth/logout` (`204`). Session courante : `GET /api/auth/me`.
- CSRF : cookie `XSRF-TOKEN` + en-tête `X-XSRF-TOKEN` (géré automatiquement par Angular).
- Cookies session et remember-me (30 jours) : `HttpOnly`, `Secure`, `SameSite=Lax`.
- 5 échecs de connexion en 15 min par IP → `429` avec `Retry-After`. Les échecs sont journalisés (`Échec de connexion depuis <ip>`), sans identifiant ni mot de passe.
- Actuator : seul `health` est exposé, sous `/bankroll/api/health`, sans détail.

## nginx (hôte)

`infra/nginx/bankroll.conf` est un bloc `location` à **inclure** dans le `server { }` HTTPS existant ; aucune conf existante n'est modifiée :
```nginx
include /home/ubuntu/dev/bankroll/infra/nginx/bankroll.conf;
```
puis `sudo nginx -t && sudo systemctl reload nginx`. La mise en production complète est l'objet du lot 8.
