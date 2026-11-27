# PLAN — Construction de Bankroll avec Claude Code

## Mode d'emploi

- **Une nouvelle session Claude Code par lot** (contexte propre). Règle le modèle et l'effort indiqués **avant** de coller le prompt.
- Lots 1 et 2 : commence en **mode plan**. Valide le plan (ou envoie-le-moi), puis laisse-le coder.
- À la fin de chaque lot, Claude Code rend un bloc **RAPPORT**. Colle-le dans notre discussion : je vérifie, puis je te donne le prompt suivant (ajusté si besoin).
- Si tu pousses le dépôt sur GitHub, je peux lire le code moi-même : plus besoin de copier les fichiers.

| Lot | Contenu | Modèle | Effort | Mode plan | Durée estimée |
|---|---|---|---|---|---|
| 0 | Préparation (toi, sans Claude Code) | — | — | — | 20 min |
| 1 | Squelette, base, sécurité, PWA vide, Docker | Opus 5.5 | high | oui | 1 session |
| 2 | Domaine et règles de calcul + tests annexe A | Opus 5.5 | high | oui | 1 session |
| 3 | API REST (tickets, sélections, mouvements, paramètres) | Sonnet 5.5 | medium | non | 1 session |
| 4 | Import du journal Google Sheets | Sonnet 5.5 | high | non | 1 session |
| 5 | Front : accueil, Nouveau ticket, À régler | Sonnet 5.5 | high | non | 1–2 sessions |
| 6 | Cadre de mise et alertes (back + front) | Sonnet 5.5 | high | non | 1 session |
| 7 | Stats et historique | Sonnet 5.5 | high | non | 1 session |
| 8 | Mise en production sur le VPS | Sonnet 5.5 | medium | non | 1 session |
| 9 | Revue finale (sécurité, calculs, UX mobile) | Opus 5.5 | high | non | 1 session |
| — | Petites corrections, renommages, messages de commit | Haiku 5.5 | low | non | à la demande |

Pourquoi : Opus pour les fondations et les calculs d'argent (une erreur se propage partout) ; Sonnet pour le code plus répétitif ; Haiku pour les retouches. Fable 5.2 n'est pas nécessaire ici.

---

## Lot 0 — Préparation (toi)

1. Sur le VPS : créer `~/dev/bankroll`, y déposer `SPEC.md`, `CLAUDE.md`, `PLAN.md`, `git init`.
2. GitHub : créer le dépôt `tclrcc/bankroll` (public possible, aucun secret dedans) et pousser.
3. Google Cloud (gratuit) : créer un projet → activer « Google Sheets API » → créer un **compte de service** → télécharger la clé JSON → la placer sur le VPS dans `~/dev/bankroll/secrets/google-sa.json` (`chmod 600`).
4. Partager le Sheets « Journal de paris » avec l'email du compte de service, en **Lecteur**.
5. Noter l'ID du Sheets : `1RYFEJOEAFwXh4sd8j7hxGH566vvkr0QzfrAiMvVdTmc`.

---

## Lot 1 — Squelette · Opus 5.5 · high · mode plan

