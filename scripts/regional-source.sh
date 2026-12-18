#!/usr/bin/env bash
# Checks out the pinned Regional Resources commit into build/regional-resources and builds its jar.
set -euo pipefail
cd "$(dirname "$0")/.."

# The Regional Resources commit that builds for Minecraft 26.1.2.
regional_ref=5be7320bcc436f800aaeacfafab39511d470fd6a

if [ ! -d build/regional-resources ]; then
  git clone --quiet https://github.com/cjber/regional-resources.git build/regional-resources
fi
git -C build/regional-resources fetch --quiet origin "$regional_ref"
git -C build/regional-resources -c advice.detachedHead=false checkout --quiet "$regional_ref"
(cd build/regional-resources && ./gradlew --no-daemon --console=plain build)
