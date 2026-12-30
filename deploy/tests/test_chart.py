"""What the Helm chart installs on a server. These checks need Helm, but no running Docker."""

import json
import re
import subprocess
from typing import Any

import pytest
import yaml
from conftest import COMPOSE_FILE, REALM_FILE, TESTS

CHART = TESTS.parent / "helm" / "homestock"
SETTINGS = {
    "url": "https://homestock.example.org",
    "authUrl": "https://auth.example.org",
    "images.tag": "0123abc",
    "issuer": "letsencrypt",
}
OURS = {"backend", "bff", "agent", "web"}


def helm_template(settings: dict[str, str]) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        ["helm", "template", "homestock", str(CHART), "--namespace", "homestock"]
        + [f"--set={name}={value}" for name, value in settings.items()],
        capture_output=True,
        encoding="utf-8",
    )


def render(**changes: str) -> str:
    result = helm_template(SETTINGS | changes)
    assert result.returncode == 0, result.stderr
    return result.stdout


@pytest.fixture(scope="module")
def text() -> str:
    return render()


@pytest.fixture(scope="module")
def objects(text: str) -> list[dict[str, Any]]:
    return [found for found in yaml.safe_load_all(text) if found]


def of_kind(objects: list[dict[str, Any]], *kinds: str) -> dict[str, dict[str, Any]]:
    return {found["metadata"]["name"]: found for found in objects if found["kind"] in kinds}


def pods(objects: list[dict[str, Any]]) -> dict[str, dict[str, Any]]:
    owners = of_kind(objects, "Deployment", "StatefulSet")
    return {name: owner["spec"]["template"]["spec"] for name, owner in owners.items()}


def environment(pod: dict[str, Any]) -> dict[str, Any]:
    [container] = pod["containers"]
    return {entry["name"]: entry.get("value", entry.get("valueFrom")) for entry in container["env"]}


def realm(objects: list[dict[str, Any]]) -> dict[str, Any]:
    return json.loads(of_kind(objects, "ConfigMap")["realm"]["data"]["homestock-realm.json"])


def test_everything_is_installed(objects: list[dict[str, Any]]) -> None:
    assert set(pods(objects)) == OURS | {"postgres", "keycloak", "mailpit"}
    assert set(of_kind(objects, "Service")) == set(pods(objects))


def test_nobody_can_register(objects: list[dict[str, Any]]) -> None:
    """The realm is the local one, except for registration and what must be secret."""
    expected = json.loads(REALM_FILE.read_text(encoding="utf-8"))
    expected["registrationAllowed"] = False
    for client in expected["clients"]:
        if "secret" in client:
            name = client["clientId"].replace("-", "_").upper()
            client["secret"] = f"${{{name}_CLIENT_SECRET}}"
    for user in expected["users"]:
        user["credentials"][0]["value"] = "${HOMESTOCK_TEST_USER_PASSWORD}"

    assert realm(objects) == expected


def test_no_secret_is_in_the_chart(text: str, objects: list[dict[str, Any]]) -> None:
    # init.sh names today's passwords as defaults. The chart must set every one of them.
    script = of_kind(objects, "ConfigMap")["postgres-init"]["data"]["init.sh"]
    defaults = set(re.findall(r"\$\{(\w+):-[\w-]*local-only\}", script))
    assert len(defaults) == 4
    assert defaults <= set(environment(pods(objects)["postgres"]))

    assert "local-only" not in text.replace(script.replace("\n", "\n    "), "")
    assert of_kind(objects, "Secret") == {}
    for name, pod in pods(objects).items():
        for key, value in environment(pod).items():
            if re.search("PASSWORD|SECRET", key):
                assert value["secretKeyRef"]["name"] == "homestock", f"{name}: {key}"


def test_every_placeholder_of_the_realm_is_filled(objects: list[dict[str, Any]]) -> None:
    placeholders = set(re.findall(r"\$\{([A-Z_]+)\}", json.dumps(realm(objects))))

    assert placeholders
    assert placeholders <= set(environment(pods(objects)["keycloak"]))


def test_only_the_app_and_the_login_are_public(objects: list[dict[str, Any]]) -> None:
    public = {
        (rule["host"], path["path"], path["pathType"], path["backend"]["service"]["name"])
        for ingress in of_kind(objects, "Ingress").values()
        for rule in ingress["spec"]["rules"]
        for path in rule["http"]["paths"]
    }

    assert public == {
        ("homestock.example.org", "/api/", "Prefix", "bff"),
        ("homestock.example.org", "/oauth2/", "Prefix", "bff"),
        ("homestock.example.org", "/login/", "Prefix", "bff"),
        ("homestock.example.org", "/logout", "Exact", "bff"),
        ("homestock.example.org", "/", "Prefix", "web"),
        ("auth.example.org", "/realms/homestock/", "Prefix", "keycloak"),
        ("auth.example.org", "/resources/", "Prefix", "keycloak"),
    }
    types = {name: found["spec"].get("type") for name, found in of_kind(objects, "Service").items()}
    assert set(types.values()) <= {None, "ClusterIP"}
    for pod in pods(objects).values():
        assert "hostNetwork" not in pod
        assert all("hostPort" not in port for port in pod["containers"][0]["ports"])


