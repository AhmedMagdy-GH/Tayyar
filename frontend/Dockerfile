# syntax=docker/dockerfile:1.7

FROM alpine:3.24.4@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf AS builder
# Alpine packages Node.js separately from npm. Use the verified native pnpm release
# as the only package manager in the builder.
RUN apk add --no-cache --upgrade \
    'busybox>=1.37.0-r35' 'busybox-binsh>=1.37.0-r35' 'ssl_client>=1.37.0-r35' \
    'nodejs=24.24.0-r0' ca-certificates
COPY scripts/install-pnpm.sh /tmp/install-pnpm.sh
RUN sh /tmp/install-pnpm.sh /opt/pnpm musl && \
    test "$(node --version)" = v24.24.0 && ! command -v npm && ! command -v npx
ENV PATH="/opt/pnpm:${PATH}"
WORKDIR /workspace
COPY package.json pnpm-lock.yaml ./
RUN --mount=type=cache,target=/pnpm/store pnpm install --frozen-lockfile --ignore-scripts --store-dir /pnpm/store
COPY . .
RUN pnpm run build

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
