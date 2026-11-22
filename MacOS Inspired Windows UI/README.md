# Glass Desktop for Windows 11 — YASB + Windhawk

A macOS/Linux-style desktop for Windows 11 built with just **two tools**:

- **[YASB](https://github.com/amnweb/yasb)** (Yet Another Status Bar) — a floating, translucent top bar.
- **[Windhawk](https://windhawk.net)** — a "liquid glass" dock at the bottom, a matching Start menu, and a glassy notification center / quick settings.

No other theming tools, no patched system files.

![Desktop](screenshots/desktop.png)

## Contents

- [What you get](#what-you-get)
- [Screenshots](#screenshots)
- [Requirements](#requirements)
- [Installation](#installation)
- [The top bar (YASB)](#the-top-bar-yasb)
- [The dock, Start menu and flyouts (Windhawk)](#the-dock-start-menu-and-flyouts-windhawk)
- [Design tokens](#design-tokens)
- [Customizing](#customizing)
- [Known limitations](#known-limitations)
- [Troubleshooting](#troubleshooting)

## What you get

- A **floating rounded top bar** (14px radius, small margin from the screen edges) that matches the dock: same dark blue-grey tint, same translucency, same thin white border.
- Left side: notifications, quick-settings shortcut, terminal launcher and a **taskbar** with app icons. The focused app gets a subtle outline.
- Right side: system tray (collapsed behind an arrow), Wi-Fi, Bluetooth, volume, battery and a clock that opens a custom calendar.
- **Color-coded battery**: green above 30%, yellow from 30% to 15%, red below 15%, green with a charging bolt while plugged in.
- **Auto-hide**: the bar disappears on fullscreen apps (YouTube, PowerPoint presentations) and the dock hides when a window is maximized.
- A Start menu, notification center and quick settings panel that use the same tint as the dock.

## Screenshots

**Top bar – left side:** notifications (with count), control center, terminal, and running apps.

![Bar left](screenshots/bar-left.png)

**Top bar – right side:** tray arrow, Wi-Fi, Bluetooth (blue), volume, battery, clock.

![Bar right](screenshots/bar-right.png)

**Start menu**

![Start menu](screenshots/start-menu.png)

**Notification center and calendar**

![Notification center](screenshots/notification-center.png)

**Quick settings**

![Quick settings](screenshots/quick-settings.png)

## Requirements

- Windows 11.
- [YASB](https://github.com/amnweb/yasb/releases) — install it and make sure `yasbc` works in a terminal.
- [Windhawk](https://windhawk.net) — the mods below are installed from inside it.
- Fonts:
  - **JetBrainsMono Nerd Font** (for the terminal, bell, control-center and bluetooth icons).
  - **Segoe Fluent Icons** and **Segoe UI Variable** — already included in Windows 11.
- Windows setting: **Personalization → Colors → Transparency effects = On**.
- A dark theme (Settings → Personalization → Colors → Dark).

## Installation

### 1. YASB

1. Copy the two files from this repo to `%USERPROFILE%\.config\yasb\`:
   - `config.yaml`
   - `styles.css`
2. Open `config.yaml` and replace `YOUR_USERNAME` in the `terminal` widget with your Windows user name (or any folder you want the shell to open in).
3. Restart YASB:
   ```powershell
   yasbc stop
   yasbc start
   ```
4. Optional — start YASB at logon:
   ```powershell
   yasbc enable-autostart
   ```

Both `watch_config` and `watch_stylesheet` are enabled, so edits to the files are applied live.

### 2. Windhawk (dock, Start menu, flyouts)

See [the Windhawk section](#the-dock-start-menu-and-flyouts-windhawk).

### 3. How the two bars share the screen

YASB uses `windows_app_bar: true`, which reserves the space at the top of the screen so maximized windows do not slide under it. The dock at the bottom is the regular Windows taskbar restyled by Windhawk.

## The top bar (YASB)

### Bar container

```yaml
bars:
  status-bar:
    class_name: "yasb-bar"
    alignment: { position: "top", center: false }
    blur_effect: { enabled: false }
    window_flags:
      always_on_top: true
      windows_app_bar: true
      hide_on_fullscreen: true
    dimensions: { width: "100%", height: 32 }
    padding: { top: 6, left: 10, bottom: 0, right: 10 }
```

Things worth knowing:

| Option | Why |
|---|---|
| `blur_effect.enabled: false` | With blur on, the bar became almost opaque and no longer matched the dock. The translucency comes from the CSS background alpha instead. |
| `padding` | The padding works as the outer margin, which is what makes the bar look *floating* instead of glued to the edges. |
| `hide_on_fullscreen: true` | Hides the bar for fullscreen video and slideshow mode. |
| `windows_app_bar: true` | Reserves screen space so windows do not overlap the bar. |

### Widgets

| Position | Widget | What it does |
|---|---|---|
| Left | `notifications` | Bell + count. Left click opens the notification panel, right click clears notifications. |
| Left | `control_center` | Slider icon. Sends **Win+A** to open Windows quick settings (see the note below). |
| Left | `terminal` | Left click opens PowerShell, right click opens Windows Terminal, both in your home folder. |
| Left | `taskbar` | Running apps as icons, hover previews, middle click closes, right click opens the context menu. The focused app has a thin outline. |
| Right | `systray` | Tray icons are collapsed behind a small arrow. `Alt` + click on an icon pins it. |
| Right | `wifi` | Icon only. Left click opens Wi-Fi settings, right click toggles the network name. |
| Right | `bluetooth` | Blue icon. Shows the connected device name if any. Left click opens Bluetooth settings. |
| Right | `volume` | Icon changes with level and shows a muted icon. Left click mutes, middle click opens sound settings, right click opens the volume menu. |
| Right | `battery` | Percentage + icon. Right click switches the label to the time remaining, left click opens battery saver settings. |
| Right | `clock` | `Sun 22 Nov  20:42`. Left click opens the calendar, right click toggles the alternate format. |

### The Win+A trick (control center)

YASB has no built-in "open quick settings" action, so the `control_center` widget runs a short PowerShell script that presses `Win` + `A`. It is passed as `-EncodedCommand` (base64 UTF-16) to avoid quoting problems in YAML. Since base64 is opaque, this is the **decoded script** so you can check it before using it:

```powershell
$k = Add-Type -MemberDefinition '[DllImport("user32.dll")] public static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);' -Name W -Namespace U -PassThru
$k::keybd_event(0x5B,0,0,[UIntPtr]::Zero)   # Win down
$k::keybd_event(0x41,0,0,[UIntPtr]::Zero)   # A down
$k::keybd_event(0x41,0,2,[UIntPtr]::Zero)   # A up
$k::keybd_event(0x5B,0,2,[UIntPtr]::Zero)   # Win up
```

It only simulates the keyboard shortcut. It does not touch the network or the system.

### Icons

Mixed icon fonts are what make a bar look "off", so the rules used here are:

- **Nerd Font glyphs** for the bell, control center, terminal and bluetooth.
- **Segoe Fluent Icons** for Wi-Fi, volume and battery, so the strokes have the same weight as the rest of Windows 11.
- Wi-Fi uses `` at 15px. The default glyphs looked thicker than the Bluetooth one.
- Volume glyphs: `` (muted, crossed speaker), then ``–`` by level.
- Battery glyphs: `` (charging, bolt inside the cell), ``, ``, ``, ``, ``.

### Battery colors

```yaml
status_thresholds: { critical: 15, low: 30, medium: 60, high: 90 }
```

```css
.battery-widget .icon.status-critical { color: #ff453a; }  /* red    < 15%  */
.battery-widget .icon.status-low      { color: #ffd60a; }  /* yellow 15–30% */
.battery-widget .icon.status-medium,
.battery-widget .icon.status-high,
.battery-widget .icon.status-full,
.battery-widget .icon.status-charging { color: #30d158; }  /* green          */
```

### Calendar popup

The clock opens YASB's calendar popup, restyled to look like a macOS-style panel: a big date number, a colored weekday, month and year with a clear hierarchy, week numbers, and Italian holidays in red (`country_code: "IT"`, change it to yours). The popup uses the same dark tint as the bar.

### Tray (systray)

`show_unpinned: false` keeps the bar clean: only the arrow is visible and icons open when you click it. Use `Alt` + click on an icon to pin the ones you always want.

The tray reflects the programs that are actually running. If you want fewer icons, stop them from starting with Windows (Task Manager → Startup apps).

### Tooltips

Tooltips need the `.tooltip` selector. `QToolTip` does not work in YASB and leaves a transparent box with unreadable text.

## The dock, Start menu and flyouts (Windhawk)

All of this is done with Windhawk mods, with no other tool.

### Dock (bottom)

- **Windows 11 Taskbar Styler** with the **LiquidGlass** theme. This is what gives the bottom taskbar its rounded, translucent, glassy look.
- **Taskbar auto-hide when maximized** hides the dock when a window is maximized or fullscreen and brings it back when the desktop is free. Install it from the Windhawk catalog and enable it. Windows' own "Automatically hide the taskbar" option hides it even when the desktop is empty, which is not what we wanted.

### Start menu

Install **Windows 11 Start Menu Styler**. Open its settings and, in **Control styles**, add a new entry:

**Target**
```
Border#AcrylicBorder
```

**Styles**
```
Background=#B31C1E24
```

This is the same tint as the top bar: color `#1C1E24` at roughly 70% opacity (`B3` in alpha-first hex).

Notes:

- The first attempt used an `AcrylicBrush` and the Start menu became fully transparent. A plain translucent color works reliably.
- If it does not change anything, check that the theme selected in the mod does not override the same element.
- To make it more or less opaque, change the first two hex digits (`80` is lighter, `CC` is more solid).
- To style inner elements (search box, app grid, user bar) find their names with [UWPSpy](https://github.com/ramensoftware/windows-11-start-menu-styling-guide).

### Notification center and quick settings

<!-- Fill in the mod name(s) and settings used for these two flyouts. -->
The notification center and quick settings panel use the same glassy tint, applied with Windhawk. Add here the mod name and the rules you used for them.

## Design tokens

Everything is built from a few values, so you can re-theme by changing them in both places (YASB CSS and Windhawk rules).

| Token | Value |
|---|---|
| Surface tint | `rgb(28, 30, 36)` / `#1C1E24` |
| Surface opacity (bar) | `0.45` |
| Surface opacity (Start menu) | `~0.70` (`B3`) |
| Border | `1px solid rgba(255, 255, 255, 0.14)` |
| Bar radius | `14px` |
| Hover | `rgba(255, 255, 255, 0.12)` |
| Text | `#f8fafc` |
| Bluetooth blue | `#0082fc` |
| Battery green / yellow / red | `#30d158` / `#ffd60a` / `#ff453a` |
| Calendar accent | `#0a84ff` |

Bar background in `styles.css`:

```css
.yasb-bar {
  background-color: rgba(28, 30, 36, 0.45);
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 14px;
  padding: 0 8px;
}
```

## Customizing

- **Spacing:** icons that sit too close are fixed with `margin`/`padding` on the widget class, not with extra spaces in the label.
- **Move widgets:** change the `left`, `center` and `right` lists under `bars.status-bar.widgets`.
- **Terminal folder:** edit the `WorkingDirectory` / `-d` path in the `terminal` widget.
- **Holidays:** change `country_code` in the `clock` widget to get your country's holidays.
- **Remove a widget:** delete it from the list. You can leave its definition in `widgets:`.

## Known limitations

These are things we tried and that YASB cannot do:

- **Wi-Fi:** no hover tooltip with the network name, no signal-strength color classes, and no difference between "off" and "disconnected" beyond the icon.
- **Battery:** there is no icon that shows both a charging bolt and a fill level. The charging icon is a fixed glyph.
- **Power-saver indicator:** a leaf on the battery would need a polling script, so it is not included.
- **Tray:** it is an inline strip, not a popup grid. Layout (rows/columns) cannot be changed, only spacing, size and colors.
- **CSS:** YASB uses Qt stylesheets. `line-height`, `backdrop-filter` and similar web properties are not supported.
- **Windows' own windows:** apps with custom rendering (Chrome, Discord, Office…) cannot be styled by Windhawk.
- **Recycle Bin:** Windows does not let you pin it to the taskbar directly.

## Troubleshooting

| Problem | Fix |
|---|---|
| Bar looks opaque | Set `blur_effect.enabled: false` and lower the alpha in `.yasb-bar`. |
| Bar overlaps maximized windows | Make sure `windows_app_bar: true`. |
| Bar stays on top of a YouTube video or a slideshow | Make sure `hide_on_fullscreen: true`, then restart YASB. |
| Tooltips have no background | Use the `.tooltip` selector, not `QToolTip`. |
| Icons show as empty boxes | Install JetBrainsMono Nerd Font and restart YASB. |
| Changes in `styles.css` do nothing | The file may have a syntax error. Restore the last working version, then edit step by step. |
| Start menu is fully transparent | Use a plain color (`Background=#B31C1E24`) instead of `AcrylicBrush`. |
| Dock hides even on an empty desktop | Turn off Windows' own auto-hide and use the Windhawk mod instead. |
| Too many tray icons | Disable startup programs in Task Manager. |

## Credits

- [YASB](https://github.com/amnweb/yasb) by AmN and contributors.
- [Windhawk](https://windhawk.net) and its mod authors.

## License

Configuration files are shared as-is. Use, change and redistribute them freely.
