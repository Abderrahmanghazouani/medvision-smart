package ma.medvision.review.security;

/** Les rôles émis par auth-service (même liste que NomRole), transmis par la Gateway dans X-User-Roles. */
public enum Role {
    RADIOLOGUE,
    ADMIN
}
