# internal-template

The baseline of every `javanix-portal` repository, as a GitHub **template repository**: `.github/CODEOWNERS`,
`.github/dependabot.yml` (extend it with the project's ecosystems), `.github/workflows/gitleaks.yml`, a caller of the shared
workflow in [`internal-ci`](https://github.com/javanix-portal/internal-ci), and a `CLAUDE.md` with the checklist of a new repository
(releases, dependencies, CI, branch protection) that stays in the new repository, so that both a person and Claude Code see it there.

Create a repository: `internal-ci/scripts/new-repo.sh <name> [--public] [--release <component>]` (`--release` also writes the files of the Release button) or "Use this template" on this page. Then follow
[new-repository.md](https://github.com/javanix-portal/internal-ci/blob/main/docs/new-repository.md). A template is copied once:
changing it does not change existing repositories.

This README is the template's own; replace it in a new repository. No LICENSE here: each project chooses its own.

Portal-wide architecture and development policy: [infrastructure docs](https://github.com/javanix-portal/infrastructure/blob/main/docs/README.md).
