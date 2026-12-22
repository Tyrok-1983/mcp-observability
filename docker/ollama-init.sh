#!/usr/bin/env bash
# Паттерн ollama-init (из проекта 5): тянем модель один раз в volume.
until curl -s http://ollama:11434/api/tags > /dev/null; do sleep 2; done
curl -s -X POST http://ollama:11434/api/pull -d '{"name":"qwen2.5:3b"}'
echo "OK: qwen2.5:3b готова"
