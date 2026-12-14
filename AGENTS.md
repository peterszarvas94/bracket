# Bracket

- Keep the documentation site and README about the generic runtime. Use
  standalone examples. Keep consumer integrations, roadmaps, progress and
  verification evidence in repository-only Markdown, outside the site.
- Reuse installed hosts for server, template and remote HXML changes. Regenerate
  templ output and restart the affected Go server as needed. Rebuild only the
  affected native apps when their code, dependencies or bundled resources change.
- After each public release, run the full verification matrix against the
  released Android and iOS apps in Revyl, including the shared browser flows.
