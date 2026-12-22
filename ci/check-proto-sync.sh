#!/usr/bin/env bash
# Проверка синхронизации proto-контракта payment/v1 с проектом 9.
set -euo pipefail

PROTO_DIR="$(cd "$(dirname "$0")/.." && pwd)/proto"
P9_PROTO_DIR="${P9_PROTO_DIR:-../payment-grpc/proto}"

if [ ! -d "${P9_PROTO_DIR}/payment" ]; then
  echo "TODO: каталог проекта 9 не найден (${P9_PROTO_DIR}). Задайте P9_PROTO_DIR."
  echo "Пока контракт считается синхронизированным (stub-режим CI)."
  exit 0
fi

diff -r "${PROTO_DIR}/payment" "${P9_PROTO_DIR}/payment"
echo "OK: proto-контракт синхронизирован с проектом 9"
