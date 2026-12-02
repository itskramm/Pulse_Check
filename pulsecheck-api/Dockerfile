FROM node:22-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --omit=dev --ignore-scripts
COPY src ./src
COPY server ./server
RUN chmod 644 ./server/prod-ca-2021.crt
ENV NODE_ENV=production
USER node
CMD ["npm", "start"]
