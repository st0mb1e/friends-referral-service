#!/usr/bin/env bash
# Проверяет 13 обязательных и 3 дополнительных сценария из ТЗ 6.2 и 6.3. Для каждого
# запроса печатает команду curl, ответ сервиса и что после него лежит в базе, а в конце
# пишет OK 13/13, доп. 3/3 или номера сценариев, которые не сошлись.
#
# Скрипт запускают перед PR, чтобы убедиться, что изменения не сломали ни один сценарий.
# По нему же идёт демо на защите, и им же проверяющий может повторить сценарии у себя.
# С флагом --markdown он заодно собирает docs/scenarios.md.
#
# Запуск из корня репозитория, когда подняты база и приложение:
#   docker compose up -d --wait db
#   java -jar target/friends-referral-service.jar
#   scripts/scenarios.sh
#
#   --no-restart  не просить перезапустить приложение в сценарии 13;
#   --no-extra    пропустить дополнительные сценарии 14–16;
#   --markdown    записать запросы и ответы в docs/scenarios.md.
#
# Перед каждым сценарием база сбрасывается через scripts/reset.sh, поэтому у
# пользователей U1–U5 из ТЗ всегда ID 1–5. Нужны только bash и curl. Адрес сервиса
# задаёт BASE (по умолчанию http://127.0.0.1:8080), базу скрипт находит так же,
# как scripts/reset.sh.
set -uo pipefail
cd "$(dirname "$0")/.."

BASE="${BASE:-http://127.0.0.1:8080}"
RESTART=1
EXTRA=1
MARKDOWN=0
for arg in "$@"; do
  case "$arg" in
    --no-restart) RESTART=0 ;;
    --no-extra) EXTRA=0 ;;
    --markdown) MARKDOWN=1 ;;
    *) echo "Неизвестный флаг: $arg" >&2; exit 2 ;;
  esac
done

