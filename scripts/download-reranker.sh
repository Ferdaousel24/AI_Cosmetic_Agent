#!/usr/bin/env bash
set -e
mkdir -p models
base=https://huggingface.co/cross-encoder/ms-marco-MiniLM-L-6-v2/resolve/main
curl -L -o models/model.onnx "$base/onnx/model.onnx"
curl -L -o models/tokenizer.json "$base/tokenizer.json"
echo "done"
