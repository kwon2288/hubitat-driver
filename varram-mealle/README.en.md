# VARRAM Mealle Feeder — Hubitat Driver

An unofficial Hubitat Elevation driver for the **VARRAM Mealle** smart pet feeder (sold in Korea).

[한국어](README.md)

The Mealle has no public API and supports neither Matter, SmartThings, HomeKit, nor IFTTT. This driver talks to the vendor cloud API, reverse engineered from the official app's traffic.

## Features

- Manual feeding (`급여(portions)`) with three safety guards: per-call cap, minimum interval, daily total limit. **The unit is portions, not grams** (see the note below)
- Per-slot schedule ON/OFF
- Today's dispensed amount, intake, and bowl remainder
- Feed failure detection (empty hopper) with failure count
- Food shortage, power source, and firmware version exposed

## Requirements

- Hubitat Elevation (platform 2.3.x or later)
- A Mealle registered to a VARRAM account
- Internet access — the device is cloud-only, local control is not possible

## Installation

If the account was created with Kakao login, a **Kakao ID alone** is enough; no token capture is needed. The driver logs in by itself and auto-discovers User / Device / Pet IDs.

1. Install the driver — [Hubitat Package Manager](https://hubitatpackagemanager.hubitatcommunity.com/) (HPM) → **Install** → **Search by Keywords**, search for `VARRAM` → select **VARRAM Mealle Feeder** → **Next**. Later updates come through HPM's **Update**. If you already installed it by hand, link it with HPM → **Package Manager Settings** → **Match Up**.
   Without HPM, **Drivers Code** → **New Driver** → paste [`drivers/varram-mealle-feeder.groovy`](drivers/varram-mealle-feeder.groovy) → **Save**
2. **Devices** → **Add Device** → **Virtual** → type `VARRAM Mealle Feeder`
3. Enter `Kakao ID`, then **Save Preferences**
4. Success looks like `자동 검색: user=OK device=… pet=…` in the log

- Login: `POST auth.varram-robot.com/v2/auth/kakao {"kakao_id":"<numeric>"}` → `data.auth_data.access_token / refresh_token`. The server takes the numeric ID without any Kakao OAuth proof, so **treat the Kakao ID like a password**.
- Discovery: JWT `userid`, `GET /res/user/info`, `GET /get/connected_pet`, `GET /res/dev/info`
- Fallback: if a token refresh fails with an HTTP error, the driver re-logs in with the Kakao ID (verified with HTTP 403). A rejection returned as HTTP 200 + `{"type":"fail"}` is not handled yet.
- Per-slot time/gram/ON-OFF are fetched from the server automatically.
- A fresh login may invalidate the official app's refresh token (unverified).
- **Never commit the Kakao ID, tokens or passwords.**

### Finding your Kakao ID

The Kakao ID is the numeric value (your Kakao member number) the app sends to the server at Kakao login. It is not shown anywhere in the app, so you read it from the login request. You only need to do this once.

1. Set up mitmproxy as in [Preparing mitmproxy](#preparing-mitmproxy) (proxy setting, install and trust the `mitm.it` certificate).
2. **Log out** of the VARRAM app. No login request is sent while you are still signed in.
3. Fully close and reopen the app, then **log in with Kakao**.
4. In mitmweb, find the `POST` to `auth.varram-robot.com/v2/auth/kakao` (type `kakao` in the filter box).
5. Copy the `kakao_id` value from the **Request** body:

```
{"kakao_id":"1234567890"}
```

6. Paste only the number into the driver's `Kakao ID` preference.

Note: logging out and in issues a new app session. The response also contains tokens, so never commit the capture file (`*.flows`).

### Accounts created with an email

For non-Kakao accounts, enter the **email and password** instead of the Kakao ID. The same driver (`VARRAM Mealle Feeder`) handles it, and it is used only when the Kakao ID is empty.

- Settings: `Email` and `Password` (both required); leave the rest empty.
- Login: `POST auth.varram-robot.com/v2/login`, form fields `email` plus `password`. Tokens, ID discovery and the fallback (re-login when a refresh fails) work as with Kakao.
- The response is assumed to match the Kakao one. Check the first run's log line `이메일 로그인 응답 키: …`; if no token is found, adjust the parser using the key names shown.
- The password is stored in plain text in Hubitat settings and backups. Use a VARRAM-only password.
- A capture of an in-app login contains the password in clear text. Never put it in docs, the repo or the wiki.

## Preparing mitmproxy

The Kakao ID is not shown in the app, so you read it from the login request.

1. Run mitmproxy — `mitmweb --listen-port 8080 --set block_global=false`
2. Set a manual proxy on your phone's Wi-Fi settings
3. Visit `mitm.it` in Safari and install the certificate
4. Enable the toggle under **Settings → General → About → Certificate Trust Settings** — skipping this leaves the app throwing certificate errors
5. Force-quit and relaunch the app

The app has no SSL pinning, so no bypass is needed.

## Schedule

The schedule is fetched from the server automatically; there is nothing to enter. The server stores the full schedule including per-slot time, gram and ON/OFF (`request_schedule_data`). The driver reads it on start and at the configured interval (default 6 hours) and shows it in `스케줄요약`. Run `스케줄조회` to pick up changes made in the official app immediately.

- Per-slot ON/OFF: `슬롯켜기(slot)` / `슬롯끄기(slot)` / `전체켜기` / `전체끄기` — changes are sent to the feeder and saved to the server right away.
- Changing times or grams: pass the new schedule to `스케줄가져오기`, then run `스케줄전송`. `스케줄가져오기` alone only changes the schedule **held by the driver**, which reverts to the server's copy at the next sync. Verify in the app's schedule screen afterwards (sending time/gram changes is not yet well tested).
- `서버스케줄확인`: read-only command that just logs the server's copy.

`스케줄가져오기` accepts a JSON array or the compact format (`time,grams,onoff[,name]`, semicolon-separated):

```
00:06,6,1;03:00,6,1;06:00,6,1;09:00,6,1;12:00,6,1;15:00,6,1;18:00,6,1;21:00,6,0
```

## Multiple feeders

Auto-discovery only picks the first feeder linked to the account. With two or more, create one Hubitat virtual device per feeder with this driver, enter the login details, and set each device's `Device ID` and `Pet ID` explicitly.

1. Run `기기목록` on any device; the account's `device_id` / `pet_id` / model list is written to the log (tokens, serials etc. are not printed).
2. Put the matching values into each device's `Device ID` and `Pet ID` preferences and **Save Preferences**.

Each device logs in separately with the same account; whether a fresh login invalidates another device's token is unverified.

## Manual feeding unit (important)

The value of `급여(portions)` is a **number of portions, not grams**. `급여(1)` equals the official app's "feed once" and dispenses one scheduled meal (close to the configured dose — about 7 g measured for an 8 g setting). Passing a gram value such as `급여(8)` dispenses eight portions (about 58 g). Guards: `maxFeedPortions` (per call, default 2), `dailyCapPortions` (manual total per day, default 4) and `minInterval` (seconds). If you have rules that used `급여(gram)` on v6.x or earlier, change them to portions.

## Connection modes

The vendor server appears to allow only one WebSocket session per device. If the driver holds the socket open, **the official app shows the feeder as offline.**

| Mode | Behaviour |
|---|---|
| `ondemand` (default) | Connects only when a command is queued, closes 15 s later. Coexists with the app |
| `persistent` | Stays connected for real-time push, but disconnects the app |

In on-demand mode, state is refreshed through the HTTP history endpoint every 15 minutes instead. Real-time `eat` / `feed_start` events are unavailable and intake data lags by up to 15 minutes.

## Attributes

| Name | Description |
|---|---|
| `오늘배급량실측` / `오늘섭취량실측` | Dispensed / consumed, by load-cell measurement |
| `오늘배급량앱` / `오늘섭취량앱` | Same figures converted to match the official app's display |
| `급여성공횟수` / `급여실패횟수` / `마지막실패시각` | Successful and failed feeds, last failure timestamp |
| `마지막식기비움시각` | Last time the user emptied the bowl (`none_bowl` record) |
| `잔여사료` | Food remaining in the bowl |
| `마지막섭취시각` | Last time the pet ate |
| `사료부족` | Hopper low |
| `급여상태` | `waiting` / `feed_start` / `feed_finish` / `eat` |
| `스케줄요약` / `스케줄활성합계` / `스케줄슬롯수` | Schedule overview |
| `연결상태` | `online` / `connecting` / `idle` / `offline` |
| `전원` / `펌웨어` | Power type, firmware versions |

### Why measured and app-displayed values differ

The `gram` field is the load cell's actual dispensed weight (a calibrated value, e.g. 5.2 g), while the official app displays figures scaled to the configured portion size (e.g. 6 g):

```
app intake = floor(measured intake × configured portion ÷ measured dispense)
```

Both are exposed. Use `오늘섭취량실측` for true weight, or `오늘섭취량앱` when cross-checking against the app.

## Commands

`급여(portions)` `이력조회` `이력출력` `스케줄조회` `스케줄가져오기` `스케줄내보내기` `서버스케줄확인` `기기목록` `스케줄전송` `슬롯켜기(slot)` `슬롯끄기(slot)` `전체켜기` `전체끄기` `기기정보출력` `세션종료` `재연결`

Slot numbers are 1-based, ordered by time.

## Automation tip

A Rule Machine notification on `feedFailCount > 0` tells you immediately when a scheduled feed failed because the hopper ran dry. The feeder fails silently otherwise, which makes this the single most useful rule to set up.

## History status values

| status | Meaning | Driver handling |
|---|---|---|
| `feed_finish` | Right after dispensing | Counted as given |
| `waiting` | After eating (last record's `left` is the remainder) | Used for intake |
| `empty_feed` | Feeding failed (low food / small dispense) | Counted as failure, updates `마지막실패시각` |
| `none_bowl` | User emptied the bowl (`gram=0`) | Not a failure; time stored in `마지막식기비움시각` |

## Known limitations

- Failure reasons (empty hopper vs. partial dispense) cannot be distinguished; the API version in use reports both identically.
- Cloud-dependent — if the vendor service goes down, so does the integration.
- If the refresh token chain breaks (app logout, password change), you must capture credentials again.
- App updates may change the API and break this driver.

## Changelog

| Version | Changes |
|---|---|
| v7.1 | **Commands and attributes renamed to Korean** (e.g. `급여` = feed, `스케줄조회` = getSchedule, `마지막급여시각` = lastFeedTime, `연결상태` = connection). Logs and comments are Korean too. **Rules/dashboards that use the English names must be re-linked to the new names.** |
| v7.0 | **Manual `급여` now takes portions instead of grams.** The `gram` field of the feeding request is the number of "feed once" portions, not grams, so sending 8 dispensed about 58 g instead of 8 g. `급여(1)` = the app's "feed once" (one scheduled meal). Preferences `maxFeedGram`/`dailyCap` (g) are replaced by `maxFeedPortions` (default 2) / `dailyCapPortions` (default 4); attributes `lastFeedGram`/`dailyFeedGram` by `마지막급여횟수`/`오늘수동급여횟수` |
| v6.2 | The schedule sync interval is now a preference (off / 1 / 6 / 12 / 24 h, default 6 h); the former 30-minute interval was excessive |
| v6.1 | Added `기기목록` — logs the account's `device_id` / `pet_id` list. Documented setup for multiple feeders |
| v6.0 | Schedule is now read from the server automatically (`request_schedule_data`, on start and every 30 minutes); the `seedSchedule` preference is removed. Added `서버스케줄확인`. `마지막급여시각` is now updated from the feeding history and timestamp attributes without a value show `-`. Phone-number login removed (email only). Driver renamed to `VARRAM Mealle Feeder`; the legacy token-capture driver is retired |
| v5.3 | Added email + password login. Added `스케줄전송` (sends the driver's schedule to the feeder). Fixed `seedSchedule` changes not being reloaded |
| v5.2 | Auto-discovery of User ID / Device ID / Pet ID after login. `none_bowl` (bowl emptied) is no longer counted as a failure and is recorded in `마지막식기비움시각` |
| v5.1 | Added Kakao ID login and automatic re-login when the refresh token renewal fails |
| v5 and earlier | Token-capture setup. Manual feeding (three safety guards), schedule slot ON/OFF, given/intake/remaining grams, failure counting, on-demand connection mode (coexists with the app) |

## Disclaimer

This project is not affiliated with VARRAM. An automatic feeder directly controls a pet's meals — review the guard settings and test with small portions before wiring it into any automation.

## License

Apache License 2.0
