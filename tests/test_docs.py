import json
import re
from pathlib import Path

from conftest import ROOT, git

MAX_INSTRUCTION_LINES = 200
ADR_SECTIONS = ["Context", "Decision", "Alternatives considered", "Consequences"]


def project_files(pattern: str) -> list[Path]:
    """Files git tracks or would track, so node_modules and build folders are left out."""
    names = git(ROOT, "ls-files", "-z", "--cached", "--others", "--exclude-standard", pattern)
    return sorted(ROOT / name for name in names.stdout.split("\0") if (ROOT / name).is_file())


def sections(text: str) -> dict[str, str]:
    """Second-level headings with the text below each."""
    parts = re.split(r"^## (.+)$", text, flags=re.MULTILINE)
    return {title.strip(): body.strip() for title, body in zip(parts[1::2], parts[2::2])}


def test_adrs_follow_the_format() -> None:
    adrs = project_files("docs/adr/*.md")
    assert len(adrs) >= 4

    for number, adr in enumerate(adrs, start=1):
        text = adr.read_text(encoding="utf-8")
        assert re.fullmatch(rf"{number:04d}-[a-z0-9-]+\.md", adr.name), adr.name
        assert text.startswith(f"# {number}. "), adr.name
        assert re.search(
            r"^Status: (proposed|accepted|superseded by \d{4}) · \d{4}-\d{2}-\d{2}$",
            text,
            flags=re.MULTILINE,
        ), adr.name
        found = sections(text)
        assert list(found) == ADR_SECTIONS, adr.name
        assert all(found.values()), f"{adr.name} has an empty section"


def test_instruction_files_are_short() -> None:
    files = [*project_files("*AGENTS.md"), *project_files("*CLAUDE.md")]
    assert ROOT / "AGENTS.md" in files
    assert ROOT / "CLAUDE.md" in files

    too_long = [
        str(path.relative_to(ROOT))
        for path in files
        if len(path.read_text(encoding="utf-8").splitlines()) > MAX_INSTRUCTION_LINES
    ]
    assert too_long == []


def test_folder_table_is_complete() -> None:
    folders = {
        name.split("/")[0] for name in git(ROOT, "ls-files").stdout.splitlines() if "/" in name
    }
    table = sections((ROOT / "AGENTS.md").read_text(encoding="utf-8"))["Folders"]

    assert sorted(folder for folder in folders if f"`{folder}/" not in table) == []


def test_instructions_name_what_exists() -> None:
    """A renamed folder or command must not leave wrong instructions behind."""
    recipes = set(
        re.findall(
            r"^([a-z][\w-]*)[^:=\n]*:(?!=)",
            (ROOT / "justfile").read_text(encoding="utf-8"),
            flags=re.MULTILINE,
        )
    )
    folders = {
        name.split("/")[0] for name in git(ROOT, "ls-files").stdout.splitlines() if "/" in name
    }
    checked, wrong = 0, []
    for file in [*project_files("*AGENTS.md"), *project_files(".claude/skills/*/SKILL.md")]:
        for code in re.findall(r"`([^`\n]+)`", file.read_text(encoding="utf-8")):
            if command := re.fullmatch(r"just ([a-z][a-z0-9 -]*)", code):
                missing = [name for name in command[1].split() if name not in recipes]
            elif re.fullmatch(r"[\w./-]+/[\w./-]*", code) and not re.search(r"\.\.\.|NNNN", code):
                first = code.split("/")[0]
                base = ROOT if first in folders else file.parent if first == "src" else None
                if base is None:
                    continue
                # Generated folders appear with the first build. Until then, git knows them as
                # folders only by the slash at the end, which a Path would drop.
                ignored = (
                    git(ROOT, "check-ignore", "-q", f"{base}/{code}", check=False).returncode == 0
                )
                missing = [] if (base / code).exists() or ignored else [code]
            else:
                continue
            checked += 1
            wrong += [f"{file.relative_to(ROOT)}: {name}" for name in missing]
    assert checked > 30
    assert wrong == []


def test_claude_md_has_the_required_rules() -> None:
    text = (ROOT / "CLAUDE.md").read_text(encoding="utf-8")

    for rule in ["@AGENTS.md", "docs/specs/", "docs/plans/", "prepare-pr"]:
        assert rule in text


def test_skills_have_name_and_description() -> None:
    skills = project_files(".claude/skills/*/SKILL.md")
    assert skills

    for skill in skills:
        text = skill.read_text(encoding="utf-8")
        frontmatter = re.match(r"---\n(.*?)\n---\n", text, flags=re.DOTALL)
        assert frontmatter, skill
        fields = dict(re.findall(r"^(\w[\w-]*): *(.+)$", frontmatter[1], flags=re.MULTILINE))
        assert fields.get("name") == skill.parent.name
        assert fields.get("description")


def test_claude_code_turns_on_the_plugin_the_plans_use() -> None:
    """Plans name superpowers skills, so a fresh clone must offer that plugin."""
    settings = json.loads((ROOT / ".claude/settings.json").read_text(encoding="utf-8"))

    assert settings["enabledPlugins"]["superpowers@claude-plugins-official"] is True
    marketplace = settings["extraKnownMarketplaces"]["claude-plugins-official"]
    assert marketplace["source"] == {
        "source": "github",
        "repo": "anthropics/claude-plugins-official",
    }


def test_the_process_is_described_and_linked() -> None:
    process = ROOT / "docs/process.md"
    assert process.is_file()
    assert "docs/process.md" in (ROOT / "AGENTS.md").read_text(encoding="utf-8")
    assert "docs/process.md" in (ROOT / "README.md").read_text(encoding="utf-8")


def test_pull_request_template_is_short() -> None:
    """Readers want to know what changed. How it was built stays in a local report."""
    text = (ROOT / ".github/pull_request_template.md").read_text(encoding="utf-8")

    assert list(sections(text)) == ["What changed", "Good to know"]
