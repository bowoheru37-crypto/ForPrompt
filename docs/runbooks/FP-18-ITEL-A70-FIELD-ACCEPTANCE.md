# FP-18 — itel A70 physical-device acceptance runbook

Status: BLOCKED_EXTERNAL until the owner/operator supplies a real device capture.
Target: itel A70 class, Unisoc T603, 3/4 GB RAM, 720p, Android Go.
Build under test: record exact integration source SHA, workflow run IDs, APK artifact ID and SHA-256 before installation. Do not use a debug build as production evidence.

## Preconditions
- Record physical device identity, Android version, RAM tier, free storage and battery level.
- Install the exact APK built from the recorded source SHA; record package/version and APK SHA-256.
- Use a clean app-data state for cold-start measurements, then a separate warm-start sequence.
- Capture Android bugreport/logcat and Perfetto/Android Studio profiler exports where available. Do not include credentials or personal data.

## Procedure
1. Perform 10 cold launches and 30 warm launches. Record startup time and failures for every iteration.
2. Run a fixed 30-minute workflow: Studio navigation, editing, local runtime, project save/reopen, Skills/Brain navigation, preview and repeated list scrolling. Record foreground PSS every 30 seconds, Java/native heap, GC count/pause, CPU, frame timing and jank.
3. Run a 30-minute mixed workload with audio/preview disabled and enabled in separate passes. Record battery delta and Android thermal status at start, every five minutes and end.
4. Exercise low-storage handling, airplane/offline mode, reconnect, process kill/relaunch, background/foreground, rotation, keyboard resize and accessibility traversal.
5. Capture logcat for fatal exceptions, ANR traces, OOM, StrictMode/main-thread disk/network violations and repeated retry loops.

## Proposed acceptance thresholds (owner may tighten; do not silently relax)
- 0 app-caused crash, ANR, OOM, uncaught exception or unrecovered data loss.
- Cold-start P95 <= 5.0 s; warm-start P95 <= 2.5 s over the stated sample counts.
- Foreground PSS steady-state <= 350 MiB and peak <= 500 MiB during the defined non-media workflow; report media-enabled peaks separately.
- Janky frames <= 5% in each measured journey; no app-caused frozen frame >= 700 ms.
- No Android thermal status at SEVERE or worse attributable to the app; no sustained CPU spin after leaving a workload.
- Battery drain <= 8 percentage points during the 30-minute defined mixed workflow, with brightness, radio and battery health recorded.
- Low-storage and offline failures are actionable, bounded, recoverable and do not corrupt local data.
- Primary actions are reachable with TalkBack and large font; no clipped critical controls at 720p.

## Required evidence
One archive containing device metadata, exact APK SHA-256, exact source SHA, run IDs, per-iteration CSV, PSS/GC/frame/thermal/battery captures, logcat/ANR traces, low-storage/offline/process-death/rotation/accessibility screenshots or recordings, and operator statement. Redact tokens, emails and user content.

## Result recording
Record PASS/FAIL per procedure and metric, actual values, timestamps, device/build identity, and evidence hashes in Issue #1. A hosted emulator run is not physical-device evidence. Until complete evidence is attached and reviewed, keep FP-18 BLOCKED_EXTERNAL.
