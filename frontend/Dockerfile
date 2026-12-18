# syntax=docker/dockerfile:1.7

FROM node:24.24.0-alpine3.25@sha256:deb5d6677935319519001805859a80efb24b45a7e9e291f574809f3b938eba6f AS builder
RUN apk add --no-cache --upgrade \
    'busybox>=1.38.0-r12' 'busybox-binsh>=1.38.0-r12' 'ssl_client>=1.38.0-r12'
WORKDIR /workspace
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts
COPY . .
RUN npm run build

FROM nginx/nginx-unprivileged:1.30.9-alpine@sha256:4d4a6da0f8f556d28219a23cf9560936a6c340575989adb5446e56847bf74829
# Alpine 3.24's fixed BusyBox packages are newer than the image's installed packages.
USER root
RUN apk add --no-cache --upgrade \
    'busybox>=1.37.0-r35' 'busybox-binsh>=1.37.0-r35' 'ssl_client>=1.37.0-r35'
USER 101
COPY docker/site.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /workspace/dist /usr/share/nginx/html
VOLUME ["/tmp"]
EXPOSE 8080
