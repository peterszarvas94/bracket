FROM node:24-bookworm-slim AS web
WORKDIR /src/docs
COPY docs/package*.json ./
COPY docs/vendor/ ./vendor/
RUN npm ci
COPY docs/ ./
COPY COMPATIBILITY.md ../
COPY assets/bracket.svg ../assets/
COPY examples/kyoto/kyoto.hxml ../examples/kyoto/
ARG BASE_PATH
ARG DOCS_SITE
RUN npm run build

FROM golang:1.26-alpine AS build
WORKDIR /src
COPY go.mod go.sum ./
COPY site/ ./site/
COPY starter/ ./starter/
COPY Package.swift ./
COPY assets/bracket.svg ./assets/
COPY Sources/ ./Sources/
COPY ThirdParty/ ./ThirdParty/
COPY examples/ ./examples/
COPY android/ ./android/
COPY --from=web /src/docs/dist/ ./docs/dist/
ARG BASE_PATH
RUN go run ./site/stage && CGO_ENABLED=0 go build -tags embedded -trimpath -ldflags "-X main.basePath=${BASE_PATH}" -o /docs ./site

# Coolify runs its HTTP health check with /bin/sh and wget.
FROM alpine:3.23
COPY --from=build /docs /docs
USER 65534:65534
EXPOSE 8788
ENTRYPOINT ["/docs"]
