# Version 11 – consultation complète → PDF immédiats (front + backend)

## Parcours médecin (dans la fiche patient)
1. Patient → **Nouvelle consultation** : formulaire A à H (consultation, antécédents, examen clinique, bilan biologique, évaluation, conduite à tenir, **médicaments** ajoutables/modifiables/supprimables, **analyses cochables** par catégorie + priorité, indication, instructions).
2. **Enregistrer la consultation et générer les documents** : enregistre la consultation, le contenu clinique, l'ordonnance (ou la supprime s'il n'y a aucun médicament), la demande d'analyses (idem), puis valide → le serveur génère et stocke les PDF.
3. Les cartes **Documents de la consultation** apparaissent aussitôt en haut : *Compte rendu* (toujours), *Ordonnance* (seulement s'il y a un médicament), *Demande d'analyses* (seulement si au moins une analyse est cochée). Chaque carte : **Aperçu**, **Télécharger PDF**, **Imprimer**.
4. **Enregistrer en brouillon** : mêmes enregistrements sans validation ; cartes « BROUILLON — non validé » avec aperçu filigrané.
5. Historique : **Détails et documents** (médecin et assistante) et **Ouvrir / modifier** (médecin). Une consultation validée est en lecture seule ; **Corriger cette consultation** (motif obligatoire, conservé) la repasse en brouillon, puis « Enregistrer » régénère les documents (nouvelle version).

## Sans doublon en cas d'échec
La consultation n'est créée qu'une fois (son identifiant est gardé dès la réponse). Si une étape échoue, le message nomme l'étape (« Échec de l'étape … Les documents n'ont pas été générés ») et le même bouton réessaie : chaque enregistrement remplace le contenu de la même consultation / ordonnance / demande. Si la validation a réussi mais que la réponse s'est perdue, le 409 « déjà validée » affiche simplement les documents.

## Identité du cabinet / médecin : plus rien en dur
Le nom du médecin, l'adresse, le téléphone, l'e-mail, le n° d'inscription viennent de `cabinet.*` (variables `CABINET_*`, voir `.env.example`). Une ligne non configurée n'est pas imprimée ; sans nom configuré, le compte du médecin est utilisé (`Dr. <compte>`). Les services Spring ne lisent pas `.env` : définissez les variables dans la fenêtre PowerShell qui lance les services (`$env:CABINET_DOCTOR = "Dr. Prénom Nom"`).

## Impression
« Imprimer » charge le PDF (récupéré avec le jeton, jamais une URL publique) dans un cadre et ouvre la boîte d'impression du navigateur ; l'aperçu a aussi un bouton Imprimer. Si le navigateur refuse, le PDF s'ouvre dans un onglet.

## Vérifié (exécuté)
- `ng build` du front : **compile** (v11), composants et gabarits compris.
- Test de bout en bout **dans Chrome** (Playwright) contre un **faux serveur API** qui applique les règles des endpoints : 24 contrôles OK — enregistrement avec échec simulé puis nouvel essai sans 2e consultation, 3 cartes, seules les 4 analyses cochées envoyées, scénarios 3/4/5/6, aperçu (blob PDF), téléchargement (PDF valide), impression (cadre blob créé), rechargement de page, rôle assistante, aucune erreur console.
- 25 tests Java purs (moteur PDF, règles métier, observations), dont un cabinet non configuré.

## NON vérifié
- Le **vrai backend Spring** (Maven Central inaccessible depuis mon environnement) : compilation, démarrage, sécurité, PostgreSQL, génération de PDF dans le service réel, persistance après redémarrage.
- La boîte d'impression réelle et le rendu imprimé (le test headless ne peut pas imprimer).
- Le build `production` du front (l'inlining des polices Google est bloqué ici ; le build `development` est vérifié).
