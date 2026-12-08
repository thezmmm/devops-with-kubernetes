# Project Kustomize deployment

The todo project is managed with a Kustomize base and a GKE overlay.

## Render the manifests

```bash
kubectl kustomize apps/project/base
kubectl kustomize apps/project/overlays/gke
```

## Deploy to GKE

```bash
kubectl apply -k apps/project/overlays/gke
kubectl get service todo-server -n project --watch
```

The GKE overlay changes the todo frontend Service to `LoadBalancer`, uses the GKE `standard-rwo` StorageClass for the shared volume, and maps the local `todo-*:latest` image names to GHCR images. The todo-server Deployment uses `Recreate` because the shared PVC uses `ReadWriteOnce`.

## Resource requests and limits

The project workloads use measured, conservative defaults:

- todo-server: `100m`/`128Mi` requests, `500m`/`512Mi` limits
- todo-backend: `100m`/`128Mi` requests, `500m`/`512Mi` limits
- todo-db: `100m`/`128Mi` requests, `500m`/`512Mi` limits
- backup and CronJob containers use smaller requests and limits

Use `kubectl top pods -n project` to inspect actual usage and adjust these values based on real load.

## Automatic deployment

A push that changes the todo apps or project Kustomize files triggers `.github/workflows/project-gitops.yml`. The workflow builds and pushes SHA-tagged images, authenticates to GKE, creates or updates the branch namespace, applies the GKE overlay, updates both Deployments, and waits for rollout completion. The `main` branch remains in the `project` namespace; every other branch is deployed into a namespace with the branch name.

Configure these GitHub Actions secrets:

- `GKE_SA_KEY`: Google Cloud service-account JSON key
- `GKE_PROJECT`: GCP project ID
- `GKE_CLUSTER`: GKE cluster name
- `GKE_ZONE`: GKE cluster zone

Important: `GKE_SA_KEY` must contain the complete JSON key (including `{` and `}`), not only the key file path. The service account needs permission to get GKE credentials and deploy resources, usually `roles/container.developer`. Secrets are unavailable to workflows triggered from untrusted forks, so fork-triggered deployments should authenticate with Workload Identity Federation or run only in the upstream repository.

## Database backup to Google Cloud Storage

`todo-db-backup` runs every day at 02:00 UTC. It creates a gzipped `pg_dump`, then uploads it to the bucket configured in `todo-backup-config`.

Create the storage service-account key secret outside GitHub and the repository:

```bash
kubectl create secret generic storage-sa-key \
  --namespace project \
  --from-file=key.json=key.json
```

Then set `GCS_BUCKET` in `apps/todo-backend/manifests/backup-configmap.yaml` to a real bucket such as `gs://my-todo-backups`. Do not commit `key.json` or the Secret.

## Branch cleanup

`.github/workflows/project-branch-cleanup.yml` runs on GitHub branch deletion events and removes the namespace matching the deleted branch. It does not delete `main` or the protected `project` namespace.
