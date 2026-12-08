/**
 *  Tuya Zigbee Curtain Motor
 *
 *  A focused driver for Tuya TS0601 curtain / cover motors of the Zigbee2MQTT
 *  "TS0601_cover_8" family (e.g. Zemismart ZM90E-DT250N/A400, Lilistore cover motor).
 *  Written to replace the generic "ZemiSmart Zigbee Blind" driver for these motors, which
 *  reverts the state to the last known position whenever position reports stop arriving.
 *
 *  Supported manufacturers (model TS0601):
 *    _TZE204_r0jdjrvi, _TZE200_r0jdjrvi, _TZE200_g5xqosu7, _TZE204_g5xqosu7, _TZE200_9vpe3fl1
 *
 *  Tuya DP map (from zigbee-herdsman-converters "TS0601_cover_8"):
 *    DP   type   name                 notes
 *    1    enum   control              0 open / 1 stop / 2 close / 3 continue
 *    2    value  position             0..100, inverted (raw 0 = fully open). Target echo AND/OR
 *                                     current position depending on firmware
 *    3    value  position             0..100, inverted, current position
 *    5    enum   reverse_direction    0 forward / 1 back
 *    7    enum   work_state           0 opening / 1 closing (some firmwares)
 *    12   bool   motor_fault
 *    13   value  battery              % (battery models only)
 *    103  bool   upper_stroke_limit   true = SET, false = RESET
 *    104  bool   middle_stroke_limit  true = SET, false = RESET
 *    105  bool   lower_stroke_limit   true = SET, false = RESET
 *    106  enum   motor_working_mode   0 continuous / 1 intermittently
 *
 *  Tuya EF00 frame: seq(2) | dp(1) | type(1) | len(2) | data(len) [| next dp ...]
 *
 *  What this driver does differently:
 *    - Command delivery check: if the motor does not answer a command within a few seconds,
 *      the command is re-sent (configurable retry count).
 *    - Movement watchdog: when position reports stop, the driver asks the motor for its real
 *      position (Tuya data query) instead of falling back to the last known value.
 *    - DP2 handling: "auto" treats DP2 as the current position, except for the first echo of a
 *      setPosition target. A value equal to the target is also accepted as arrival.
 *    - A report equal to the target within 2 s of a long move is not taken as arrival
 *      (some firmwares answer with the target at once); the move is confirmed later.
 *    - Every DP in a multi-DP frame is processed (the generic driver reads only the first one).
 *    - Preferences that matter for these motors only, kept across Configure.
 *
 *  Based on ideas and protocol knowledge from the "ZemiSmart Zigbee Blind" driver
 *  (Amos Yuen, kkossev, iquix, ShinJjang; Apache License 2.0) and zigbee-herdsman-converters.
 *
 *  Licensed under the Apache License, Version 2.0
 *
 *  Version: 1.1.0
 *    - FIX: switching an existing device to this driver did not run updated(), so the health
 *      check and the debug-log auto-off were never scheduled. Now initialised on the first report
 *    - CHG: a position report with no command of ours (remote/buttons) is the final position.
 *      These motors report a remote move once on arrival, so it is no longer shown as "closing"
 *    - NEW: after remote activity the position is re-read at +20 s and +60 s, because a second
 *      remote press can go unreported
 *    - NEW: periodic position check on the motor's ~3 min check-in (default every 10 min)
 *    - FIX: the motor's periodic Basic-cluster check-in was counted as a ping answer
 *  Version: 1.0.0
 *    - Initial release
 */

import groovy.transform.Field

@Field static final String VERSION = "1.1.0"

@Field static final int CLUSTER_TUYA = 0xEF00
@Field static final int TUYA_SET_DATA   = 0x00
@Field static final int TUYA_QUERY_DATA = 0x03
@Field static final int TUYA_TIME_SYNC  = 0x24

@Field static final int DP_TYPE_BOOL  = 0x01
@Field static final int DP_TYPE_VALUE = 0x02
@Field static final int DP_TYPE_ENUM  = 0x04

