#!/usr/bin/env bash
set -euo pipefail
repo_root="$(cd "$(dirname "$0")/.." && pwd)"
ru_dir="$1"
checksums="$repo_root/app/src/main/assets/ru/SHA256SUMS"
if [[ -d "$ru_dir" ]] && (cd "$ru_dir" && sha256sum --check --status "$checksums"); then
  echo "Russian models already verified."
  exit 0
fi
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
model=sherpa-onnx-small-zipformer-ru-2024-09-18
base=https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models
curl --fail --location --retry 3 --connect-timeout 20 --max-time 600 "$base/$model.tar.bz2" -o "$tmp/model.tar.bz2"
curl --fail --location --retry 3 --connect-timeout 20 --max-time 120 "$base/silero_vad.onnx" -o "$tmp/silero_vad.onnx"
(
  cd "$tmp"
  printf '%s\n' \
    'f766cea7df7e7204a5eac9edfba2d05e7546523a88e803f4a110b1865358d51a  model.tar.bz2' \
    '9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6  silero_vad.onnx' | sha256sum --check
  tar -xjf model.tar.bz2
)
mkdir -p "$tmp/verified" "$ru_dir"
for f in encoder.int8.onnx decoder.onnx joiner.int8.onnx tokens.txt; do
  cp "$tmp/$model/$f" "$tmp/verified/$f"
done
cp "$tmp/silero_vad.onnx" "$tmp/verified/silero_vad.onnx"
(cd "$tmp/verified" && sha256sum --check "$checksums")
for f in encoder.int8.onnx decoder.onnx joiner.int8.onnx tokens.txt silero_vad.onnx; do
  cp "$tmp/verified/$f" "$ru_dir/$f.tmp"
  mv "$ru_dir/$f.tmp" "$ru_dir/$f"
done
