# Version 9 – cœur médical (consultation validée, ordonnance, demande d'analyses, compte rendu)

Backend uniquement (aucun fichier Angular modifié).

## Ce qui est livré
- **consultation-service**
  - Nouvelles tables (ajout seulement, aucune table existante modifiée) : `consultation_records`, `consultation_amendments`, `prescriptions`, `prescription_items`, `lab_requests`, `lab_request_items`, `laboratory_tests`, `medical_documents`.
  - Statut officiel DRAFT / VALIDATED / CANCELLED dans `consultation_records` ; les statuts V8 (SCHEDULED/IN_PROGRESS/COMPLETED/CANCELLED) sont conservés.
  - Consultation validée = non modifiable par les anciens endpoints (409) ; correction uniquement via `POST /amend` (motif obligatoire, instantané de l'ancienne version conservé, audit).
  - Catalogue d'analyses (7 catégories) créé au démarrage de façon idempotente ; l'administrateur peut ajouter, renommer, réordonner, désactiver (jamais supprimer).
  - 3 PDF distincts générés **sans bibliothèque externe** (`pdf/SimplePdf`) : ordonnance, demande d'analyses (catalogue complet, seules les analyses choisies par le médecin sont cochées), compte rendu (8 sections). Aperçu brouillon avec filigrane « BROUILLON ». Pas de PDF vide : scénarios A/B/C/D respectés.
  - Documents stockés dans un dossier privé (`documents.storage-dir`), nom UUID, SHA-256, versions (anciennes versions marquées remplacées), téléchargement uniquement via l'API avec contrôle d'accès.
- **patient-service** : `GET /internal/patients/{id}/identity` (clé interne), utilisé pour l'en-tête des PDF.
- **Gateway** : routes `/api/lab-catalogue/**` et `/api/documents/**`.
- **PostgreSQL par défaut** pour les 7 services avec base (profil `h2` pour garder l'ancien mode), `.env.example`, healthcheck et variables dans `docker-compose.yml`.

## Endpoints (tous via le gateway :8080)
| Méthode | URL | Rôles |
|---|---|---|
| GET/PUT | `/api/consultations/{id}/clinical` | DOCTOR |
| GET/PUT/DELETE | `/api/consultations/{id}/prescription` | DOCTOR |
| GET/PUT/DELETE | `/api/consultations/{id}/lab-request` | DOCTOR |
| POST | `/api/consultations/{id}/validate` | DOCTOR |
| POST | `/api/consultations/{id}/amend` `{reason}` | DOCTOR |
| GET | `/api/consultations/{id}/amendments`, `/documents` | DOCTOR |
| GET | `/api/consultations/{id}/documents/{CONSULTATION_REPORT, PRESCRIPTION, LAB_REQUEST}/preview` | DOCTOR |
| GET | `/api/lab-catalogue` (`?includeInactive=true` pour l'admin) | DOCTOR, ASSISTANT, ADMIN |
| POST, PUT `/{id}`, PATCH `/{id}/active` | `/api/lab-catalogue` | ADMIN |
| GET | `/api/documents?patientId=` | DOCTOR (toutes versions), ASSISTANT (validés et courants) |
| GET | `/api/documents/mine`, `/api/documents/{id}/download` | PATIENT (les siens, validés), DOCTOR, ASSISTANT |

## Flux
1. `PUT clinical` (brouillon, IMC calculé, jamais saisi) → 2. `PUT prescription` / `PUT lab-request` (codes du catalogue) → 3. `GET …/preview` → 4. `POST validate` → documents générés → 5. `GET /api/documents/{id}/download`.

## Configuration du cabinet
`cabinet.*` dans `application.yml` (variables `CABINET_*`). Les valeurs par défaut sont celles de votre maquette ; numéro d'inscription, signature et cachet ne sont jamais inventés : zone à signer/cacheter à la main.

## PostgreSQL
- `docker compose up -d`, puis démarrer les services. Les tables sont créées par Hibernate (`ddl-auto: update`, jamais `create`).
- Vos anciennes données H2 ne sont ni supprimées ni migrées : `SPRING_PROFILES_ACTIVE=h2` les relit. Un transfert H2 → PostgreSQL est une opération séparée, à faire à la demande.

## Vérifié / non vérifié
Vérifié (exécuté ici) : compilation `javac` du moteur PDF, du catalogue et des règles ; 17 tests unitaires (11 PDF dont « seules les analyses choisies sont cochées » + 6 règles métier) ; rendu visuel des 3 PDF.
**Non vérifié** (pas de Maven, Docker ni PostgreSQL ici) : compilation Spring des entités/dépôts/services/contrôleurs, démarrage, sécurité, PostgreSQL, `mvn test`. Lancez `mvn -q test` ; en cas d'erreur de compilation, envoyez-moi la sortie.

## Pas fait dans cette livraison
Flyway/Liquibase, Testcontainers, OCR et extraction étendue, RAG/pgvector, export CSV et mmol/L glycémie, notifications supplémentaires, activation de compte patient, Swagger.