@Field static final int DP_CONTROL        = 1
@Field static final int DP_TARGET         = 2
@Field static final int DP_POSITION       = 3
@Field static final int DP_DIRECTION      = 5
@Field static final int DP_WORK_STATE     = 7
@Field static final int DP_FAULT          = 12
@Field static final int DP_BATTERY        = 13
@Field static final int DP_LIMIT_UPPER    = 103
@Field static final int DP_LIMIT_MIDDLE   = 104
@Field static final int DP_LIMIT_LOWER    = 105
@Field static final int DP_WORKING_MODE   = 106

@Field static final int CTRL_OPEN  = 0
@Field static final int CTRL_STOP  = 1
@Field static final int CTRL_CLOSE = 2

@Field static final int CLOSED_MAX = 1     // position <= 1  -> closed
@Field static final int OPEN_MIN   = 99    // position >= 99 -> open

@Field static final int ACK_TIMEOUT_SEC   = 4    // wait for the motor to answer a command
@Field static final int QUERY_WINDOW_MS   = 4000 // DP2 inside a query answer is never a position
@Field static final int QUERY_WAIT_SEC    = 5    // wait for the answer to a watchdog query
@Field static final int OFFLINE_AFTER_HRS = 3    // Tuya motors ask for time sync about hourly
@Field static final List<Integer> FOLLOW_UP_DELAYS_SEC = [20, 60]  // re-reads after remote activity

@Field static final Map<String, Integer> LIMIT_DP = [upper: 103, middle: 104, lower: 105]  // DP_LIMIT_* (literal: Hubitat cannot reference another @Field here)

metadata {
    definition(name: "Tuya Zigbee Curtain Motor", namespace: "kwon2288", author: "kwon2288",
               singleThreaded: true,
               importUrl: "https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/tuya-curtain-motor/drivers/tuya-curtain-motor.groovy") {
        capability "Actuator"
        capability "WindowShade"
        capability "SwitchLevel"
        capability "Switch"
        capability "Refresh"
        capability "Configuration"
        capability "HealthCheck"

        attribute "targetPosition", "number"
        attribute "commandStatus", "enum", ["idle", "sent", "retrying", "noResponse"]
        attribute "healthStatus", "enum", ["unknown", "online", "offline"]
        attribute "motorFault", "enum", ["clear", "fault"]
        attribute "workingMode", "enum", ["continuous", "intermittently"]
        attribute "battery", "number"
        attribute "rtt", "number"
        attribute "lastReport", "string"

        command "stop"
        command "setStrokeLimit", [
            [name: "limit*",  type: "ENUM", constraints: ["upper", "middle", "lower"], description: "Which stroke limit"],
            [name: "action*", type: "ENUM", constraints: ["set", "reset"], description: "Set at the current position, or clear it"]
        ]

        fingerprint profileId: "0104", endpointId: "01", inClusters: "0000,0004,0005,EF00", outClusters: "0019,000A", model: "TS0601", manufacturer: "_TZE204_r0jdjrvi", deviceJoinName: "Tuya Curtain Motor"
        fingerprint profileId: "0104", endpointId: "01", inClusters: "0000,0004,0005,EF00", outClusters: "0019,000A", model: "TS0601", manufacturer: "_TZE200_r0jdjrvi", deviceJoinName: "Tuya Curtain Motor"
        fingerprint profileId: "0104", endpointId: "01", inClusters: "0000,0004,0005,EF00", outClusters: "0019,000A", model: "TS0601", manufacturer: "_TZE200_g5xqosu7", deviceJoinName: "Tuya Curtain Motor"
        fingerprint profileId: "0104", endpointId: "01", inClusters: "0000,0004,0005,EF00", outClusters: "0019,000A", model: "TS0601", manufacturer: "_TZE204_g5xqosu7", deviceJoinName: "Tuya Curtain Motor"
        fingerprint profileId: "0104", endpointId: "01", inClusters: "0000,0004,0005,EF00", outClusters: "0019,000A", model: "TS0601", manufacturer: "_TZE200_9vpe3fl1", deviceJoinName: "Tuya Roller Blind Motor"
    }

    preferences {
        input name: "invertPosition", type: "bool", title: "위치 반전 (이 모터 계열은 켜는 게 기본)",
              description: "모터가 보고하는 0~100 값을 뒤집습니다. 열림/닫힘이 반대로 보이면 바꾸세요.", defaultValue: true
        input name: "reverseDirection", type: "bool", title: "모터 회전 방향 반대",
              description: "열기를 눌렀는데 닫히면 켜세요. (DP 5)", defaultValue: false
        input name: "dp2Mode", type: "enum", title: "DP2 처리 방식",
              options: ["auto": "자동 (권장)", "position": "항상 현재 위치", "target": "항상 목표값 (기존 드라이버 방식)"],
              defaultValue: "auto"
        input name: "moveTimeoutSec", type: "number", title: "위치 보고 대기 시간 (초, 5~120)",
              description: "이 시간 동안 위치 보고가 없으면 모터에 실제 위치를 물어봅니다.", defaultValue: 20
        input name: "retryCount", type: "number", title: "명령 재전송 횟수 (0~3)",
              description: "모터가 명령에 응답하지 않을 때 다시 보내는 횟수", defaultValue: 2
        input name: "pollMinutes", type: "enum", title: "주기적 위치 확인",
              options: ["0": "끔", "5": "5분", "10": "10분 (권장)", "30": "30분"], defaultValue: "10",
              description: "리모컨으로 움직여도 모터가 보고하지 않는 경우를 잡아냅니다."
        input name: "txtEnable", type: "bool", title: "설명 로그 (info)", defaultValue: true
        input name: "logEnable", type: "bool", title: "디버그 로그 (30분 후 자동 꺼짐)", defaultValue: false
    }
}

