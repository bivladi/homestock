#!/usr/bin/env bash
# Runs Homestock in k3s on this computer, from the images built here. Safe to run again.
# `just cluster` builds the images' content first.
set -euo pipefail
cd "$(dirname "$0")/../.."

cluster=homestock
context=k3d-$cluster
registry=ghcr.io/bivladi

if ! k3d cluster list "$cluster" >/dev/null 2>&1; then
  k3d cluster create --config deploy/cluster/k3d.yaml
fi

ids=()
for name in backend bff agent web; do
  # Without provenance, which holds the time and would make every build a new image.
  docker build --quiet --provenance=false --tag "$registry/homestock-$name:local" "$name" >/dev/null
  ids+=("$(docker image inspect --format '{{.Id}}' "$registry/homestock-$name:local")")
done
# The same images get the same name, so what did not change is not started again.
tag=local-$(printf '%s\n' "${ids[@]}" | shasum -a 256 | cut -c1-12)
images=()
for name in backend bff agent web; do
  docker tag "$registry/homestock-$name:local" "$registry/homestock-$name:$tag"
  images+=("$registry/homestock-$name:$tag")
done
k3d image import --cluster "$cluster" "${images[@]}"

deploy/cluster/prepare.sh "$context"
# What somebody changed by hand is put back, instead of stopping the update.
helm upgrade homestock deploy/helm/homestock --kube-context "$context" --install \
  --namespace homestock --values deploy/cluster/local.yaml --set images.tag="$tag" \
  --force-conflicts --wait --timeout 10m >/dev/null
echo "Homestock https://homestock.localhost:28443"
