-- exam_db : schéma initial d'exam-image-service (dossier de conception, chapitre « Modèle de données »)
-- Les énumérations sont stockées en texte, contrôlées par des contraintes CHECK.

CREATE TABLE examen (
    id              uuid         PRIMARY KEY,
    reference       varchar(20)  NOT NULL UNIQUE,
    jeu_donnees     varchar(10)  NOT NULL CHECK (jeu_donnees IN ('BUSI', 'KVASIR')),
    modalite        varchar(15)  NOT NULL CHECK (modalite IN ('ECHOGRAPHIE', 'COLOSCOPIE')),
    date_examen     date,
    commentaire     varchar(500),
    statut          varchar(10)  NOT NULL CHECK (statut IN ('CREE', 'SEGMENTE', 'VALIDE')),
    cree_par        uuid         NOT NULL,
    date_creation   timestamptz  NOT NULL
);

-- Index pour la liste filtrée GET /api/v1/exams?jeuDonnees=&statut=&du=&au=
CREATE INDEX idx_examen_jeu_statut_date ON examen (jeu_donnees, statut, date_creation);

-- Un examen contient exactement une image (relation 1--1 grâce à UNIQUE)
CREATE TABLE image (
    id                uuid          PRIMARY KEY,
    examen_id         uuid          NOT NULL UNIQUE REFERENCES examen (id) ON DELETE CASCADE,
    object_key        varchar(255)  NOT NULL,
    nom_fichier       varchar(255)  NOT NULL,
    type_mime         varchar(30)   NOT NULL,
    taille_octets     bigint        NOT NULL,
    largeur           int           NOT NULL,
    hauteur           int           NOT NULL,
    empreinte_sha256  char(64)      NOT NULL
);

-- Métadonnées libres et fictives (0..* par examen)
CREATE TABLE metadonnee (
    id          bigserial     PRIMARY KEY,
    examen_id   uuid          NOT NULL REFERENCES examen (id) ON DELETE CASCADE,
    cle         varchar(50)   NOT NULL,
    valeur      varchar(255)
);
CREATE INDEX idx_metadonnee_examen ON metadonnee (examen_id);

-- Idempotence des consommateurs RabbitMQ : un événement n'est traité qu'une fois
CREATE TABLE evenement_traite (
    event_id         uuid         PRIMARY KEY,
    type             varchar(50)  NOT NULL,
    date_traitement  timestamptz  NOT NULL
);
