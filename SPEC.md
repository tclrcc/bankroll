# SPEC — Bankroll (appli perso de gestion de bankroll paris sportifs)

> Cahier des charges de référence. Toute décision d'implémentation doit pouvoir se rattacher à une section de ce document. En cas de doute ou de contradiction : **demander à Tony, ne pas inventer**.

## 1. Contexte et objectif

Tony parie sur Betclic (foot, tennis, parfois rugby), depuis son téléphone Android, souvent moins d'une heure avant le match. Ses analyses sont produites par des skills Claude qui alimentent un Google Sheets « Journal de paris » (paris **proposés**). Les paris **réellement joués** ne sont tracés nulle part.

L'appli doit :
1. Enregistrer les tickets réellement joués (simples et combinés) **en moins de 20 secondes depuis le téléphone**.
2. Relier chaque sélection jouée au pari proposé dans le journal (ou la marquer « perso »).
3. Calculer la vraie bankroll, le bilan et le ROI, par type de ticket, marché, sport, origine (skill / perso), version de skill.
4. Faire respecter un cadre de mise : budget mensuel, unité, plafond par soirée, stop-loss.

Non-objectifs V1 : prédiction, calcul de value/edge/Kelly, conseils de mise automatiques, connexion au compte Betclic, multi-utilisateur.

## 2. Contraintes techniques

| Sujet | Choix |
|---|---|
| Backend | Java 25 (LTS ; 21 minimum), Spring Boot 4.x dernière stable, Maven |
| Persistance | PostgreSQL 17, Liquibase (changelogs YAML ou XML), Spring Data JPA |
| Frontend | Angular dernière stable : standalone, zoneless, signals, Reactive Forms, conventions Angular 20+ |
| PWA | `@angular/pwa` : manifest, service worker, installable sur l'écran d'accueil Android |
| Packaging | **Un seul conteneur** : le build Angular est embarqué dans le jar Spring Boot (resources/static) via build Docker multi-étapes |
| Déploiement | VPS OVH Ubuntu 26.04, Docker Compose (`bankroll-app` + `bankroll-db`), nginx **sur l'hôte** en reverse proxy HTTPS |
| URL | `https://<domaine>/bankroll/` → `server.servlet.context-path=/bankroll`, Angular `base-href=/bankroll/`, API sous `/bankroll/api/**` |
| Port | App liée à `127.0.0.1:8095` uniquement (jamais exposée directement) |
| APIs payantes | **Aucune**. Seule API externe : Google Sheets API (gratuite), lecture seule |
| Lecture de capture | Tesseract local (`tesseract-ocr`, `tesseract-ocr-fra`), installé dans l'image Docker et appelé dans un processus séparé (§13) |
| Langue | UI en français. Domaine métier nommé en français (`Ticket`, `Selection`, `StatutTicket`…), code technique en anglais |
| Montants | `BigDecimal` partout (jamais `double`), 2 décimales, arrondi HALF_UP. Cotes : 2 décimales minimum (stocker 3) |
| Dates | Fuseau `Europe/Paris`. Stockage `timestamptz` |

## 3. Glossaire

| Terme | Définition |
|---|---|
| **Ticket** | Un pari validé chez Betclic : simple (1 sélection) ou combiné (2+ sélections), avec une mise et une cote finale |
| **Sélection** | Une ligne d'un ticket : un match, un marché, un choix, une cote |
| **Proposition** | Un pari proposé par un skill, importé depuis le journal Google Sheets (lecture seule) |
| **Cote finale** | La cote **affichée par Betclic** sur le ticket (peut inclure un boost Multiboost). Jamais recalculée d'office |
| **Freebet** | Mise en crédits de jeu (« feebets » Betclic) : la mise ne coûte rien et n'est pas rendue ; seul le gain net est crédité |
| **Journée de jeu** | De 06:00 à 05:59 le lendemain (un pari posé à 00:30 compte dans la soirée de la veille) |
| **Unité** | Mise de référence, en € fixe ou en % de la bankroll au 1er du mois |
| **Origine** | `SKILL` (sélection liée à une proposition), `PERSO` (aucun lien), `MIXTE` (au niveau ticket : les deux) |

## 4. Modèle de données

### 4.1 `Parametres` (une seule ligne)
- `capitalInitial` (€), `dateDebut`
- `modeUnite` : `FIXE` | `POURCENTAGE` ; `valeurUnite` (€ ou %)
- `budgetDepotMensuel` (€, nullable)
- `plafondSoiree` (€ de mises cumulées sur une journée de jeu, nullable)
- `stopLossMensuel` (€ de perte nette sur le mois, nullable)
- `stopLossHebdo` (€, nullable)