```
Lis CLAUDE.md puis SPEC.md en entier. Ce lot couvre uniquement le squelette technique (SPEC §2, §9, §10).

Objectif : un monorepo qui démarre en local sur le VPS avec `docker compose up`, accessible sur http://127.0.0.1:8095/bankroll/, avec connexion obligatoire.

À livrer :
1. backend/ : Spring Boot 4.x (vérifie la dernière version stable et la version Java supportée), Maven, context path /bankroll, API sous /api, PostgreSQL + Liquibase (changelog initial vide ou table technique), Actuator health exposé en /api/health uniquement.
2. Spring Security selon SPEC §9 : formulaire de connexion, utilisateur unique via APP_USER / APP_PASSWORD_HASH, remember-me 30 jours, CSRF compatible Angular, limitation des tentatives de connexion. Fournis une commande pour générer le hash BCrypt.
3. frontend/ : Angular dernière stable (standalone, zoneless, signals), @angular/pwa, base-href /bankroll/, thème sombre, page de connexion et page d'accueil vide protégée, appel à /api/health affiché.
4. Build Docker multi-étapes : build Angular → embarqué dans le jar → image unique. Redirection des routes Angular inconnues vers index.html.
5. infra/docker-compose.yml (bankroll-db postgres:17 sans port publié, bankroll-app sur 127.0.0.1:8095), .env.example, .gitignore (secrets/, .env), infra/nginx/bankroll.conf (à inclure, ne touche pas la conf existante).
6. README : lancement local, variables d'environnement.
7. Test d'intégration : /api/health accessible, toute autre route /api renvoie 401 sans session.

Ne code aucune règle métier dans ce lot. Montre-moi d'abord ton plan (arborescence, versions choisies, dépendances) avant d'écrire le code. Termine par le bloc RAPPORT.
```

---

## Lot 2 — Domaine et calculs · Opus 5.5 · high · mode plan

```
Lis CLAUDE.md, puis SPEC.md §3, §4, §5, §6 et l'annexe A.

Objectif : le modèle de données et toutes les règles de calcul, sans API ni écran.

À livrer :
1. Changelogs Liquibase pour Parametres, Mouvement, CategorieTicket (avec les valeurs initiales de §4.6), Ticket, Selection, Proposition (avec contrainte d'unicité sur cleStable).
2. Entités JPA et repositories.
3. Classes de calcul SANS import Spring/JPA :
   - gain net (§5.1, y compris freebet, cash out, gainCredite),
   - statut dérivé (§5.2, sans écraser CASH_OUT/ANNULE manuels),
   - cote estimée en cas d'annulation (§5.3), cote pré-remplie (§5.4),
   - journée de jeu (§3), bankroll / disponible / solde freebet / unité (§5.5),
   - détection des sélections « fatales seules » (§5.6),
   - vérification des limites (§6) qui renvoie une liste de dépassements typés.
4. Clé stable des propositions (§4.5) : normalisation + sha256 + suffixe d'occurrence.
5. Tests unitaires : les 19 cas de l'annexe A, un test par cas, nommés d'après le cas, plus les cas limites que tu juges utiles.

Montre-moi d'abord le plan (classes, signatures publiques, choix d'arrondi). Termine par le bloc RAPPORT, avec la liste des 19 cas et leur statut.
```

---

## Lot 3 — API REST · Sonnet 5.5 · medium

```
Lis CLAUDE.md, puis SPEC.md §4, §5, §6 et §8. Le domaine du lot 2 existe : réutilise ses classes de calcul, ne les duplique pas.

À livrer, sous /api, DTO en record, erreurs en ProblemDetail, validation Bean Validation :
- Tickets : créer (avec ses sélections), lire, lister (filtres période, catégorie, statut, sport, origine ; pagination), modifier, supprimer, régler une sélection (GAGNE/PERDU/ANNULE), passer en CASH_OUT, saisir gainCredite. Recalcul du statut et du gain net à chaque changement.
- Création de ticket : appliquer la vérification des limites (§6). Si dépassement et pas de `depassementAccepte=true` + motif → 409 avec la liste des dépassements. Avertissement « > 5 unités » renvoyé sans bloquer.
- Mouvements : CRUD.
- Paramètres : lire / modifier. Catégories : lister, créer, réordonner, désactiver.
- Résumé : GET /api/bankroll/resume (bankroll courante, disponible, engagé, solde freebet, unité du mois, bilan jour/semaine/mois, alertes actives).
- Propositions : GET /api/propositions?journee=AAAA-MM-JJ (journée de jeu ± 1 jour, groupées par match).

Tests d'intégration Testcontainers pour chaque endpoint, dont le 409 de dépassement. Termine par le bloc RAPPORT avec la liste des endpoints.
```

---

## Lot 4 — Import du journal · Sonnet 5.5 · high

