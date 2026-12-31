# Internal notes

## Documentation

The documentation is written in Markdown and built with [MkDocs](https://www.mkdocs.org/) using the
[Material](https://squidfunk.github.io/mkdocs-material/) theme.

| Item | Location |
|---|---|
| Configuration and navigation | `mkdocs.yml` |
| Pages | `docs/` |
| Extra styles | `docs/stylesheets/extra.css` |
| Deployment | `.github/workflows/mkdocs-deploy.yml` |

Run all commands below from the root of the repository.

### Set up (once)

Create a Python virtual environment and install the theme, which brings MkDocs with it:

```bash
python3 -m venv .venv
```

```bash
source .venv/bin/activate
```

```bash
pip install mkdocs-material
```

`.venv` is listed in `.gitignore`.

### Start a local server

In each new terminal, activate the environment and start the server:

```bash
source .venv/bin/activate
```

```bash
mkdocs serve --livereload
```

Open <http://127.0.0.1:8000/>. The page reloads when a file is saved. Stop the server with `Ctrl+C`.
To use another port, add `-a 127.0.0.1:8001`.

### Check the build

```bash
mkdocs build --strict
```

This writes the static site to `site/` and fails on warnings, such as links to missing pages. Do not commit
`site/`.

### Add a page

1. Create the Markdown file in `docs/`.
2. Add it to the `nav` section of `mkdocs.yml`, for example `- Benchmarking: 'benchmarking.md'`.

A page in `docs/` that is missing from `nav` is still built and reachable by its address.

### Pages that should not be published

List them under `draft_docs` in `mkdocs.yml`. They are shown by `mkdocs serve` but left out of the built site:

```yaml
draft_docs: |
  internal.md
```

This keeps a page off the website only. It is still visible to anyone who can read the repository.

### Publish

There is nothing to run by hand. A push to `main`, `develop` or `documentation` starts the
`mkdocs-generation` workflow, which runs `mkdocs gh-deploy --force` and replaces the published site.
