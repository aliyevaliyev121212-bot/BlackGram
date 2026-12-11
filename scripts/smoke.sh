#!/usr/bin/env bash
# Сквозная проверка сервера BLACKGRAM: регистрация (+1000 STARS бонус) → чаты → подарки → маркет → виртуальные номера → боты → OWNER.
# Использование: scripts/smoke.sh http://localhost:8080 owner owner-password [ci-token]
set -euo pipefail
BASE="${1:?base url}"; OWNER_USER="${2:?owner}"; OWNER_PASS="${3:?owner password}"; CI_TOKEN="${4:-}"
SUF=$RANDOM
fail() { echo "FAIL: $*" >&2; exit 1; }
json() { curl -fsS -H 'Content-Type: application/json' "$@"; }

echo "1. health";            json "$BASE/health" | jq -e '.status=="ok"' >/dev/null
echo "2. owner login";       OT=$(json -d "{\"username\":\"$OWNER_USER\",\"password\":\"$OWNER_PASS\"}" "$BASE/api/auth/login" | jq -er .token)

echo "3. register alice/bob (must grant 1000 STARS welcome bonus once)"
ARESP=$(json -d "{\"username\":\"alice$SUF\",\"password\":\"password-alice\"}" "$BASE/api/auth/register")
AT=$(echo "$ARESP" | jq -er .token)
echo "$ARESP" | jq -e '.welcomeBonusAwarded==true and .user.stars==1000' >/dev/null || fail "alice welcome bonus"
BRESP=$(json -d "{\"username\":\"bob$SUF\",\"password\":\"password-bob\"}" "$BASE/api/auth/register")
BT=$(echo "$BRESP" | jq -er .token)
echo "$BRESP" | jq -e '.welcomeBonusAwarded==true and .user.stars==1000' >/dev/null || fail "bob welcome bonus"

echo "3a. re-login must NOT grant another welcome bonus"
json -d "{\"username\":\"bob$SUF\",\"password\":\"password-bob\"}" "$BASE/api/auth/login" | jq -e '.welcomeBonusAwarded==false and .user.stars==1000' >/dev/null || fail "re-login welcome bonus"
json -H "Authorization: Bearer $AT" "$BASE/api/notifications" | jq -e 'any(.[]; .type=="WELCOME_BONUS")' >/dev/null || fail "welcome notification missing"

echo "4. duplicate register must fail"
code=$(curl -s -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d "{\"username\":\"alice$SUF\",\"password\":\"password-alice\"}" "$BASE/api/auth/register")
[ "$code" = 409 ] || fail "duplicate register gave $code"

echo "5. non-owner is forbidden"
code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $AT" -H 'Content-Type: application/json' -d '{"slug":"x1","title":"x"}' "$BASE/api/owner/collections")
[ "$code" = 403 ] || fail "non-owner got $code"

echo "6. upload png"
printf 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==' | base64 -d > /tmp/pixel.png
UP=$(curl -fsS -H "Authorization: Bearer $OT" -F "file=@/tmp/pixel.png" "$BASE/api/owner/files")
FILE=$(echo "$UP" | jq -er .name); URL=$(echo "$UP" | jq -er .url)
curl -fsS "$URL" -o /tmp/pixel.out; cmp /tmp/pixel.png /tmp/pixel.out || fail "downloaded file differs"

echo "7. non-image upload must fail"
echo '<script>1</script>' > /tmp/bad.html
code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $OT" -F "file=@/tmp/bad.html" "$BASE/api/owner/files")
[ "$code" = 400 ] || fail "bad upload gave $code"

echo "8. collection + model"
CID=$(json -H "Authorization: Bearer $OT" -d "{\"slug\":\"smoke-$SUF\",\"title\":\"Smoke\",\"coverFile\":\"$FILE\"}" "$BASE/api/owner/collections" | jq -er .id)
MID=$(json -H "Authorization: Bearer $OT" -d "{\"collectionId\":$CID,\"name\":\"Black Cat\",\"rarity\":\"RARE\",\"imageFile\":\"$FILE\",\"supplyLimit\":2}" "$BASE/api/owner/gift-models" | jq -er .id)