/* ------------------------------------------------------------------ */
/* Lifecycle                                                          */
/* ------------------------------------------------------------------ */

def installed() {
    log.info "${device.displayName} installed (v${VERSION})"
    initState()
    sendEvent(name: "healthStatus", value: "unknown")
    runIn(2, "configure")
}

def updated() {
    log.info "${device.displayName} preferences updated (v${VERSION})"
    unschedule("logsOff")
    if (logEnable) runIn(1800, "logsOff")
    initState()
    scheduleHealthCheck()
    state.driverVersion = VERSION

    List<String> cmds = []
    int dir = reverseDirection ? 1 : 0
    if (state.lastDirection == null || (state.lastDirection as int) != dir) {
        cmds += tuyaCommand(DP_DIRECTION, DP_TYPE_ENUM, dir)
        state.lastDirection = dir
    }
    sendZigbeeCommands(cmds)
}

// Configure never resets user preferences; it only fills in missing ones.
def configure() {
    log.info "${device.displayName} configure (v${VERSION})"
    if (settings.invertPosition == null) device.updateSetting("invertPosition", [value: "true", type: "bool"])
    if (settings.reverseDirection == null) device.updateSetting("reverseDirection", [value: "false", type: "bool"])
    if (settings.dp2Mode == null) device.updateSetting("dp2Mode", [value: "auto", type: "enum"])
    if (settings.moveTimeoutSec == null) device.updateSetting("moveTimeoutSec", [value: 20, type: "number"])
    if (settings.retryCount == null) device.updateSetting("retryCount", [value: 2, type: "number"])
    if (settings.pollMinutes == null) device.updateSetting("pollMinutes", [value: "10", type: "enum"])
    if (settings.txtEnable == null) device.updateSetting("txtEnable", [value: "true", type: "bool"])

    initState()
    scheduleHealthCheck()
    state.lastDirection = reverseDirection ? 1 : 0

    List<String> cmds = []
    // Tuya "magic" read: many TS0601 devices only start reporting after this
    cmds += zigbee.readAttribute(0x0000, [0x0004, 0x0000, 0x0001, 0x0005, 0x0007, 0xFFFE], [:], 200)
    cmds += tuyaCommand(DP_DIRECTION, DP_TYPE_ENUM, state.lastDirection as int)
    cmds += zigbee.command(CLUSTER_TUYA, TUYA_QUERY_DATA, [:], 200)
    sendZigbeeCommands(cmds)
}

def logsOff() {
    log.warn "${device.displayName} debug logging disabled"
    device.updateSetting("logEnable", [value: "false", type: "bool"])
}