```
Lis CLAUDE.md, puis SPEC.md §4.5 et §7 en détail.

À livrer :
1. Client Google Sheets en lecture seule avec compte de service (fichier monté en /run/secrets/google-sa.json, variables JOURNAL_SHEET_ID et JOURNAL_SHEET_TAB). Monte le secret dans docker-compose.
2. Parseur tolérant de la plage A2:AE (UNFORMATTED_VALUE + dateTimeRenderOption FORMATTED_STRING) selon le mapping de colonnes §4.5. Colonnes non listées ignorées.
3. Upsert par cleStable, gestion de vueAuDernierImport, report des résultats G/P/R vers les sélections liées EN_ATTENTE (resultatImporte=true), sans jamais écraser une correction manuelle.
4. Rapport d'import persisté (lues, créées, mises à jour, ignorées + raisons) et endpoints : POST /api/import/journal (manuel), GET /api/import/dernier.
5. Tâche planifiée configurable (par défaut toutes les 30 min de 10h à 01h, Europe/Paris), désactivable par variable d'environnement.
6. Tests : parseur (cas de l'annexe A n°17 et 18 + lignes réelles ci-dessous), upsert, report de résultats ; client Google mocké.

Lignes réelles du journal pour les tests (en-têtes A→AE) :
Date | Sport | Compétition | Match | Marché | Sélection | Cote prise | Mise (€) | Proba estimée | Cote juste | Value attendue | Cote clôture | CLV | Résultat (G/P/R) | Gain net (€) | Montante (palier) | Commentaire | Heure du pari | Surface | Niveau | Marge Betclic | p_marché | p_modèle | Edge | Abandon (O/N) | Joué (O/N) | Statut | Niveau du pari | Version skill | Famille | Mouvement
11/11/2026 | Tennis | ATP Stockholm | Gojo - Humbert | Gagne au moins 1 set | Gojo | 1,54 | | 60,0% | 1,67 | -7,6% | 1,54 | 0,0% | P | - | | 8e de finale... | 15:57 | Dur indoor | ATP 250 | 11,2% | 59,9% | | -4,9% | N | | | | Skill v1 | Vainqueur et sets | 8,4%
Valeurs vues en colonne Statut : Principal, Alternative, Joueur, Score exact, Grosse cote, Retiré. Colonne Niveau du pari : ✅ ⚠️ 🎯 🚀 Fort Moyen Faible.

Termine par le bloc RAPPORT, et indique-moi comment lancer un premier import réel.
```

---

## Lot 5 — Front saisie · Sonnet 5.5 · high

```
Lis CLAUDE.md, puis SPEC.md §8 (écrans Accueil, Nouveau ticket, À régler) et §5.4. L'API du lot 3 existe.

Priorité absolue : l'écran « Nouveau ticket » sur téléphone (360–412 px). Objectif mesurable : un combiné de 3 propositions enregistré en 6 taps maximum et moins de 20 s.

À livrer :
1. Accueil : cartes bankroll / disponible / engagé / freebet / unité, bilan jour-semaine-mois, bandeaux d'alerte, bouton flottant « + Ticket », raccourci « À régler (n) ».
2. Nouveau ticket : étape 1 propositions de la journée groupées par match (heure, sport, statut, niveau, marché, choix, cote), cases à cocher, filtre sport, « + Sélection perso » avec autocomplétion des matchs du jour ; étape 2 cote finale pré-remplie et éditable, mise avec raccourcis (1 u, 2 u, 5 €, 10 €), catégorie (dernière utilisée par défaut), freebet, ressenti, note. Gestion du 409 de dépassement : bandeau rouge + case « Je dépasse volontairement ma limite » + motif obligatoire.
3. À régler : tickets en cours, boutons G / P / A par sélection en un tap, cash out, gain crédité, cote estimée affichée comme « estimée » (§5.3).
4. Format français des montants et cotes, signe toujours affiché, vert/rouge, thème sombre lisible en extérieur.
5. Tests des composants du formulaire et du calcul de pré-remplissage.

Compte et liste dans le RAPPORT le nombre de taps réel pour le scénario « combiné de 3 propositions ».
```

