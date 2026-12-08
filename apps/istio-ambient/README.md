# Istio Ambient Mesh

This directory contains the setup for Exercise 5.2: the Istio Ambient mode on a k3d cluster.

## Prerequisites

- k3d cluster
- `kubectl`
- `istioctl`
- Prometheus in the `monitoring` namespace

Install the Istio CLI, for example:

```powershell
curl.exe -LO https://github.com/istio/istio/releases/download/<ISTIO_VERSION>/istio-<ISTIO_VERSION>-win.zip
Expand-Archive istio-<ISTIO_VERSION>-win.zip -DestinationPath .
$env:PATH += ";$PWD\istio-<ISTIO_VERSION>-win\bin"
```

Create or start the k3d cluster, then run:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/setup-istio-ambient.ps1
```

The script installs Gateway API, Istio in ambient profile, Prometheus/Kiali addons, the Bookinfo sample app, and an HTTP route.

## Prometheus

The Kiali configuration is in `manifests/kiali.yaml`:

```yaml
prometheus:
  enabled: true
  url: http://prom-prometheus-server.monitoring:80
```

If the Helm release name differs, inspect the service:

```powershell
kubectl get svc -n monitoring
```

## Verify

```powershell
kubectl get pods -n istio-system
kubectl get pods -n default
kubectl get gateway,httproute -n default
istioctl ztunnel-config workloads
```

Open the Bookinfo product page:

```powershell
kubectl port-forward -n default svc/bookinfo-gateway-istio 8080:80
```

Then open `http://localhost:8080/productpage`.

Open Kiali:

```powershell
istioctl dashboard kiali
```

Generate traffic with:

```powershell
1..100 | ForEach-Object { Invoke-WebRequest http://localhost:8080/productpage -UseBasicParsing | Out-Null }
```

## Cleanup

```powershell
kubectl delete -f apps/istio-ambient/manifests/httproute.yaml
kubectl delete -f apps/istio-ambient/manifests/gateway.yaml
kubectl delete -f https://raw.githubusercontent.com/istio/istio/master/samples/bookinfo/platform/kube/bookinfo.yaml
kubectl delete -f apps/istio-ambient/manifests/kiali.yaml
istioctl uninstall --purge -y
kubectl delete namespace istio-system
```
