-- =====================================================================
-- auth-service : V1 - création des tables de auth_db
-- Aligné sur le dossier de conception (er_1.puml, cl_auth.puml).
-- Ajout : echecs_connexion et bloque_jusqua pour le blocage après
-- 5 échecs (UC-04, variante 2b : réponse 423).
-- =====================================================================

CREATE TABLE utilisateur (
    id                 UUID          PRIMARY KEY,
    email              VARCHAR(255)  NOT NULL UNIQUE,
    mot_de_passe_hash  VARCHAR(100)  NOT NULL,              -- BCrypt, jamais en clair
    nom_affiche        VARCHAR(100)  NOT NULL,
    actif              BOOLEAN       NOT NULL DEFAULT TRUE,
    echecs_connexion   INTEGER       NOT NULL DEFAULT 0,
    bloque_jusqua      TIMESTAMPTZ,
    date_creation      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    derniere_connexion TIMESTAMPTZ
);

CREATE TABLE role (
    id   BIGSERIAL    PRIMARY KEY,
    nom  VARCHAR(20)  NOT NULL UNIQUE
);

CREATE TABLE utilisateur_role (
    utilisateur_id UUID   NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
    role_id        BIGINT NOT NULL REFERENCES role(id),
    PRIMARY KEY (utilisateur_id, role_id)
);

CREATE TABLE jeton_rafraichissement (
    id              UUID          PRIMARY KEY,
    utilisateur_id  UUID          NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
    valeur_hash     VARCHAR(100)  NOT NULL UNIQUE,          -- SHA-256 du jeton, jamais le jeton lui-même
    expiration      TIMESTAMPTZ   NOT NULL,
    revoque         BOOLEAN       NOT NULL DEFAULT FALSE,
    date_creation   TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_jeton_utilisateur ON jeton_rafraichissement(utilisateur_id);

-- Données de référence
INSERT INTO role (nom) VALUES ('RADIOLOGUE'), ('ADMIN');
