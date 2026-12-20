"""The API contract that Java and the web app are generated from."""

import yaml
from conftest import ROOT, git

CONTRACT = ROOT / "contracts/openapi.yaml"


def test_generated_code_is_ignored() -> None:
    for path in ["web/src/generated/api.ts", "backend/build/generated/openapi/x.java"]:
        assert git(ROOT, "check-ignore", "--no-index", path, check=False).returncode == 0, path


def test_contract_describes_the_java_api() -> None:
    contract = yaml.safe_load(CONTRACT.read_text(encoding="utf-8"))

    assert contract["openapi"].startswith("3.1")
    assert {"/api/me", "/api/households", "/api/households/{householdId}"} <= set(contract["paths"])
    assert "Problem" in contract["components"]["schemas"]


def test_every_error_is_a_problem() -> None:
    contract = yaml.safe_load(CONTRACT.read_text(encoding="utf-8"))
    responses = contract["components"].get("responses", {})

    for path, operations in contract["paths"].items():
        for method, operation in operations.items():
            if method == "parameters":
                continue
            for status, response in operation["responses"].items():
                if not status.startswith("4"):
                    continue
                if "$ref" in response:
                    response = responses[response["$ref"].rsplit("/", 1)[1]]
                if status == "401":
                    # Spring Security and the BFF answer 401 without a body.
                    assert "content" not in response, (path, method)
                    continue
                schema = response["content"]["application/problem+json"]["schema"]
                assert schema == {"$ref": "#/components/schemas/Problem"}, (path, method, status)