### 4.2 `Mouvement` (argent réel entre la banque et le compte Betclic)
- `id`, `date`, `type` : `DEPOT` | `RETRAIT` | `FREEBET_RECU` | `AJUSTEMENT`
- `montant` (> 0), `commentaire`
- `depassementLimite` (bool, défaut `false`) + `motifDepassement` : renseignés quand un `DEPOT` dépasse le budget mensuel et que Tony l'accepte (§6) ; même contrainte que sur le ticket (motif obligatoire si `depassementLimite`).
- `FREEBET_RECU` alimente le solde freebet, pas la bankroll en €. `AJUSTEMENT` (signé) sert à recaler sur le solde réel Betclic.

### 4.3 `Ticket`
- `id`, `datePose` (timestamptz), `journeeJeu` (date calculée, cf. §3)
- `categorie` : référence vers `CategorieTicket` (liste éditable, cf. 4.6)
- `mise` (€ > 0), `freebet` (bool)
- `coteFinale` (≥ 1,01), `boost` (bool, informatif)
- `statut` : `EN_COURS` | `GAGNE` | `PERDU` | `REMBOURSE` | `CASH_OUT` | `ANNULE`
- `montantCashOut` (€, requis si `CASH_OUT`) ; un `CASH_OUT` ou `ANNULE` posé par erreur peut être annulé : `montantCashOut` est effacé et le statut recalculé depuis les sélections (§5.2)
- `gainCredite` (€, nullable) : **montant réellement crédité par Betclic** ; s'il est renseigné, il prime sur le calcul, mais **uniquement pour `GAGNE` et `REMBOURSE`**. Pour `PERDU`, `CASH_OUT`, `ANNULE` (et `EN_COURS`) il est ignoré, et il est remis à `null` dès que le statut dérivé n'est plus `GAGNE` ni `REMBOURSE`
- `gainNet` (calculé, persisté à chaque changement de statut)
- `depassementLimite` (bool) + `motifDepassement` (texte) — cf. §6
- `note` (texte libre), `ressenti` : `SUIVI_ANALYSE` | `CONTRE_ANALYSE` | `SANS_AVIS` (nullable)
- `origine` (calculée : SKILL / PERSO / MIXTE)
- `nbSelections` (calculé)

