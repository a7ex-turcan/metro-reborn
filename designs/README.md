# Designs

These are the screens from the Metro reborn design canvas. Each `.dc.html` file is one artboard (a 390 × 844 phone screen, apart from the tile kit). `canvas.json` is the canvas layout, and `assets/` holds every image the screens use.

The files are design components made in Claude's design canvas. They need the canvas runtime (`support.js`) to render, so open them on the canvas to click through the prototypes. Here they serve as the reference for building the launcher: layout, sizes, colours, copy and the interaction logic in each file's script.

## Screens

| Preview | File | Screen | What it shows |
| --- | --- | --- | --- |
| <img src="screenshots/Main.png" width="120" alt="Start"> | `Main.dc.html` | Start | The first take: live tiles, wide music tile, photo and people tiles |
| <img src="screenshots/Music.png" width="120" alt="Music hub"> | `Music.dc.html` | Music hub | Zune-style panorama with huge type and now-playing controls |
| <img src="screenshots/Messages.png" width="120" alt="Conversation"> | `Messages.dc.html` | Conversation | Metro speech blocks with tails, photo message, circular app bar |
| <img src="screenshots/Live.png" width="120" alt="Start with control tiles"> | `Live.dc.html` | Start with control tiles | Tiles you can use in place: skip songs, call Ana, like posts, toggles |
| <img src="screenshots/AppList.png" width="120" alt="App list"> | `AppList.dc.html` | App list | Search, recent apps, A to Z list and the letter jump grid |
| <img src="screenshots/TileKit.png" width="240" alt="Tile kit"> | `TileKit.dc.html` | Tile kit | Tile sizes, kinds, states and the four tile rules |
| <img src="screenshots/Search.png" width="120" alt="Pull to search"> | `Search.dc.html` | Pull to search | Pull-down search with results, people and quick actions |
| <img src="screenshots/Stage.png" width="120" alt="Stage mode"> | `Stage.dc.html` | Stage mode | The full prototype: stage, tiles, all apps and search |
| <img src="screenshots/Wallpaper.png" width="120" alt="Wallpaper through tiles"> | `Wallpaper.dc.html` | Wallpaper through tiles | Same prototype with the wallpaper showing through the tiles |
| <img src="screenshots/Behind.png" width="120" alt="Wallpaper behind tiles"> | `Behind.dc.html` | Wallpaper behind tiles | Same prototype with one panoramic wallpaper behind everything |
| <img src="screenshots/NowPlaying.png" width="120" alt="Now playing, album cover"> | `NowPlaying.dc.html` | Now playing, album cover | The stage as most people will see it: the album cover in place of an artist photo |
| <img src="screenshots/FirstRun.png" width="240" alt="First run"> | `FirstRun.dc.html` | First run | Welcome, the three permissions worth asking up front, and the in-place ask when a tile needs more |
| <img src="screenshots/EmptyStates.png" width="240" alt="Empty states"> | `EmptyStates.dc.html` | Empty states | Every tile, search and the stage when there is nothing to show or no permission yet |
| <img src="screenshots/EditMode.png" width="200" alt="Tile editing and pinning"> | `EditMode.dc.html` | Tile editing and pinning | Start in edit mode with unpin and resize, the undo bar, and the pin menu in the app list |
| <img src="screenshots/Settings.png" width="240" alt="Settings"> | `Settings.dc.html` | Settings | The look, stage and permissions pages |
| <img src="screenshots/Access.png" width="260" alt="Motion, TalkBack and legibility"> | `Access.dc.html` | Motion, TalkBack and legibility | The buttons at the end of Start, TalkBack reading order and actions, the largest text, and glass contrast steps |
| <img src="screenshots/RealApps.png" width="260" alt="Real apps"> | `RealApps.dc.html` | Real apps | Three kinds of icon, long names, the letter grid with # and Cyrillic, plain app tiles and search results |
| <img src="screenshots/SystemBars.png" width="300" alt="System bars, edges and sizes"> | `SystemBars.dc.html` | System bars, edges and sizes | Start inside the status and gesture bars, the edge zones, a narrow phone, a tablet and a foldable |
| <img src="screenshots/MoreTiles.png" width="300" alt="Person, weather and app tiles"> | `MoreTiles.dc.html` | Person, weather and app tiles | The weather page on the stage, weather colours, the person tile without call history, the medium app tile, tile colours for multi-colour logos |
| <img src="screenshots/MoreScreens.png" width="300" alt="Scrolling, search, wallpaper and tablets"> | `MoreScreens.dc.html` | Scrolling, search, wallpaper and tablets | Start and all apps part-way down, the brightness slider in search, the built-in wallpaper, the arc on a tablet |
| <img src="screenshots/Shade.png" width="300" alt="Notifications and control centre"> | `Shade.dc.html` | Notifications and control centre (Lumia 950 XL) | The toast, the shade pulled a little and all the way, notifications, editing quick actions |
| <img src="screenshots/Lock.png" width="300" alt="Glance, lock, volume and power"> | `Lock.dc.html` | Glance, lock, volume and power (Lumia 950 XL) | The always-on Glance screen, the lock screen, PIN entry, the volume band and "slide down to power off" |
| <img src="screenshots/Calls.png" width="300" alt="Calls and recent apps"> | `Calls.dc.html` | Calls and recent apps (Lumia 950 XL) | Incoming call, a call while in an app, the in-call screen, recent apps |
| <img src="screenshots/Iris.png" width="300" alt="Iris"> | `Iris.dc.html` | Iris (Lumia 950 XL) | Setting up iris, scanning, unlocking by looking, and the confirm-it's-you sheet in apps |
| <img src="screenshots/Keys.png" width="300" alt="Pull to reply and the keyboard"> | `Keys.dc.html` | Pull to reply and the keyboard (Lumia 950 XL) | Pulling a message toast down into a reply, the keyboard in English, Romanian and Russian, numbers and symbols |
| <img src="screenshots/SysSettings.png" width="300" alt="System settings"> | `SysSettings.dc.html` | System settings (Lumia 950 XL) | The settings home, wi-fi, look (the system accent, lock screen, Glance), iris and PIN, about |
| <img src="screenshots/Dialogs.png" width="300" alt="Dialogs, share and pickers"> | `Dialogs.dc.html` | Dialogs, share and pickers (Lumia 950 XL) | A permission prompt, an alert, the share screen, the looping date picker |
| <img src="screenshots/Setup.png" width="300" alt="Boot and setup"> | `Setup.dc.html` | Boot and setup (Lumia 950 XL) | The boot dots, then language, wi-fi, colour, PIN, iris and "all set" |
| <img src="screenshots/Camera.png" width="300" alt="Camera"> | `Camera.dc.html` | Camera (Lumia 950 XL) | The viewfinder, the pro dial, the camera key half pressed, the camera roll, recording |
| <img src="screenshots/Clock.png" width="300" alt="Alarms and timers"> | `Clock.dc.html` | Alarms and timers (Lumia 950 XL) | Alarms, an alarm ringing, a new alarm, the timer, the stopwatch |

