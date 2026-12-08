import http from 'node:http';
import https from 'node:https';
import k8s from '@kubernetes/client-node';

const GROUP = 'course.example.com';
const VERSION = 'v1';
const PLURAL = 'dummysites';

const kc = new k8s.KubeConfig();
if (process.env.KUBERNETES_SERVICE_HOST) kc.loadFromCluster();
else kc.loadFromDefault();

const custom = kc.makeApiClient(k8s.CustomObjectsApi);
const core = kc.makeApiClient(k8s.CoreV1Api);
const apps = kc.makeApiClient(k8s.AppsV1Api);

function safeName(name) {
  return String(name).toLowerCase().replace(/[^a-z0-9-]/g, '-').replace(/^-+|-+$/g, '').slice(0, 63);
}

async function fetchWebsite(value) {
  const url = new URL(value);
  if (!['http:', 'https:'].includes(url.protocol)) throw new Error(`Unsupported URL protocol: ${url.protocol}`);
  const client = url.protocol === 'https:' ? https : http;
  return new Promise((resolve, reject) => {
    const req = client.get(url, { headers: { 'User-Agent': 'DummySite-Controller/1.0' } }, response => {
      if (response.statusCode >= 300 && response.statusCode < 400 && response.headers.location) {
        response.resume();
        fetchWebsite(new URL(response.headers.location, url).toString()).then(resolve, reject);
        return;
      }
      if (response.statusCode < 200 || response.statusCode >= 300) {
        response.resume();
        reject(new Error(`Failed to fetch ${value}: HTTP ${response.statusCode}`));
        return;
      }
      const chunks = [];
      response.on('data', chunk => chunks.push(chunk));
      response.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
    });
    req.setTimeout(15000, () => req.destroy(new Error('Website request timed out')));
    req.on('error', reject);
  });
}

async function patchOrCreate(read, patch, create) {
  try {
    await read();
    await patch();
  } catch (error) {
    if (error.statusCode === 404) await create();
    else throw error;
  }
}

async function reconcile(site) {
  const namespace = site.metadata.namespace;
  const name = safeName(`dummysite-${site.metadata.name}`);
  const uid = site.metadata.uid;
  const websiteUrl = site.spec && site.spec.website_url;
  if (!websiteUrl) throw new Error(`DummySite ${namespace}/${site.metadata.name} has no website_url`);

  const html = await fetchWebsite(websiteUrl);
  const owner = {
    apiVersion: `${GROUP}/${VERSION}`,
    kind: 'DummySite',
    name: site.metadata.name,
    uid,
    controller: true,
    blockOwnerDeletion: true,
  };

  const configName = `${name}-html`;
  const configBody = { apiVersion: 'v1', kind: 'ConfigMap', metadata: { name: configName, namespace, ownerReferences: [owner] }, data: { 'index.html': html } };
  await patchOrCreate(
    () => core.readNamespacedConfigMap({ name: configName, namespace }),
    () => core.patchNamespacedConfigMap({ name: configName, namespace, body: configBody }),
    () => core.createNamespacedConfigMap({ namespace, body: configBody }),
  );

  const deployment = {
    apiVersion: 'apps/v1',
    kind: 'Deployment',
    metadata: { name, namespace, ownerReferences: [owner] },
    spec: {
      replicas: 1,
      selector: { matchLabels: { app: name } },
      template: {
        metadata: { labels: { app: name } },
        spec: {
          containers: [{
            name: 'nginx',
            image: 'nginx:1.27-alpine',
            ports: [{ containerPort: 80 }],
            volumeMounts: [{ name: 'html', mountPath: '/usr/share/nginx/html', readOnly: true }],
            resources: { requests: { cpu: '10m', memory: '16Mi' }, limits: { cpu: '100m', memory: '64Mi' } },
          }],
          volumes: [{ name: 'html', configMap: { name: configName } }],
        },
      },
    },
  };

  await patchOrCreate(
    () => apps.readNamespacedDeployment({ name, namespace }),
    () => apps.patchNamespacedDeployment({ name, namespace, body: deployment }),
    () => apps.createNamespacedDeployment({ namespace, body: deployment }),
  );

  const service = {
    apiVersion: 'v1',
    kind: 'Service',
    metadata: { name, namespace, ownerReferences: [owner] },
    spec: { selector: { app: name }, ports: [{ name: 'http', port: 80, targetPort: 80 }] },
  };

  await patchOrCreate(
    () => core.readNamespacedService({ name, namespace }),
    () => core.patchNamespacedService({ name, namespace, body: service }),
    () => core.createNamespacedService({ namespace, body: service }),
  );

  console.log(`Reconciled DummySite ${namespace}/${site.metadata.name} -> Service ${namespace}/${name}`);
}

async function reconcileAll() {
  try {
    const response = await custom.listClusterCustomObject({ group: GROUP, version: VERSION, plural: PLURAL });
    for (const site of response.items || []) {
      try {
        await reconcile(site);
      } catch (error) {
        console.error(`Failed to reconcile ${site.metadata.namespace}/${site.metadata.name}: ${error.message}`);
      }
    }
  } catch (error) {
    console.error(`Failed to list DummySites: ${error.message}`);
  }
}

const interval = Number(process.env.RECONCILE_INTERVAL_MS || 10000);
await reconcileAll();
setInterval(reconcileAll, interval);
console.log(`DummySite controller started; reconciliation every ${interval}ms`);