echo "9. grant gift to alice (supply limit 2)"
json -H "Authorization: Bearer $OT" -d "{\"username\":\"alice$SUF\",\"modelId\":$MID}" "$BASE/api/owner/grant/gift" >/dev/null
json -H "Authorization: Bearer $OT" -d "{\"username\":\"alice$SUF\",\"modelId\":$MID}" "$BASE/api/owner/grant/gift" >/dev/null
code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $OT" -H 'Content-Type: application/json' -d "{\"username\":\"alice$SUF\",\"modelId\":$MID}" "$BASE/api/owner/grant/gift")
[ "$code" = 409 ] || fail "supply limit not enforced ($code)"
ITEM=$(json -H "Authorization: Bearer $AT" "$BASE/api/inventory" | jq -er '.[0].id')

echo "10. alice lists item for 1100"
json -H "Authorization: Bearer $AT" -d "{\"itemId\":$ITEM,\"price\":1100}" "$BASE/api/market/listings" >/dev/null
LID=$(json -H "Authorization: Bearer $BT" "$BASE/api/market/listings" | jq -er "[.[]|select(.item.id==$ITEM)][0].id")

echo "11. bob can't buy for 1100 with only 1000 welcome stars"
code=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $BT" "$BASE/api/market/listings/$LID/buy")
[ "$code" = 409 ] || fail "buy without enough stars gave $code"

echo "12. owner grants 150 stars + premium, bob buys (1150 - 1100 = 50; alice 1000 + 1045 = 2045)"
json -H "Authorization: Bearer $OT" -d "{\"username\":\"bob$SUF\",\"amount\":150}" "$BASE/api/owner/grant/stars" >/dev/null
json -H "Authorization: Bearer $OT" -d "{\"username\":\"bob$SUF\",\"days\":30}" "$BASE/api/owner/grant/premium" >/dev/null
curl -fsS -X POST -H "Authorization: Bearer $BT" "$BASE/api/market/listings/$LID/buy" >/dev/null

echo "13. balances: bob 50, alice 2045 (5% fee)"
json -H "Authorization: Bearer $BT" "$BASE/api/me" | jq -e '.stars==50 and .premiumUntil!=null' >/dev/null || fail "bob balance"
json -H "Authorization: Bearer $AT" "$BASE/api/me" | jq -e '.stars==2045' >/dev/null || fail "alice balance"

echo "14. second buy must fail"
code=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $BT" "$BASE/api/market/listings/$LID/buy")
[ "$code" = 409 ] || fail "double buy gave $code"

echo "14a. regions are public: +1, +52, +222 free, +888 paid"
json "$BASE/api/regions" | jq -e '(map(.code)|sort)==["+1","+222","+52","+888"] and (map(select(.priceStars==0))|length)==3' >/dev/null || fail "regions list"

echo "14b. register with free region gets a number; login by number works"
RESP=$(json -d "{\"username\":\"carol$SUF\",\"password\":\"password-carol\",\"region\":\"+1\"}" "$BASE/api/auth/register")
CT=$(echo "$RESP" | jq -er .token); NUM=$(echo "$RESP" | jq -er '.user.numbers[0]')
case "$NUM" in +1[1-9]*) ;; *) fail "unexpected number $NUM" ;; esac
json -d "{\"username\":\"$NUM\",\"password\":\"password-carol\"}" "$BASE/api/auth/login" | jq -e ".user.username==\"carol$SUF\"" >/dev/null || fail "login by number"

echo "14c. paid region at registration must fail and must not create the account"
code=$(curl -s -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d "{\"username\":\"dave$SUF\",\"password\":\"password-dave\",\"region\":\"+888\"}" "$BASE/api/auth/register")
[ "$code" = 400 ] || fail "paid region at registration gave $code"
code=$(curl -s -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d "{\"username\":\"dave$SUF\",\"password\":\"password-dave\"}" "$BASE/api/auth/login")
[ "$code" = 401 ] || fail "failed registration left an account ($code)"

echo "14d. custom +888 number check and purchase using welcome stars (1000 - 500 = 500)"
CUSTOM_SUFFIX="77$((1000 + SUF % 8999))"
json -H "Authorization: Bearer $CT" "$BASE/api/numbers/check?region=%2B888&number=$CUSTOM_SUFFIX" | jq -e '.available==true' >/dev/null || fail "+888 check"
json -H "Authorization: Bearer $CT" -d "{\"region\":\"+888\",\"customNumber\":\"$CUSTOM_SUFFIX\"}" "$BASE/api/numbers/claim" | jq -e ".message==\"+888$CUSTOM_SUFFIX\"" >/dev/null || fail "+888 custom claim"
json -H "Authorization: Bearer $CT" "$BASE/api/me" | jq -e '.stars==500 and (.numbers|length)==2' >/dev/null || fail "carol balance after +888"

