#!/usr/bin/env bash
# Runs the online tests against the cluster on this computer. Arguments go to pytest.
set -euo pipefail
cd "$(dirname "$0")/../.."

kube=(kubectl --context k3d-homestock --namespace homestock)
"${kube[@]}" port-forward service/mailpit 28026:8025 >/dev/null &
forward=$!
trap 'kill "$forward"' EXIT

ONLINE_PASSWORD=$("${kube[@]}" get secret homestock --output 'go-template={{index .data "test-user-password" | base64decode}}')
export ONLINE_PASSWORD
export ONLINE_URL=https://homestock.localhost:28443
export ONLINE_HTTP_URL=http://homestock.localhost:28880
export ONLINE_AUTH_URL=https://auth.localhost:28443
export ONLINE_MAILPIT_URL=http://localhost:28026
export ONLINE_INSECURE=yes
until curl --silent --fail --output /dev/null "$ONLINE_MAILPIT_URL/readyz"; do sleep 0.2; done
just test-online "$@"
