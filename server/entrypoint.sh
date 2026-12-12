#!/bin/sh
# Officium Local: make sure the key that seals secrets at rest exists, then start the server.
# An operator-set JAVADABA_SECRETS_MASTER_KEY wins; otherwise 32 random bytes (base64, mode 0600) are
# created on the first start in the officium-secrets volume and reused after it.
set -eu
KEY_FILE=/var/lib/officium/master.key
if [ -z "${JAVADABA_SECRETS_MASTER_KEY:-}" ]; then
  if [ ! -s "$KEY_FILE" ]; then
    (umask 077 && head -c 32 /dev/urandom | base64 | tr -d '\n' > "$KEY_FILE")
  fi
  JAVADABA_SECRETS_MASTER_KEY="$(cat "$KEY_FILE")"
  export JAVADABA_SECRETS_MASTER_KEY
fi
exec java -XX:+UseSerialGC -jar /app/quarkus-run.jar
