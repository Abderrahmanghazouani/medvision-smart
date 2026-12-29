package ma.medvision.commons.security;

/** 401 : la Gateway n'a pas transmis l'identité de l'utilisateur. */
public class NonAuthentifieException extends RuntimeException {
    public NonAuthentifieException(String message) {
        super(message);
    }
}
