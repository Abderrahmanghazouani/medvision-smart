# MedVision Smart — Frontend (Angular 22)

Interface web de la plateforme. Elle ne parle qu'à l'**API Gateway** (`/api/v1/...`).

## Lancer en local

Prérequis : Node 22+ ; l'infrastructure Docker, `auth-service` (8081) et `api-gateway` (8080) démarrés.

```bash
npm install
npm start          # http://localhost:4200 — /api est relayé vers la Gateway (proxy.conf.json)
npm test           # tests unitaires (Vitest)
npm run build      # build de production dans dist/
```

## Organisation

```
src/app/
  core/        services uniques : auth (JWT en mémoire), intercepteurs, gardes, thème, notifications
  shared/      composants réutilisables sans logique métier (alert, badge, empty-state, ...)
  layout/      coque : menu latéral repliable, barre du haut, fil d'Ariane
  features/    une page = un dossier, chargé à la demande (lazy loading)
src/styles/    design system : jetons (couleurs, espacements...), base, composants CSS
```

## Choix importants

- **JWT d'accès en mémoire** (signal), jamais dans le stockage du navigateur ; le refresh token en `sessionStorage`.
- **Intercepteurs** : `errorInterceptor` (extérieur) convertit les erreurs en `ApiError` ; `authInterceptor` ajoute le `Bearer` et, sur un 401, rafraîchit le jeton une seule fois puis rejoue la requête.
- **Gardes** : `authGuard` (connecté), `roleGuard` (rôle ADMIN), `guestGuard` (page de connexion). Ce n'est qu'un confort : la vraie sécurité est dans la Gateway.
- Les pages métier non encore branchées affichent un état « en cours d'intégration », jamais de fausses données.
