# Offene Entitäten (Open Entities) for Kiosk Satellite

A Kiosk Satellite plugin that shows a small widget over any screensaver (or over the dashboard) and lists every Home Assistant entity that is in a state you care about, for example all open windows or all lights that are on. The plugin is not a screensaver of its own: it sits on top of whichever screensaver you have configured, such as the clock, the dashboard or photos.

*Auf Deutsch: Zeigt live offene Fenster, eingeschaltete Lichter und beliebige andere Entitäten als Widget über dem Bildschirmschoner an.*

## Installation

### Community Plugins (Recommended)

Offene Entitäten is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=arnetho/open-entities)

Or search for `Offene Entitäten` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### Manual

1. Open **Settings > Plugin Manager** in Kiosk Satellite and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/arnetho/open-entities` and choose **Preview**.
3. Review the plugin and choose **Trust and install**.

## What it does

- Watches Home Assistant live through a template, so the list updates the moment a window opens or closes.
- Shows the matches in a widget over the screensaver. It does not block touches: a tap still wakes the screen.
- Lists the matches under **Readings** on the plugin page, so you can check your settings right away.

## Settings

| Group | Setting | Meaning |
| --- | --- | --- |
| Display | Show on | Screensaver (default), Dashboard or Always. Always also draws over menus and camera views |
| Display | Hide when nothing matches | Off shows the empty text, on hides the widget completely |
| Display | Heading, empty text | Texts of the widget. An empty heading is hidden |
| Filters | Filters (up to 8) | Each filter has a label, a domain (or all), an optional device class, an optional name filter and the state to look for |
| Fixed entities | Fixed entities (up to 16) | Pick single entities from a list. They appear when they are in the chosen state, with an optional display name |
| Position & size | Position, size | Top or bottom and left, centre or right. Size from 30 % to 200 % |
| Colors | Text, accent, background, opacity | Background colour with opacity from 0 % to 100 % |
| Advanced | Custom template | Replaces all filters and fixed entities with your own Home Assistant template that returns a list of names |

Name filter: matches the entity ID and the friendly name, ignores case. Separate several terms with a comma, for example `window, fenster`.

Examples:

- Open windows: domain `binary_sensor`, device class `window`, state `on`
- Lights that are on: domain `light`, state `on`
- Everything with "window" in its name: domain `all`, name filter `window`, state `on`

## Permissions and data

| Capability | Why |
| --- | --- |
| `overlay` | Draws the widget |
| `host.read` | Learns when the screensaver starts and stops |
| `ha` | Subscribes to one Home Assistant template through the connection Kiosk Satellite already has |
| `entities` | Shows the matches as readings. With ESPHome enabled they also show up as text sensors in Home Assistant, which you can exclude in the entity picker |

The plugin reads entity states from your Home Assistant. It does not call services, change anything in Home Assistant, use the network on its own or send data to anyone else.

## Build

```sh
python3 tools/test.py
python3 tools/build.py --version 1.0.0
```

`tools/build.py` needs a JDK, an Android SDK platform and the build tools (the release workflow installs them). Releases are built by GitHub Actions from a tag, see `.github/workflows/build.yml`.

## License

Apache License 2.0, see [LICENSE](LICENSE).
