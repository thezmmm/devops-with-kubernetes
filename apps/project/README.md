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

The GKE overlay changes the todo frontend Service to `LoadBalancer`, uses the GKE `standard-rwo` StorageClass for the shared volume, and maps the local `todo-*:latest` image names to GHCR images.
