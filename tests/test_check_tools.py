from typing import Optional

from check_tools import missing_tools


def test_missing_tools_lists_only_missing() -> None:
    def which(name: str) -> Optional[str]:
        return None if name in {"gitleaks", "pnpm"} else f"/usr/bin/{name}"

    assert sorted(missing_tools(which)) == ["gitleaks", "pnpm"]


def test_nothing_missing() -> None:
    assert missing_tools(lambda name: f"/usr/bin/{name}") == []
