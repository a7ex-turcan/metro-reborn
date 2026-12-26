# Lineage METRO Boot Animation (`1440×2560 @ 60 fps`)

Generates the uncompressed (`ZIP_STORED`) Android `bootanimation.zip` from `designs/Setup.dc.html` for the Lumia 950 XL (`cityman`):

- Pure `#000000` AMOLED background at native `1440×2560` QHD+
- Thin `"lineage"` (`Inter ExtraLight 200`) + tracked `"METRO"` (`#8E8E95`) wordmark
- Five chasing dots orbiting a `72 dp` ring (`2.4 s` loop = `144` frames @ `60 fps`, `cubic-bezier(0.5, 0.15, 0.5, 0.85)`, `0.14 s` stagger) in the Metro accent colour
- `"Lumia 950 XL"` footer (`#5A5A60`)

## Usage

```bash
python bootanimation/generate_bootanimation.py \
  --accent magenta \
  --out bootanimation/bootanimation.zip
```

Supported `--accent` presets: `magenta` (`#E3007D`, default), `cobalt` (`#1F4FE0`), `violet` (`#6A2BD9`), `emerald` (`#0A7A4F`), `white` (`#FFFFFF`), or any `#RRGGBB` hex string.