if [[ "${DB_URL:-}" == jdbc:postgresql://* ]]; then
  rest="${DB_URL#jdbc:postgresql://}"
  host_port="${rest%%/*}"
  database="${rest#*/}"
  host="${host_port%%:*}"
  if [[ "$host_port" == *:* ]]; then
    port="${host_port##*:}"
  else
    port=5432
  fi
  export PGPASSWORD="${DB_PASSWORD:-friends}"
  PSQL=(psql -h "$host" -p "$port" -U "${DB_USER:-friends}" -d "$database")
else
  PSQL=(docker compose exec -T db psql -U "${DB_USER:-friends}" -d friends)
fi

TOTAL=0
PASSED=0
FAILED_LIST=""
SCENARIO=""
SCENARIO_OK=1
STATUS=""
BODY=""
RUN_DIR="$(mktemp -d)" || exit 1
trap 'rm -f "$RUN_DIR"/{report,u2,u3} && rmdir "$RUN_DIR"' EXIT
MD_FILE=""
if [[ "$MARKDOWN" == 1 ]]; then
  MD_FILE="$RUN_DIR/report"
fi

say() {
  printf '%s\n' "$*"
}

md() {
  if [[ -n "$MD_FILE" ]]; then
    printf '%s\n' "$*" >> "$MD_FILE"
  fi
}

fail() {
  say "  FAIL: $*"
  md "- **FAIL:** $*"
  SCENARIO_OK=0
}

# Результат запроса к БД одной строкой, строки результата через "; ".
sql() {
  "${PSQL[@]}" -At -F ' ' -c "$1" 2>&1 | awk 'NR > 1 { printf "; " } { printf "%s", $0 }'
}

# Значение поля из тела последнего ответа: число, null или строка без кавычек.
# Берётся первое вхождение, jq не нужен.
field() {
  printf '%s' "$BODY" | grep -oE "\"$1\":(\"[^\"]*\"|[^,}]*)" | head -n 1 | cut -d: -f2- | tr -d '"'
}

# step <статус> <метод> <путь> [тело] [X-User-Id]
step() {
  local expected="$1" method="$2" path="$3" body="${4:-}" user="${5:-}"
  local args=(-s -X "$method" "$BASE$path")
  local shown="curl -s -X $method $BASE$path"
  if [[ -n "$user" ]]; then
    args+=(-H "X-User-Id: $user")
    shown="$shown -H 'X-User-Id: $user'"
  fi
  if [[ -n "$body" ]]; then
    args+=(-H 'Content-Type: application/json' -d "$body")
    shown="$shown -H 'Content-Type: application/json' -d '$body'"
  fi
  local raw
  raw="$(curl "${args[@]}" -w '\n%{http_code}')" || true
  STATUS="${raw##*$'\n'}"
  BODY="${raw%$'\n'*}"
  [[ "$raw" == *$'\n'* ]] || BODY=""

  say "\$ $shown"
  say "  $STATUS${BODY:+ $BODY}"
  md ""
  md '```'
  md "\$ $shown"
  md "$STATUS${BODY:+ $BODY}"
  md '```'
  md ""
  if [[ "$STATUS" != "$expected" ]]; then
    fail "$method $path: ожидался статус $expected, получен $STATUS"
  fi
}

# check <что проверяется> <получено> <ожидается>
check() {
  if [[ "$2" == "$3" ]]; then
    say "  ok: $1 = $3"
    md "- $1: \`$3\`"
  else
    fail "$1: получено '$2', ожидалось '$3'"
  fi
}

# check_db <что проверяется> <SQL> <ожидается>
check_db() {
  check "$1" "$(sql "$2")" "$3"
}

db_state() {
  local state
  state="$(sql "SELECT concat_ws(', ',
      'В базе ' || (SELECT count(*) FROM users) || ' пользователей',
      coalesce((SELECT string_agg('U' || inviter_id || ' пригласил U' || invitee_id, ', ' ORDER BY invitee_id) FROM referrals), 'приглашений нет'),
      coalesce('заявки: ' || (SELECT string_agg('№' || id || ' от U' || sender_id || ' к U' || recipient_id || ' (' || status || ')', ', ' ORDER BY id) FROM friend_requests), 'заявок нет'),
      coalesce((SELECT string_agg('дружат U' || user_low_id || ' и U' || user_high_id, ', ' ORDER BY user_low_id, user_high_id) FROM friendships), 'друзей нет')
    ) || '.'")"
  say "  $state"
  if [[ "${1:-}" != console ]]; then
    md ""
    md "$state"
  fi
}

# scenario <номер> <название> <что проверить>
scenario() {
  finish_scenario
  SCENARIO="$1"
  SCENARIO_OK=1
  TOTAL=$((TOTAL + 1))
  say ""
  say "== $1. $2"
  md ""
  md "## $1. $2"
  md ""
  md "$3"
  md ""
  # Без сброса ID и состояние БД непредсказуемы, дальше проверять бессмысленно.
  if ! scripts/reset.sh > /dev/null; then
    echo "scripts/reset.sh завершился с ошибкой, прогон остановлен" >&2
    exit 1
  fi
}

finish_scenario() {
  if [[ -z "$SCENARIO" ]]; then
    return
  fi
  if [[ "$SCENARIO_OK" == 1 ]]; then
    PASSED=$((PASSED + 1))
  else
    FAILED_LIST="$FAILED_LIST $SCENARIO"
  fi
  SCENARIO=""
}

wait_for_health() {
  local attempt
  for attempt in $(seq 1 30); do
    if curl -sf "$BASE/health" > /dev/null; then
      return 0
    fi
    sleep 1
  done
  return 1
}

# Готовит U6 с приглашением от U1, ID у него 6.
register_user6() {
  step 200 POST /users '{"login":"user6","referralCode":"DEMO0001"}'
}

# Отправляет заявку от первого пользователя второму и кладёт её ID в REQUEST_ID.
open_request() {
  step 200 POST /friend-requests "{\"recipientId\":$2}" "$1"
  REQUEST_ID="$(field id)"
}

if ! curl -sf "$BASE/health" > /dev/null; then
  echo "Сервис не отвечает на $BASE/health: запустите приложение" >&2
  exit 1
fi

# Перезапуск в сценарии 13 подтверждается с терминала. Без терминала прогон
# останавливается сразу, до первого сброса базы.
if [[ "$RESTART" == 1 ]] && ! ( : <> /dev/tty ) 2> /dev/null; then
  echo "Нет терминала, чтобы подтвердить перезапуск в сценарии 13: запустите с --no-restart" >&2
  exit 1
fi

md "# Проверочные сценарии"
md ""
md "В протоколе собраны запросы, ответы и результаты проверок в PostgreSQL. Первые 13 сценариев соответствуют разделу 6.2 ТЗ."
if [[ "$EXTRA" == 1 ]]; then
  md "Сценарии 14–16 проверяют дополнительные задания из раздела 6.3."
fi
md ""
md "После [запуска сервиса](../README.md) команда \`scripts/scenarios.sh $*\` повторяет прогон и обновляет этот файл. Для проверки без записи достаточно убрать \`--markdown\`."
md ""
md "Перед каждым сценарием база сбрасывается к пяти пользователям из ТЗ, их ID совпадают с номерами. Новый пользователь user6 получает ID 6. Его код случайный, поэтому в файле он заменён на \`<8 символов>\`."
md ""
md "| Пользователь ТЗ | ID | Логин | Код |"
md "| --- | --- | --- | --- |"
for n in 1 2 3 4 5; do
  md "| U$n | $n | user$n | DEMO000$n |"
done

scenario 1 "Получение реферального кода" \
  "U1 получает свой код, повторный запрос возвращает тот же код и 200."
step 200 GET /me/referral-code "" 1
check "код U1" "$(field referralCode)" DEMO0001
step 200 GET /me/referral-code "" 1
check "код U1 при повторе" "$(field referralCode)" DEMO0001
db_state

scenario 2 "Регистрация по действительному коду" \
  "user6 регистрируется по коду DEMO0001. Появляются U6 и запись о том, что его пригласил U1. У U1 один приглашённый, списки друзей у обоих пустые."
register_user6
check "ID нового пользователя" "$(field id)" 6
check "inviterId" "$(field inviterId)" 1
check_db "кто пригласил U6 по базе" "SELECT inviter_id FROM referrals WHERE invitee_id = 6" 1
step 200 GET /me/referrals "" 1
check "приглашённых у U1" "$(field count)" 1
step 200 GET /friends "" 1
check "друзья U1" "$BODY" '{"items":[]}'
step 200 GET /friends "" 6
check "друзья U6" "$BODY" '{"items":[]}'
db_state

scenario 3 "Регистрация с неизвестным кодом" \
  "Код ZZZZ9999 даёт 400, пользователь не создаётся, число приглашённых не меняется."
step 400 POST /users '{"login":"user6","referralCode":"ZZZZ9999"}'
check "код ошибки" "$(field code)" unknown_referral_code
check_db "пользователей в базе" "SELECT count(*) FROM users" 5
check_db "приглашений в базе" "SELECT count(*) FROM referrals" 0
step 200 GET /me/referrals "" 1
check "приглашённых у U1" "$(field count)" 0
db_state

scenario 4 "Отправка заявки" \
  "U2 отправляет заявку U3 и получает 200 и статус pending. В базе одна открытая заявка, дружбы нет."
open_request 2 3
check "статус заявки" "$(field status)" pending
check_db "открытых заявок в базе" "SELECT count(*) FROM friend_requests WHERE status = 'pending'" 1
check_db "дружеских пар в базе" "SELECT count(*) FROM friendships" 0
db_state

scenario 5 "Получение входящих заявок" \
  "После заявки от U2 к U3 у U3 одна входящая заявка в статусе pending, у U2 входящих нет."
open_request 2 3
step 200 GET /friend-requests/incoming "" 3
check "входящие U3" "$BODY" "{\"items\":[{\"id\":$REQUEST_ID,\"senderId\":2,\"status\":\"pending\"}]}"
step 200 GET /friend-requests/incoming "" 2
check "входящие U2" "$BODY" '{"items":[]}'
db_state

scenario 6 "Принятие заявки" \
  "U3 принимает открытую заявку от U2 и получает 200 и статус accepted. Оба видят друг друга в списке друзей по одному разу."
open_request 2 3
step 200 POST "/friend-requests/$REQUEST_ID/accept" "" 3
check "статус заявки" "$(field status)" accepted
step 200 GET /friends "" 2
check "друзья U2" "$BODY" '{"items":[{"id":3,"login":"user3"}]}'
step 200 GET /friends "" 3
check "друзья U3" "$BODY" '{"items":[{"id":2,"login":"user2"}]}'
check_db "пар U2 и U3 в таблице дружбы" "SELECT count(*) FROM friendships WHERE user_low_id = 2 AND user_high_id = 3" 1
db_state

scenario 7 "Отклонение заявки" \
  "U3 отклоняет открытую заявку от U2 и получает 200 и статус rejected. Друзей у них нет, а U2 может отправить новую заявку."
open_request 2 3
first_request="$REQUEST_ID"
step 200 POST "/friend-requests/$first_request/reject" "" 3
check "статус заявки" "$(field status)" rejected
step 200 GET /friends "" 2
check "друзья U2" "$BODY" '{"items":[]}'
step 200 GET /friends "" 3
check "друзья U3" "$BODY" '{"items":[]}'
open_request 2 3
check "статус новой заявки" "$(field status)" pending
if [[ "$REQUEST_ID" == "$first_request" ]]; then
  fail "новая заявка получила ID отклонённой ($first_request)"
fi
db_state

scenario 8 "Запрещённое действие и встречная заявка" \
  "U4 пытается принять заявку, которую U2 отправил U3, и получает 403. Пока эта заявка открыта, встречная заявка от U3 к U2 получает 409."
open_request 2 3
step 403 POST "/friend-requests/$REQUEST_ID/accept" "" 4
check "код ошибки" "$(field code)" not_request_recipient
step 409 POST /friend-requests '{"recipientId":2}' 3
check "код ошибки" "$(field code)" counter_request_pending
check_db "заявки в базе" "SELECT 'от U' || sender_id || ' к U' || recipient_id || ', ' || status FROM friend_requests" "от U2 к U3, pending"
check_db "дружеских пар в базе" "SELECT count(*) FROM friendships" 0
db_state

scenario 9 "Получение списка друзей" \
  "После принятия заявки U2 и U3 видят друг друга, повторный запрос возвращает то же."
open_request 2 3
step 200 POST "/friend-requests/$REQUEST_ID/accept" "" 3
step 200 GET /friends "" 2
check "друзья U2" "$BODY" '{"items":[{"id":3,"login":"user3"}]}'
step 200 GET /friends "" 2
check "друзья U2 при повторе" "$BODY" '{"items":[{"id":3,"login":"user3"}]}'
step 200 GET /friends "" 3
check "друзья U3" "$BODY" '{"items":[{"id":2,"login":"user2"}]}'
db_state

scenario 10 "Регистрация без кода" \
  "Новый пользователь получает ID и свой код, пригласившего нет. Повторная регистрация с тем же логином даёт 409."
step 200 POST /users '{"login":"user6"}'
check "ID" "$(field id)" 6
check "inviterId" "$(field inviterId)" null
code_length="$(field referralCode | tr -cd 'A-Z0-9' | wc -c | tr -d ' ')"
check "символов в коде (A-Z и 0-9)" "$code_length" 8
step 409 POST /users '{"login":"user6"}'
check "код ошибки" "$(field code)" login_taken
check_db "пользователей в базе" "SELECT count(*) FROM users" 6
check_db "приглашений в базе" "SELECT count(*) FROM referrals" 0
db_state

scenario 11 "Список приглашённых" \
  "После регистрации U6 по коду U1 в списке приглашённых U1 есть U6, count равен 1. У U2 список пуст, count равен 0."
register_user6
step 200 GET /me/referrals "" 1
check "приглашённые U1" "$BODY" '{"items":[{"id":6,"login":"user6"}],"count":1}'
step 200 GET /me/referrals "" 2
check "приглашённые U2" "$BODY" '{"items":[],"count":0}'
db_state

scenario 12 "Удаление друга" \
  "U6 и U1 становятся друзьями, U6 дважды удаляет U1 и оба раза получает 204. Списки друзей пусты, U6 остаётся приглашённым U1."
register_user6
open_request 6 1
step 200 POST "/friend-requests/$REQUEST_ID/accept" "" 1
step 200 GET /friends "" 6
check "друзья U6 до удаления" "$BODY" '{"items":[{"id":1,"login":"user1"}]}'
step 204 DELETE /friends/1 "" 6
step 204 DELETE /friends/1 "" 6
step 200 GET /friends "" 6
check "друзья U6" "$BODY" '{"items":[]}'
step 200 GET /friends "" 1
check "друзья U1" "$BODY" '{"items":[]}'
step 200 GET /me/referrals "" 1
check "приглашённые U1" "$BODY" '{"items":[{"id":6,"login":"user6"}],"count":1}'
check_db "кто пригласил U6 по базе" "SELECT inviter_id FROM referrals WHERE invitee_id = 6" 1
db_state

scenario 13 "Повторные операции и сохранение данных" \
  "Повторная отправка открытой заявки возвращает тот же ID, повторное принятие не создаёт вторую дружбу. После перезапуска коды, заявки и связи на месте."
register_user6
user6_code="$(field referralCode)"
open_request 2 3
accepted_request="$REQUEST_ID"
step 200 POST /friend-requests '{"recipientId":3}' 2
check "ID повторной заявки" "$(field id)" "$accepted_request"
step 200 POST "/friend-requests/$accepted_request/accept" "" 3
step 200 POST "/friend-requests/$accepted_request/accept" "" 3
check "статус при повторном принятии" "$(field status)" accepted
check_db "пар U2 и U3 в таблице дружбы" "SELECT count(*) FROM friendships WHERE user_low_id = 2 AND user_high_id = 3" 1
open_request 4 5
pending_request="$REQUEST_ID"
db_state
if [[ "$RESTART" == 1 ]]; then
  printf '\nПерезапустите приложение и нажмите Enter: ' > /dev/tty
  if ! read -r _ < /dev/tty; then
    echo "Перезапуск не подтверждён: ввод с терминала закрыт. Без перезапуска запустите с --no-restart" >&2
    exit 1
  fi
  if wait_for_health; then
    md ""
    md "Здесь приложение перезапущено."
    md ""
  else
    fail "после перезапуска сервис не ответил на /health за 30 секунд"
  fi
else
  say "  перезапуск пропущен (--no-restart)"
  md ""
  md "Прогон без перезапуска (\`--no-restart\`): ниже повторные чтения без остановки приложения."
  md ""
fi
step 200 GET /me/referral-code "" 1
check "код U1" "$(field referralCode)" DEMO0001
step 200 GET /me/referral-code "" 6
same_code=нет
if [[ "$(field referralCode)" == "$user6_code" ]]; then
  same_code=да
fi
check "код U6 тот же, что при регистрации" "$same_code" да
step 200 GET /me/referrals "" 1
check "приглашённые U1" "$BODY" '{"items":[{"id":6,"login":"user6"}],"count":1}'
step 200 GET /friends "" 2
check "друзья U2" "$BODY" '{"items":[{"id":3,"login":"user3"}]}'
step 200 GET /friend-requests/incoming "" 5
check "входящие U5" "$BODY" "{\"items\":[{\"id\":$pending_request,\"senderId\":4,\"status\":\"pending\"}]}"
db_state

finish_scenario
required_passed=$PASSED
required_total=$TOTAL

# Оба curl стартуют до первого wait. Порядок ответов и направление заявки произвольны.
counter_requests() {
  local sender recipient pid2 pid3 raw winner="" request_id="" success="" conflict="" command
  local peer=([2]=3 [3]=2)
  md ""
  md '```bash'
  for sender in 2 3; do
    recipient="${peer[$sender]}"
    command="curl -s -X POST $BASE/friend-requests -H 'X-User-Id: $sender' -H 'Content-Type: application/json' -d '{\"recipientId\":$recipient}' &"
    say "\$ $command"
    md "$command"
    curl -s -X POST "$BASE/friend-requests" -H "X-User-Id: $sender" \
      -H 'Content-Type: application/json' -d "{\"recipientId\":$recipient}" \
      -w '\n%{http_code}' > "$RUN_DIR/u$sender" &
    if [[ "$sender" == 2 ]]; then pid2=$!; else pid3=$!; fi
  done
  md 'wait'
  md '```'
  wait "$pid2" || fail "curl от U2 завершился с ошибкой"
  wait "$pid3" || fail "curl от U3 завершился с ошибкой"

  for sender in 2 3; do
    raw="$(cat "$RUN_DIR/u$sender")"
    STATUS="${raw##*$'\n'}"
    BODY="${raw%$'\n'*}"
    say "  U$sender: $STATUS $BODY"
    case "$STATUS" in
      200)
        winner="$sender"
        success="$BODY"
        request_id="$(field id)"
        [[ "$(field status)" == pending ]] || fail "заявка U$sender не открыта"
        ;;
      409)
        conflict="$BODY"
        [[ "$(field code)" == counter_request_pending ]] || fail "неверная причина конфликта у U$sender"
        ;;
      *) fail "неожиданный HTTP-статус $STATUS у U$sender" ;;
    esac
  done
  if [[ -z "$winner" || -z "$conflict" || ! "$request_id" =~ ^[1-9][0-9]*$ ]]; then
    fail "ожидались один ответ 200 с ID и один ответ 409"
    return
  fi
  md ""
  md "Ответы приведены по статусу. Любое из двух направлений может получить 200. Числовой ID заменён на \`<ID>\`."
  md ""
  md '```'
  md "200 $(printf '%s' "$success" | sed -E 's/"id":[0-9]+/"id":"<ID>"/')"
  md "409 $conflict"
  md '```'
  md ""
  check_db "всего заявок" "SELECT count(*) FROM friend_requests" 1
  check_db "открытых заявок с ID и направлением из ответа 200" \
    "SELECT count(*) FROM friend_requests WHERE id = $request_id AND sender_id = $winner AND recipient_id = ${peer[$winner]} AND status = 'pending'" 1
  check_db "дружеских пар" "SELECT count(*) FROM friendships" 0
  db_state console
}

