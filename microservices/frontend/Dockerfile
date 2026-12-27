# frontend : image Docker en deux étapes
# À construire depuis le dossier microservices/frontend :
#   docker build -t medvision/frontend microservices/frontend

# ---------- Étape 1 : compiler l'application Angular ----------
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

# ---------- Étape 2 : Nginx sert les fichiers statiques et relaie /api vers la Gateway ----------
FROM nginx:1.27-alpine
# Applique les correctifs de securite Alpine (failles CRITICAL vues par Trivy : openssl, brotli...)
RUN apk upgrade --no-cache
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
EXPOSE 80
