#!/usr/bin/env bash
# Installs in a cluster what the chart of Homestock needs. Safe to run again.
# Usage: deploy/cluster/prepare.sh <context>
set -euo pipefail

context=${1:?Usage: prepare.sh <context>}
folder=$(cd "$(dirname "$0")" && pwd)

helm upgrade cert-manager oci://quay.io/jetstack/charts/cert-manager --version v1.22.0 \
  --kube-context "$context" --install --namespace cert-manager --create-namespace \
  --set crds.enabled=true --wait --timeout 5m >/dev/null
echo "cert-manager is ready."

# k3s installs Traefik by itself, a moment after its first start.
until kubectl --context "$context" get crd middlewares.traefik.io >/dev/null 2>&1; do sleep 2; done
kubectl --context "$context" create namespace homestock --dry-run=client --output yaml |
  kubectl --context "$context" apply --filename - >/dev/null
"$folder/secrets.sh" "$context"
