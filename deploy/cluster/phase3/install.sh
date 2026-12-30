#!/usr/bin/env bash
# Adds to the cluster on this computer what Phase 3 will bring, only to measure its memory.
# One copy of each, small, and nothing kept. `just cluster-down` removes it.
set -euo pipefail
cd "$(dirname "$0")"

# Only ever this computer. A server gets these with a plan of its own.
context=k3d-homestock

install() {
  local name=$1 namespace=$2 repository=$3 version=$4
  helm upgrade "$name" "$name" --repo "$repository" --version "$version" --install \
    --kube-context "$context" --namespace "$namespace" --create-namespace \
    --values "$name.yaml" --wait --timeout 8m >/dev/null
  echo "$name is ready."
}

install argo-cd argocd https://argoproj.github.io/argo-helm 10.20.13
install cloudnative-pg cnpg-system https://cloudnative-pg.github.io/charts 0.30.0
grafana=https://grafana-community.github.io/helm-charts
install loki monitoring "$grafana" 22.6.0
install tempo monitoring "$grafana" 3.2.2
install prometheus monitoring https://prometheus-community.github.io/helm-charts 31.3.1
install alloy monitoring https://grafana.github.io/helm-charts 1.17.0
install grafana monitoring "$grafana" 15.5.2
