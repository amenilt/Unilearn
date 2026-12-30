# Image Docker de MS5 Duels (Node.js)
FROM node:20-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --omit=dev
COPY src ./src
RUN mkdir -p /app/logs
EXPOSE 8085
CMD ["node", "src/index.js"]
