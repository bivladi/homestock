#!/usr/bin/env bash
# Creates the passwords of an installation, in the cluster of the given context. They are random
# and exist only there. Existing ones never change, because the database and Keycloak keep them.
# Usage: deploy/cluster/secrets.sh <context>
set -euo pipefail

context=${1:?Usage: secrets.sh <context>}
kube=(kubectl --context "$context" --namespace homestock)

# An error, such as a server that does not answer, must not look like "there is no secret".
if [[ -n $("${kube[@]}" get secret homestock --ignore-not-found --output name) ]]; then
  echo "The passwords exist already."
  exit
fi

keys=(
  postgres-password keycloak-db-password core-db-password ai-db-password bff-db-password
  keycloak-admin-password bff-client-secret agent-client-secret test-user-password
)
# Through a pipe, because other programs can read the arguments of a command.
for key in "${keys[@]}"; do
  value=$(openssl rand -hex 24)
  printf '%s=%s\n' "$key" "$value"
done | "${kube[@]}" create secret generic homestock --from-env-file=/dev/stdin >/dev/null
echo "Created the passwords."
