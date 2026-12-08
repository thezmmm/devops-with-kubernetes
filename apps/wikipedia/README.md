# Wikipedia init and sidecar app

This app demonstrates init containers and sidecar containers:

- `initial-wikipedia-page` downloads the Kubernetes Wikipedia page before nginx starts.
- `nginx` serves `/usr/share/nginx/html`.
- `wikipedia-random-sidecar` waits 5–15 minutes, downloads a random Wikipedia page, and atomically replaces `index.html`.

Both containers share an `emptyDir` volume mounted at nginx's public directory.

## Deploy

```powershell
kubectl apply -f apps/wikipedia/manifests/deployment.yaml
kubectl apply -f apps/wikipedia/manifests/service.yaml
kubectl apply -f apps/wikipedia/manifests/ingress.yaml
```

Verify:

```powershell
kubectl get pods -n exercises -l app=wikipedia
kubectl logs -n exercises deployment/wikipedia -c initial-wikipedia-page
kubectl logs -n exercises deployment/wikipedia -c wikipedia-random-sidecar
kubectl port-forward -n exercises service/wikipedia 8080:80
```

Open `http://localhost:8080/`.
