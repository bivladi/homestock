{{/* A value of the secret "homestock" as an environment variable: (list "NAME" "key") */}}
{{- define "homestock.secret" -}}
- name: {{ index . 0 }}
  valueFrom:
    secretKeyRef: {name: homestock, key: {{ index . 1 }}}
{{- end }}

{{/* The image that the local stack uses, so its version is written once: (list . "postgres") */}}
{{- define "homestock.localImage" -}}
{{- $compose := (index . 0).Files.Get "files/compose.yaml" | fromYaml -}}
{{- get (get $compose.services (index . 1)) "image" -}}
{{- end }}

{{- define "homestock.ourImage" -}}
{{- $root := index . 0 -}}
{{ $root.Values.images.registry }}/homestock-{{ index . 1 }}:{{ required "images.tag is required: the commit to run" $root.Values.images.tag }}
{{- end }}

{{- define "homestock.url" -}}
{{ required "url is required, such as https://homestock.example.org" .Values.url }}
{{- end }}

{{- define "homestock.authUrl" -}}
{{ required "authUrl is required, such as https://auth.example.org" .Values.authUrl }}
{{- end }}

{{- define "homestock.host" -}}
{{ (split ":" (urlParse (include "homestock.url" .)).host)._0 }}
{{- end }}

{{- define "homestock.authHost" -}}
{{ (split ":" (urlParse (include "homestock.authUrl" .)).host)._0 }}
{{- end }}

{{/* Memory of one container: (list . "postgres") */}}
{{- define "homestock.resources" -}}
{{- $memory := get (index . 0).Values.memory (index . 1) -}}
requests: {memory: {{ $memory.request }}}
limits: {memory: {{ $memory.limit }}}
{{- end }}

{{/* What every pod has in common. The argument is the user it runs as. */}}
{{- define "homestock.pod" -}}
automountServiceAccountToken: false
# Otherwise Kubernetes adds variables such as POSTGRES_PORT, which mean something else to us.
enableServiceLinks: false
securityContext:
  runAsNonRoot: true
  runAsUser: {{ . }}
  runAsGroup: {{ . }}
  fsGroup: {{ . }}
  seccompProfile: {type: RuntimeDefault}
{{- end }}

{{- define "homestock.container" -}}
securityContext:
  allowPrivilegeEscalation: false
  capabilities: {drop: [ALL]}
{{- end }}

{{/* Waits for the database, so that a restart of the server is not a row of crashes. */}}
{{- define "homestock.waitForPostgres" -}}
initContainers:
  - name: wait-for-postgres
    image: {{ include "homestock.localImage" (list . "postgres") }}
    # Without a name for the user, pg_isready does not even try: this pod's user has none.
    command: [sh, -c, "until pg_isready --quiet --host=postgres --username=postgres; do sleep 1; done"]
    {{- include "homestock.container" . | nindent 4 }}
{{- end }}

{{/* Ready when the path answers. A slow start gets 5 minutes: (list "/path" port) */}}
{{- define "homestock.probes" -}}
startupProbe:
  httpGet: &health {path: {{ index . 0 }}, port: {{ index . 1 }}}
  periodSeconds: 2
  failureThreshold: 150
readinessProbe:
  httpGet: *health
  timeoutSeconds: 5
livenessProbe:
  httpGet: *health
  timeoutSeconds: 5
  periodSeconds: 20
  failureThreshold: 6
{{- end }}

{{/* A service inside the cluster: (list "name" port) */}}
{{- define "homestock.service" -}}
apiVersion: v1
kind: Service
metadata:
  name: {{ index . 0 }}
spec:
  selector: {app: {{ index . 0 }}}
  ports:
    - {name: http, port: {{ index . 1 }}}
{{- end }}
