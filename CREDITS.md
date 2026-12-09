# Credits

## Kvaesitso

**Agentdroid is a hard fork of [Kvaesitso](https://github.com/MM2-0/Kvaesitso) by MM2-0, licensed under the [GNU General Public License 3.0](LICENSE.txt).**

Kvaesitso is a search-focused, free and open source Android launcher. Agentdroid inherits its launcher foundation, including search, data providers, widgets, backup and the plugin system. Agentdroid is a modified version: the changes began in December 2026 and are recorded in the git history.

Thank you to MM2-0, to all [Kvaesitso code contributors and translators](https://github.com/MM2-0/Kvaesitso/graphs/contributors), and to [@EliotAku](https://github.com/EliotAku) for the Kvaesitso app icon.

**Please [support Kvaesitso](https://github.com/sponsors/MM2-0).** Problems in Agentdroid belong in Agentdroid's tracker, not in theirs.

Copyright (C) 2021–2026 MM2-0 and the Kvaesitso contributors.

## Licenses inside the repository

| Part | License |
| --- | --- |
| Agentdroid and Kvaesitso code | [GPL-3.0](LICENSE.txt) |
| Plugin SDK: `plugins/sdk` | [Apache-2.0](plugins/sdk/LICENSE.txt) |
| Shared plugin code: `core/shared` | [Apache-2.0](core/shared/LICENSE.txt) |
| `libs/material-color-utilities` (Google) | [Apache-2.0](libs/material-color-utilities/src/main/java/LICENSE) |

## Fonts

| Font | Used for | License |
| --- | --- | --- |
| Doto | Dot-matrix headers | [SIL OFL 1.1](agentdroid/glass/src/main/assets/licenses/fonts/Doto-OFL.txt) |
| Host Grotesk | Interface text | [SIL OFL 1.1](agentdroid/glass/src/main/assets/licenses/fonts/HostGrotesk-OFL.txt) |
| IBM Plex Sans Arabic | Arabic text | [SIL OFL 1.1](agentdroid/glass/src/main/assets/licenses/fonts/IBMPlexSansArabic-OFL.txt) |
| Google Sans Flex | Inherited from Kvaesitso | [SIL OFL 1.1](core/base/src/main/res/raw/license_ofl.txt) |

## Third-party libraries

The main libraries the app uses from the [Gradle version catalog](gradle/libs.versions.toml), which also holds their versions. Each is used under its own license.

| Library | Used for |
| --- | --- |
| [Kotlin](https://kotlinlang.org/), [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines), [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization), [kotlinx.collections.immutable](https://github.com/Kotlin/kotlinx.collections.immutable) | Language and core libraries |
| [Jetpack Compose and Material 3](https://developer.android.com/jetpack/compose) | User interface |
| [AndroidX](https://developer.android.com/jetpack/androidx) (Lifecycle, Navigation 3, Room, DataStore, WorkManager and more) | Android platform libraries |
| [Koin](https://insert-koin.io/) | Dependency injection |
| [Ktor](https://ktor.io/) with [OkHttp](https://square.github.io/okhttp/) | Networking |
| [Coil](https://coil-kt.github.io/coil/) | Image loading |
| [jsoup](https://jsoup.org/) | HTML parsing |
| [JetBrains Markdown](https://github.com/JetBrains/markdown) | Markdown parsing |
| [Apache Commons Text](https://commons.apache.org/proper/commons-text/) | Text utilities |
| [commons-suncalc](https://github.com/shred/commons-suncalc) | Sun and moon times |
| [mXparser](https://mathparser.org/) 4.4.2 | Calculator |
| [string-similarity-kotlin](https://github.com/aallam/string-similarity-kotlin) | Fuzzy matching |
| [Smartspacer SDK](https://github.com/KieronQuinn/Smartspacer) | Smartspacer integration |

Test and benchmark tools (JUnit, Robolectric, Espresso, UI Automator, AndroidX Benchmark) are in the same catalog.
