FROM node:24-alpine AS dependencies
WORKDIR /app
COPY package*.json ./
RUN npm ci --no-audit --no-fund

FROM dependencies AS development
COPY . .
CMD ["npm", "run", "start:docker"]

FROM dependencies AS build
COPY . .
RUN npm run build

FROM nginx:alpine AS presentation
COPY --from=build /app/dist/vag/browser /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

