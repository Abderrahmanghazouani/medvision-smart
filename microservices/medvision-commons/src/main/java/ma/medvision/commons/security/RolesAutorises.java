package ma.medvision.commons.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * À poser sur une méthode de contrôleur : seuls ces rôles peuvent l'appeler.
 * Sans X-User-Id : 401. Avec un X-User-Id mais aucun de ces rôles : 403.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RolesAutorises {
    Role[] value();
}
