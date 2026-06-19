# GitOps (OpenShift GitOps / Argo CD)

Este directorio contiene los manifiestos para instalar Surf Report en OpenShift vía Argo CD.

## Estructura
- `argocd/`: `ApplicationSet` y `Application` de bootstrap
- `apps/`: apps Kustomize (base + overlays por ambiente)

## Ambientes
- `dev` despliega a `surf-report-dev`
- `prod` despliega a `surf-report-prod`

## Instalación (alto nivel)
1. Asegura que exista OpenShift GitOps (namespace `openshift-gitops`) y que el Argo CD instance tenga permisos para crear recursos en los namespaces destino.
2. Aplica `gitops/argocd/applicationset-env.yaml` para que Argo descubra y sincronice las apps de `gitops/apps/*/overlays/{dev,prod}`.
3. Crea los secretos necesarios (por ejemplo `OPENAI_API_KEY`, `OPENAI_BASE_URL`) en los namespaces `surf-report-dev` / `surf-report-prod`.