// Changing a device's Type does not call installed()/updated(); catch up on the first report
private void ensureInitialized() {
    if (state.driverVersion == VERSION) return
    state.driverVersion = VERSION
    log.info "${device.displayName} driver v${VERSION} initialised"
    initState()
    scheduleHealthCheck()
    if (logEnable) runIn(1800, "logsOff")
}

private void initState() {
    if (state.cmdActive == null) state.cmdActive = false
    if (state.ackPending == null) state.ackPending = false
    state.remove("lastCommand")
}

/* ------------------------------------------------------------------ */
/* Commands                                                           */
/* ------------------------------------------------------------------ */

def open() {
    logInfo "open"
    startMove(100, CTRL_OPEN, true)
}

def close() {
    logInfo "close"
    startMove(0, CTRL_CLOSE, true)
}

def on() { open() }

def off() { close() }

def setLevel(level, duration = null) { setPosition(level) }

def setPosition(position) {
    if (position == null) return
    int target = Math.max(0, Math.min(100, (position as BigDecimal).setScale(0, java.math.RoundingMode.HALF_UP).intValue()))
    logInfo "setPosition ${target}"
    // Full travel uses the control DP: it is what the motor's own buttons send and it ignores a stale position
    if (target >= OPEN_MIN) { startMove(100, CTRL_OPEN, true); return }
    if (target <= CLOSED_MAX) { startMove(0, CTRL_CLOSE, true); return }
    startMove(target, null, false)
}

def startPositionChange(direction) {
    if (direction == "open") open()
    else if (direction == "close") close()
    else log.warn "${device.displayName} startPositionChange: unknown direction '${direction}'"
}

def stopPositionChange() { stop() }

def stop() {
    logInfo "stop"
    state.cmdActive = false
    unschedule("watchdogFired")
    unschedule("watchdogFinal")
    sendWithAck(DP_CONTROL, DP_TYPE_ENUM, CTRL_STOP)
    // The motor reports where it stopped; ask in case it does not
    runIn(2, "refresh")
}

def refresh() {
    logDebug "refresh: Tuya data query"
    state.queryUntil = now() + QUERY_WINDOW_MS
    sendZigbeeCommands(zigbee.command(CLUSTER_TUYA, TUYA_QUERY_DATA, [:], 200))
}

def ping() {
    state.pingSentAt = now()
    logDebug "ping"
    sendZigbeeCommands(zigbee.readAttribute(0x0000, 0x0001, [:], 0))
    runIn(10, "pingTimeout")
}

def pingTimeout() {
    if (state.pingSentAt == null) return
    state.remove("pingSentAt")
    log.warn "${device.displayName} ping: no answer within 10 s"
    sendEvent(name: "rtt", value: -1, unit: "ms", descriptionText: "ping timeout")
}

def setStrokeLimit(limit, action) {
    Integer dp = LIMIT_DP[limit as String]
    if (dp == null || !(action in ["set", "reset"])) {
        log.warn "${device.displayName} setStrokeLimit: invalid arguments ${limit}/${action}"
        return
    }
    logInfo "stroke limit ${limit} -> ${action}"
    sendZigbeeCommands(tuyaCommand(dp, DP_TYPE_BOOL, action == "set" ? 1 : 0))
}

/* ------------------------------------------------------------------ */
/* Movement state machine                                             */
/* ------------------------------------------------------------------ */

// ctrl != null -> send DP1 (open/close); ctrl == null -> send DP2 (setPosition)
private void startMove(int target, Integer ctrl, boolean viaControl) {
    int current = currentPosition()
    state.cmdActive = true
    state.cmdTarget = target
    // DP1 commands are not echoed on DP2, so there is no target echo to skip
    state.cmdEchoSeen = viaControl
    state.watchdogQueried = false
    state.cmdStartedAt = now()
    state.cmdStartPos = current

    sendEvent(name: "targetPosition", value: target, unit: "%")
    String shade = (target > current) ? "opening" : (target < current ? "closing" : (target >= OPEN_MIN ? "opening" : "closing"))
    sendEvent(name: "windowShade", value: shade)

    if (viaControl) {
        sendWithAck(DP_CONTROL, DP_TYPE_ENUM, ctrl as int)
    } else {
        sendWithAck(DP_TARGET, DP_TYPE_VALUE, toRaw(target))
    }
    restartWatchdog()
}

