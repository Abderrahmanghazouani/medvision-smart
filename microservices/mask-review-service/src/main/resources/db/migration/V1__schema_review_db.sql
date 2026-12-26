-- review_db : schéma initial de mask-review-service (dossier de conception, chapitre « Modèle de données »)

CREATE TABLE revue (
    id                      uuid           PRIMARY KEY,
    segmentation_id         uuid           NOT NULL UNIQUE,      -- une seule revue par segmentation
    exam_id                 uuid           NOT NULL,             -- id d'un AUTRE service : pas de clé étrangère
    modele                  varchar(10)    NOT NULL,
    masque_source_url       varchar(1000)  NOT NULL,
    statut                  varchar(10)    NOT NULL CHECK (statut IN ('EN_ATTENTE', 'VALIDEE', 'CORRIGEE', 'REJETEE')),
    date_creation           timestamptz    NOT NULL,
    date_derniere_decision  timestamptz,
    verrou                  int            NOT NULL DEFAULT 0    -- @Version : verrouillage optimiste
);
CREATE INDEX idx_revue_statut_exam ON revue (statut, exam_id);

-- Historique : une décision n'est jamais modifiée, chaque nouvelle décision a une nouvelle version
CREATE TABLE decision (
    id           uuid           PRIMARY KEY,
    revue_id     uuid           NOT NULL REFERENCES revue (id) ON DELETE CASCADE,
    type         varchar(10)    NOT NULL CHECK (type IN ('VALIDER', 'CORRIGER', 'REJETER')),
    commentaire  varchar(1000),
    auteur_id    uuid           NOT NULL,
    version      int            NOT NULL,
    date         timestamptz    NOT NULL,
    CONSTRAINT uq_decision_revue_version UNIQUE (revue_id, version)
);

-- Présent seulement pour une décision CORRIGER (0..1)
CREATE TABLE masque_corrige (
    id           uuid          PRIMARY KEY,
    decision_id  uuid          NOT NULL UNIQUE REFERENCES decision (id) ON DELETE CASCADE,
    object_key   varchar(255)  NOT NULL,
    largeur      int           NOT NULL,
    hauteur      int           NOT NULL
);

-- Idempotence du consommateur segmentation.terminee
CREATE TABLE evenement_traite (
    event_id         uuid         PRIMARY KEY,
    type             varchar(50)  NOT NULL,
    date_traitement  timestamptz  NOT NULL
);
