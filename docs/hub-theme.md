# Hub theme: "Night cockpit"

Shared car-screen pieces in `app/src/main/kotlin/dev/caraalink/hub/ui/theme/` (PLAN §9). Use these on every Hub screen.
Golden of every piece, per colour set: `app/src/test/screenshots/theme/gallery_<blue|green|purple>.png`.

| Piece | Use |
|---|---|
| `HubBackground` | Drawn by `HubRoot`; screens do not draw their own background. |
| `HubGlass(modifier, onClick, hot, radius, contentAlignment)` | Every panel. `hot = colour` marks the active one (next prayer, current trip). `Modifier.glass()` for custom layouts. `HubCard` is an older name for it. |
| `HubChip(glyph \| icon, color, size)` | `HubGlyph` glyphs draw Amr's 3D icons from `res/drawable-nodpi/hub_ic_<name>.png` on their own; without a PNG, the line icon in a glossy colour chip. |
| `HubIcons` / `HubIcon(icon, tint, size)` | The one line-icon set. No emoji on the car screen. |
| `Hub.type.number`, `Hub.type.clock`, `TextStyle.numerals(hot)`, `TextStyle.glow(color)` | Big numbers: Cairo Light/ExtraLight with the white→#A9BCCB gradient, tabular figures. Labels in `Hub.colors.label`. |
| `Modifier.tightLine(height)` | Put on every big Cairo number. Cairo's line box is ~1.9 em tall whatever the line height, so without it a 150 sp clock pushes the date and labels under it out of their card. About 0.9 × font size for clocks, 1.1 × for numbers. |
| `SpeedGauge(speed, limit, size, intro)` | Instrument gauge. `intro = true` on Home/Speedo; `GaugeIntro.reset()` on each link-up. |
| `CompassDial(bearing, size)` | Qibla and other headings. |
| `HubPrimaryButton(onClick, color) { … }` | Android Auto tile and primary actions (glossy, slow sheen). |
| `Pill`, `Tile(glyph, …)`, `BackButton`, `LiveDot` | Status chips, dock tiles, back, live dot. |

Motion: only the gauge's startup sweep orchestrates; sheen and breathing stop with reduced motion and in screenshot tests (`LocalHubTicks = false`).
