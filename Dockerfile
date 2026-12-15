# F-042: Java 21 is the long term support release.
# F-044: every base image is pinned by digest, so a build is reproducible.

# Build stage
# The tag stays next to the digest, so Dependabot bumps the digest within the same tag.
FROM gradle:9.8.2-jdk21@sha256:85f8f572045bfb31874d66d7d8a2bd0c17d8cb9ad34b6a4d02f5d552b4b92c04 AS builder
WORKDIR /app
COPY . .
# .dockerignore excludes .git, so Gradle cannot derive the version from the tag. The release passes it.
ARG BUILD_VERSION=0.0.0-SNAPSHOT
RUN gradle :app:installDist --no-daemon -PqueueboxVersion=${BUILD_VERSION}

# Runtime stage
FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70
WORKDIR /app

# The base image lags the Alpine security branch, and a released image must not carry a known
# HIGH advisory that a patched package already fixes. This upgrades the TLS packages, libexpat,
# brotli-libs, musl, zlib, busybox and sqlite-libs only, so the rest of the image stays exactly as
# the pinned digest built it. Remove it once the pinned Temurin digest ships the fixed packages itself.
RUN apk --no-cache upgrade openssl libssl3 libcrypto3 libexpat brotli-libs musl musl-utils zlib \
    busybox busybox-binsh ssl_client sqlite-libs

# Copy built application
COPY --from=builder /app/app/build/install/app .

# Create non-root user
RUN addgroup -S queuebox && adduser -S queuebox -G queuebox

# The default capture state directory. Docker copies this ownership onto an empty named
# volume, so the non-root user can write the capture offsets. Chown a bind mount yourself.
RUN mkdir -p /var/lib/queuebox/capture && chown -R queuebox:queuebox /var/lib/queuebox

USER queuebox

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8080/health || exit 1

ENTRYPOINT ["./bin/app"]