echo "14e. chats + messages + bots catalog"
CHAT_ID=$(json -H "Authorization: Bearer $AT" -d "{\"target\":\"bob$SUF\"}" "$BASE/api/chats" | jq -er .id)
json -H "Authorization: Bearer $AT" -d '{"body":"Привет BLACKGRAM"}' "$BASE/api/chats/$CHAT_ID/messages" | jq -e '.body=="Привет BLACKGRAM"' >/dev/null || fail "chat message"
code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $CT" "$BASE/api/chats/$CHAT_ID/messages")
[ "$code" = 403 ] || fail "non-participant accessed chat ($code)"
json -H "Authorization: Bearer $AT" "$BASE/api/bots" | jq -e 'length>=3' >/dev/null || fail "bots catalog"

echo "14f. only OWNER changes region prices; audit is readable"
code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $CT" -H 'Content-Type: application/json' -d '{"code":"+888","priceStars":1}' "$BASE/api/owner/regions/update")
[ "$code" = 403 ] || fail "non-owner region update gave $code"
json -H "Authorization: Bearer $OT" -d '{"code":"+888","priceStars":500}' "$BASE/api/owner/regions/update" | jq -e '.priceStars==500' >/dev/null || fail "owner region update"
json -H "Authorization: Bearer $OT" "$BASE/api/owner/audit?limit=5" | jq -e 'length>=1' >/dev/null || fail "audit"

if [ -n "$CI_TOKEN" ]; then
  echo "15. releases: APK upload, integrity, signature guard"
  python3 - <<'PY'
import zipfile
with zipfile.ZipFile('/tmp/fake.apk', 'w') as z:
    z.writestr('AndroidManifest.xml', 'manifest'); z.writestr('classes.dex', 'dex-bytes')
PY
  SHA=$(sha256sum /tmp/fake.apk | cut -d' ' -f1)
  CODE=$((RANDOM + 1000)); CERT1=$(printf 'a%.0s' $(seq 64)); CERT2=$(printf 'b%.0s' $(seq 64))
  up() { curl -s -o /tmp/up.out -w '%{http_code}' -H "X-CI-Token: $CI_TOKEN" -F "apk=@${5:-/tmp/fake.apk}" -F "versionName=$1" -F "versionCode=$2" -F "certSha256=$3" --form-string "notes=$4" "$BASE/api/ci/releases"; }
  code=$(curl -s -o /dev/null -w '%{http_code}' -F "apk=@/tmp/fake.apk" -F versionName=0.0.1 -F versionCode=1 "$BASE/api/ci/releases"); [ "$code" = 401 ] || fail "upload without token gave $code"
  code=$(curl -s -o /dev/null -w '%{http_code}' -H "X-CI-Token: wrong-token-wrong-token-wrong" -F "apk=@/tmp/fake.apk" -F versionName=0.0.1 -F versionCode=1 "$BASE/api/ci/releases"); [ "$code" = 401 ] || fail "wrong token gave $code"
  code=$(up 0.1.$CODE $CODE $CERT1 "not an apk" /tmp/bad.html); [ "$code" = 400 ] || fail "non-APK upload gave $code"
  code=$(up 0.1.$CODE $CODE $CERT1 "first build"); [ "$code" = 201 ] || fail "APK upload gave $code: $(cat /tmp/up.out)"
  json "$BASE/api/releases/latest" | jq -e ".versionCode==$CODE and .sha256==\"$SHA\" and .sizeBytes>0" >/dev/null || fail "latest meta mismatch"
  code=$(up 0.1.$CODE $CODE $CERT1 "dup"); [ "$code" = 409 ] || fail "duplicate versionCode gave $code"
  code=$(up 0.1.$((CODE+1)) $((CODE+1)) $CERT2 "other key"); [ "$code" = 409 ] || fail "signature change not blocked ($code)"
  code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $OT" -F "apk=@/tmp/fake.apk" -F versionName=0.2.0 -F versionCode=$((CODE+2)) -F certSha256=$CERT2 -F allowKeyChange=true "$BASE/api/owner/releases"); [ "$code" = 201 ] || fail "owner upload with allowKeyChange gave $code"
fi
echo "ALL OK"
