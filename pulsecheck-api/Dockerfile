FROM node:22-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --omit=dev
COPY src ./src
COPY server ./server
ENV NODE_ENV=production
USER node
CMD ["npm", "start"]
