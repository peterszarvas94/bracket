FROM golang:1.26-alpine AS build
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY site/ ./site/
COPY starter/ ./starter/
RUN CGO_ENABLED=0 go build -trimpath -o /docs ./site

FROM alpine:3.23
WORKDIR /app
COPY --from=build /docs /usr/local/bin/docs
COPY --from=build /src/site ./site
COPY --from=build /src/starter/app ./starter/app
COPY COMPATIBILITY.md Package.swift ./
COPY assets/bracket.svg ./assets/
COPY Sources/ ./Sources/
COPY examples/ ./examples/
COPY android/ ./android/
USER 65534:65534
EXPOSE 8788
CMD ["docs"]
