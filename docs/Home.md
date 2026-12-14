# Aquilo wiki

Aquilo is a free, open-source Android weather app with a polished, familiar layout and an
animated painted sky. No ads, no trackers, no API keys.

These pages live in `docs/` so they're versioned with the code, and they're published as the wiki
on the website.

| Page | What's in it |
|---|---|
| [Architecture](Architecture.md) | How the app is put together: data → state → screens, and where each piece lives |
| [Rendering](Rendering.md) | How the sky, moon, frosted cards, icons and charts are drawn |
| [Performance](Performance.md) | The rules we follow for smooth 60/120 Hz, and a log of every optimisation and why |
| [Customizing](Customizing.md) | "I want to change X" → which file and which setting |
| [Data sources](Data-sources.md) | Every API, its limits and its attribution rules |
| [Widgets](Widgets.md) | The home-screen widgets and how to add one |
| [Building and testing](Building-and-testing.md) | Building, screenshot tests, and release-build gotchas |
| [Releasing](Releasing.md) | How releases and the website are built and published |

The version history is in [CHANGELOG.md](../CHANGELOG.md).

## Conventions

- Every source file starts with a short comment saying what it's for, and every class, object and
  function has a comment saying what it does.
- Values meant to be tweaked by hand are marked **`HAND-TUNING`** in the code. Search for it.
- Anything subtle (a workaround, a performance trick, a licence condition) has a comment saying *why*,
  not just *what*.
- When you make something faster, add a line to the log in [Performance](Performance.md).
