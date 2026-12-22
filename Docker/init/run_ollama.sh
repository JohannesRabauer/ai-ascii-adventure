#!/bin/sh

echo "Starting Ollama server..."
ollama serve &

echo "Waiting for Ollama server to be active..."
until ollama list >/dev/null 2>&1; do
  sleep 1
done
echo "Ollama is ready"

MODEL="${ADVENTURE_MODEL:-gemma3:4b}"
echo "Making sure the model $MODEL is available..."
ollama pull "$MODEL"
echo "Model $MODEL is ready"

# Keep the container alive for as long as the server runs
wait