private void restartWatchdog() {
    int t = Math.max(5, Math.min(120, ((moveTimeoutSec ?: 20) as BigDecimal).intValue()))
    runIn(t, "watchdogFired", [overwrite: true])
}

// No position report for moveTimeoutSec: ask the motor where it is
def watchdogFired() {
    if (!state.cmdActive) return
    if (!state.watchdogQueried) {
        state.watchdogQueried = true
        logDebug "watchdog: no position report, querying motor"
        refresh()
        runIn(QUERY_WAIT_SEC, "watchdogFinal", [overwrite: true])
    } else {
        watchdogFinal()
    }
}

// Still nothing after the query: settle on the last known position, and say so
def watchdogFinal() {
    if (!state.cmdActive) return
    int pos = currentPosition()
    log.warn "${device.displayName} no position report from the motor; keeping last known position ${pos}%"
    finishMove(pos)
}

private void finishMove(int pos) {
    boolean wasActive = state.cmdActive
    state.cmdActive = false
    state.remove("moving")
    state.watchdogQueried = false
    unschedule("watchdogFired")
    unschedule("watchdogFinal")
    String shade = shadeFor(pos)
    if (device.currentValue("windowShade") != shade) {
        sendEvent(name: "windowShade", value: shade, descriptionText: "${device.displayName} is ${shade}")
        logInfo "is ${shade}${shade == 'partially open' ? " (${pos}%)" : ''}"
    }
    if (wasActive && state.cmdStartedAt) {
        logDebug "movement took ${((now() - (state.cmdStartedAt as long)) / 1000.0)} s"
    }
}

// A current-position report from the motor
private void handlePosition(int pos, String source) {
    int last = currentPosition()
    state.watchdogQueried = false
    state.lastPosAt = now()
    sendEvent(name: "lastReport", value: "${source} ${pos}% @ ${new Date().format('HH:mm:ss', location.timeZone)}")

    if (state.cmdActive) {
        int target = (state.cmdTarget ?: 0) as int
        if (Math.abs(pos - target) <= 1 && isTooEarlyForArrival(target)) {
            // Some firmwares answer a command with the target value right away. A curtain cannot
            // travel that far in under 2 s, so wait for a later report or the watchdog query.
            logDebug "${source} = target ${pos} right after the command; waiting to confirm"
            restartWatchdog()
            return
        }
        emitPosition(pos)
        if (Math.abs(pos - target) <= 1) {
            finishMove(pos)
        } else {
            String shade = pos < target ? "opening" : "closing"
            if (device.currentValue("windowShade") != shade) sendEvent(name: "windowShade", value: shade)
            restartWatchdog()
        }
        return
    }

    // No command of ours in progress: a query answer, or movement from the remote/buttons.
    // These motors report a remote move once, on arrival (or not at all), so the report is
    // taken as the final position.
    emitPosition(pos)
    finishMove(pos)
    if (!inQueryWindow() && pos != last) {
        logInfo "moved by remote/buttons to ${pos}%"
        // The remote may be pressed again without any report (seen: remote open after a
        // remote close sent nothing). Check back a couple of times.
        startFollowUps()
    }
}

/* ------------------------------------------------------------------ */
/* Catching remote moves the motor does not report                    */
/* ------------------------------------------------------------------ */

private void startFollowUps() {
    state.followUpsLeft = FOLLOW_UP_DELAYS_SEC.size()
    runIn(FOLLOW_UP_DELAYS_SEC[0], "followUpQuery", [overwrite: true])
}

def followUpQuery() {
    int left = ((state.followUpsLeft ?: 0) as int) - 1
    state.followUpsLeft = Math.max(0, left)
    if (state.cmdActive) return   // a command in progress has its own watchdog
    logDebug "follow-up position query after remote activity"
    refresh()
    if (left > 0) {
        int idx = FOLLOW_UP_DELAYS_SEC.size() - left
        runIn(FOLLOW_UP_DELAYS_SEC[idx] - FOLLOW_UP_DELAYS_SEC[idx - 1], "followUpQuery", [overwrite: true])
    }
}

