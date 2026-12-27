#!/usr/bin/env bash
# Build both Docker images for InvestLog from source:
#   - server: Spring Boot Cloud Native Buildpacks image (via Gradle)
#   - client: Vue SPA served by nginx (via docker build)
#
# Usage: ./build-from-source/build.sh (or: cd build-from-source && ./build.sh)
set -euo pipefail

cd "$(dirname "$0")"

# Load .env if present (for image tags); fall back to defaults otherwise.
if [ -f .env ]; then
    set -a
    # shellcheck disable=SC1091
    . ./.env
    set +a
fi

SERVER_IMAGE_TAG="${SERVER_IMAGE_TAG:-latest}"
CLIENT_IMAGE_TAG="${CLIENT_IMAGE_TAG:-latest}"

APP_VERSION="$(git describe --tags --always 2>/dev/null || echo dev)"

echo "==> Building server image (Gradle bootBuildImage) -> investlog/server:${SERVER_IMAGE_TAG}"
( cd ../server && ./gradlew bootBuildImage --imageName="investlog/server:${SERVER_IMAGE_TAG}" )

echo "==> Building client image (docker build) -> investlog/client:${CLIENT_IMAGE_TAG} (${APP_VERSION})"
docker build --build-arg "VITE_APP_VERSION=${APP_VERSION}" -t "investlog/client:${CLIENT_IMAGE_TAG}" ../client

echo
echo "Done. Images:"
echo "  investlog/server:${SERVER_IMAGE_TAG}"
echo "  investlog/client:${CLIENT_IMAGE_TAG}"
echo
echo "Next: docker compose up -d   (run from this build-from-source/ folder)"
