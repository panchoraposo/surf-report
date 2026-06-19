# Ansible (bootstrap opcional)

Estos playbooks ayudan a bootstrapear la instalación GitOps en un clúster OpenShift donde **ya existe** OpenShift GitOps (Argo CD).

## Requisitos
- `oc` autenticado contra el clúster
- Ansible + colección `kubernetes.core`

## Uso

```bash
ansible-galaxy collection install -r ansible/requirements.yml
ansible-playbook -i ansible/inventory.ini ansible/playbooks/bootstrap-gitops.yml
```

El playbook aplica `gitops/argocd/applicationset-env.yaml` y crea secretos placeholder (`surf-openai`) en `surf-report-dev` y `surf-report-prod`.

