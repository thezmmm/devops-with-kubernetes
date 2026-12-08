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

## Automatic deployment

A push that changes the todo apps or project Kustomize files triggers `.github/workflows/project-gitops.yml`. The workflow builds and pushes SHA-tagged images, authenticates to GKE, creates or updates the branch namespace, applies the GKE overlay, updates both Deployments, and waits for rollout completion. The `main` branch remains in the `project` namespace; every other branch is deployed into a namespace with the branch name.

Configure these GitHub Actions secrets:

- `GKE_SA_KEY`: Google Cloud service-account JSON key
- `GKE_PROJECT`: GCP project ID
- `GKE_CLUSTER`: GKE cluster name
- `GKE_ZONE`: GKE cluster zone

## Branch cleanup

`.github/workflows/project-branch-cleanup.yml` runs on GitHub branch deletion events and removes the namespace matching the deleted branch. It does not delete `main` or the protected `project` namespace.
