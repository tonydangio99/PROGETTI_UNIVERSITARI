# Glass Desktop for Windows 11 — YASB + Windhawk

A macOS/Linux-style desktop for Windows 11 built with just **two tools**:

- **[YASB](https://github.com/amnweb/yasb)** (Yet Another Status Bar): a floating, translucent top bar.
- **[Windhawk](https://windhawk.net)**: a "liquid glass" dock at the bottom, plus a matching Start menu, notification center and quick settings.

No other theming tools, no patched system files.

![Desktop](screenshots/desktop.png)

## Contents

- [What you get](#what-you-get)
- [Screenshots](#screenshots)
- [Repository contents](#repository-contents)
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
- Right side: system tray (collapsed behind an arrow), Wi-Fi with a **hover tooltip** (signal, link speed, live download and upload), Bluetooth, volume, battery and a clock that opens a custom calendar.
- **Color-coded battery**: green above 30%, yellow from 30% to 15%, red below 15%, green with a charging bolt while plugged in.
- **Auto-hide**: the bar disappears on fullscreen apps (YouTube, PowerPoint slideshows) and the dock hides only when a window is maximized.
- **Fixed-width widgets** (notification count, clock, battery percentage) so the bar does not "wiggle" when digits change.
- A Start menu, notification center and quick settings panel that use the same glass look as the dock.

## Screenshots

**Top bar, left side:** notifications (with count), control center, terminal, and running apps.

![Bar left](screenshots/bar-left.png)

**Top bar, right side:** tray arrow, Wi-Fi, Bluetooth (blue), volume, battery, clock.

![Bar right](screenshots/bar-right.png)

**Wi-Fi tooltip** (hover over the Wi-Fi icon). The labels in this screenshot are in Italian; the shared `config.yaml` uses English labels.

![Wi-Fi tooltip](screenshots/wifi-tooltip.png)

**Start menu**

![Start menu](screenshots/start-menu.png)

**Notification center and calendar**

![Notification center](screenshots/notification-center.png)

**Quick settings**

![Quick settings](screenshots/quick-settings.png)

## Repository contents

| File | Purpose |
|---|---|
| `config.yaml` | YASB configuration (bar, widgets, click actions). |
| `styles.css` | YASB styles (colors, spacing, fonts, calendar). |
| `wifi_state.ps1` | Small PowerShell script used by the Wi-Fi widget to read signal, link speed and traffic. |
| `screenshots/` | Images used in this README. |

## Requirements

- Windows 11.
- [YASB](https://github.com/amnweb/yasb/releases): install it and make sure `yasbc` works in a terminal.
- [Windhawk](https://windhawk.net): the mods below are installed from inside it.
- Fonts:
  - **JetBrainsMono Nerd Font** (for the terminal, bell, control-center and Bluetooth icons).
  - **Segoe Fluent Icons** and **Segoe UI Variable**: already included in Windows 11.
- Windows setting: **Personalization → Colors → Transparency effects = On**.
- A dark theme (Settings → Personalization → Colors → Dark).

## Installation

### 1. YASB

1. Copy these files to `%USERPROFILE%\.config\yasb\`:
   - `config.yaml`
   - `styles.css`
   - `wifi_state.ps1`
2. Open `config.yaml` and replace `YOUR_USERNAME` with your Windows user name. It appears three times: in the `terminal` widget and in the two Wi-Fi widgets (`wifi_on` and `wifi_off`). Use `Ctrl+H` in your editor.
3. Restart YASB:
   ```powershell
   yasbc stop
   yasbc start
   ```
4. Optional: start YASB at logon:
   ```powershell
   yasbc enable-autostart
   ```

`watch_config` and `watch_stylesheet` are enabled, so edits to the files are applied live.

### 2. Windhawk

Install the four mods and apply the settings listed in [the Windhawk section](#the-dock-start-menu-and-flyouts-windhawk).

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
| Left | `control_center` | Slider icon. Sends **Win+A** to open Windows quick settings (see below). |
| Left | `terminal` | Left click opens PowerShell in your home folder. Right click does nothing. |
| Left | `taskbar` | Running apps as icons with hover previews. Middle click closes, right click opens the context menu. The focused app has a thin outline. |
| Right | `systray` | Tray icons are collapsed behind a small arrow. `Alt` + click on an icon pins it. |
| Right | `wifi_on` / `wifi_off` | Wi-Fi icon (crossed when disconnected). Hover for details, right click toggles the network name, left click opens Wi-Fi settings. See [Wi-Fi](#wi-fi-with-a-hover-tooltip). |
| Right | `bluetooth` | Blue icon. Shows the connected device name if any. Left click opens Bluetooth settings. |
| Right | `volume` | Icon changes with level and shows a crossed speaker when muted. Left click mutes, middle click opens sound settings, right click opens the volume menu. |
| Right | `battery` | Percentage + icon. Right click switches the label to the time remaining, left click opens battery saver settings. |
| Right | `clock` | `Sun 22 Nov  20:42`. Left click opens the calendar, right click switches to `dd/mm/yyyy hh:mm:ss`. |

### Wi-Fi with a hover tooltip

YASB's built-in `wifi` widget has no tooltip, so the bar uses two **custom widgets** that run a small script (`wifi_state.ps1`) every 5 seconds:

- `wifi_on` is visible only when you are connected. Its tooltip shows signal, link speed, download and upload speed.
- `wifi_off` is visible only when you are disconnected: a crossed Wi-Fi icon and a "Disconnected" tooltip.

Both hide themselves (`hide_empty: true`) when the script prints nothing, so exactly one of them is on screen at any time.

How the script works:

- Reads the connection state with `netsh wlan show interfaces`. It looks for the `SSID` line and for the `%` and `(Mbps)` values, so it does not depend on the language of Windows.
- Computes download and upload speed from the adapter byte counters (`Get-NetAdapterStatistics`) between two consecutive runs. The previous values are stored in `%TEMP%\yasb_wifi_stats.txt`.
- Prints one line of JSON (`wifi_on`) or a plain string (`wifi_off`). Non-ASCII characters are escaped as `\uXXXX`, so the console encoding does not matter.

A few YASB details that took some trial and error:

- **`{data[...]}` placeholders do not work inside `<span>...</span>`.** Keep the icon in a `<span>` and put the placeholders outside it (`"<span>\ue701</span> {data[ssid]}"`).
- `label_alt` is toggled with a right click (`toggle_label`), which is how the network name is shown next to the icon.
- Use forward slashes in `run_cmd` paths (`C:/Users/.../wifi_state.ps1`).
- The native `wifi` widget is still defined in `config.yaml` but not used. If you do not want the script, replace `wifi_on` and `wifi_off` with `wifi` in the `right` list.

The script is plain PowerShell, so please read it before running it. It only reads network information and writes one small file in `%TEMP%`.

### The Win+A trick (control center)

YASB has no built-in "open quick settings" action, so the `control_center` widget runs a short PowerShell script that presses `Win` + `A`. It is passed as `-EncodedCommand` (base64 UTF-16) to avoid quoting problems in YAML. Since base64 is opaque, this is the **decoded script**:

```powershell
$k = Add-Type -MemberDefinition '[DllImport("user32.dll")] public static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);' -Name W -Namespace U -PassThru
$k::keybd_event(0x5B,0,0,[UIntPtr]::Zero)   # Win down
$k::keybd_event(0x41,0,0,[UIntPtr]::Zero)   # A down
$k::keybd_event(0x41,0,2,[UIntPtr]::Zero)   # A up
$k::keybd_event(0x5B,0,2,[UIntPtr]::Zero)   # Win up
```

It only simulates the keyboard shortcut.

### Icons

Mixed icon fonts are what make a bar look "off", so the rules used here are:

- **Nerd Font glyphs** for the bell, control center, terminal and Bluetooth.
- **Segoe Fluent Icons** for Wi-Fi, volume and battery, so the strokes have the same weight as the rest of Windows 11.
- Wi-Fi uses `\ue701` at 15px, with `\udb81\uddaa` (crossed) when disconnected.
- Volume glyphs: `\ue74f` (muted), then `\ue992`-`\ue995` by level.
- Battery glyphs: `\uebb5` (charging, bolt inside the cell), `\ueba1`, `\ueba3`, `\ueba6`, `\ueba8`, `\uebaa`.

### Battery colors

```yaml
status_thresholds: { critical: 15, low: 30, medium: 60, high: 90 }
```

```css
.battery-widget .icon.status-critical { color: #ff453a; }  /* red    < 15%  */
.battery-widget .icon.status-low      { color: #ffd60a; }  /* yellow 15-30% */
.battery-widget .icon.status-medium,
.battery-widget .icon.status-high,
.battery-widget .icon.status-full,
.battery-widget .icon.status-charging { color: #30d158; }  /* green          */
```

### Fixed-width widgets

Digits have different widths in proportional fonts ("1" is narrower than "0"), so widgets that show numbers change size. The fix is a minimum width:

```css
.notification-widget .label { min-width: 10px; }
.battery-widget .label      { min-width: 32px; qproperty-alignment: 'AlignRight | AlignVCenter'; }
.clock-widget .label        { min-width: 114px; qproperty-alignment: AlignCenter; }
.clock-widget .label.alt    { min-width: 126px; }
```

The values were tuned on one specific display (13px font, scaled display). Adjust them if you see extra space or if the text still moves.

### Centering the Bluetooth icon

The icon and the device name live in the same widget. To keep the icon centered when no device is connected (empty name), the template has no space between them (`"<span>{icon}</span>{device_name}"`) and the gap is made with `padding-right: 6px` on the icon, balanced by the widget padding (`0 6px 0 12px`).

### Calendar popup

The clock opens YASB's calendar popup, restyled like a macOS-style panel: a big date number, a colored weekday, month and year with a clear hierarchy, week numbers, and holidays in red (`country_code: "IT"`, change it to yours). The popup uses the same dark tint as the bar.

### Tray (systray)

`show_unpinned: false` keeps the bar clean: only the arrow is visible and icons appear when you click it. Use `Alt` + click on an icon to pin the ones you always want. The tray reflects the programs that are actually running, so to see fewer icons stop programs from starting with Windows (Task Manager → Startup apps).

### Tooltips

Tooltips need the `.tooltip` selector. `QToolTip` does not work in YASB and leaves a transparent box with unreadable text. The text of the Bluetooth tooltip ("Connected devices" plus a bullet list) is fixed by YASB; you can only turn it on or off (`tooltip: true/false`).

## The dock, Start menu and flyouts (Windhawk)

Everything below is done with four Windhawk mods. These are the versions and settings used in the screenshots.

| Mod | Version | Used for |
|---|---|---|
| Windows 11 Taskbar Styler | 1.11.2 | The dock at the bottom |
| Taskbar auto-hide when maximized | 1.2.6 | Hides the dock only when a window is maximized |
| Windows 11 Start Menu Styler | 1.8 | The Start menu |
| Windows 11 Notification Center Styler | 1.8 | Notification center, calendar flyout and quick settings |

### Dock: Windows 11 Taskbar Styler

- **Theme:** `LiquidGlass_variant_Alternate`
- **Control styles** (Settings → Control styles → Add new):

| Target | Style | Effect |
|---|---|---|
| `SystemTray.SystemTrayFrame` | `Visibility=Collapsed` | Hides the native system tray (YASB has its own). |
| `Taskbar.TaskbarFrame#TaskbarFrame` | `HorizontalAlignment=Center` | Centers the dock frame horizontally. |
| `Rectangle#BackgroundStroke` | `Visibility=Collapsed` | Hides the stroke drawn around the taskbar background. |

### Dock: Taskbar auto-hide when maximized

- **Mode:** `maximized` (the dock hides only when a window is maximized, and stays visible on a free desktop).
- Other options (foreground window only, excluded programs, primary monitor only, old taskbar on Windows 11): left at their defaults (off/empty).

Windows' own "Automatically hide the taskbar" setting is not needed: the mod turns auto-hide on by itself.

### Start menu: Windows 11 Start Menu Styler

- **Theme:** `LiquidGlass2`
- **Control styles** (add one entry):

**Target**
```
Border#AcrylicBorder
```

**Style**
```
Background=#B31C1E24
```

This is the same tint as the top bar: color `#1C1E24` at roughly 70% opacity (`B3` in alpha-first hex).

Notes:

- A plain translucent color works reliably. A first attempt with an `AcrylicBrush` made the Start menu fully transparent.
- To make it more or less opaque, change the first two hex digits (`80` is lighter, `CC` is more solid).
- To style inner elements (search box, app grid, user bar) find their names with [UWPSpy](https://github.com/ramensoftware/windows-11-start-menu-styling-guide).

### Notification center and quick settings: Windows 11 Notification Center Styler

- **Theme:** `LiquidGlass`
- No custom control styles. The mod runs inside `ShellExperienceHost.exe` and `ShellHost.exe`, so the theme applies to the notification center, the calendar flyout and the quick settings panel.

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
- **Terminal folder:** edit the `WorkingDirectory` path in the `terminal` widget.
- **Holidays:** change `country_code` in the `clock` widget.
- **Remove a widget:** delete it from the list. You can leave its definition in `widgets:`.
- **Wi-Fi refresh rate:** `run_interval` (milliseconds) in `wifi_on` and `wifi_off`. The script starts PowerShell every time, so a larger value saves some battery.

## Known limitations

- **Wi-Fi:** there is no signal-strength color or icon change, and the tooltip depends on a custom script (see above).
- **Battery:** there is no icon that shows both a charging bolt and a fill level. The charging icon is a fixed glyph.
- **Power-saver indicator:** a leaf on the battery would need a polling script, so it is not included.
- **Tray:** it is an inline strip, not a popup grid. Layout (rows/columns) cannot be changed, only spacing, size and colors.
- **CSS:** YASB uses Qt stylesheets. `line-height`, `backdrop-filter` and similar web properties are not supported.
- **Windows' own windows:** apps with custom rendering (Chrome, Discord, Office...) cannot be styled by Windhawk.
- **Recycle Bin:** Windows does not let you pin it to the taskbar directly.
- **Show Desktop:** with `hide_on_fullscreen` on, the bar sometimes disappears when you press `Win+D` or use the touchpad gesture, because the desktop window covers the whole screen. It is intermittent.
- **Dock after closing some apps:** after closing a Microsoft Store app that was maximized or fullscreen (Photos, Samsung Gallery), the dock can take up to about 30 seconds to come back. This comes from the auto-hide mod, which waits for the window to disappear.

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
| Wi-Fi icon shows `{data[...]}` | The placeholder is inside a `<span>`. Move it outside the span. |
| No Wi-Fi icon at all | Check that `wifi_state.ps1` is in `%USERPROFILE%\.config\yasb\` and that `YOUR_USERNAME` was replaced. Test the script by hand: `powershell -NoProfile -ExecutionPolicy Bypass -File "$env:USERPROFILE\.config\yasb\wifi_state.ps1" on` |
| Too many tray icons | Disable startup programs in Task Manager. |

## Credits

- [YASB](https://github.com/amnweb/yasb) by AmN and contributors.
- [Windhawk](https://windhawk.net) and its mod authors.

## License

Configuration files are shared as-is. Use, change and redistribute them freely.
