# syntax=docker/dockerfile:1
FROM golang:1.27.5-alpine AS source
WORKDIR /workspace
ENV CGO_ENABLED=0
COPY . .

FROM source AS test
CMD ["sh", "-c", "test -z \"$(gofmt -l . | tee /dev/stderr)\" && go vet ./... && go test -cover ./..."]

FROM source AS build
ARG VERSION=desarrollo
RUN for target in linux/amd64 linux/arm64 darwin/arm64 windows/amd64; do \
      os="${target%/*}"; arch="${target#*/}"; extension=""; \
      if [ "$os" = windows ]; then extension=.exe; fi; \
      GOOS="$os" GOARCH="$arch" go build -trimpath -ldflags "-s -w -X main.version=$VERSION" \
        -o "/dist/contractguard-$os-$arch$extension" . || exit 1; \
    done

# docker build --target binaries --output cli/dist cli
FROM scratch AS binaries
COPY --from=build /dist /

# Imagen para integración continua
FROM scratch AS runtime
ARG TARGETARCH
COPY --from=build /dist/contractguard-linux-${TARGETARCH} /contractguard
USER 65532
ENTRYPOINT ["/contractguard"]