// Called on the motor's periodic check-in: re-read the position if it is older than the poll interval
private void maybePoll() {
    int mins = ((pollMinutes ?: "10") as String).toInteger()
    if (mins <= 0 || state.cmdActive) return
    long last = (state.lastPosAt ?: 0L) as long
    if (now() - last >= mins * 60000L) {
        logDebug "periodic position check (${mins} min)"
        state.lastPosAt = now()   // do not re-query on every check-in if the motor stays silent
        refresh()
    }
}

/* ------------------------------------------------------------------ */
/* Command delivery check                                             */
/* ------------------------------------------------------------------ */

private void sendWithAck(int dp, int type, int value) {
    state.ackPending = true
    state.ackTries = 1
    state.ackDp = dp
    state.ackType = type
    state.ackValue = value
    sendEvent(name: "commandStatus", value: "sent")
    sendZigbeeCommands(tuyaCommand(dp, type, value))
    runIn(ACK_TIMEOUT_SEC, "ackCheck", [overwrite: true])
}

def ackCheck() {
    if (!state.ackPending) return
    int tries = (state.ackTries ?: 1) as int
    int maxRetries = Math.max(0, Math.min(3, ((retryCount != null ? retryCount : 2) as BigDecimal).intValue()))
    if (tries <= maxRetries) {
        state.ackTries = tries + 1
        log.warn "${device.displayName} no answer from the motor, re-sending (${tries}/${maxRetries})"
        sendEvent(name: "commandStatus", value: "retrying")
        sendZigbeeCommands(tuyaCommand(state.ackDp as int, state.ackType as int, state.ackValue as int))
        runIn(ACK_TIMEOUT_SEC, "ackCheck", [overwrite: true])
    } else {
        state.ackPending = false
        log.warn "${device.displayName} the motor did not answer the command after ${maxRetries} retries"
        sendEvent(name: "commandStatus", value: "noResponse")
        // Let the watchdog query settle the real state
        if (state.cmdActive) {
            state.watchdogQueried = false
            watchdogFired()
        }
    }
}

private void ackReceived() {
    if (!state.ackPending) return
    state.ackPending = false
    unschedule("ackCheck")
    sendEvent(name: "commandStatus", value: "idle")
}

/* ------------------------------------------------------------------ */
/* Parsing                                                            */
/* ------------------------------------------------------------------ */

def parse(String description) {
    logDebug "parse: ${description}"
    markOnline()
    ensureInitialized()

    Map descMap
    try {
        descMap = zigbee.parseDescriptionAsMap(description)
    } catch (e) {
        log.warn "${device.displayName} failed to parse: ${description} (${e})"
        return null
    }
    if (descMap == null) return null

    if (descMap.clusterInt == CLUSTER_TUYA) {
        parseTuyaCommand(descMap)
    } else if (descMap.clusterInt == 0x0000) {
        // "01" = read response (our ping); "0A" = the motor's periodic check-in report
        if (descMap.attrInt == 0x0001 && descMap.command == "0A") {
            logDebug "check-in"
            maybePoll()
        } else if (descMap.attrInt == 0x0001 && state.pingSentAt != null) {
            long rtt = now() - (state.pingSentAt as long)
            state.remove("pingSentAt")
            unschedule("pingTimeout")
            sendEvent(name: "rtt", value: rtt, unit: "ms", descriptionText: "round-trip ${rtt} ms")
            logInfo "ping ${rtt} ms"
        } else {
            logDebug "Basic cluster: attr ${descMap.attrId} = ${descMap.value}"
        }
    } else {
        logDebug "unhandled message: ${descMap}"
    }
    return null
}

private void parseTuyaCommand(Map descMap) {
    switch (descMap.command) {
        case "01":  // data response
        case "02":  // data report
        case "05":  // record report
        case "06":  // proactive report
            parseTuyaData(descMap.data)
            break
        case "24":  // device requests time sync
            syncTime()
            break
        case "0B":  // default response
        case "10":
        case "11":  // MCU version
            logDebug "ignored Tuya command ${descMap.command}: ${descMap.data}"
            break
        default:
            logDebug "unhandled Tuya command ${descMap.command}: ${descMap.data}"
    }
}

