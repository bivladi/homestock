# Runbook: Homestock on a server

One virtual machine runs everything in k3s ([ADR 9](../adr/0009-k3s-from-the-first-deployment.md)). **It holds test data only**, and all of it may be deleted at any time. A person starts each deployment from their own computer; GitHub has no access to the server.

Try every step on your own computer first: `just cluster` runs the same chart at https://homestock.localhost:28443, `just test-cluster` tests it, and `just cluster-down` deletes it. It needs `brew install k3d helm`, and Docker with 12 GB of memory.

Your computer needs `just setup` once, and `brew install kubectl`. Helm has to be version 4: `helm version --short`.

Replace `SERVER` with the address of the server, and `example.org` with your domain.

## Set up

### 1. Order the server

- Size: see [Memory](#memory). x86 or ARM, both work.
- Ubuntu LTS, with your SSH key and without a password.
- Firewall of the provider: let in TCP 22, 80 and 443, and nothing else.

`ssh root@SERVER true` asks for no password. The first time, it asks whether you trust the server.

### 2. Two addresses

At your domain provider, create two `A` records with the address of the server: `homestock` and `auth`.

`dig +short homestock.example.org auth.example.org` prints the address twice.

### 3. Install k3s

```bash
ssh root@SERVER 'curl -sfL https://get.k3s.io | INSTALL_K3S_VERSION=v1.37.4+k3s1 sh -s - --secrets-encryption --write-kubeconfig-mode 600'
```

`ssh root@SERVER k3s kubectl get nodes` prints one node that is `Ready`. Keep the version the same as in [`k3d.yaml`](../../deploy/cluster/k3d.yaml).

### 4. Give your computer access

The port of Kubernetes stays closed, so everything goes through SSH. The file with the access rights is as valuable as the server itself.

```bash
mkdir -p ~/.kube && install -m 600 /dev/null ~/.kube/homestock-server
```

```bash
ssh root@SERVER cat /etc/rancher/k3s/k3s.yaml | sed 's/: default$/: homestock-server/' > ~/.kube/homestock-server
```

In every terminal in which you work with the server:

```bash
export KUBECONFIG=~/.kube/homestock-server
```

Keep this open in another terminal:

```bash
ssh -N -L 6443:127.0.0.1:6443 root@SERVER
```

`kubectl --context homestock-server get nodes` prints the node.

### 5. Prepare the cluster

```bash
deploy/cluster/prepare.sh homestock-server
```

It prints "cert-manager is ready." and "Created the passwords." They are random, exist only on the server, and stay the same when you run it again.

### 6. Say where Homestock is

Create `deploy/cluster/server.yaml`, which Git ignores:

```yaml
url: https://homestock.example.org
authUrl: https://auth.example.org
issuer: letsencrypt-staging
```

Start with `letsencrypt-staging`: browsers do not trust its certificates, but mistakes do not count towards the limits of Let's Encrypt. Change it to `letsencrypt` once the certificate below is ready, and deploy again.

Choose the addresses for good. Keycloak stores them on its first start and refuses to sign in from others; changing them means [starting from nothing](#start-from-nothing).

### 7. Deploy

See below. Then `kubectl --context homestock-server --namespace homestock get certificate` says `True`, usually within two minutes. A deployment does not wait for it. If it stays `False`, `describe challenge` in the same namespace says why; mostly an address does not lead to the server yet. It tries again by itself.

## Deploy

`main` builds images for each commit, in the workflow "Images". The first time, make the four packages `homestock-*` public in their settings on GitHub.

```bash
just deploy main
```

It also takes the id of an older commit of `main`. It prints what runs now, what comes, and "Done.". The app is away for about a minute. A version that does not become ready within ten minutes is replaced by the one before it, and the command fails. The app is away for that time, because there is memory for one copy only. Ctrl-C does the same at once; wait until the command has ended.

**Going back** is deploying the older commit. The database keeps its newer form, so this works only when the migrations in between just added something.

### When a deployment fails

- **"… is deployed again"**: nothing to repair. To see why the new version failed, run `kubectl … get pods` and `describe pod` from [Look inside](#look-inside) while you deploy it again.
- **The very first one failed**: it stays, so look at its pods in the same way. Then deploy again, no matter which commit.
- **"… was cut off, or still runs"**: somebody else deploys right now, or a computer went to sleep in the middle. `helm history homestock --kube-context homestock-server --namespace homestock` shows since when. If nobody does:
  - When a version was deployed before, go back to it, and then deploy again:

    ```bash
    helm rollback homestock --kube-context homestock-server --namespace homestock --wait=legacy --force-conflicts
    ```

  - When it was the first one, remove it, and then deploy again:

    ```bash
    helm uninstall homestock --kube-context homestock-server --namespace homestock
    ```

  Both keep the database and the passwords.

## Test

Open the way to Mailpit in another terminal, then run the tests:

```bash
kubectl --context homestock-server --namespace homestock port-forward service/mailpit 28026:8025
```

```bash
export ONLINE_PASSWORD=$(kubectl --context homestock-server --namespace homestock get secret homestock --output 'go-template={{index .data "test-user-password" | base64decode}}')
```

```bash
ONLINE_URL=https://homestock.example.org ONLINE_AUTH_URL=https://auth.example.org ONLINE_MAILPIT_URL=http://localhost:28026 just test-online
```

Every test passes and none is skipped. Each run leaves a household "Home …".

## Look inside

All of these need the context and namespace: `--context homestock-server --namespace homestock`.

| What | How |
|---|---|
| Is everything running? | `kubectl … get pods` |
| Logs of a service | `kubectl … logs deployment/backend --tail 100` |
| Why does a pod not start? | `kubectl … describe pod <name>` |
| Emails | `kubectl … port-forward service/mailpit 28026:8025`, then http://localhost:28026 |
| Password of anna@example.com and ben@example.com | `kubectl … get secret homestock --output 'go-template={{index .data "test-user-password" \| base64decode}}'` |
| Database | `kubectl … exec --stdin --tty postgres-0 -- psql --username=postgres homestock` |
| Versions so far | `helm history homestock --kube-context homestock-server --namespace homestock` |

**Keycloak's settings** have no address, not even through SSH, because its admin pages insist on the public one. Its command line works. For example, to see the settings of the realm:

```bash
kubectl --context homestock-server --namespace homestock exec deployment/keycloak --container keycloak -- bash -c '/opt/keycloak/bin/kcadm.sh get realms/homestock --no-config --server http://localhost:8080 --realm master --user admin --password "$KC_BOOTSTRAP_ADMIN_PASSWORD"'
```

Keycloak reads the realm file only once, into an empty database. A later change of the file needs the same change with `kcadm.sh update`, or starting from nothing.

## Start from nothing

This deletes all households, accounts and passwords for good:

```bash
kubectl --context homestock-server delete namespace homestock
```

Then continue at step 5.

## Memory

Measured on 2026-12-30 with `just cluster`: k3s in Docker on an ARM Mac, limited to 7600 MiB like a server with 8 GB. In MiB, the usual use and the highest:

| | Idle, 5 minutes | Gate scenario, 3 times |
|---|---|---|
| The application and k3s | 2919 / 2926 | 3110 / 3114 |
| With the additions of Phase 3 | 5238 / 5295 | 5283 / 5303 |
| The same, while a new version starts | | 5534 / 5566 |

Nothing was killed or restarted. Single parts under load: Keycloak 584, backend 364, BFF 270, Postgres 102, agent 69, Prometheus 407, Grafana 234, Loki 152, all of Argo CD 120.

**It fits in 8 GB, but Phase 3 leaves little room.** The highest number is 5566 MiB, or 5.8 GB, and the plan allowed 6 GB. The numbers count files that were read recently, about 900 MiB of them with everything installed; Linux can give some of that back when a program needs it. k3s itself takes about 1200 MiB. The application as it is deployed now needs less than half of the server.

What these numbers do not show, and what will add to them:

- Our services send no traces yet, so Tempo was idle. Argo CD had no application to watch.
- The agent does nothing yet. Its work arrives in Phase 2.
- An x86 server and its operating system may differ.

To measure again, on a server too: `python3 scripts/measure_memory.py --context homestock-server --seconds 60`. The additions of Phase 3 are in [`deploy/cluster/phase3`](../../deploy/cluster/phase3) and go only into the cluster on this computer.
