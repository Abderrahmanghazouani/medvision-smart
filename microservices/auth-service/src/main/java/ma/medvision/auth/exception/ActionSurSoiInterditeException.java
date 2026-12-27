package ma.medvision.auth.exception;

/**
 * Un administrateur ne peut ni désactiver son propre compte, ni retirer son propre rôle ADMIN :
 * sinon il pourrait se retrouver sans aucun accès d'administration (et l'application sans admin).
 */
public class ActionSurSoiInterditeException extends RuntimeException {
    public ActionSurSoiInterditeException(String message) {
        super(message);
    }
}