---

## Lot 6 — Cadre de mise · Sonnet 5.5 · high

```
Lis CLAUDE.md, puis SPEC.md §4.1, §5.5 et §6.

Vérifie que les règles de §6 sont complètement appliquées de bout en bout (back + front) et complète ce qui manque :
- écran Paramètres : capital initial, mode et valeur d'unité, budget dépôts, plafond soirée, stop-loss hebdo et mensuel ;
- bandeau permanent sur l'accueil quand un stop-loss est atteint, jusqu'à la fin de la période ;
- alerte budget dépôts sur l'écran Mouvements ;
- compteur des dépassements du mois sur l'accueil ;
- freebets exclus du plafond et des stop-loss.
Ajoute les tests manquants (back et front). Termine par le bloc RAPPORT avec un tableau règle → où c'est appliqué → test associé.
```

---

## Lot 7 — Stats et historique · Sonnet 5.5 · high

```
Lis CLAUDE.md, puis SPEC.md §5.6 et §8 (Historique, Stats).

À livrer :
1. Historique : liste filtrable (période, catégorie, statut, sport, origine), détail, modification, suppression avec confirmation.
2. Stats sur une période choisie : courbe de bankroll ; tableaux ROI / bilan / taux de réussite par catégorie, par nombre de sélections (1, 2, 3, 4, 5+), par famille, par sport, par origine, par ressenti, par version de skill, par niveau de pari ; « sélections fatales seules » par famille et par statut de proposition ; comparaison théorique « propositions Principal en simple à 1 unité » vs réel.
3. Calculs côté backend (requêtes ou agrégations testées), le front ne fait qu'afficher. Tableaux lisibles sur mobile (défilement horizontal si besoin).
4. Tests d'intégration des agrégations avec un jeu de données fixe dont les résultats attendus sont calculés à la main dans le test.

Termine par le bloc RAPPORT.
```

---

## Lot 8 — Production · Sonnet 5.5 · medium

```
Lis CLAUDE.md, puis SPEC.md §9 et §10.

Prépare la mise en production sur ce VPS sans toucher aux autres applis :
1. Vérifie docker-compose (limites mémoire, healthchecks, restart, secret Google monté en lecture seule, aucun port public hors 127.0.0.1:8095).
2. Finalise infra/nginx/bankroll.conf et donne-moi les commandes exactes pour l'inclure dans mon server block existant, tester (`nginx -t`) et recharger. Ne modifie pas toi-même la conf nginx de l'hôte.
3. infra/backup.sh (pg_dump quotidien, rotation 14 jours) + la ligne cron à ajouter.
4. Vérifie l'installation PWA (manifest, icônes, service worker servis sous /bankroll/) et le remember-me derrière HTTPS.
5. Checklist de mise en service dans le README.
Termine par le bloc RAPPORT avec la liste des commandes que je dois lancer moi-même.
```

---

## Lot 9 — Revue finale · Opus 5.5 · high

```
Tu n'as pas écrit ce code. Fais une revue critique complète du dépôt par rapport à SPEC.md et CLAUDE.md, sans rien modifier d'abord :
1. Exactitude des calculs d'argent (§5) : relis chaque formule, cherche les erreurs d'arrondi, de signe, de freebet, de cash out.
2. Sécurité (§9) : routes non protégées, CSRF, cookies, secrets, logs, en-têtes nginx.
3. Import (§7) : cas de lignes cassées, doublons, écrasement de corrections manuelles.
4. UX mobile de « Nouveau ticket » : nombre de taps, lisibilité.
5. Écarts avec la spec et code mort.
Rends un tableau des constats classés par gravité (bloquant / important / mineur) avec fichier et ligne, puis propose les corrections. N'applique que les bloquants après mon accord.
```
