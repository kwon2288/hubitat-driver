# hubitat-driver

[한국어 README](README.md)

Custom Hubitat Elevation drivers, organized one folder per project. Each
project folder is self-contained with its own README, driver code, and
(where relevant) companion scripts.

## Drivers

| Project | Description |
|---|---|
| [`awair-omni-local/`](awair-omni-local/README.md) | Polls an Awair Omni air quality monitor's local API for temperature, humidity, CO2, VOC, PM2.5, lux, noise, and a locally-calculated EPA AQI. Also supports the Awair R2. |
| [`homey-bridge/`](homey-bridge/README.md) | Bridges Homey Pro devices into Hubitat via Homey's local REST API (`/api/manager/devices/device/...`). Plain on/off devices get a dedicated driver (`homey-switch-driver`), dimming/color devices get a dedicated driver (`homey-dimmer-driver`), radio/speaker-type devices get a dedicated driver on the standard MusicPlayer capability (`homey-onair-radio-driver`), and remaining sensors/buttons/window coverings use a generic driver (`homey-generic-device-driver`). Update mode is configurable: polling / polling+webhook (Homey Flow) / webhook only. |
| [`lg-thinq/`](lg-thinq/README.md) | Integration built on LG's official ThinQ Connect API (PAT authentication). Beyond the framework's stock support (washer, dryer, dishwasher, etc.), this includes added/modified drivers for air purifier, air conditioner (system-type and a dedicated wall-mount variant), styler, dehumidifier, mini washer, and water purifier (monitoring-only). Built on the [jonozzz/hubitat-thinqconnect](https://github.com/jonozzz/hubitat-thinqconnect) framework. |
| [`lg-webos-tv/`](lg-webos-tv/README.en.md) | A patched fork of [dandanache's "LGTV with webOS"](https://codeberg.org/dan-danache/hubitat/src/branch/main/lgtv-drivers), which controls LG webOS TVs over the SSAP websocket. Recent webOS firmware refuses to pair with `403 Pairing rejected: blacklisted certificate detected`; this fork fixes that by removing the `signatures`/`signed` blocks from the pairing manifest. Upstream already ships an HPM package, so this folder is not offered as one and installs by URL import only. |
| [`lotto645/`](lotto645/README.md) | Fetches the Korean Lotto 6/45 winning numbers automatically right after each Saturday draw. Calls the query endpoint behind Dongheung Lottery's redesigned results page (the legacy `common.do` API now just redirects and no longer works), and checks your registered numbers against the draw to report 1st–5th place or no win. |
| [`navien-mate/`](navien-mate/README.md) | Brings the Navien Smart sleep mat (숙면매트, step-type/1.0L, e.g. EME-500) into Hubitat with real-time state. Split into per-mode subfolders: `bridge-mode/` (Docker bridge) and `onhub-mode/` (App+driver only, no Docker) — both verified on real hardware. |
| [`replica-s-pillow/`](replica-s-pillow/README.en.md) | Trimmed HubiThings Replica driver for the Samsung SmartThings S-PILLOW anti-snoring pillow — pillow on/off and state, snore detection (and enabling/disabling it), plus bedroom temperature, humidity and CO2. |
| [`samsung-soundbar-local/`](samsung-soundbar-local/README.md) | Local (LAN-only) control of 2024+ Samsung Wi-Fi soundbars over the local JSON-RPC API on TCP 1516 — power, volume, mute, input source, sound mode, subwoofer. Protocol reverse-engineered by ZtF for Home Assistant; ported here as a native Hubitat driver. |
| [`solity-doorlock-cloud/`](solity-doorlock-cloud/README.md) | Controls SOLITY smart door locks directly through the Solity cloud API, no SmartThings required — remote unlock/lock, battery, and open detection within seconds by polling the cloud access log (which does not wake the lock). Reports who opened the door and how (fingerprint/card/passcode/app/inside thumb-turn) in attributes and on the `lock` event, plus a recent-access table for dashboards. API endpoints and polling strategy ported from [tpgi2013-hue/Smart-Solity-Doorlock](https://github.com/tpgi2013-hue/Smart-Solity-Doorlock) (Home Assistant integration). |
| [`tuya-bed-presence/`](tuya-bed-presence/README.en.md) | Zigbee driver for the Tuya TS0601 pressure-strap bed occupancy sensors (`_TZE200_seq9cm6u` and HOBEIAN ZG-210Z `_TZE200_ihizzpzn`). Reports whether it is pressed as `presence` (optionally mirrored to `motion`) along with battery and work state, and exposes sensitivity, sampling interval and presence/absence report delays as device preferences. Tuya DP definitions ported from Zigbee2MQTT (zigbee-herdsman-converters). |
| [`tuya-curtain-motor/`](tuya-curtain-motor/README.en.md) | Zigbee driver for Tuya TS0601 curtain motors (Z2M `TS0601_cover_8` family, `_TZE204_r0jdjrvi` and others). Unlike the generic `ZemiSmart Zigbee Blind` driver, it does not fall back to the last known position when reports stop: it queries the motor for its real position and re-sends unanswered commands. DP2/DP3 position reports are handled automatically and Configure keeps your preferences. DP definitions taken from Zigbee2MQTT (zigbee-herdsman-converters). |
| [`varram-mealle/`](varram-mealle/README.en.md) | Control the VARRAM Mealle auto pet feeder from Hubitat — manual feeding, schedule slot ON/OFF/time/gram push, daily given/intake grams, and feed-failure / bowl-emptied timestamps. Logs in with a Kakao ID or email and auto-discovers User/Device/Pet IDs. Unofficial, based on observed app traffic. |
| [`wan-failover-monitor/`](wan-failover-monitor/README.md) | Detects a UniFi 5G/LTE WAN failover via public IP polling, auto-updates Cloudflare DDNS, and restarts affected Docker containers (via Portainer) / Proxmox LXCs (via Proxmox VE API) |
| [`withings/`](withings/README.en.md) | Patched copy of [lnjustin/hubitat-withings](https://github.com/lnjustin/hubitat-withings) v1.7.4 for Withings devices (Sleep Analyzer, scales, BP monitors, …). Fixes the `Withings User` app failing on every run under Hubitat 2.5.x, which blocks `metaClass` access (BSD 3-Clause). |

More drivers will be added here over time — see each project's own
`README.md` for installation and configuration details specific to that
driver.

## Install with HPM

This repository is listed in the official [Hubitat Package Manager](https://hubitatpackagemanager.hubitatcommunity.com/)
(HPM) repository list. No custom repository is needed: in HPM go to **Install** →
**Search by Keywords** and search by package name, or find it under **Browse by Tags**.
See each project's README for package-specific install steps.

Repository file: `https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/repository.json`
(If you added it earlier as a custom repository, you can remove it under **Package Manager Settings**.)

Drivers you already installed by hand can be linked with **Package Manager Settings →
Match Up** so they receive updates. `lg-thinq/`, `lg-webos-tv/` and `replica-s-pillow/` are not offered
as HPM packages; `withings/` is left out of the listing because it shares names with the original and installs by URL only (see its [README](withings/README.en.md)); the `navien-mate/` bridge mode is also left out and installs via **Install → From a URL** with `https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/navien-mate/bridge-mode/packageManifest.json`.

## Repository structure

```
hubitat-driver/
├── README.md                  Korean (default)
├── README.en.md                (this file)
├── LICENSE                    (Apache 2.0, applies repo-wide)
├── repository.json            HPM repository list (points at each packageManifest.json)
└── <project-name>/
    ├── README.md               project-specific docs
    ├── README.en.md            (optional) English project docs
    ├── packageManifest.json    (optional) HPM package manifest
    ├── drivers/                 .groovy driver files for that project
    │   └── *.groovy
    └── scripts/                 optional companion scripts (non-Hubitat)
        └── *.sh
```

Adding a new driver means adding a new top-level `<project-name>/` folder
following this same layout.

## Author

kwon2288 — see also `Hubitat-AwAir` for other published drivers.

## License

Apache License 2.0 applies repo-wide by default — see [LICENSE](LICENSE).
Individual project folders may specify a different license in their own
`LICENSE` file (e.g. `awair-omni-local/` uses CC0 and `lg-webos-tv/` uses the
Unlicense); that project-level
license takes precedence for that folder's contents.
