# LGTV with webOS — blacklisted-certificate patch fork

A patched fork of
[dandanache's "LGTV with webOS"](https://codeberg.org/dan-danache/hubitat/src/branch/main/lgtv-drivers),
the Hubitat driver that controls LG webOS TVs over the SSAP websocket. It fixes one thing — recent
webOS firmware refusing to pair — and leaves the rest of the driver untouched.

[한국어](README.md)

## Why fork

Recent webOS firmware answers the upstream driver's pairing request with:

```
403 Pairing rejected: blacklisted certificate detected
```

LG has blacklisted the `com.lge.test` signing certificate (`test-signing-cert`) in firmware. That
certificate belongs to LG's own remote app and had been copied verbatim by virtually every
third-party webOS implementation. Once it is rejected, **the TV never shows the pairing prompt**, so
the driver never receives a `client-key` and never connects.

## What changed

The `signatures` and `signed` blocks were removed from the pairing manifest in `register()`.

| | Upstream | This fork |
|---|---|---|
| `appVersion`, `manifestVersion` | present | present |
| `permissions` (54 entries) | present | present |
| `signatures` (RSA-SHA256 signature) | present | **removed** |
| `signed` (`appId: com.lge.test`, …) | present | **removed** |

An unsigned manifest pairs normally and is still granted **every** permission listed in the
`permissions` array.

### Trade-off

The permissions that only the signed block carried are gone. Two confirmed consequences:

**1. `READ_UPDATE_INFO` — firmware version lookup**

`ssap://com.webos.service.update/getCurrentSWInformation` is refused with
`401 insufficient permissions`. Upstream calls it from `refresh()`, so **every refresh — which
includes every preference save — logged a 401 error.** This fork no longer sends that request. It
only populated the `fwVersion` data value, and the same information already arrives as
`platformVersion` from `config/getConfigs`, so nothing is lost.

**2. `WRITE_SETTINGS` — changing picture values**

`setPicture()` *changing* backlight / brightness / contrast / colour returns
`401 insufficient permissions`. Adding `WRITE_SETTINGS` to the `permissions` array does not help —
it is only granted against a signature. Reading still works, so `pictureBacklight` and friends
still populate.

**Kept** — everything else: power, volume, mute, sound output, input/app switching, channels,
screen on/off, screen saver, screenshots, TTS, toast notifications and the remote buttons.

> Whether changing the picture *mode* (`pictureMode`) also trips `WRITE_SETTINGS` has not been
> tested yet.

## Verified on

LG OLED65C2SNC / webOS 11.2.0 (`deviceOSVersion` 4.1.0) — 2026-12-26

Pairing, power on/off, volume, sound output (`external_arc`), input enumeration and picture-value
reads all confirmed.

## Install

**This folder is deliberately not published as an HPM package.** Upstream already ships one, and a
second package under the same name would collide. Manual import only.

1. **Drivers Code** → **New Driver** → **Import** from the hamburger menu → the URLs below →
   **Import** → **Save**

   ```
   https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/lg-webos-tv/drivers/lgtv-with-webos.groovy
   https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/lg-webos-tv/drivers/lgtv-remote.groovy
   ```

   Install both. `lgtv-remote.groovy` is the child driver for remote buttons and is unmodified
   from upstream.

2. **Devices** → **Add Device** → **Virtual** → Type `LGTV with webOS` → **Next**.
   HPM installs driver code only; the device itself has to be created by hand.
3. Set the preferences
   - `IP address` — the TV's address
   - `Enable SSL` — **leave on**. Firmware from January 2023 onward refuses plaintext `ws://:3000`
   - `Simulate TV Remote` — enable if you want the remote buttons (creates a child device)
4. **Save Preferences**, then accept the pairing prompt on the TV screen
5. Done once `Current States` shows `websocket: online` and the attributes populate

### TV-side settings

- Turn on **General → Network → Network IP Control**. With it off, port 3001 is closed and you get
  nothing but `Failed to connect to <IP>:3001`
- Turn on **General → Devices → External Devices → TV On With Mobile → Turn on via Wi-Fi**.
  SSAP can only turn the set off; turning it on is a Wake-on-LAN magic packet
- On OLED panels, turning **General → Screen Protection → Always Ready** off is recommended
- Give the TV a **DHCP reservation**. A changed IP looks exactly like a connection failure

## Relationship to upstream updates

If upstream is installed via HPM, **an HPM Update overwrites this patch and the 403 comes back.**
Pick one:

- **This fork only** — HPM → **Package Manager Settings** → **Unmatch** to drop the package link and
  manage it through the import URLs above. The drivers' `importUrl` now points at this repository, so
  Hubitat's own **Import** button pulls the patched copy
- **Keep upstream** — re-import from the URLs above after every HPM update

The namespace is left as upstream's `dandanache`. Changing it would detach existing devices from
their Type and break child-device creation
(`addChildDevice('dandanache', 'LGTV Remote', …)`).

## Troubleshooting

| Symptom | Cause |
|---|---|
| `403 Pairing rejected: blacklisted certificate detected` | Upstream code is still installed. Re-import from the URLs above |
| `Failed to connect to <IP>:3001` | Wrong IP, Network IP Control off, or the set is in standby. **If the address answers ping but still gives this, another device has taken that IP** |
| No pairing prompt appears | A previous rejection is remembered. Clear the entry under **General → Devices → External Devices → Connected Devices** and retry |
| `401 insufficient permissions` | Expected — see "Trade-off" above |

## Credits

- Original driver by [Dan Danache](https://codeberg.org/dan-danache/hubitat/src/branch/main/lgtv-drivers)
  ([community thread](https://community.hubitat.com/t/release-lgtv-with-webos/148892))
- The certificate workaround was worked out by users hitting the same failure in that thread

## License

[Unlicense](LICENSE.txt) — public domain, same as upstream.
(The repository defaults to Apache 2.0, but this folder follows the upstream license.)

## Changelog

- **2026-12-26** — Forked from upstream v1.8.3. Removed `signatures`/`signed` from the pairing
  manifest; re-pointed `importUrl` at this repository; dropped the `getCurrentSWInformation`
  call from `refresh()`, which logged a 401 on every refresh once `READ_UPDATE_INFO` was lost
