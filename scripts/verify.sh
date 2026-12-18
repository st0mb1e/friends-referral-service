#!/usr/bin/env bash
# Полный прогон на запущенном PostgreSQL. Пропущенные тесты считаются ошибкой.
set -euo pipefail
cd "$(dirname "$0")/.."

export TEST_DB_URL="${TEST_DB_URL:-jdbc:postgresql://127.0.0.1:55432/friends}"
export TEST_DB_USER="${TEST_DB_USER:-${DB_USER:-friends}}"
export TEST_DB_PASSWORD="${TEST_DB_PASSWORD:-${DB_PASSWORD:-friends}}"

mvn -B verify

reports=target/surefire-reports
acceptance="$reports/TEST-ru.hackathon.friends.acceptance.AcceptanceTest.xml"
for number in 01 02 03 04 05 06 07 08 09 10 11 12 13; do
  if ! grep -q "<testcase name=\"s${number}_" "$acceptance"; then
    echo "Нет результата приёмочного теста $number" >&2
    exit 1
  fi
done
if grep -lE ' skipped="[1-9]' "$reports"/TEST-*.xml; then
  echo "Есть пропущенные тесты. Проверьте TEST_DB_URL и отчёты Surefire." >&2
  exit 1
fi
echo "Все 13 приёмочных сценариев выполнены. Пропущенных тестов нет."
