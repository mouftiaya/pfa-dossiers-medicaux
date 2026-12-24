# Version 10 – allergies, doublons de patients, mesures historisées, résumé patient

Trois notions restent séparées :
1. **Dossier patient** (patient-service) : identité, CIN, coordonnées, allergies.
2. **Observations de consultation** (consultation-service) : une série de mesures par consultation, jamais écrasée par une autre.
3. **Tableau de bord patient** : un endpoint dédié qui ne renvoie que poids, taille, IMC et date.

## 1. Allergies (patient-service)
- Table `patient_allergies` (patient, code catalogue ou texte libre, nom, catégorie, réaction, gravité MILD/MODERATE/SEVERE, confirmée ou déclarée par le patient).
- `patients.allergy_status` : `UNKNOWN` (non renseigné), `NONE_KNOWN` (aucune allergie connue, explicite) ou `KNOWN`. Rien n'est jamais ajouté automatiquement.
- Catalogue de départ (24 entrées, 4 catégories) dans `AllergyCatalogue` (extensible : une ligne) ; `GET /api/patients/allergy-catalogue`.
- Les allergies sont renvoyées dans `allergyEntries` à chaque lecture du dossier. L'ancien champ texte `allergies` est conservé et synchronisé (AI, endpoint interne, anciens écrans).
- `allergyEntries` absent = allergies inchangées (anciens clients) ; liste vide = aucune sélection.

## 2. Doublons de patients
- Nouveau champ `cin` (facultatif, normalisé, **index unique** ; vide = null donc jamais en collision).
- Règles (`DuplicateRules`) : même CIN → **bloqué** ; même nom + prénom + date de naissance : CIN différents → autorisé ; téléphone ou e-mail identique → **bloqué** ; sinon (rien à comparer ou coordonnées différentes) → **avertissement** à confirmer ; même nom mais autre date de naissance → autorisé. Le nom seul n'est jamais un critère. Accents, casse, tirets et format de téléphone sont ignorés.
- Réponse 409 : `{code: DUPLICATE_PATIENT | POSSIBLE_DUPLICATE, message, existingPatients:[{id,…}]}`. Pour `POSSIBLE_DUPLICATE`, renvoyer la requête avec `confirmPossibleDuplicate: true`. Aucune fusion automatique.
- Concurrence : verrou par clé d'identité autour de « vérifier puis enregistrer » (une seule instance de patient-service) + index unique sur le CIN comme garantie en base.

## 3. Mesures historisées (consultation-service)
- Tables `patient_observations` (une ligne par consultation : patient, consultation, date, auteur, validée) et `patient_observation_values` (paramètre, valeur à pleine précision, unité). Un nouveau paramètre = une ligne dans l'enum `ObservationParameter`, sans changement de schéma.
- Paramètres : poids (kg), taille (cm, unité interne unique), IMC, tension systolique/diastolique, fréquence cardiaque, glycémie capillaire.
- Les mesures sont saisies via `PUT /api/consultations/{id}/clinical` (champs existants) : elles créent/mettent à jour **l'observation de cette consultation uniquement**. Une consultation validée est figée ; les mesures des autres visites ne sont jamais touchées.
- IMC = kg / m², calculé côté serveur à partir du poids et de la taille **de la même observation** (pas de reprise silencieuse d'une ancienne taille) ; stocké en pleine précision, affiché arrondi à 0,1.
- Valeurs invraisemblables ou tension mal formée : refus 400 (rien n'est ignoré en silence).

| Endpoint | Rôle | Contenu |
|---|---|---|
| `GET /api/observations?patientId=` | DOCTOR | historique complet, du plus ancien au plus récent |
| `GET /api/observations/latest?patientId=` | DOCTOR | dernières mesures (404 si aucune) |
| `GET /api/observations/parameter?patientId=&name=WEIGHT` | DOCTOR | évolution d'un paramètre |
| `GET /api/observations/compare?patientId=[&previousId=&currentId=]` | DOCTOR | dernière vs précédente (ou deux choisies) avec variations |
| `GET /api/consultations/{id}/observation` | DOCTOR | mesures de cette consultation |
| `GET /api/observations/mine/summary` | PATIENT | poids, taille, IMC, date (consultations **validées** seulement) |

## 4. Résumé patient
L'identifiant vient du jeton (claim `patientId`), jamais d'un paramètre : un patient ne peut pas lire un autre patient ni modifier une mesure (aucun endpoint d'écriture pour lui). Sans mesure validée : `hasData: false` (état vide, aucune valeur inventée). Les notes cliniques ne sont jamais renvoyées.

## Front (frontend-v10.zip, à copier dans `frontend/`)
`allergy-select.component.ts` (liste cherchable à choix multiples, « Autre » en texte libre, retrait, « non renseigné » ≠ « aucune connue »), formulaire de création/édition (CIN, allergies), avertissement de doublon avec lien vers le dossier existant, panneau « Mesures et évolution » (médecin), carte « Mes mesures » dans l'espace patient (rafraîchie chaque minute).

## Vérifié / non vérifié
Exécuté ici (javac + exécuteur de tests de substitution) : **23 tests purs** — allergies (sans / une / plusieurs / hors catalogue / statuts / gravité), doublons (identique, même nom autre naissance, même nom + naissance + contacts différents, même CIN, CIN vide, accents, mise à jour), concurrence (16 enregistrements simultanés identiques → 1 accepté), IMC, historique, comparaison 1re/2e consultation, tension.
**Non vérifié** : compilation Spring et Angular, base de données réelle (l'index unique CIN, les cascades, la concurrence réelle entre requêtes HTTP), tests d'intégration sur PostgreSQL, accès patient aux endpoints (sécurité). Lancez `mvn -q test`, puis `ng build`.

## Limites connues
- Le verrou anti-doublon est local à l'instance ; plusieurs instances s'appuient sur l'index unique du CIN seulement.
- Les observations d'anciennes consultations (avant V10) n'existent pas : l'historique démarre à la première sauvegarde clinique.
- Le panneau front de mesures passe par l'endpoint clinique ; il relit le dossier clinique pour ne pas effacer les autres champs.
- L'assistante n'a pas accès à l'historique des mesures (données cliniques réservées au médecin).