private void parseTuyaData(List<String> data) {
    if (!data || data.size() < 6) {
        logDebug "Tuya frame too short: ${data}"
        return
    }
    List<Map> dps = []
    int i = 2  // skip 2-byte sequence number
    while (i + 4 <= data.size()) {
        int dp   = hexToInt(data[i])
        int type = hexToInt(data[i + 1])
        int len  = (hexToInt(data[i + 2]) << 8) | hexToInt(data[i + 3])
        if (i + 4 + len > data.size()) {
            log.warn "${device.displayName} truncated Tuya frame: ${data}"
            break
        }
        long value = 0L
        data.subList(i + 4, i + 4 + len).each { value = (value << 8) | hexToInt(it) }
        dps << [dp: dp, type: type, value: value]
        i += 4 + len
    }
    // If a frame carries DP3 (current position), DP2 in the same frame is only the target
    boolean hasCurrent = dps.any { it.dp == DP_POSITION }
    dps.each { processDp(it.dp as int, it.type as int, it.value as long, hasCurrent) }
}

private void processDp(int dp, int type, long v, boolean frameHasCurrent) {
    logDebug "DP ${dp} (type ${type}) = ${v}"
    switch (dp) {
        case DP_CONTROL:
            ackReceived()
            if (v == CTRL_OPEN) logDebug "motor acknowledged: open"
            else if (v == CTRL_CLOSE) logDebug "motor acknowledged: close"
            else if (v == CTRL_STOP) logDebug "motor acknowledged: stop"
            else logDebug "motor control state ${v}"
            if (state.cmdActive) restartWatchdog()
            break

        case DP_TARGET:
            ackReceived()
            if (v < 0 || v > 100) { log.warn "${device.displayName} DP2 out of range: ${v}"; break }
            handleDp2(fromRaw((int) v), frameHasCurrent)
            break

        case DP_POSITION:
            ackReceived()
            if (v < 0 || v > 100) { log.warn "${device.displayName} DP3 out of range: ${v}"; break }
            handlePosition(fromRaw((int) v), "DP3")
            break

        case DP_DIRECTION:
            logDebug "motor direction: ${v == 0 ? 'forward' : 'back'}"
            state.lastDirection = (int) v
            break

        case DP_WORK_STATE:
            logDebug "work state: ${v == 0 ? 'opening' : 'closing'}"
            if (state.cmdActive) restartWatchdog()
            break

        case DP_FAULT:
            String f = v ? "fault" : "clear"
            if (device.currentValue("motorFault") != f) {
                sendEvent(name: "motorFault", value: f)
                if (v) log.warn "${device.displayName} motor fault reported (stroke limits may be missing)"
            }
            break

        case DP_BATTERY:
            sendEvent(name: "battery", value: (int) v, unit: "%")
            break

        case DP_LIMIT_UPPER:
        case DP_LIMIT_MIDDLE:
        case DP_LIMIT_LOWER:
            String which = LIMIT_DP.find { it.value == dp }?.key
            logInfo "stroke limit ${which}: ${v ? 'set' : 'reset'}"
            break

        case DP_WORKING_MODE:
            sendEvent(name: "workingMode", value: v == 1 ? "intermittently" : "continuous")
            break

        default:
            logDebug "unknown DP ${dp} (type ${type}) = ${v}"
    }
}

private void handleDp2(int pos, boolean frameHasCurrent) {
    String mode = (dp2Mode ?: "auto") as String
    if (mode == "target" || frameHasCurrent || inQueryWindow()) {
        logDebug "DP2 as target: ${pos}"
        sendEvent(name: "targetPosition", value: pos, unit: "%")
        return
    }
    if (mode == "auto" && state.cmdActive && !state.cmdEchoSeen && Math.abs(pos - ((state.cmdTarget ?: 0) as int)) <= 1) {
        // First DP2 after setPosition is the echo of the target we sent
        state.cmdEchoSeen = true
        logDebug "DP2 target echo: ${pos}"
        if (state.cmdActive) restartWatchdog()
        return
    }
    if (mode == "auto" && !state.dp2Learned && state.cmdActive && Math.abs(pos - ((state.cmdTarget ?: 0) as int)) > 1) {
        state.dp2Learned = true
        logInfo "this motor reports movement on DP2 (learned)"
    }
    handlePosition(pos, "DP2")
}

