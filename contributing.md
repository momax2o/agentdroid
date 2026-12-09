# Contributing to Agentdroid

Agentdroid is a personal launcher and a proof of concept, so please
[open an issue](https://github.com/momax2o/agentdroid/issues) to discuss a change before you write it.

Report problems you see in Agentdroid here, not to [Kvaesitso](https://github.com/MM2-0/Kvaesitso). If a
bug also happens in Kvaesitso itself, it helps both projects to report it there too.

## Build and test

See [Build](README.md#build) in the README. Run the unit tests before opening a pull request:

```bash
./gradlew testDebugUnitTest :app:app:testPersonalDebugUnitTest
```

## Licensing your contribution

By submitting a contribution to this project, you agree that:

- **You retain ownership.** You keep the copyright and all other rights to your work. You are free
  to use, modify, or license it elsewhere as you see fit.
- **You license your contribution under GPL-3.0-or-later.** Your contribution is provided under
  the same GPL-3.0-or-later license as this project, and you grant the
  project a worldwide, perpetual, irrevocable, and royalty-free right to use,
  reproduce, modify, and distribute it under GPL-3.0-or-later.
- **You confirm you are authorized to contribute.** You warrant that you are the rightful author of
  the code or have the necessary permission to share it.
- **You disclose third-party material.** You will inform the maintainers in the pull request if your
  contribution includes any third-party material that requires special attribution or licensing.

Changes under `plugins/sdk` and `core/shared` are licensed under the Apache License 2.0, like the rest
of those modules.
