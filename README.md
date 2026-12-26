# metro-reborn

A modern take on Microsoft's Metro design language, the Windows Phone 8.1 live tiles and the colourful, content-first look of Zune, rebuilt as an Android launcher.

The goal is not to copy Windows Phone. It's to keep what made it special (type, colour, motion and content in the centre) and bring it up to date: control tiles you can use without opening an app, a content stage, real photos, and gestures on every edge of the home screen.

![Start, control tiles, music hub, conversation, and Start with wallpaper](designs/screenshots/overview.png)

## Why this exists

Metro was one of the few phone design languages with a real point of view: type, colour and motion as the interface itself, content first and chrome last. Windows Phone and Zune were dropped before those ideas ever had the chance to mature, and I've missed them since.

This project grew out of that nostalgia, and out of David V. Kimball's [Metro: The Documentary on Microsoft's Boldest Design](https://www.youtube.com/watch?v=MYyyhAhHgT8), which brought it all back. metro-reborn is my attempt to pick the language up where it was left and see what it could look like on a phone today.

## Repository layout

| Folder | What's in it |
| --- | --- |
| [`designs/`](designs/) | The design source: every screen from the design canvas, the images they use, and notes on the interaction model |
| [`launcher/`](launcher/) | The Android Metro Live-Tiles launcher (Kotlin + Jetpack Compose) |
| [`camera/`](camera/) | Metro Lumia Camera: Camera2 viewfinder, Lumia Pro curved thumb arc dial (`WB`, `FOCUS`, `ISO`, `SHUTTER`, `EV`), two-stage camera key (`KEYCODE_FOCUS` / `KEYCODE_CAMERA`), video recording, and swipe-right Camera Roll |
| [`keyboard/`](keyboard/) | Metro Keyboard (`InputMethodService`): flat `#2B2B30` keys, accent Enter, live 3-word suggestions, slide-spacebar `English` / `Română` / `Русский` switching, hold-for-diacritics (`ș ț ă â î`), and `&123` symbols |
| [`clock/`](clock/) | Metro Alarms & Clock Hub: swipeable `alarms` / `timer` / `stopwatch` / `world` pivots, looping square time pickers, blurred-wallpaper ringing alarm with volume/camera key snooze |
| [`phone/`](phone/) | Metro Phone & Dialer (`InCallService`): `keypad` / `recents` / `contacts` pivots, full-screen incoming call with quick text replies, and 3×2 Metro toggle-tile in-call controls |
| [`iris/`](iris/) | Metro Iris Hello: Windows Hello 850 nm NIR iris setup, scanning viewfinder with top IR lamp indicator, and `confirm it's you` biometric prompt integration |
| [`bootanimation/`](bootanimation/) | Generator for the `1440×2560 @ 60 fps` `lineage METRO` Android `bootanimation.zip` |

## The idea in one picture

```
            search (pull down)
                    ↑
  stage  ←  ← ←   START   → →  →  all apps
 (content)         (tiles)        (A to Z)
```

- **Start** is a grid of live tiles. Content tiles show information; control tiles let you act on it (play, call, toggle) without opening the app.
- **Swipe right** to bring in the **stage**: whatever matters right now (the song playing, a photo, your next meeting) shown full screen.
- **Swipe left** for **all apps**.
- **Pull down** for **search** across apps, people and quick actions.

See [`designs/README.md`](designs/README.md) for every screen, the tile rules and how each gesture behaves.
