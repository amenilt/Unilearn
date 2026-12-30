# Image Docker du front Angular (2 etapes)
# 1) construire l'application Angular avec Node
FROM node:20-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npx ng build --configuration production

# 2) la servir avec Nginx (qui redirige aussi /api vers la Gateway)
FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/unilearn-front/browser /usr/share/nginx/html
EXPOSE 80
