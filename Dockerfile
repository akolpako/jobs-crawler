# syntax=docker/dockerfile:1

FROM node:26-alpine AS ui
WORKDIR /ui
COPY ui/package.json ui/package-lock.json ./
RUN npm ci
COPY ui/ ./
RUN npx ng build

FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /build
COPY .mvn/ .mvn/
COPY pom.xml ./
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src/ src/
COPY --from=ui /ui/dist/ui/browser/ ui/dist/ui/browser/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests

# curl-impersonate gives LinkedIn requests the TLS and HTTP/2 fingerprint of Chrome. The release has
# no checksum file: the SHA-256 here is the point of trust, raised by hand with the version (docs/development.md).
FROM alpine:3 AS curl-impersonate
ARG TARGETARCH
ARG CURL_IMPERSONATE_VERSION=2.4.2
ARG CURL_IMPERSONATE_SHA256_AMD64=aee33c289653a64201fe053545ad52cd3bbd94c7a93424fc08c6db569eb79f4f
ARG CURL_IMPERSONATE_SHA256_ARM64=34e49caa81d0c52d2460c30436d54b3030664fa197e53daf5b16e12701e12a7a
WORKDIR /curl
RUN set -eu; \
    case "$TARGETARCH" in \
      amd64) arch=x86_64; sum="$CURL_IMPERSONATE_SHA256_AMD64" ;; \
      arm64) arch=aarch64; sum="$CURL_IMPERSONATE_SHA256_ARM64" ;; \
      *) echo "no curl-impersonate for $TARGETARCH" >&2; exit 1 ;; \
    esac; \
    archive="curl-impersonate-v${CURL_IMPERSONATE_VERSION}.${arch}-linux-musl.tar.gz"; \
    wget -q -O "$archive" "https://github.com/lexiforest/curl-impersonate/releases/download/v${CURL_IMPERSONATE_VERSION}/$archive"; \
    echo "$sum  $archive" | sha256sum -c -; \
    mkdir licenses; \
    tar -xzf "$archive" curl-impersonate; \
    licenses=$(tar -tzf "$archive" | grep '^LICENSE') || { echo "no LICENSE files in $archive" >&2; exit 1; }; \
    tar -xzf "$archive" -C licenses $licenses; \
    apk add --no-cache binutils >/dev/null; \
    strip curl-impersonate; \
    chown -R 0:0 curl-impersonate licenses

FROM eclipse-temurin:25-jre-alpine
COPY --from=curl-impersonate /curl/curl-impersonate /usr/local/bin/curl-impersonate
COPY --from=curl-impersonate /curl/licenses/ /usr/local/share/licenses/curl-impersonate/
# The numbers are fixed: the master key on the volume is readable only by the user that wrote it, also after the base
# image changes. An empty named volume takes the owner and the mode of /secrets from the image.
RUN addgroup -S -g 101 app && adduser -S -u 100 -G app app && install -d -o app -g app -m 700 /secrets
USER app
WORKDIR /app
COPY --from=build /build/target/jobs-crawler.jar app.jar
EXPOSE 8731
ENTRYPOINT ["java", "-jar", "app.jar"]
