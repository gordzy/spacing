# Spacing Timer (Fabric 1.21.11, client-side)

A small HUD number that tells you how many ticks it took to hit an enemy after they entered your reach.

- Arms when your attack is charged (above 90%) and no player is in range.
- Starts counting the tick a player gets within range (default 3.0 blocks).
- Stops when you attack a player. Hit on the first tick = 0, next tick = 1, and so on.
- Shows the last result constantly. Green is 0-1, yellow 2-3, red 4+ (configurable).
- If the enemy leaves range without being hit, or nothing happens for 40 ticks, that attempt is dropped and the old number stays.

## Commands
- `/spacing` opens the settings menu.
- `/spacing hud` opens the drag-to-move HUD editor (drag to move, scroll to resize).
- `/spacing toggle` enable or disable.
- `/spacing clear` clears the displayed number.

## Settings menu
- Mod and sounds on/off, cut-off and scale sliders, label / shadow / background toggles, Move HUD button.
- Defaults: label off, shadow on, background off.
- Page through results 0 to 10+ with the arrows. Each one has its own sound, volume, pitch and hex colour.
- "Copy to all later ticks" copies the current page to every higher tick.
- Cut-off: if you haven't hit this many ticks after they enter range, that attempt is dropped. Nothing shows and no sound plays.

## Config
`config/spacingtimer.json`: range, minCharge, cutoffTicks, position, scale, prefix, background, shadow, and `ticks` (sound, volume, pitch, color for each result). Sound ids can be any Minecraft sound event, not just the menu presets.

## Build
Push to `main`. GitHub Actions builds it and puts the jar on the `dist` branch.
