# metro reborn · the launcher

The Android home screen built from the designs in [`../designs`](../designs/README.md).
Kotlin and Jetpack Compose, one activity, no Material components and no dependency injection.

## Try it on an emulator

You need a JDK (17 or newer) and the Android SDK, with `JAVA_HOME` and `ANDROID_HOME` set.
From this folder, in PowerShell:

```powershell
.\tools\emulator.ps1 -Sample -Allow
```

That starts the `metro_reborn` emulator (and creates it the first time: a Pixel 8 on Android 16),
builds the launcher, installs it and makes it the home screen. The two switches are optional:

| Switch | What it does |
| --- | --- |
| `-Sample` | Adds made-up events, contacts and pictures, a position for the weather, and starts the pretend music player. |
| `-Allow` | Allows calendar, contacts, photos, calls, location and notification access, so every tile is live at once. Leave it out to walk through the permission screens yourself. |
| `-Fresh` | Wipes the launcher's own data and takes its permissions back first, so first run shows as on a new phone. |
| `-NoBuild` | Installs what is already built. |

The script only ever talks to an emulator, never to a phone plugged in over USB.

Once it is up: swipe right for the stage, left for all apps, pull down from the top to search,
and long press a tile to edit Start. The launcher's own settings are the gear in edit mode, or
"metro reborn settings" in the app list.

## Build by hand

```powershell
.\gradlew.bat :app:assembleDebug        # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat :app:testDebugUnitTest    # tile packing, sizes, search matching, and the rules in "What Android allows"
```

It compiles against Android API 37.2 (the current Compose libraries need it), targets 36 and
runs on Android 12 (API 31) and newer.

## What is where

```
app/src/main/java/io/github/a7exturcan/metroreborn/
  LauncherActivity.kt   the one activity: system bars, permissions, home button
  LauncherApp.kt        the few long-lived objects
  data/                 what tiles show: apps, calendar, photos, contacts, weather, media, switches, saved settings
  ui/Nav.kt             where you are (Start, stage, all apps, search) and the swipes between them
  ui/Root.kt            everything layered on one screen; the permission sheet
  ui/start/             Start: the date, the tile grid, edit mode, the buttons at the end
  ui/stage/             the stage and its pages: now playing, photos, next up, weather
  ui/apps/              the app list and the letter grid
  ui/search/            search
  ui/settings/          settings: look, stage, permissions, about
  ui/firstrun/          welcome, permissions, the three swipes
  ui/tiles/             what each tile looks like
  ui/theme/             colours, type, glyphs
demoplayer/             a pretend music player for emulators (below)
tools/                  the emulator scripts
```

The numbers behind the swipes (distances, thresholds, the turnstile, timings) come from
`designs/Stage.dc.html` and are noted where they are used. What Android does not allow, and what
the launcher does instead, is settled in "What Android allows" in
[`../designs/README.md`](../designs/README.md): the rules for a tile's colour, the weather colours,
the person tile, brightness in search, the built-in wallpaper (`res/drawable-nodpi`) and the swipe
distances on tablets. The parts of those rules that are plain logic live in `data/` without any
Android classes, so `AnswersTest` can check them.

## The pretend music player

`demoplayer` is a second, tiny app that tells Android a song is playing, with a title, a cover
and working play, pause, next and previous. It makes no sound. It exists so the music tile and
the now playing page can be tried on an emulator that has no music on it. It is not part of the
launcher and is never shipped. Its third "song" has a grey cover on purpose: that is how to see
the stage fall back to the accent colour.

## What leaves the phone

Only the weather (the tile and its page on the stage) uses the network. It sends a position
rounded to about a kilometre (or the city typed in settings) to [Open-Meteo](https://open-meteo.com)
and gets the forecast back. Nothing else is sent anywhere; there is no analytics and no account.

## What it reads, and keeps to itself

- **Notifications** (with notification access): how many each app has, for the count on its
  tile, and for a person tile how many new messages came from that person. Only the sender and
  the number are looked at, never what a message says. Group chats are left out.
- **Contacts**: names, pictures, stars and birthdays, for the people tiles and search.
- **Calls and messages started from the launcher** are counted on the phone, so search can offer
  the people reached most. The launcher cannot see call history and does not ask to.

## Credits

- Weather data by [Open-Meteo.com](https://open-meteo.com).
- [Inter](https://rsms.me/inter/) by The Inter Project Authors, under the SIL Open Font License 1.1
  (`licenses/Inter-OFL.txt`).
