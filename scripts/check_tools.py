"""Report the tools this repository needs that are not installed."""

import shutil
import sys
from typing import Callable, Optional

# Command -> Homebrew package
REQUIRED = {
    "git": "git",
    "java": "temurin",
    "uv": "uv",
    "node": "node",
    "pnpm": "pnpm",
    "gitleaks": "gitleaks",
    "docker": "docker-desktop",
    "helm": "helm",
}


def missing_tools(which: Callable[[str], Optional[str]]) -> list[str]:
    return [tool for tool in REQUIRED if which(tool) is None]


def main() -> int:
    missing = missing_tools(shutil.which)
    if not missing:
        print("All required tools are installed.")
        return 0
    print(f"Missing tools: {', '.join(missing)}", file=sys.stderr)
    packages = " ".join(REQUIRED[tool] for tool in missing)
    print(f"Install them with: brew install {packages}", file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main())
