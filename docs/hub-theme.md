# Hub theme: "Night cockpit"

Shared car-screen pieces in `app/src/main/kotlin/dev/caraalink/hub/ui/theme/` (PLAN §9). Use these on every Hub screen.
Golden of every piece, per colour set: `app/src/test/screenshots/theme/gallery_<blue|green|purple>.png`.

| Piece | Use |
|---|---|
| `HubBackground` | Drawn by `HubRoot`; screens do not draw their own background. |
| `HubGlass(modifier, onClick, hot, radius, contentAlignment)` | Every panel. `hot = colour` marks the active one (next prayer, current trip). `Modifier.glass()` for custom layouts. `HubCard` is an older name for it. |
| `HubChip(glyph \| icon, color, size)` | Glossy icon square. `HubGlyph` glyphs use `res/drawable-nodpi/hub_ic_<trips\|prayer\|video\|maint\|fuel\|aa>.png` when present, else the line icon. |
| `HubIcons` / `HubIcon(icon, tint, size)` | The one line-icon set. No emoji on the car screen. |
| `Hub.type.number`, `Hub.type.clock`, `TextStyle.numerals(hot)`, `TextStyle.glow(color)` | Big numbers: Cairo Light/ExtraLight with the white→#A9BCCB gradient, tabular figures. Labels in `Hub.colors.label`. |
| `SpeedGauge(speed, limit, size, intro)` | Instrument gauge. `intro = true` on Home/Speedo; `GaugeIntro.reset()` on each link-up. |
| `CompassDial(bearing, size)` | Qibla and other headings. |
| `HubPrimaryButton(onClick, color) { … }` | Android Auto tile and primary actions (glossy, slow sheen). |
| `Pill`, `Tile(glyph, …)`, `BackButton`, `LiveDot` | Status chips, dock tiles, back, live dot. |

Motion: only the gauge's startup sweep orchestrates; sheen and breathing stop with reduced motion and in screenshot tests (`LocalHubTicks = false`).