`Stage`, `Wallpaper` and `Behind` are the most complete: they contain every gesture below. The previews in [`screenshots/`](screenshots/) show each screen at rest; the stage, all apps and search open with the gestures described below.

## Tile rules

1. Anything you can press sits in a circle. Tapping the rest of the tile opens the app.
2. Text over a photo always sits on a dark label or a colour tint.
3. Controls start at medium (2 × 2). A small tile gets one switch at most.
4. A tile with controls never flips on its own while you might tap it.

Sizes: small 1 × 1 (84 px), medium 2 × 2, wide 4 × 2, on a 4-column grid with 8 px gaps. Type is Inter, often at weights 200 to 300 for large headings. The default accent is `#E3007D`, with cobalt `#1F4FE0`, violet `#6A2BD9` and emerald `#0A7A4F` as alternatives.

## Tile decisions

Decided in #10. Where the earlier screens (`Main`, `Live`, `Search`) differ, the tile kit and the latest prototypes (`Stage`, `Wallpaper`, `Behind`) are final.

- **Music tile.** Wide: cover, "now playing", title, artist, a 3 px progress bar and three circles (previous, play/pause, next). The play circle is white with its icon in the tile colour. Medium: the cover fills the tile, with one play/pause circle in the bottom-right corner. Small: the app icon.
- **Toggle tile.** A 36 px outlined circle with the icon inside, never filled. The tile colour shows the state: the accent when on, `#26262A` when off. The label reads "torch · on".
- **Calendar tile.** "tomorrow", the time, the title, and a detail line (place · duration) when the event has one. The word "calendar" sits bottom left, with no icon.
- **Weather tile.** Medium: temperature, condition, and high and low. Small: temperature and condition. The word "weather" sits bottom left, with no icon.
- **Photos and people tiles.** The app name sits on a dark label in the bottom-left corner, because the photos change and the label is what identifies the tile. People shows a 2 × 2 grid of faces; a contact without a photo gets their initials on a colour square.
- **Date on Start.** `#EDEDF0` with a soft shadow (`0 1px 2px` at 55% black, plus a 14 px glow at 40%), on every background.
- **Calendar stage.** The time is 128 px, weight 200, so it fits the screen width.