/* ------------------------------------------------------------------ */
/* Health                                                             */
/* ------------------------------------------------------------------ */

private void markOnline() {
    state.lastRx = now()
    if (device.currentValue("healthStatus") != "online") {
        sendEvent(name: "healthStatus", value: "online")
        logInfo "is online"
    }
}

private void scheduleHealthCheck() {
    unschedule("healthCheck")
    runEvery1Hour("healthCheck")
}

def healthCheck() {
    if (state.lastRx == null) return
    long silentMs = now() - (state.lastRx as long)
    if (silentMs > OFFLINE_AFTER_HRS * 3600000L && device.currentValue("healthStatus") != "offline") {
        sendEvent(name: "healthStatus", value: "offline")
        log.warn "${device.displayName} nothing heard for ${(silentMs / 3600000L) as int} h, marked offline"
    }
}

/* ------------------------------------------------------------------ */
/* Helpers                                                            */
/* ------------------------------------------------------------------ */

private void emitPosition(int pos) {
    sendEvent(name: "position", value: pos, unit: "%")
    sendEvent(name: "level", value: pos, unit: "%")
    sendEvent(name: "switch", value: pos <= CLOSED_MAX ? "off" : "on")
}

private int currentPosition() {
    def p = device.currentValue("position")
    return (p != null) ? (p as BigDecimal).intValue() : 50
}

private String shadeFor(int pos) {
    if (pos <= CLOSED_MAX) return "closed"
    if (pos >= OPEN_MIN) return "open"
    return "partially open"
}

private boolean isTooEarlyForArrival(int target) {
    if (inQueryWindow() || state.cmdStartedAt == null || state.cmdStartPos == null) return false
    boolean early = (now() - (state.cmdStartedAt as long)) < 2000L
    boolean farAway = Math.abs(((state.cmdStartPos as int) - target)) > 10
    return early && farAway
}

private boolean inQueryWindow() {
    return state.queryUntil != null && now() < (state.queryUntil as long)
}

private int toRaw(int pos) { return invertPosition ? 100 - pos : pos }

private int fromRaw(int raw) { return invertPosition ? 100 - raw : raw }

private List<String> tuyaCommand(int dp, int type, int value) {
    String data = (type == DP_TYPE_VALUE) ? toHex32(value) : zigbee.convertToHexString(value & 0xFF, 2)
    int len = (int) (data.length() / 2)
    String payload = nextSeq() + zigbee.convertToHexString(dp, 2) + zigbee.convertToHexString(type, 2) +
                     zigbee.convertToHexString(len, 4) + data
    logDebug "Tuya set DP ${dp} = ${value} (payload ${payload})"
    return zigbee.command(CLUSTER_TUYA, TUYA_SET_DATA, [:], 200, payload)
}

private void syncTime() {
    long nowMs = now()
    int offsetMs = location.timeZone.getOffset(nowMs)
    int utcSec = (int) nowMs.intdiv(1000L)
    int localSec = (int) (nowMs + offsetMs).intdiv(1000L)
    String payload = "0008" + toHex32(utcSec) + toHex32(localSec)
    logDebug "time sync requested, replying ${payload}"
    sendZigbeeCommands(zigbee.command(CLUSTER_TUYA, TUYA_TIME_SYNC, [:], 0, payload))
}

private String nextSeq() {
    int seq = (((state.seq ?: 0) as int) + 1) & 0xFFFF
    state.seq = seq
    return zigbee.convertToHexString(seq, 4)
}

private void sendZigbeeCommands(List<String> cmds) {
    if (!cmds) return
    sendHubCommand(new hubitat.device.HubMultiAction(cmds, hubitat.device.Protocol.ZIGBEE))
}

private static int hexToInt(String h) {
    return Integer.parseInt(h, 16)
}

private static String toHex32(int v) {
    return String.format("%08X", ((long) v) & 0xFFFFFFFFL)
}

private void logDebug(String msg) {
    if (logEnable) log.debug "${device.displayName} ${msg}"
}

private void logInfo(String msg) {
    if (txtEnable != false) log.info "${device.displayName} ${msg}"
}