if [[ "$EXTRA" == 1 ]]; then
  scenario 14 "Просмотр исходящих заявок" \
    "У U2 две исходящие заявки по возрастанию ID. Первая открыта, вторая отклонена. У получателя U3 исходящих заявок нет."
  open_request 2 3
  open_request 2 4
  step 200 POST "/friend-requests/$REQUEST_ID/reject" "" 4
  step 200 GET /friend-requests/outgoing "" 2
  check "исходящие U2" "$BODY" '{"items":[{"id":1,"recipientId":3,"status":"pending"},{"id":2,"recipientId":4,"status":"rejected"}]}'
  step 200 GET /friend-requests/outgoing "" 3
  check "исходящие U3" "$BODY" '{"items":[]}'
  db_state

  scenario 15 "Отмена заявки" \
    "Заявку может отменить только отправитель. Повторная отмена безопасна. После отмены можно отправить новую заявку."
  open_request 2 3
  step 403 POST /friend-requests/1/cancel "" 3
  check "код ошибки" "$(field code)" not_request_sender
  step 200 POST /friend-requests/1/cancel "" 2
  check "статус после отмены" "$(field status)" cancelled
  step 200 POST /friend-requests/1/cancel "" 2
  check "статус при повторной отмене" "$(field status)" cancelled
  step 200 GET /friend-requests/incoming "" 3
  check "входящие U3" "$BODY" '{"items":[]}'
  step 409 POST /friend-requests/1/accept "" 3
  check "код ошибки" "$(field code)" decision_conflict
  open_request 2 3
  check "статус новой заявки" "$(field status)" pending
  check_db "история заявок U2 к U3" \
    "SELECT string_agg(status, ', ' ORDER BY id) FROM friend_requests WHERE sender_id = 2 AND recipient_id = 3" "cancelled, pending"
  check_db "дружеских пар" "SELECT count(*) FROM friendships" 0
  db_state

  scenario 16 "Одновременные запросы" \
    "U2 и U3 одновременно отправляют друг другу заявки. Сервис принимает одну и возвращает 409 для встречной."
  counter_requests
  finish_scenario
