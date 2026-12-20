#!/usr/bin/env bash
set -euo pipefail

# One-time download of local MediaPipe Tasks Vision runtime, WASM, and Hand Landmarker model
# so Lisan runs completely offline from ./vendor/ without any internet access.
VERSION="0.10.21"
BASE_URL="https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@${VERSION}"
MODEL_URL="https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task"

mkdir -p vendor/wasm

curl -fL "${BASE_URL}/vision_bundle.mjs" -o vendor/vision_bundle.mjs
curl -fL "${BASE_URL}/wasm/vision_wasm_internal.js" -o vendor/wasm/vision_wasm_internal.js
curl -fL "${BASE_URL}/wasm/vision_wasm_internal.wasm" -o vendor/wasm/vision_wasm_internal.wasm
curl -fL "${BASE_URL}/wasm/vision_wasm_nosimd_internal.js" -o vendor/wasm/vision_wasm_nosimd_internal.js
curl -fL "${BASE_URL}/wasm/vision_wasm_nosimd_internal.wasm" -o vendor/wasm/vision_wasm_nosimd_internal.wasm
curl -fL "${MODEL_URL}" -o vendor/hand_landmarker.task

echo "Offline vendor files ready in Lisan/vendor/."