### 4.4 `Selection`
- `id`, `ticketId`, `ordre`
- `sport`, `competition`, `match`, `dateMatch` (nullable)
- `marche`, `choix`
- `cote` : **la cote réellement prise chez Betclic**, éditable à l'étape 2 (pré-remplie avec la cote du journal pour une sélection liée). C'est elle qui sert au pré-remplissage de la cote finale (§5.4) et aux statistiques par sélection.
- `coteProposee` (nullable) : snapshot de la cote du journal au moment de la liaison ; `null` pour une sélection perso. Elle ne change plus ensuite (migration : `coteProposee = cote` pour les sélections liées existantes).
- `famille` (texte, reprend la colonne « Famille » du journal si liée ; sinon choisie dans la liste des familles connues). Sélection perso lue sur une capture : « Buteur » ou « Décisif » si le marché le dit clairement, sinon vide (§13)
- `remplacant` (bool, défaut `false`) : variante « ou son remplaçant » des familles **Buteur** et **Décisif**. Quand elle est posée, le `choix` se termine par « (ou son remplaçant) » (ajouté une seule fois, retiré quand la variante est levée). Les statistiques par famille ventilent Buteur et Décisif selon ce drapeau (§8)
- `resultat` : `EN_ATTENTE` | `GAGNE` | `PERDU` | `ANNULE`
- `resultatImporte` (bool : résultat repris automatiquement du journal)
- `propositionId` (nullable) → origine `SKILL` si renseigné, sinon `PERSO`
- Snapshot : à la liaison, copier les champs de la proposition, `coteProposee` comprise (le journal peut changer ensuite)
- Si la proposition est déjà `G`/`P`/`R` au moment de la liaison (saisie après le match, ou ajout d'une sélection liée à un ticket existant), le résultat est reporté tout de suite avec `resultatImporte = true` (règle de §7).
- Un ticket se modifie avec ses sélections : ajout, suppression, correction (au moins une sélection) ; le statut, le gain net et l'origine sont recalculés.

### 4.5 `Proposition` (copie en lecture seule du journal)
Colonnes du Sheets « Journal de paris », onglet `Journal`, ligne 1 = en-têtes (A→AE) :

| Col | En-tête | Champ |
|---|---|---|
| A | Date | `date` (jj/mm/aaaa) |
| B | Sport | `sport` |
| C | Compétition | `competition` |
| D | Match | `match` |
| E | Marché | `marche` |
| F | Sélection | `choix` |
| G | Cote prise | `cote` |
| N | Résultat (G/P/R) | `resultat` (G=gagné, P=perdu, R=remboursé, vide=en attente) |
| Q | Commentaire | `commentaire` |
| S | Surface | `surface` (tennis) |
| T | Niveau | `niveauCompetition` |
| AA | Statut | `statutProposition` : Principal, Alternative, Joueur, Score exact, Grosse cote, Retiré… (texte libre, ne pas figer en enum) |
| AB | Niveau du pari | `niveauPari` : ✅ ⚠️ 🎯 🚀 Fort Moyen Faible… (texte libre) |
| AC | Version skill | `versionSkill` (« Skill v1 », « Skill v2 », « Skill v3 »…) |
| AD | Famille | `famille` (Buts du match, Buts par équipe, Mi-temps, Résultat, Combiné, Buteur, Décisif, Score exact, Jeux, 1er set, Vainqueur et sets, Service et breaks…) |

Les autres colonnes (H–M, O, P, R, U–Z, AE) sont **ignorées** en V1 (ne pas importer edge/value/CLV).

Champs techniques : `cleStable`, `ligneSource` (informatif), `vueAuDernierImport` (bool), `importeLe`.

**Clé stable** (le journal n'a pas d'ID) : `sha256(normalise(date|sport|match|marche|choix|versionSkill))` + suffixe d'occurrence si doublon exact. `normalise` = trim, minuscules, espaces multiples réduits, accents conservés. Le numéro de ligne n'est **pas** une clé (Tony peut trier ou insérer).

### 4.6 `CategorieTicket` (liste éditable, valeurs initiales)
`Confiance`, `Phare`, `Fun`, `Giga fun`, `Pour vibrer`, `Ticket global`, `Joueurs / buteurs`, `Scores exacts`, `Simple belle cote`, `Autre`. Champs : `libelle`, `ordre`, `active`.

## 5. Règles de calcul (cœur métier — à couvrir à 100 % par des tests unitaires sans Spring)

### 5.1 Gain net d'un ticket
| Statut | Mise réelle | Freebet |
|---|---|---|
| `GAGNE` | `mise × coteFinale − mise` | `mise × (coteFinale − 1)` (identique en valeur, mais la mise ne sort pas de la bankroll) |
| `PERDU` | `−mise` | `0` |
| `CASH_OUT` | `montantCashOut − mise` | `montantCashOut` |
| `REMBOURSE` / `ANNULE` | `0` | `0` |
| `EN_COURS` | non compté | non compté |

Si `gainCredite` est renseigné **et que le statut est `GAGNE` ou `REMBOURSE`** : `gainNet = gainCredite − mise` (mise réelle) ou `gainCredite` (freebet). `gainCredite` = montant total crédité par Betclic (mise incluse pour une mise réelle). Pour `PERDU`, `CASH_OUT` et `ANNULE` il est ignoré (gain net = règle du tableau) et effacé : saisir un `gainCredite` puis passer une sélection à `PERDU` donne −mise et `gainCredite = null`.

### 5.2 Statut dérivé des sélections
Recalculé à chaque mise à jour de sélection, **sauf** si le statut a été posé manuellement à `CASH_OUT` ou `ANNULE` :
- au moins une sélection `PERDU` → `PERDU`
- sinon, au moins une `EN_ATTENTE` → `EN_COURS`
- sinon toutes `ANNULE` → `REMBOURSE`
- sinon (que des `GAGNE` et `ANNULE`) → `GAGNE`

### 5.3 Combiné avec sélection(s) annulée(s)
Une sélection `ANNULE` compte pour une cote de 1. L'appli **propose** une cote recalculée = `coteFinale / Π(cotes annulées)` (approximation, le boost peut changer), l'affiche comme « estimée », et invite Tony à saisir `gainCredite` si le montant Betclic diffère. Ne jamais l'appliquer sans affichage.

### 5.4 Cote pré-remplie à la saisie
Produit des cotes **réellement prises** des sélections (§4.4 `cote`), arrondi à 2 décimales, **éditable** (Betclic peut afficher autre chose : boost, arrondis). La valeur enregistrée est celle saisie ; une cote finale saisie à la main n'est jamais écrasée par un recalcul. Pour un simple, la cote de la sélection et la cote finale restent synchronisées dans les deux sens.

### 5.5 Bankroll
- `bankrollCourante = capitalInitial + Σ DEPOT − Σ RETRAIT + Σ AJUSTEMENT + Σ gainNet (tickets réglés)`
- `misesEngagees = Σ mise des tickets EN_COURS non freebet`
- `disponible = bankrollCourante − misesEngagees`
- `soldeFreebet = Σ FREEBET_RECU − Σ mise des tickets freebet`, **hors tickets `REMBOURSE` ou `ANNULE`** (le freebet est recrédité par Betclic : il n'est pas déduit du solde)
- `unite` = `valeurUnite` (FIXE) ou `bankrollCourante au 1er du mois × valeurUnite %` (POURCENTAGE), arrondie à 0,50 € **au plus proche (HALF_UP)** : 5,10 → 5,00 ; 5,25 → 5,50

### 5.6 Statistiques (tickets réglés uniquement, freebets exclus du ROI)
- `ROI = Σ gainNet / Σ mise` ; `taux de réussite tickets = nb GAGNE / nb (GAGNE + PERDU + CASH_OUT)`
- `taux de réussite sélections = nb GAGNE / nb (GAGNE + PERDU)` (les annulées sont exclues)
- **Sélection fatale** : dans un combiné `PERDU`, une sélection est « fatale seule » si c'est **la seule** `PERDU` du ticket. Compter par famille / marché / statut de proposition → « qui fait tomber mes combinés ».
- **Comparaison théorique** : pour une période, gain théorique si Tony avait joué chaque proposition `Principal` en simple à 1 unité (à partir du résultat G/P/R et de la cote du journal), comparé au gain réel.

## 6. Cadre de mise et alertes

| Règle | Déclencheur | Comportement |
|---|---|---|
| Plafond soirée | `Σ mises (journée de jeu) + nouvelle mise > plafondSoiree` | Bandeau rouge dans le formulaire ; enregistrement possible **seulement** en cochant « Je dépasse volontairement ma limite » + motif obligatoire → `depassementLimite = true` |
| Stop-loss hebdo / mensuel | perte nette de la période ≥ seuil | Même mécanisme + bandeau permanent sur l'accueil jusqu'à la fin de la période |
| Budget dépôts | `Σ DEPOT du mois > budgetDepotMensuel` | Alerte à la saisie du dépôt, même mécanisme |
| Mise > 5 unités | `mise > 5 × unite` | Avertissement orange (non bloquant) |

À la **modification** d'un ticket non freebet, le cadre est revérifié (le ticket lui-même exclu des existants) si la mise augmente, si la journée de jeu change ou si le ticket cesse d'être freebet ; même mécanisme case + motif. Le budget dépôts est aussi revérifié à la modification d'un mouvement (lui-même exclu) ; le drapeau `depassementLimite` du mouvement reflète l'état courant.

Les freebets ne comptent pas dans le plafond soirée ni dans le stop-loss. Le tableau de bord affiche le nombre de dépassements du mois.

## 7. Import du journal Google Sheets

- Authentification : **compte de service Google** (gratuit). Fichier JSON monté en lecture seule dans le conteneur (`/run/secrets/google-sa.json`), **jamais dans Git**. Tony partage le Sheets avec l'email du compte de service en **Lecteur**.
- ID du Sheets et nom d'onglet en configuration (variables d'environnement `JOURNAL_SHEET_ID`, `JOURNAL_SHEET_TAB=Journal`).
- Lecture `Journal!A2:AE` avec `valueRenderOption=UNFORMATTED_VALUE` et `dateTimeRenderOption=FORMATTED_STRING`. Parseur **tolérant** : nombres en `1.5` ou `"1,50"`, dates `jj/mm/aaaa`, cellules vides, lignes incomplètes (sans date ou sans match → ignorées et comptées dans le rapport).
- Déclenchement : bouton « Synchroniser » + tâche planifiée toutes les 30 min de 10h à 01h (configurable).
- Upsert par `cleStable`. Proposition absente du dernier import → `vueAuDernierImport = false` (jamais supprimée si une sélection y est liée).
- **Résultats** : quand une proposition passe à G/P/R et qu'une sélection liée est `EN_ATTENTE` **ou** a `resultatImporte = true`, appliquer G→`GAGNE`, P→`PERDU`, R→`ANNULE`, avec `resultatImporte = true` (le journal peut corriger sa propre erreur, ex. G → P). Tony peut corriger : une modification manuelle met `resultatImporte = false` et n'est plus jamais écrasée par un import ultérieur. Une proposition revenue à « en attente » (cellule vidée) ne modifie rien.
- Rapport d'import conservé (date, lignes lues, créées, mises à jour, ignorées + raisons) et visible dans l'UI.
- **Aucune écriture dans le Sheets en V1.**

## 8. Écrans (mobile d'abord, 360–412 px de large ; desktop = même écran élargi)

| Écran | Contenu |
|---|---|
| **Accueil** | Bankroll courante, disponible, mises engagées, solde freebet, unité du mois, bilan du jour / semaine / mois, bandeaux d'alerte, bouton flottant « + Ticket », raccourci « À régler (n) » |
| **Nouveau ticket** (cœur de l'appli) | En haut de l'étape 1 : lecture d'une capture Betclic (coller ou choisir une image), suivie d'un écran de vérification (§13). Étape 1 : propositions de la journée de jeu (± 1 jour), **groupées par match**, triées par heure ; filtre sport ; cases à cocher. **Tous les matchs sont pliés par défaut** : l'en-tête affiche le match, la compétition, le nombre de propositions et le nombre de cochées ; une flèche déplie, « Tout déplier / Tout replier » agit sur tous, un match reste déplié tant qu'il a une proposition cochée. Quand toutes les propositions d'un match ont un résultat G/P/R, le match passe dans une section repliée « Matchs terminés (n) » en bas de liste. Une proposition déjà dans un ticket non annulé porte le badge « Jouée ×n » et sa ligne est grisée, mais reste cochable (même sélection en simple et en combiné). Bouton « + Sélection perso » (match avec autocomplétion sur les matchs du jour, marché, choix, cote). Étape 2 : chaque sélection affiche sa **cote prise**, éditable, pré-remplie avec la cote du journal (« Cote du journal : x » quand elle diffère) ; pour les familles Buteur et Décisif, une bascule « + remplaçant » ajoute « (ou son remplaçant) » au choix, pose `remplacant = true` et met le focus sur la cote ; cote finale pré-remplie (§5.4), mise (raccourcis : 0,25 u · 0,5 u · 1 u · 2 u · 5 € · 10 €, les fractions d'unité arrondies au centime HALF_UP ; 1 u par défaut), catégorie (dernière utilisée par défaut), freebet, ressenti, note. Enregistrer. **Objectif : ≤ 20 s ; combiné de 3 propositions de matchs différents en 6 taps sur l'écran (« Tout déplier », 3 cases, Continuer, Enregistrer), 7 depuis « + Ticket »** (le pliage par défaut coûte un tap par rapport à la version précédente : 5 / 6) |
| **À régler** | Tickets `EN_COURS`, sélections avec boutons G / P / A en un tap, cash out. Le gain crédité n'est pas affiché d'emblée : lien « Corriger le gain » (ouvert d'emblée si un montant est déjà enregistré) vers le champ « Montant versé par Betclic (si différent) » avec l'aide « Seulement si Betclic a versé un autre montant que le calcul (boost, sélection annulée). Montant total versé, mise comprise. » (= `gainCredite`, §4.3) |
| **Historique** | Liste filtrable (période, catégorie, statut, sport, origine). Titre de ligne lisible : simple → « Match · choix » (« Lecce - Atalanta · Nikola Krstovic ») ; combiné → « Combiné (4) · Cagliari - Milan AC, Espanyol - Getafe +2 » (les deux premiers matchs distincts, puis le nombre de matchs restants) ; catégorie, heure, mise, cote et statut inchangés. **Réglage rapide** sur un ticket `EN_COURS` : boutons G / P / A sur la ligne pour un simple ; pour un combiné, la ligne se déplie avec les sélections et leurs boutons (même composant que « À régler »). Détail ticket, modification, suppression avec confirmation |
| **Stats** | Courbe de bankroll ; tableaux : par catégorie, par nombre de sélections (1, 2, 3, 4, 5+), par famille, par sport, par origine, par ressenti, par version de skill, par niveau de pari ; « sélections fatales » ; comparaison théorique (§5.6). Période sélectionnable. Dans les tableaux par famille (et les sélections fatales par famille), **Buteur et Décisif sont ventilés par remplaçant** : « Buteur · avec remplaçant » / « Buteur · sans remplaçant » (idem Décisif) |
| **Mouvements** | Dépôts, retraits, freebets reçus, ajustements |
| **Paramètres** | §4.1, catégories, état et rapport du dernier import, bouton Synchroniser |

UI sobre, lisible au soleil, thème sombre par défaut. Montants : vert positif, rouge négatif, toujours avec signe. Format français (`1 234,50 €`, `1,85`).

## 9. Sécurité

- Exposé sur Internet ⇒ authentification obligatoire sur **tout** sauf la page de connexion et les fichiers statiques du shell.
- Un seul utilisateur. Identifiant + hash BCrypt fournis par variables d'environnement (`APP_USER`, `APP_PASSWORD_HASH`), jamais en clair dans le dépôt.
- Spring Security : connexion par formulaire, session cookie `HttpOnly`, `Secure`, `SameSite=Lax`, remember-me 30 jours (usage téléphone), CSRF activé avec cookie compatible Angular.
- Limitation des tentatives de connexion (ex. 5 / 15 min par IP, via un filtre simple ou fail2ban sur les logs).
- Aucune donnée sensible dans les URLs. Aucun secret dans les logs.
- Captures : l'image est traitée en mémoire puis jetée, jamais écrite sur disque. Ni l'image ni le texte lu ne vont dans les logs (§13).
- Le dépôt Git peut être public : `.env`, `secrets/`, dumps exclus par `.gitignore`.

## 10. Exploitation

- `docker-compose.yml` : `bankroll-db` (postgres:17, volume nommé, aucun port publié) et `bankroll-app` (`127.0.0.1:8095:8080`), healthchecks, `restart: unless-stopped`, limites mémoire raisonnables (app ≈ 512 Mo, db ≈ 256 Mo ; le VPS a ~11 Go partagés).
- Fichier `infra/nginx/bankroll.conf` : `location /bankroll/` → `proxy_pass http://127.0.0.1:8095;` avec en-têtes `X-Forwarded-*`, `client_max_body_size 6m` et `proxy_request_buffering off` (captures, §13). Ce fichier est **copié** dans `/etc/nginx/snippets/bankroll-location.conf` : le recopier après chaque modification. Spring : `server.forward-headers-strategy=framework`.
- Sauvegarde : script `infra/backup.sh` (pg_dump quotidien via cron hôte, rotation 14 jours) dans un dossier couvert par le backup OVH.
- Actuator : `health` seulement, non exposé publiquement hors `/bankroll/api/health`.
- Angular : routes inconnues hors `/api/**` renvoyées vers `index.html`.

## 11. Qualité

- Tests unitaires du domaine (§5, §6, clé stable, parseur du journal) **sans Spring**, cas listés en annexe A.
- Tests d'intégration API avec Testcontainers PostgreSQL.
- Lecture de capture : les captures réelles de `backend/src/test/resources/captures/` sont lues par le vrai Tesseract, et toutes les valeurs attendues sont vérifiées. Tesseract et son français sont requis sur la machine de test : s'ils manquent, les tests échouent.
- Front : tests des calculs de pré-remplissage et du formulaire « Nouveau ticket ».
- Conventional Commits. README avec lancement local, variables d'environnement, déploiement.

## 12. Hors V1 (V2 et plus)

1. Lecture d'une capture : fait, voir §13 (sauf le partage depuis Android).
2. Export CSV / Excel.
3. Turf (Solo, Duo, Tertio).
4. Écriture dans le journal (colonne « Joué »).
5. Lecture de la bankroll par le skill « ticket-de-la-soirée ».

## 13. Lecture d'une capture Betclic

Tony fournit une capture de son ticket, l'appli pré-remplit « Nouveau ticket ». **Tony vérifie et valide toujours** : la lecture n'enregistre rien. Usage principal : PC (Ctrl+V).

### 13.1 Réception
- `POST /api/captures/lecture` : session + CSRF, image dans le **corps brut** (pas de multipart, qui passerait par un fichier temporaire).
- PNG et JPEG seulement, 5 Mo et 12 Mpx au maximum. Le format est vérifié sur le contenu, les dimensions avant de décoder les pixels.
- **L'image n'est jamais stockée** : elle est traitée en mémoire puis jetée, et nginx la transmet sans l'écrire sur disque. Les logs ne gardent que la taille, la durée et le nombre de sélections.
- Erreurs `ProblemDetail` : 413 (trop lourde), 415 (autre format), 422 `capture-illisible` (image abîmée, trop grande ou sans ticket lisible), 503 `lecture-indisponible` (Tesseract absent, occupé ou plus de 10 s par passe).

### 13.2 Moteur
- Interface `LecteurCapture` : image → **ticket structuré**, pour pouvoir brancher un autre moteur plus tard (modèle de vision, par exemple). Seule implémentation : Tesseract local.
- Tesseract tourne dans un processus séparé (image par stdin, mots et positions par stdout, sans fichier temporaire), une lecture à la fois. `choom` le désigne comme premier processus à arrêter si la mémoire manque.
- Prétraitement : la pastille sombre du score est effacée, seul le canal rouge est gardé (cadres, minute et fond jaune deviennent presque blancs), puis l'image est agrandie (× 3 sous 800 px de large, × 2 sous 1400 px, sinon × 1).
- **Seconde passe** à une autre échelle si la première laisse un doute. La lecture la plus complète est gardée. Un doute de confiance est levé si les deux passes lisent la même valeur ; une différence entre les passes crée un doute.

### 13.3 Lecture du ticket
- En-tête « Simple » ou « Combiné (n) », puis les sélections (choix, marché, cote à droite, encadré du match), puis « Cote totale », « Mise » et « Gains possibles ». Sans en-tête ni aucun de ces libellés, l'image n'est pas un ticket. Si elle contient plusieurs tickets, seul le premier est lu (avertissement).
- Les repères viennent du contenu (hauteur du texte, libellés, montants), jamais de la taille de l'image.
- **Encadré du match** : « A 0 - 1 B » en direct (score, minute et buteurs ignorés) ; avant le match, « A - B » ou deux noms séparés par une heure ou une date. Seul un tiret entouré d'espaces sépare deux équipes.
- Nombres : Betclic affiche toujours 2 décimales (« 225 » → 2,25). Dans un nombre, les lettres qui ressemblent à un chiffre sont corrigées (O → 0). Une cote < 1,01 est refusée.
- Textes : les scores exacts s'écrivent « 1 - 0, 2 - 0 ou 3 - 0 ». Un petit vocabulaire corrige une lettre dans le **marché** (« Résuitat » → « Résultat »). Les noms d'équipes et de joueurs ne sont **jamais** corrigés.
- « + son remplaçant » ou « ou son remplaçant » → `remplacant = true` (§4.4).
- **Champs à vérifier** : absents, réparés (sauf si un contrôle les confirme), lus avec moins de 60 % de confiance (sauf si les deux passes concordent), lus différemment par les deux passes, ou de structure ambiguë.

### 13.4 Contrôles (non bloquants)
- Produit des cotes contre cote totale lue : avertissement si l'écart dépasse 2 % de la valeur lue (boost ou erreur de lecture).
- Mise × cote totale contre gains possibles : écart de plus de 2 % **et** de plus de 0,01 € (arrondi des petites mises).
- Nombre de sélections différent du n de l'en-tête ; plusieurs tickets sur la capture.

### 13.5 Rapprochement avec le journal
**Un lien faux est pire qu'un lien manqué** (l'import appliquerait le résultat d'un autre pari) : au moindre doute, la sélection reste perso et Tony peut la lier à la main. Candidats : propositions de la journée de jeu ± 1 jour encore présentes au journal.
1. **Match**, équipes dans l'ordre domicile / extérieur, sans accents, casse ni sigles (FC, AC…). Score d'une équipe = 70 % de couverture du nom le plus court + 30 % de Dice ; deux mots se correspondent à partir de 80 % (Levenshtein). Il faut **au moins 60 % par équipe, 75 % en moyenne et 10 points d'avance** sur un autre match. Équipe féminine, de jeunes ou réserve : doit être identique des deux côtés.
2. **Pari**, dans ce match. Doivent être **identiques** : période, plus / moins, oui / non, nombres, scores exacts (quel que soit leur ordre), équipe visée et type de marché (« remboursé si match nul », double chance, buteur, décisif, marchés combinés…). Joueurs : même nom de famille et prénoms compatibles. Puis **marché ≥ 60 %, choix ≥ 70 %, et 45 % × marché + 55 % × choix ≥ 75 %**. Deux paris différents à moins de 5 points : aucun lien. « Remplaçant » au journal mais pas sur la capture : aucun lien (l'inverse est la variante de §4.4).
3. Le même pari proposé plusieurs fois : non retirée d'abord, puis date la plus proche, puis ligne la plus récente. Une proposition n'est liée qu'à une seule sélection du ticket.
- Pari reconnu → sélection liée (origine `SKILL`), la cote lue devenant la cote prise (`cote`, §4.4) ; si elle est illisible, la cote du journal pré-remplit le champ, à vérifier. Sinon → sélection perso pré-remplie. Si seul le match est reconnu, elle reprend son nom, son sport et sa compétition du journal.

### 13.6 Écran
- **Étape 1** (création seulement) : boutons « Coller une capture » et « Choisir une image », avec l'astuce « Ctrl+V fonctionne partout sur cette page ». Ctrl+V n'est intercepté que si le presse-papiers contient une image (dans un champ de saisie, un collage qui contient du texte reste normal). En cas d'échec : message clair, saisie manuelle et brouillon conservés.
- **Vérification** : chaque sélection avec son lien (journal ou perso, modifiable parmi les propositions du match reconnu), les champs à vérifier surlignés, la cote totale, la mise et les avertissements, recalculés à chaque correction. « Continuer » est bloqué tant qu'un champ obligatoire manque. « Abandonner la lecture » rend la saisie d'avant.
- **Étape 2** habituelle : catégorie, cadre de mise et 409 inchangés. La cote totale et la mise lues comptent comme saisies à la main. Une mise illisible reste vide. Une cote totale illisible est pré-remplie avec le produit des cotes (§5.4), à vérifier. « Boost » n'est jamais coché d'office.

### 13.7 Limites
- **Non vérifié sur une vraie capture** : encadrés d'avant-match (textes construits seulement), captures de téléphone, thème sombre de Betclic, tennis et rugby, tickets avec boost ou freebet.
- Choix ou marché sur plusieurs lignes : la première est prise comme choix, les autres comme marché, et les deux champs sont à vérifier. Tennis : si Betclic inverse l'ordre des joueurs, le match n'est pas reconnu.
- **Partage Android : non fait.** Pistes techniques : un `share_target` dans le manifest (POST multipart) exige qu'un service worker reçoive l'image, car l'envoi du système n'a pas de jeton CSRF. Cela revient à envelopper celui d'Angular (un script qui traite ce POST puis fait `importScripts('./ngsw-worker.js')`), avec un risque pour la PWA à évaluer. L'image resterait en mémoire dans le service worker jusqu'à ce que la page l'envoie au serveur avec le jeton CSRF.

## Annexe A — Cas de test obligatoires

1. Simple gagné 10 € @ 1,85 → +8,50 €
2. Simple perdu 10 € → −10,00 €
3. Combiné 3 sélections gagné 5 € @ 4,62 → +18,10 €
4. Combiné 3 sélections, 1 perdue → statut PERDU, −5,00 €, sélection perdue « fatale seule »
5. Combiné 3 sélections, 2 perdues → aucune « fatale seule »
6. Combiné 3 sélections dont 1 annulée, 2 gagnées → GAGNE, cote estimée = coteFinale / cote annulée
7. Toutes annulées → REMBOURSE, 0 €
8. Freebet 10 € @ 2,00 gagné → +10,00 €, aucune sortie de bankroll
9. Freebet perdu → 0 €
10. Cash out 20 € sur mise 10 € → +10,00 €
11. `gainCredite` 47,30 € sur mise 10 € → +37,30 € (prime sur le calcul)
12. Pari posé le 28/11 à 00:40 → journée de jeu du 27/11
13. Plafond soirée 30 €, déjà 25 € misés, nouvelle mise 10 € → dépassement, refus sans case cochée + motif
14. Freebet ignoré dans le plafond soirée
15. Statut CASH_OUT manuel non écrasé par une mise à jour de sélection
16. Correction manuelle d'un résultat non écrasée par l'import suivant
17. Clé stable identique après tri du Sheets ; doublon exact → suffixe d'occurrence
18. Parseur : `"1,50"`, `1.5`, `"67,0%"`, cellule vide, ligne sans match
19. Unité POURCENTAGE 2 % d'une bankroll de 263 € → 5,26 € arrondi à 5,50 €
20. Freebet 10 € sur ticket REMBOURSE → solde freebet inchangé
21. Unité 5,10 € → 5,00 €
22. Cote proposée 1,83, cote prise 1,72 (« Nikola Krstovic (ou son remplaçant) »), simple 0,50 € gagné → +0,36 € ; la sélection est enregistrée à 1,72 et garde `coteProposee` = 1,83
23. Capture `combine-4.png` → Combiné (4), 59,35, mise 0,25 €, gains 14,84 €, et les 4 sélections exactes (Pavlidis : `remplacant = true`) ; aucun champ à vérifier, aucun avertissement
24. Capture `simple-braga.png` → Simple, mise 1,00 €, gains 1,40 €, « + de 0,5 » à 1,40
25. Encadrés « Casa Pia 0 - 1 Braga », « Casa Pia - Braga » et « Casa Pia 20:45 Braga » → « Casa Pia - Braga »
26. Journal du 30/11 : le score exact de Casa Pia - Braga est lié ; Cagliari et Espanyol restent perso, avec le match reconnu ; Benfica reste perso
27. « + de 0,5 » en 2e mi-temps pour Braga : lié ; la même ligne pour Casa Pia, en 1re mi-temps, en « - de » ou à 1,5 : jamais liée
28. Cote totale à plus de 2 % du produit des cotes → avertissement, pas à 2 % ; 0,10 € × 1,05 et 0,11 € de gains → aucun avertissement
