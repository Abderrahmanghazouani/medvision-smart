package ma.medvision.auth.exception;

import java.time.Instant;

public class CompteBloqueException extends RuntimeException {

    private final Instant jusqua;

    public CompteBloqueException(Instant jusqua) {
        super("Compte temporairement bloqué après plusieurs échecs de connexion.");
        this.jusqua = jusqua;
    }

    public Instant getJusqua() { return jusqua; }
}