fi

say ""
if [[ "$PASSED" != "$TOTAL" ]]; then
  say "FAIL в сценариях:$FAILED_LIST"
  say "Пройдено $PASSED/$TOTAL"
  exit 1
fi

MD_FAILED=0
if [[ -n "$MD_FILE" ]]; then
  # Порядок полей в теле ошибки меняется от запуска к запуску приложения, а файл должен
  # совпадать между прогонами, поэтому ошибки записываются как {"code":…,"message":…}.
  # Случайный код маскируется только в ответах: в запросах коды заданы скриптом.
  if mkdir -p docs && sed -E \
      -e 's/^([0-9]{3}) \{"message":("[^"]*"),"code":("[^"]*")\}$/\1 {"code":\3,"message":\2}/' \
      -e '/^200 /s/"referralCode":"([A-Z0-9]{8})"/"referralCode":"<\1>"/g' \
      -e 's/"referralCode":"<(DEMO[0-9]{4})>"/"referralCode":"\1"/g' \
      -e 's/"referralCode":"<[A-Z0-9]{8}>"/"referralCode":"<8 символов>"/g' \
      "$MD_FILE" > docs/scenarios.md; then
    say ""
    say "Записан docs/scenarios.md"
  else
    echo "Не удалось записать docs/scenarios.md" >&2
    MD_FAILED=1
  fi
fi

say "OK $required_passed/$required_total"
if [[ "$EXTRA" == 1 ]]; then
  say "доп. $((PASSED - required_passed))/$((TOTAL - required_total))"
fi
exit "$MD_FAILED"
