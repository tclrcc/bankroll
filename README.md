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
infra/      docker-compose.yml, .env.example, nginx/bankroll.conf, backup.sh, hash-password.sh, generer-icones.py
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

Backend (tests unitaires + intégration Testcontainers ; Docker doit tourner). Les tests de lecture de capture utilisent le vrai Tesseract, avec `choom` (paquet `util-linux`, présent d'office sur Ubuntu) ; s'il manque, ils échouent. Pour l'installer : `sudo apt install tesseract-ocr tesseract-ocr-fra`.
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
- **Nouveau ticket, étape 2** : la mise par défaut est la dernière mise de la catégorie choisie (sinon 1 u) et suit la catégorie tant qu'elle n'a pas été modifiée à la main. Revenir à l'étape 1 conserve la saisie ; seule la cote pré-remplie est recalculée si les sélections ont changé et qu'elle n'a pas été saisie à la main. Chaque sélection a sa propre cote (cote réellement prise, pré-remplie avec celle du journal) et, pour Buteur / Décisif, une bascule « + remplaçant ».
- **Nouveau ticket depuis une capture** (lot 11, SPEC §13) : à l'étape 1, Ctrl+V, « Coller une capture » ou « Choisir une image » (PNG ou JPEG, 5 Mo maximum), puis écran de vérification (`?etape=verification`) avant l'étape 2. La lecture est locale (Tesseract), prend 0,5 s (simple) à 2 s (combiné de 4) et ne garde rien : réglages sous `app.capture` dans `application.yml`.
- **Nouveau ticket, étape 1** (lot 10) : matchs pliés par défaut (« Tout déplier / Tout replier »), matchs terminés rangés en bas, badge « Jouée ×n » sur les propositions déjà dans un ticket.
- **Historique** (lot 10) : titres lisibles et réglage rapide G / P / A depuis la ligne (simple) ou en dépliant la ligne (combiné).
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

`infra/nginx/bankroll.conf` est un bloc `location` inclus dans le `server { }` HTTPS existant. nginx ne lit pas le dépôt : le fichier est **copié** dans `/etc/nginx/snippets/bankroll-location.conf`. À refaire après chaque modification :
```bash
sudo cp /home/ubuntu/dev/bankroll/infra/nginx/bankroll.conf /etc/nginx/snippets/bankroll-location.conf && sudo nginx -t && sudo systemctl reload nginx
```
Première installation seulement : dans `/etc/nginx/sites-available/myassistantbet.conf` (`server { listen 443 ssl; }`, qui sert aussi FreshRSS), ajouter `include snippets/bankroll-location.conf;` juste après `include snippets/freshrss-location.conf;`.

Pour les captures (SPEC §13), le bloc accepte 6 Mo (l'appli limite à 5 Mo, avec un message clair) et transmet l'image sans l'écrire sur disque (`proxy_request_buffering off`).

Ce `server { }` impose `auth_basic` à tout : le bloc Bankroll le désactive (`auth_basic off;`), l'appli ayant sa propre connexion. Sans cela, double mot de passe et PWA non installable (manifest et service worker en 401).

## Mise en service (checklist)

À faire dans l'ordre, une seule fois. Rien ici ne touche aux autres applis du VPS.

1. **Variables** : `infra/.env` rempli (voir « Lancement local », étapes 1 à 3) avec `APP_COOKIE_SECURE=true`, `JOURNAL_SHEET_ID`, et `chmod 600 infra/.env`.
2. **Clé Google** (lecture seule) : `secrets/google-sa.json` en `600`, propriétaire = l'utilisateur sous lequel tourne le conteneur (`user:` du compose, par défaut `1000:1000` = `ubuntu`) :
   ```bash
   chmod 700 secrets && chmod 600 secrets/google-sa.json
   ```
   ```bash
   id -u && id -g && stat -c '%U %a' secrets/google-sa.json
   ```
   Si l'UID/GID affichés ne sont pas `1000`, ajouter `BANKROLL_UID` / `BANKROLL_GID` dans `infra/.env`. Partager le Sheets en **Lecteur** avec l'e-mail du compte de service.
3. **Démarrage** :
   ```bash
   docker compose -f infra/docker-compose.yml up -d --build
   ```
   ```bash
   docker ps --filter name=bankroll --format '{{.Names}} {{.Status}} {{.Ports}}'
   ```
   `bankroll-app` et `bankroll-db` doivent être `healthy` ; seul port publié : `127.0.0.1:8095->8080`.
4. **nginx** : copier le bloc et ajouter la ligne `include` (section précédente), puis `sudo nginx -t && sudo systemctl reload nginx`.
5. **Vérification HTTPS** (remplacer `<hote>` par le nom d'hôte du VPS) :
   ```bash
   curl -sI https://<hote>/bankroll/ | head -3
   ```
   ```bash
   curl -s https://<hote>/bankroll/api/health
   ```
   ```bash
   curl -s -o /dev/null -w '%{http_code} %{content_type}\n' https://<hote>/bankroll/manifest.webmanifest
   ```
   Attendu : `200`, `{"status":"UP"}`, `200 application/manifest+json`. Sans session, `https://<hote>/bankroll/api/auth/me` répond `401` (et non une demande d'authentification basique).
6. **Premier réglage** depuis le téléphone : se connecter en cochant « Rester connecté », renseigner Paramètres (capital initial, date de début, unité), puis « Synchroniser » le journal.
7. **PWA** : dans Chrome Android, ouvrir `https://<hote>/bankroll/`, menu ⋮ → « Installer l'application » (ou « Ajouter à l'écran d'accueil »). L'icône « Bankroll » (B clair sur fond sombre) apparaît ; l'appli s'ouvre en plein écran, sans barre d'adresse. Contrôle : DevTools → Application → Manifest sans erreur, service worker `ngsw-worker.js` activé (scope `/bankroll/`).
8. **Remember-me** : se déconnecter, se reconnecter avec « Rester connecté », fermer complètement l'appli, la rouvrir : elle doit rouvrir sur l'accueil sans redemander le mot de passe (cookies `JSESSIONID` et `remember-me`, `Secure`, `HttpOnly`, `SameSite=Lax`, chemin `/bankroll`).
9. **Sauvegarde** : installer la tâche cron (section suivante), la lancer une fois à la main et vérifier le fichier créé.
10. **Redémarrage** : après un `sudo reboot` (ou `docker restart bankroll-app bankroll-db`), l'appli repart seule (`restart: unless-stopped`).

## Sauvegarde / restauration

`infra/backup.sh` : `pg_dump` compressé de `bankroll-db` dans `~/backups/bankroll/bankroll-AAAA-MM-JJ_HHMMSS.sql.gz` (`600`), rotation 14 jours, aucun dump vide ou corrompu ne remplace une sauvegarde. Cron de l'utilisateur `ubuntu` (`crontab -e`), chaque nuit à 04:15 :
```cron
15 4 * * * /home/ubuntu/dev/bankroll/infra/backup.sh >> /home/ubuntu/backups/bankroll/backup.log 2>&1
```
Ne pas laisser `~/backups/bankroll` hors du périmètre de la sauvegarde OVH du VPS : c'est elle qui protège contre la perte du disque. Restauration dans une base vide (l'appli arrêtée) :
```bash
docker compose -f infra/docker-compose.yml stop bankroll-app
```
```bash
gunzip -c ~/backups/bankroll/bankroll-AAAA-MM-JJ_HHMMSS.sql.gz | docker exec -i bankroll-db psql -U bankroll -d bankroll -v ON_ERROR_STOP=1
```
```bash
docker compose -f infra/docker-compose.yml start bankroll-app
```

## Icônes PWA

Générées localement, sans dépendance (`python3 infra/generer-icones.py`) : monogramme « B » clair sur fond `#0e1116`, tailles 72 à 512 px (`any`), 192 et 512 px `maskable`, `apple-touch-icon` et `favicon.ico`, dans `frontend/public/`. Nom sur l'écran d'accueil : « Bankroll » (`manifest.webmanifest`).
