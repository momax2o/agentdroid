# Agentdroid: a Claude-first Android launcher

**An open source AI launcher that puts Claude one tap away on your home screen, with a Nothing OS style dot-matrix look.** Built with Kotlin and Jetpack Compose.

<p>
  <img src="docs/graphics/banner.png" width="100%" alt="Agentdroid, a Claude-first Android launcher, with three of its screens: Your apps, Edit home and Import your home screen">
</p>

Agentdroid is a hard fork of [Kvaesitso](https://github.com/MM2-0/Kvaesitso) by MM2-0. See [Credits](#credits).

## What it is for

A home screen built around talking to Claude, instead of opening an app to do it:

- **Ask from home.** Tap the dot-matrix orb in the dock to type, or hold it to talk.
- **See your day.** The Today page greets you with what is next.
- **Follow your agents.** The Agents page shows Claude Duet messages that need you.
- **Keep artifacts live.** Pin [claude.ai](https://claude.ai) artifacts and they stay on their own page.

Version 0.1 is a personal build and a proof of concept, made first for a Nothing Phone (3a) Pro.

## Features

**Claude**

- Type or hold-to-talk through the orb, or press Enter on the "Ask Claude" row in search.
- Claude proposes actions as a checklist: open an app, call, text or WhatsApp someone, set an alarm or a timer, add a calendar event. Nothing runs until you tap **Do**.
- Choose the model, have answers read aloud, and see this month's token use and estimated cost.
- Voice input in English and Egyptian Arabic, using on-device recognition (Android 12 or newer).
- Hold the orb and slide onto the Claude app, ChatGPT or MausBot to send your words there instead.
- Import your old home screen: pick screenshots, Claude reads them, you review the report, and you can undo.
- One switch turns every AI feature off and leaves a plain home screen with a clock.

**Home screen**

- Four pages: **Agents**, **Today**, **Your apps** and **Artifacts**. Reorder or hide them and choose which one is Home.
- Folders, widgets and widget stacks, an adjustable dock and an edit mode.
- Three drawer views: A–Z grid, dense grid and A–Z list.
- Search for apps, contacts, calendar events and files, plus a calculator and unit converter, inherited from Kvaesitso.
- Portrait and landscape layouts.
- A safe mode that steps in after repeated crashes.

**Artifacts**

- Pin from Android's share sheet in the Claude app.
- Pages load live, show a saved snapshot first, and turn up in search.

**Look**

- "Glass": frosted cards, the Doto dot-matrix font and one red accent (`#ff3b30`), in the spirit of Nothing OS.

Not built yet: pairing the Agents page with MausBot on a PC.

## Screenshots

Taken on a Pixel 8 emulator.

| Your apps | Artifacts | Edit home | Import |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/your-apps.png" width="200" alt="Your apps page with the orb in the dock"> | <img src="docs/screenshots/artifacts.png" width="200" alt="Empty Artifacts page explaining how to pin"> | <img src="docs/screenshots/edit-home.png" width="200" alt="Edit mode with wallpaper, widgets, pages and settings"> | <img src="docs/screenshots/import-home.png" width="200" alt="Import your home screen, asking for a Claude API key"> |

**Today**

<img src="docs/screenshots/today-landscape.png" width="640" alt="Today page in landscape with a greeting and the day's timeline">

**Agents**

<img src="docs/screenshots/agents-landscape.png" width="640" alt="Agents page in landscape with the Claude Duet section">

## Install

There is no published download yet. Build the personal APK (below), then sideload it:

```bash
adb install -r app/app/build/outputs/apk/personal/debug/app-personal-debug.apk
```

Press Home and choose Agentdroid, or set it under Android's default apps.

- Android 8.0 or newer. It is designed for bar phones, not foldables or tablets.
- Claude features need your own [Anthropic API key](https://console.anthropic.com/). Anthropic bills you for what you use. Add it in Claude settings with **Paste key**.

## Build

You need JDK 21 and the Android SDK.

```bash
git clone https://github.com/momax2o/agentdroid.git
cd agentdroid
./gradlew :app:app:assemblePersonalDebug
```

On Windows use `.\gradlew.bat`. Most Agentdroid code lives in [`agentdroid/`](agentdroid), alongside the modules inherited from Kvaesitso.

## Privacy

- **Your API key is encrypted on the device** (AES-256-GCM with a key held in the Android Keystore) and left out of backups.
- **What goes to Anthropic:** your Claude conversation, the date, time and time zone, and what happened to the proposed steps (which can include matching contact or app names, never phone numbers). Home screen import sends the screenshots you pick, only after you confirm.
- **Artifact sign-in happens in the app,** on claude.ai itself. Agentdroid only checks whether you are signed in.
- **Nothing about your Claude chats is logged.** Keys, prompts and replies are never written to logs, and chats stay on the phone.
- No analytics or tracking SDKs.
- Features inherited from Kvaesitso, such as weather, currency rates and web search shortcuts, contact their own providers.

Full details are in the [privacy policy](docs/privacy-policy.md).

## License

Free software under the [GNU General Public License 3.0](LICENSE.txt).

```
Copyright (C) 2021–2026 MM2-0 and the Kvaesitso contributors
Modifications for Agentdroid, from December 2026: Copyright (C) 2026 Mohab Fawzy

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program.  If not, see <https://www.gnu.org/licenses/>.
```

The plugin SDK modules ([`plugins/sdk`](plugins/sdk) and [`core/shared`](core/shared)) are licensed under the Apache License 2.0.

## Credits

**Agentdroid is a hard fork of [Kvaesitso](https://github.com/MM2-0/Kvaesitso) by MM2-0, licensed under GPL-3.0.** Kvaesitso provides the launcher foundation that Agentdroid stands on. Thank you to MM2-0 and every Kvaesitso contributor and translator.

If you find this useful, please [support Kvaesitso](https://github.com/sponsors/MM2-0).

Third-party libraries and fonts are listed in [CREDITS.md](CREDITS.md).

Agentdroid is an independent project. It is not affiliated with or endorsed by Anthropic, Nothing or the Kvaesitso project. Claude, Nothing OS and other names belong to their owners.

## Contributing

See [contributing.md](contributing.md).

## Support and contact

- Support Agentdroid on [Ko-fi](https://ko-fi.com/mohabfismail).
- Contact: [hello@fawzyismail.com](mailto:hello@fawzyismail.com)

Made by Mohab Fawzy.
