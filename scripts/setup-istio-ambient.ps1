param(
  [string]$Context = "k3d-mycluster"
)

$ErrorActionPreference = "Stop"

kubectl config use-context $Context
kubectl config current-context

Write-Host "Installing Gateway API CRDs..."
kubectl get crd gateways.gateway.networking.k8s.io 2>$null
if ($LASTEXITCODE -ne 0) {
  kubectl apply -f https://github.com/kubernetes-sigs/gateway-api/releases/download/v1.4.0/standard-install.yaml
}

Write-Host "Installing Istio ambient profile..."
istioctl install --set profile=ambient --skip-confirmation

Write-Host "Labeling default namespace for ambient dataplane..."
kubectl apply -f apps/istio-ambient/manifests/namespace.yaml

Write-Host "Checking Prometheus in monitoring namespace..."
kubectl get svc prom-prometheus-server -n monitoring
if ($LASTEXITCODE -ne 0) {
  throw "Prometheus service prom-prometheus-server was not found in namespace monitoring"
}

Write-Host "Installing Kiali addon..."
kubectl apply -f https://raw.githubusercontent.com/istio/istio/master/samples/addons/kiali.yaml
kubectl -n istio-system apply -f apps/istio-ambient/manifests/kiali.yaml
kubectl -n istio-system rollout restart deployment/kiali

Write-Host "Deploying Bookinfo sample application..."
kubectl apply -f https://raw.githubusercontent.com/istio/istio/master/samples/bookinfo/platform/kube/bookinfo.yaml
kubectl apply -f apps/istio-ambient/manifests/gateway.yaml
kubectl apply -f apps/istio-ambient/manifests/httproute.yaml

Write-Host "Waiting for Bookinfo pods..."
kubectl -n default wait --for=condition=Ready pods --all --timeout=5m

Write-Host "Validating installation..."
kubectl get pods -n istio-system
kubectl get pods -n default
kubectl get gateway,httproute -n default
kubectl get svc kiali -n istio-system
