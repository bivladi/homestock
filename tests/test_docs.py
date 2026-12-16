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


def test_pull_request_template_has_four_parts() -> None:
    text = (ROOT / ".github/pull_request_template.md").read_text(encoding="utf-8")

    found = sections(text)

    assert list(found) == ["Spec and plan", "Decisions", "Problems found", "Verification"]
    assert "| Problem | Found by | Resolution |" in found["Problems found"]
