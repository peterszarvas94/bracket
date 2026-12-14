# Bracket

- For every task in `peterszarvas94/bracket`, once the relevant checks and
  verification pass, commit, push, open a GitHub PR and merge it into `master`
  without asking for approval. Delete the merged remote task branch and
  fast-forward the base checkout. This approval covers Bracket only; public
  releases require a separate request.
- Keep the documentation site and README about the generic runtime. Use
  standalone examples. Keep consumer integrations, roadmaps, progress and
  verification evidence in repository-only Markdown, outside the site.
- Reuse installed hosts for server, template and remote HXML changes. Regenerate
  templ output and restart the affected Go server as needed. Rebuild only the
  affected native apps when their code, dependencies or bundled resources change.
- After each public release, run the full verification matrix against the
  released Android and iOS apps in Revyl, including the shared browser flows.
