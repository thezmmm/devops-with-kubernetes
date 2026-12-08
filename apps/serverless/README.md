# Knative Serving on k3d

## Create the cluster

The cluster disables Traefik and uses Kubernetes 1.34 because the latest Kourier/Knative components may require it.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/setup-knative.ps1 -CreateCluster
```

Without recreating an existing cluster:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/setup-knative.ps1
```

## Verify Knative

```powershell
kubectl get pods -n knative-serving
kubectl get pods -n kourier-system
kubectl get configmap config-domain -n knative-serving
```

## Deploy examples

```powershell
kubectl apply -f apps/serverless/manifests/hello.yaml
kubectl apply -f apps/serverless/manifests/autoscale.yaml
kubectl get ksvc
```

The setup script configures Magic DNS with sslip.io. Call a service by using its URL from `kubectl get ksvc` as the HTTP `Host` header:

```powershell
$hostName = kubectl get ksvc hello -o jsonpath='{.status.url}'
$hostName = $hostName.Replace('http://', '')
curl.exe -H "Host: $hostName" http://localhost:8081/
```

## Autoscaling

```powershell
kubectl get pods -n default -w
kubectl get ksvc autoscale
```

## Traffic splitting

Create the first revision:

```powershell
kubectl apply -f apps/serverless/manifests/traffic-v1.yaml
kubectl get ksvc traffic
kubectl get revisions
```

Create the second revision and split traffic 75/25:

```powershell
kubectl apply -f apps/serverless/manifests/traffic-v2.yaml
kubectl get ksvc traffic -o jsonpath='{.status.traffic}'
```

Test repeatedly:

```powershell
$hostName = (kubectl get ksvc traffic -o jsonpath='{.status.url}').Replace('http://', '')
1..40 | ForEach-Object { curl.exe -s -H "Host: $hostName" http://localhost:8081/ }
```

## CrashLoopBackOff troubleshooting

If webhook, controller, or net-kourier-controller pods crash, inspect logs:

```powershell
kubectl logs -n knative-serving deploy/controller
kubectl logs -n knative-serving deploy/webhook
kubectl logs -n kourier-system deploy/net-kourier-controller
```

A common cause is an incompatible Kubernetes minor version or missing feature gates. This setup uses k3d Kubernetes `v1.34.1-k3s1`; all pods must become Ready before deploying services.

## Cleanup

```powershell
k3d cluster delete knative
```
