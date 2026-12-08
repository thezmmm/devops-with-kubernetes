param(
  [switch]$CreateCluster,
  [string]$ClusterName = "knative",
  [string]$ServingVersion = "1.20.0",
  [string]$KourierVersion = "1.20.0"
)

$ErrorActionPreference = "Stop"

if ($CreateCluster) {
  k3d cluster delete $ClusterName 2>$null
  k3d cluster create $ClusterName `
    --port "8082:30080@agent:0" `
    -p "8081:80@loadbalancer" `
    --agents 2 `
    --k3s-arg "--disable=traefik@server:0" `
    --image "rancher/k3s:v1.34.1-k3s1"
}

kubectl config use-context "k3d-$ClusterName"

Write-Host "Installing Knative Serving $ServingVersion..."
kubectl apply -f "https://github.com/knative/serving/releases/download/knative-v$ServingVersion/serving-crds.yaml"
kubectl apply -f "https://github.com/knative/serving/releases/download/knative-v$ServingVersion/serving-core.yaml"

Write-Host "Installing Kourier $KourierVersion..."
kubectl apply -f "https://github.com/knative-extensions/net-kourier/releases/download/knative-v$KourierVersion/kourier.yaml"
kubectl patch configmap/config-network `
  --namespace knative-serving `
  --type merge `
  --patch '{"data":{"ingress-class":"kourier.ingress.networking.knative.dev"}}'

Write-Host "Configuring magic DNS (sslip.io)..."
kubectl apply -f "https://github.com/knative/serving/releases/download/knative-v$ServingVersion/serving-default-domain.yaml"

Write-Host "Waiting for Knative components..."
kubectl wait --for=condition=Ready pods --all -n knative-serving --timeout=5m
kubectl wait --for=condition=Ready pods --all -n kourier-system --timeout=5m

Write-Host "Deploying serverless examples..."
kubectl apply -f apps/serverless/manifests

kubectl get pods -n knative-serving
kubectl get ksvc
