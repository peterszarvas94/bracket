# Bracket

- For every task in `peterszarvas94/bracket`, once the relevant checks and
  verification pass, commit, push, open a GitHub PR and merge it into `master`
  without asking for approval. Delete the merged remote task branch and
  fast-forward the base checkout. This approval covers Bracket only.
- Every merge to `master` is a public release, including docs changes. After
  updating from `origin/master`, run `make release-prepare` for a patch or
  `make release-prepare VERSION=x.y.z` for an explicit version. Commit `VERSION`
  and the updated examples and plist. Run `make release-check` before pushing.
  GitHub requires **Fresh release version** on an up-to-date PR. The release
  workflow tags the merge commit for SwiftPM and creates a GitHub release.
  Android uses the same version for local Maven publication. No npm package.
- Keep the documentation site and README about the generic runtime. Use
  standalone examples. Keep consumer integrations, roadmaps, progress and
  verification evidence in repository-only Markdown, outside the site.
- Reuse installed hosts for server, template and remote HXML changes. Regenerate
  templ output and restart the affected Go server as needed. Rebuild only the
  affected native apps when their code, dependencies or bundled resources change.
- After each public release, run the full verification matrix against the
  released Android and iOS apps in Limrun, including the shared browser flows.
