# Agentdroid Privacy Policy

Last updated: 9 December 2026

Agentdroid is an Android launcher made by Mohab Fawzy. It is a modified version of
[Kvaesitso](https://github.com/MM2-0/Kvaesitso). This policy covers Agentdroid only, not Kvaesitso.

## The short version

- The developer runs no server for Agentdroid and receives none of your data.
- There are no ads, analytics or tracking SDKs.
- Data leaves your phone only through the services listed below.

## Data kept on your phone

To work as a launcher, Agentdroid reads and stores some data on your phone:

- Installed apps and shortcuts, and how often you open them.
- Your home screen layout, widgets and settings.
- Contacts, calendar events, tasks and files, if you grant access, so you can search them and see your day.
- Notifications and media playback details, if you grant notification access. This includes Claude Duet
  messages shown on the Agents page.
- Your Claude chats and a count of tokens used.
- Artifacts you pin, with saved pictures of them for offline viewing.
- Crash reports.

## Claude (Anthropic)

Claude features are optional, use your own Anthropic API key and can be switched off together.

Your phone sends these to Anthropic:

- What you type or say to Claude, the earlier messages of that conversation, and your local date, time and
  time zone.
- What happened to the steps Claude proposed: for example that you cancelled, or that a step did not run.
  When a name is ambiguous, this can include the matching contact or app names. Phone numbers are not included.
- For home screen import, the screenshots you pick, only after you confirm. They can show widget contents,
  notification badges and your wallpaper. Agentdroid does not keep them.

[Anthropic's privacy policy](https://www.anthropic.com/legal/privacy) applies to what Anthropic receives.

**Your API key** is encrypted with AES-256-GCM using a key held in the Android Keystore. It is sent only to
Anthropic, to authorize your requests. Agentdroid does not write your key, prompts or replies to logs.

## Voice

Voice input uses Android's on-device speech recognition (Android 12 or newer). If you turn on spoken
answers, your phone's text-to-speech engine reads them. If you set the orb to open your keyboard for
dictation, your keyboard's privacy policy applies.

## Artifacts and claude.ai

Pinned artifacts load from claude.ai inside the app. You sign in on claude.ai's own page. The sign-in
cookies stay in the app's web view storage, and Agentdroid only checks whether you are signed in.
Anthropic receives the same kind of requests a browser would send.

## Other apps you hand text to

If you send your words to the Claude app, ChatGPT or MausBot instead, or send a message through WhatsApp,
SMS or Claude Duet, that app handles them under its own policy.

## Services inherited from Kvaesitso

- **Weather:** if you allow location or set a place, those coordinates are sent to the weather provider you
  choose: MET Norway (default), Bright Sky or OpenWeatherMap. Weather can also come from Breezy Weather or a
  plugin on your phone.
- **Currency conversion:** exchange rates are downloaded from the European Central Bank. This is on by
  default and can be turned off in the unit converter settings.
- **Web search shortcuts:** choosing one opens your query in that website. Adding your own shortcut fetches
  the website you name.
- **Plugins:** a plugin you enable may receive your search queries or location. Its own policy applies.

## Backups

If Android backup is on, it can include the launcher's inherited settings and database, such as favorites
and search settings. Your API key, chats, saved artifact pictures, and Agentdroid's own settings file are
left out.

## Your control

- Android permissions are optional, and you can revoke them in system settings.
- You can remove your API key and clear chat history in Claude settings.
- Uninstalling the app or clearing its storage removes the data it stored on your phone. It does not remove
  data already sent to a service above, or copies in your Android backup.
- Crash reports stay on your phone unless you share them yourself.

## Contact

Questions: [hello@fawzyismail.com](mailto:hello@fawzyismail.com)