## What Android can and can't feed

Decided in #8. A launcher only gets what Android and other apps hand over, so some ideas in the early screens changed.

- **Weather tile: kept.** Data comes from a free weather service (Open-Meteo, no key) using approximate location. If location is refused, the person types a city in settings.
- **Friends tile: dropped.** No app hands its feed to a launcher. If an app offers its own Android widget, a widget tile may host it later. In `Live` its place is now a wide "next up" calendar tile.
- **"free now": dropped.** The person tile shows new messages from that person or an upcoming birthday instead (see #29 under "What Android allows").
- **Calling inside the tile: dropped.** The call button starts the call and the phone app takes over.
- **Wi-fi: a shortcut, not a switch.** The tile shows the real state; tapping opens Android's wi-fi panel. A small arrow on the corner of the circle marks any tile or action that opens a system panel.
- **Silent, rotate and brightness: kept.** The first tap explains the one-time permission and opens the right Android screen (see #7).
- **Now playing: the album cover is the main layout** (`NowPlaying.dc.html`). The full-screen artist photo is a bonus, used only when the music app or a free source such as MusicBrainz provides one.
- **"next up" stage: "join" stays; "snooze" is replaced by "directions"** when the event has an address.
- **Photos stage title:** the date and the folder ("18 jul", "camera · 1 of 24"), since photos have no titles.
- **Quick actions in search:** with no query, the switches, then up to two people you call most and the last thing played. While typing, results match by name. Everything is worked out on the phone.

## First run and empty states

Decided in #7.

**First run** (`FirstRun.dc.html`): three short steps, then everything else is asked in place.
1. **Welcome:** "make it my home screen" opens Android's own default home app prompt.
2. **Bring your tiles to life:** the three permissions that light up the most tiles (notifications; calendar; contacts and photos), each with its own "allow", and a "later" for the lot.
3. **Asked in place:** calls, do not disturb and system settings are asked the first time a tile needs them, in a sheet that explains why before handing over to Android's dialog.

**A tile is never empty or broken** (`EmptyStates.dc.html`). It shows what it can, or becomes a plain app tile.
- **Before its permission:** a plain app tile with "tap to set up". Tapping opens the explaining sheet.
- **Music, nothing playing:** the last song, dimmed, labelled "last played", with a play circle to resume. Never played: a plain app tile.
- **Calendar:** "free today" plus the next event on a later day; "no events this week" when there is nothing in 7 days.
- **Photos:** a plain app tile when there are no photos or no access; only the allowed photos with partial access.
- **People:** one person fills the tile, two split it, three are one large and two small; a contact without a photo gets initials on a colour square; none is a plain app tile.
- **Stage:** only pages with content appear. One page: no page markers. No pages: no arc and no swipe; a swipe right gives a small bounce.
- **Search:** "nothing on your phone for …" with the web row; without contacts access, the people section becomes "allow contacts to search people".
- **Counts:** above 99 read "99+".

## Editing Start

Decided in #1 (`EditMode.dc.html`).

- **Getting in:** long press a tile, or empty space on Start. The pressed tile lifts (scale 1.04, dashed white outline) and the rest dim to about 55%. The top bar reads "EDITING START" with a settings circle and a done circle.
- **Getting out:** done, tapping empty space, or back.
- **On the lifted tile:** an unpin circle at top right and a resize circle at bottom right, both white with a dark icon.
- **Moving:** drag the lifted tile; the others reflow and the grid packs upward. A cell stays empty only when no tile fits it, and shows as a dashed outline while editing.
- **Sizes each kind may take:** music, calendar and weather: small, medium, wide. Photos and people: medium, wide. Person: small, medium. Toggle: small only. Plain app: small, plus medium when it has live content. Resize steps through these in order.
- **Unpinning:** the tile drops out and a bar at the bottom reads "unpinned camera · undo" for 4 seconds.
- **Pinning:** long press an app in the app list or in search for a menu: pin to start, app info, uninstall. People and switches pin the same way from search. A new tile goes to the bottom of Start: medium if it has live content, otherwise small.

## Settings

Decided in #2 (`Settings.dc.html`).

- **Opening it:** the settings circle in edit mode, or "metro reborn settings" in the app list and search.
- **Layout:** Metro pivots under a large "settings" title: look, stage, permissions, about.
- **Look:** accent (four swatches), tiles (solid or glass), wallpaper (none, behind tiles, through tiles) and choose image.
- **Stage:** each page (now playing, photos, next up) on or off; stage colour; the arc on Start on or off.
- **Stage colour:** taken from the artwork when the cover has a vivid colour (the lime `#9CFF5B` from the 4×4=12 cover), otherwise the accent. "Always the accent" is the alternative.
- **Permissions:** each permission with what it is for, its state, and "manage", or "allow" when not yet granted.

## Motion, TalkBack and legibility

Decided in #9 (`Access.dc.html`).

**With Android's "remove animations" on.** What follows your finger still follows it, because you are moving it. Nothing moves on its own.

- Tile flip: the tiles cross-fade together, with no turn and no ripple.
- Stage reveal: a cross-fade, with no growing oval and no unblur.
- Wallpaper pan and text parallax: off. The wallpaper stays put.
- Snapping open or shut: instant, with a short fade.

**TalkBack and switch access.**

- Start has three custom actions in TalkBack's actions menu: open stage, open all apps, search.
- The very end of Start can show a row of three circles (stage, search, all apps) for anyone who can't swipe. It turns on by itself with TalkBack or Switch Access; see "Buttons at the end of Start" below.
- Reading order: the date header as one stop ("monday 14 december"), then tiles left to right, top to bottom. Each tile is one stop and its circle buttons come right after it.
- Tiles stay quiet when their content changes. The one exception is after you press play, next or previous: the new song title is read out. Counts are read when a tile gets focus ("Mail, 12 unread").

**Legibility.**

- Glass tiles: the launcher samples the wallpaper under each glass tile. If white text falls below 4.5:1, that tile steps up from 72% to 80%, 88%, 94% and then solid, and takes the first step that passes. Over a bright wallpaper the pink accent only passes solid; green passes at 94%.
- No text is smaller than 12 px.
- Large text: tile text grows with the system up to 1.3×. Past that, small tiles drop their label (TalkBack still reads it) and medium tiles drop detail lines first. The date header and big numbers keep their size.

## Touch: tiles and the stage

Decided in #6 (built into `Stage.dc.html`, `Wallpaper.dc.html` and `Behind.dc.html`).

- **No double tap.** Waiting for a possible second tap makes every tap on a tile feel slower.
- **Tap:** a circle does its one thing; the rest of the tile opens the app (rule 1). That includes the album cover on the music tile.
- **Long press:** edit mode (see Editing Start).
- **Showing a tile on the stage:** start the swipe right on that tile. A swipe that starts on the music, photos or calendar tile opens the stage on now playing, photos or next up. TalkBack gets an "open on stage" action on those tiles.
- **Which page a plain swipe opens:** now playing while something plays; otherwise next up, within 2 hours of an event; otherwise the last page you looked at.
- **Pressed look:** pressing a circle scales it to 0.92 and dims it, and nothing else moves. Pressing the rest of the tile scales the whole tile to 0.96 and dims it. Nothing looks pressed once a swipe has started.
- **Moving through photos:** two circles beside the "1 of 24" count step back and forward. Swipes stay free for leaving the stage and changing page.
- **Tapping stage content** opens the app at that item: the event in the calendar, the photo in the gallery, the song in the music app.

## Real apps

Decided in #4 (`RealApps.dc.html`). The apps and icons on the board are made up.

- **Apps that offer a single-colour icon** (Android 13 and later): a white glyph on a tile coloured from the icon's main colour, darkened until white text passes 4.5:1.
- **Apps with only a full-colour icon:** the app's own icon, 44 px on a tile, on dark grey `#26262A`. Never recoloured.
- **Phone, messages, camera, calendar, mail and settings:** our own glyph and colour, whichever app on the phone does that job.
- **Names:** apps keep their own casing ("YouTube" stays "YouTube"). Our own text and the six standard apps stay lower case. Names are one line everywhere and end in an ellipsis when they don't fit; TalkBack reads them whole.
- **Sizes:** a plain app with nothing live comes small only (see Editing Start).
- **Letter grid:** # for names starting with a digit or symbol; accented letters under their base letter (ș under s); other alphabets in their own block after the Latin one. Android's `AlphabeticIndex` does the grouping for the phone's languages. Search folds accents the same way, so "st" finds "Știri".

## System bars, edges and sizes

Decided in #3 (`SystemBars.dc.html`).

- **No clock on Start.** Android's status bar always shows the time and a launcher can't hide only the clock, so Start's header is the date: the weekday large and thin, the day and month beside it. Windows Phone did the same. The stage pages hide the status bar, like a photo viewer, and show our small clock.
- **Bars:** both see-through on Start. Tiles start 16 dp below the status bar and scroll under the gesture bar; the last row stops 16 dp above it.
- **Edges:** Android keeps about 24 dp of each side for back. The swipes to the stage and all apps start anywhere else on Start. On the left edge we claim the 200 dp around the arc's middle, the most Android allows, so the stage can be pulled from the arc itself.
- **Top:** the status bar opens notifications; pull to search starts anywhere below it.
- **Phones:** always four columns; tiles fill the width, between 72 and 104 dp (84 dp at 390). Text follows the font setting, not the tile size.
- **Tablets and unfolded foldables:** columns go up in pairs to keep tiles in that range, eight at most; past that Start is centred. The stage stays full screen; the app list is a centred column, 480 dp at most.
- **Landscape:** phones stay portrait; tablets and unfolded foldables rotate.
- **Clock and date formats:** the stage clock follows the phone's 12 or 24 hour setting, with a small am/pm marker in the phone's language. When a long weekday and the date don't fit side by side, the date moves under the weekday; a weekday still too wide shrinks, down to 40 px. Never cut off.

## A Start taller than the screen

Decided in #5 (built into `Stage.dc.html`; `Main.dc.html` and `Live.dc.html` show the row of circles starting below the last tile).

- **Start scrolls up and down** when the tiles don't fit.
- **Pull to search only from the very top.** A pull that starts with Start already at the top opens search; anywhere else, dragging down scrolls back up. Reaching the top mid-scroll or with a fling doesn't open search: it takes a fresh pull.
- **The date header scrolls away** with the tiles. The status bar stays, so the time is always there.
- **The old "all apps →" button is gone.** Swiping left opens all apps from anywhere; the optional row of circles at the end of Start (below) also has it.
- **The arc stays put** on the left edge while Start scrolls: it belongs to the screen, not the tiles.
- **Pressing home** while on Start scrolls back to the top.

## Buttons at the end of Start

Decided after #5 and #9 (`FirstRun.dc.html`, `Settings.dc.html`, `EditMode.dc.html`; a tweak on `Stage.dc.html` shows them).

- **Hidden by default.** The three swipes are the way in, and the row is clutter once you know them.
- **On by itself when TalkBack or Switch Access is running.** Both also offer the custom actions from #9 (open stage, open all apps, search), so nobody is left without a way in.
- **First run teaches the swipes.** Page 3, "three swipes get you everywhere", shows swipe right for the stage, swipe left for all apps and pull down for search, and ends with a switch, off: "buttons for these at the end of Start".
- **Settings → look → START:** the same switch, any time.
- **Long press the row** for a menu: hide these buttons, settings. Hiding takes effect at once and can be undone from settings.
- **In the prototypes:** Main and Live no longer show the row. The Stage prototype has a "Buttons at the end of Start" tweak to switch it on.

## What Android allows

Decided in #29 to #36 (`MoreTiles.dc.html`, `MoreScreens.dc.html`).

**Person tile without call history (#29).** Only the default phone app may read call history, so "called yesterday" is gone.
- Second line, in order: new messages from that person, counted from chat app notifications (the count only, never the text); a birthday within a week, from contacts; otherwise nothing.
- The small person tile shows the count only.
- Search with no query offers starred people first, then whoever you call or message most from the launcher, which the launcher counts itself. Nobody yet: no people row.

**Weather tile (#30).**
- One flat colour per condition, never a photo, with a large faint glyph behind the text: clear day `#9A5300`, clear night `#1B2A6B`, cloud `#4A5563`, rain `#2F5F8A`, snow `#0A6E8A`, fog `#5C5C63`, storm `#4B2A7A`. Each passes 4.5:1 for white text. In the wallpaper modes the tile follows glass or through like every other tile.
- A tap (or a swipe right that starts on it) opens a weather page on the stage: now, the next five hours, five days. Settings → stage has a switch for it.
- Wide: the temperature, the condition with high and low, and the next four hours.

**Medium app tile (#31).** The icon top left, the name bottom left, the unread count large (56 px, weight 200) bottom right. Never notification text. With nothing unread, the count goes and the tile shows the icon and name.

**Brightness in search (#32).** The row is a slider: it fills to the current level and a drag across it sets brightness. A tap switches automatic brightness on and off; the right side reads "auto" or the level. It shows only when the search matches bri, screen or display.

**Wallpaper before any image (#33).** The launcher ships its own wide panorama, made from the four accents (`assets/default-wallpaper.jpg`). Behind and through use it at once; "choose image" replaces it.

**Under the status bar mid-scroll (#34).** Tiles and app rows are cut at the bottom of the status bar with an 8 dp fade, so text never sits on text. A wallpaper is its own layer and carries on under the status bar.

**Tile colour from a multi-colour logo (#35).** Measured at a fixed 48 × 48, leaving out white, black and greys. If one colour covers 60% or more, the tile takes it, darkened until white passes 4.5:1. Otherwise, or with no colour at all, the tile takes the accent.

**Tablets (#36).** Swipe distances are fixed in dp: 120 to open, 110 to close, or a quick flick. The arc stays phone-sized, 56 dp at rest, and tablets have it too.

## System UI: LineageOS on the Lumia 950 XL

`Shade.dc.html` and `Lock.dc.html` take the same language past the launcher, into the system UI of a LineageOS build for the Lumia 950 XL (16:9, drawn at 411 × 731 dp). Same type, tiles, circles and accent.

- **One system accent,** set in system settings from the launcher's four. The launcher, toasts, the control centre, the lock screen and the volume band all read it.
- **Toast:** a new notification drops in as a full-width accent band over the status bar for 4 seconds. Tap opens it, swipe up hides it, swipe right dismisses it.
- **Pull down to reply:** pull a message toast down and it stretches with the finger; past 56 dp a bar fills and it opens into a reply panel in the accent, with the last three messages and the keyboard, over the app you were in. Let go earlier and it springs back. Send, back or a swipe up closes it. The same pull works on a message card in the shade, and the circle on the toast does the same in one tap.
- **The shade, pulled a little:** the date, battery and time left, a settings circle, and the first row of quick actions.
- **The shade, pulled all the way:** two rows of quick actions, brightness (the slider row from search), then notifications grouped by app, newest first. Music always sits first as a small now playing tile. "Clear all" keeps music and ongoing items.
- **Quick actions** are the launcher's toggle tile: an icon in a circle, accent when on, `#26262A` when off, a second line for what it's connected to. Tap toggles, long press opens its settings. Editing drags them between the first row, the rest, and "more" (which includes the Lumia's glance screen).
- **Notifications:** flat `#1A1A1D` cards under a small app header. Tap opens, tap and hold expands, actions are circles, a reply field opens in the card, swipe right dismisses.
- **Glance (always on):** grey on black, under 10% of pixels lit, moved a few pixels every minute. The time, the date, counts, the next event and what's playing; never message text.
- **Lock screen:** the time large at the bottom left over the wallpaper, the date, one detailed line (the next event), counts, and music on top while it plays. The whole screen slides up like a curtain to unlock.
- **PIN:** flat square keys over the blurred wallpaper; six squares fill as you type.
- **Volume:** a band from the top, like a toast: the stream being changed as a full-width slider, a ringer circle that cycles ring, vibrate and silent, and "more" for ring and alarm.
- **Power:** Windows Phone's "slide down to power off" panel, with restart, recovery, screenshot and emergency below. Holding restart goes to the bootloader.

- **Incoming call:** the caller's photo full screen and the name in big thin type. Decline in red `#C42B1C`, answer in green `#0A7A4F`: the only colours outside the accent, because they mean the same everywhere. A text reply circle between them. No photo: the name on the accent.
- **A call while in an app:** a band from the top like a toast, with decline and answer.
- **In call:** the photo and name at the top; mute, speaker, keypad, add call, hold and bluetooth as toggle tiles, accent when on; end call as a full-width red bar, the one rectangular button.
- **Recent apps:** one app at a time, centred, with its neighbours peeking. Swipe sideways to move, up to close, tap to open; close all at the bottom.
- **Iris set up:** from first run or settings. Plain tips (25 to 35 cm, glasses fine, works in the dark, stays on the phone), then the scanner's own infrared view cropped to the eyes with a progress bar. Two passes.
- **The red light:** the 950 XL's infrared lamp glows while scanning, so the screen points at it ("look at the red light"). It's never on without the screen saying so.
- **Unlocking by looking:** waking the phone starts the scan; "looking for you" shows under the time. A match says "welcome back, alex" and the lock slides up into Start. After 3 misses, or after a restart, the PIN.
- **In apps:** Android's biometric prompt as a Metro sheet: who's asking and why, the eye circle, cancel, and "use PIN".

- **Keyboard:** flat `#2B2B30` keys with 5 dp gaps, letters at 20 px, function keys a shade darker, enter in the accent; a pressed key flashes white. Three suggestions above the keys, the likeliest in the middle in bold; space accepts it; mic on the right.
- **Languages:** the space bar names the language; slide along it to switch between English, Română and Русский. Romanian keeps the Latin layout and holding a letter shows its diacritics (ș ț ă â î). Suggestions follow the language.

- **System settings:** one list of categories, each with a coloured square and a line saying what's set now, and search at the top. Pages have a small caps parent, a big thin title and labelled groups of rows with the launcher's square switch. **look** holds the one system accent, the lock screen and Glance (with a red night mode). **iris and PIN** spells out Android's rule: after a restart or 72 hours, the PIN once before iris. **about** shows the phone's name big, storage as one bar, the build, and "tap 7 times" for developer options.
- **Dialogs:** Windows Phone style, a full-width panel from the top over the dimmed app, a thin title, plain text and full-width buttons, the main one in the accent.
- **Permission prompts:** the app's icon and name, one line on why, and Android's choices as rows with radio circles (while using, only this time, don't allow).
- **Share:** a full screen, not a sheet: what's being shared, the people you share with most, apps as tiles, then copy and nearby.
- **Pickers:** Windows Phone's looping columns of squares, the chosen one in the accent; time works the same way.

- **Boot:** a thin "lineage" wordmark and Windows Phone's five dots chasing round a ring, in the accent (white before one is set). With animations removed, the dots fade in and out in place.
- **Setup:** "hello · salut · привет" and the language first, with emergency call always on screen; then four numbered steps: wi-fi, colour (the system accent, with a live preview strip), PIN (six digits) and iris. Everything but the PIN can be skipped. One action per screen, bottom right, in the accent. "all set" hands over to the launcher's own first run, so nothing is asked twice.

- **Camera key:** the 950 XL's two-stage key. Holding it opens the camera from anywhere, Glance and the lock screen included; a half press focuses and locks, a full press shoots. The screen marks where the key is.
- **Viewfinder:** full screen with no status bar. Flash, timer, front camera and settings as circles along the top; the modes (video, photo, pro) on a dark strip; the last photo, the shutter and video along the bottom.
- **Pro:** Lumia Camera's dial: tap a setting (white balance, focus, ISO, shutter, exposure) and turn the arc at the right edge with your thumb; the chosen setting is in the accent.
- **Camera roll and recording:** swipe right into the roll, with share, edit, info and delete as circles. While recording, a red time badge and a red square stop; red only ever means recording.
- **Alarms and clock:** one hub with alarms, timer, stopwatch and world clock as pivots. Alarm times big and thin with a switch each, the next one and how long till it at the top. A ringing alarm fills the screen over the blurred wallpaper with the weather and first event; snooze is the big accent bar, dismiss under it, and the volume or camera key also snoozes. New alarms use the looping picker and square day toggles. The timer is a huge countdown with a thick bar and its end time, and stays in the shade, on the lock screen and on Glance while it runs.

## Gestures and motion

The first direction your finger moves decides the gesture.

**Swipe right: the stage.** While Start is showing, a blurred arc of the stage glows behind the tiles on the left edge: zero at the top and bottom, widest at thumb height. Dragging right grows the arc into a full-screen oval and sharpens the content as it comes in, while the tiles flip away one after another from the top, hinged on their right edge (the classic Windows Phone turnstile). Everything follows the finger, and letting go past about a third of the screen snaps it open. Dragging left reverses it, with the tiles flipping back in from the top.

**Inside the stage.** Stages (now playing, photos, next up) are stacked vertically. Dragging up or down moves between them, following the finger, with the text moving at a different speed from the picture. The page markers on the right edge grow and shrink with the drag. Now playing uses a full-screen artist photo when there is one, with the album cover small beside the title, and falls back to a large album cover when there isn't.

**Swipe left: all apps.** The app list slides in from the right while the tiles flip away hinged on their left edge.

**Pull down: search.** Start stretches down after the finger and a search bar fades in. Past the threshold it reads "release to search". Results include apps, people with call and message buttons, and quick actions such as torch and Wi-Fi switches.

**The rule behind it:** sideways moves between places (stage, Start, apps); up and down moves through what's inside a place.

## Wallpaper

- **Through the tiles:** the tiles become windows onto one shared image, with parallax as you swipe. Gaps stay black. Photo tiles stay solid.
- **Behind the tiles:** one wide panoramic wallpaper sits behind everything and pans slowly as you move between the stage, Start and all apps. It darkens to about 60% behind the app list and the stage, and blurs behind search. Tiles can be solid or glass.

Stages without their own picture (such as the calendar) use the wallpaper.

## Images

`assets/` contains the photos used in the mockups. The album cover, artist photo and stock photos belong to their respective owners and stand in for real content.
