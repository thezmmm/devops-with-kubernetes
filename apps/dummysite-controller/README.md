# DummySite controller

This controller implements a custom `course.example.com/v1` `DummySite` resource.

For each resource it:

1. reads `spec.website_url`;
2. downloads the HTML;
3. creates a ConfigMap containing `index.html`;
4. creates an nginx Deployment that mounts the ConfigMap;
5. creates a ClusterIP Service.

## Apply

```bash
kubectl apply -f apps/dummysite-controller/manifests/crd.yaml
kubectl apply -f apps/dummysite-controller/manifests/rbac.yaml
kubectl apply -f apps/dummysite-controller/manifests/deployment.yaml
kubectl apply -f apps/dummysite-controller/manifests/dummysite-example.yaml
```

Check the resources:

```bash
kubectl get dummysites
kubectl get configmap,deployment,service -l ''
kubectl get deployment dummysite-example
kubectl get service dummysite-example
kubectl logs deployment/dummysite-controller
```

Test the generated site on k3d or GKE:

```bash
kubectl port-forward service/dummysite-example 8080:80
```

Open `http://localhost:8080/`.

## Custom resource

```yaml
apiVersion: course.example.com/v1
kind: DummySite
metadata:
  name: example
  namespace: default
spec:
  website_url: "https://example.com/"
```