def test_http_leads_to_https(objects: list[dict[str, Any]]) -> None:
    ingresses = of_kind(objects, "Ingress")
    entry = "traefik.ingress.kubernetes.io/router.entrypoints"
    by_entry = {found["metadata"]["annotations"][entry]: found for found in ingresses.values()}

    assert set(by_entry) == {"web", "websecure"}
    assert by_entry["websecure"]["spec"]["tls"][0]["hosts"] == [
        "homestock.example.org",
        "auth.example.org",
    ]
    middleware = by_entry["web"]["metadata"]["annotations"][
        "traefik.ingress.kubernetes.io/router.middlewares"
    ]
    assert middleware == "homestock-https@kubernetescrd"
    assert of_kind(objects, "Middleware")["https"]["spec"] == {
        "redirectScheme": {"scheme": "https", "permanent": True}
    }


def test_the_agent_has_no_test_endpoints(objects: list[dict[str, Any]]) -> None:
    assert environment(pods(objects)["agent"])["HOMESTOCK_PROFILE"] == "production"
    assert "SPRING_PROFILES_ACTIVE" not in environment(pods(objects)["bff"])


def test_each_service_gets_only_its_own_client_secret(objects: list[dict[str, Any]]) -> None:
    found = {
        name: {key for key in environment(pod) if key.endswith("CLIENT_SECRET")}
        for name, pod in pods(objects).items()
        if name in OURS
    }
    assert found == {
        "backend": set(),
        "bff": {"HOMESTOCK_BFF_CLIENT_SECRET"},
        "agent": {"HOMESTOCK_AGENT_CLIENT_SECRET"},
        "web": set(),
    }


def test_every_container_has_limits_and_checks(objects: list[dict[str, Any]]) -> None:
    for name, pod in pods(objects).items():
        [container] = pod["containers"]
        assert container["resources"]["requests"]["memory"], name
        assert container["resources"]["limits"]["memory"], name
        assert "readinessProbe" in container, name
        assert pod["automountServiceAccountToken"] is False, name
        assert pod["securityContext"]["runAsNonRoot"] is True, name
        assert pod["securityContext"]["runAsUser"] > 0, name
        for found in [container, *pod.get("initContainers", [])]:
            assert found["securityContext"] == {
                "allowPrivilegeEscalation": False,
                "capabilities": {"drop": ["ALL"]},
            }, name


def test_images_are_those_of_the_local_stack(objects: list[dict[str, Any]]) -> None:
    local = yaml.safe_load(COMPOSE_FILE.read_text(encoding="utf-8"))["services"]
    images = {name: pod["containers"][0]["image"] for name, pod in pods(objects).items()}

    assert images == {
        **{name: local[name]["image"] for name in ["postgres", "keycloak", "mailpit"]},
        **{name: f"ghcr.io/bivladi/homestock-{name}:0123abc" for name in OURS},
    }


def test_an_update_never_needs_memory_for_two_copies(objects: list[dict[str, Any]]) -> None:
    deployments = of_kind(objects, "Deployment")
    assert deployments
    for name, found in deployments.items():
        assert found["spec"]["strategy"] == {"type": "Recreate"}, name
        assert found["spec"]["replicas"] == 1, name


@pytest.mark.parametrize(
    ("issuer", "server"),
    [
        ("selfsigned", None),
        ("letsencrypt-staging", "https://acme-staging-v02.api.letsencrypt.org/directory"),
        ("letsencrypt", "https://acme-v02.api.letsencrypt.org/directory"),
    ],
)
def test_who_signs_the_certificate(issuer: str, server: str | None) -> None:
    found = [entry for entry in yaml.safe_load_all(render(issuer=issuer)) if entry]
    [spec] = [entry["spec"] for entry in of_kind(found, "Issuer").values()]

    assert spec.get("acme", {}).get("server") == server
    assert ("selfSigned" in spec) == (server is None)


def test_a_broken_postgres_is_replaced_by_the_old_one(objects: list[dict[str, Any]]) -> None:
    """With the default, Kubernetes keeps waiting for the broken pod, even after going back."""
    [postgres] = of_kind(objects, "StatefulSet").values()
    assert postgres["spec"].get("podManagementPolicy") == "Parallel"


@pytest.mark.parametrize("missing", ["url", "authUrl", "images.tag"])
def test_missing_settings_are_refused(missing: str) -> None:
    result = helm_template(SETTINGS | {missing: ""})
    assert result.returncode != 0
    assert f"{missing} is required" in result.stderr


def test_unknown_issuer_is_refused() -> None:
    result = helm_template(SETTINGS | {"issuer": "letsencrpt"})
    assert result.returncode != 0
    assert "issuer must be" in result.stderr


def test_a_port_in_the_address_is_kept() -> None:
    """The cluster on a developer's computer is not on port 443."""
    text = render(url="https://homestock.localhost:28443", authUrl="https://auth.localhost:28443")
    found = [entry for entry in yaml.safe_load_all(text) if entry]

    redirect = of_kind(found, "Middleware")["https"]["spec"]["redirectScheme"]
    assert redirect["port"] == "28443"
    [certificate] = of_kind(found, "Certificate").values()
    assert certificate["spec"]["dnsNames"] == ["homestock.localhost", "auth.localhost"]
    issuer = environment(pods(found)["bff"])["HOMESTOCK_ISSUER"]
    assert issuer == "https://auth.localhost:28443/realms/homestock"
