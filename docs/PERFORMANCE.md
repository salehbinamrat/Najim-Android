# Performance acceptance — Phase 10

Baseline commit: 06cde4a8d1414db4cdacaf955a3f97d7ba90af96 (Phase 09B).
Compare the candidate build against baseline on the same device, Android version, ABI, build type, network, lighting and printed synthetic test cards. No actual subscriber credentials.

| Metric | Protocol | Acceptance |
|---|---|---|
| Cold launch | 10 cold starts; record Activity displayed time via adb shell am start -W, report median and p95 | No regression |
| UI responsiveness | 30s scanning and switching sections, adb shell dumpsys gfxinfo com.najim.android reset / framestats; compare slow frames | No regression; reduced UI blocking expected |
| Scan latency | 20 OCR and 20 QR attempts, time from first stable framing to candidate; report median and p95, misses and false candidates separately | No loss of correct results or stability; no auto-login |
| Memory | adb shell dumpsys meminfo com.najim.android at idle, after scan, after 20 open/close cycles and after 30s idle | No retained growth beyond normal caches; no OOM |
| Battery / thermal | Same 10-minute scan scenario, brightness and radio state; measure supported device battery/thermal stats; note measurement noise | No regression |
| Lifecycle | Rapid camera open/close, switch OCR/QR, background/resume, gallery cancellation, orientation change | No stale candidate, crash, or leaked camera |
| Data safety | Leading zeros, ambiguous input, invalid QR, failed login, profile switch | Preserve previous behavior |

Use a low-memory ARM32 device and ARM64 device where available, include Android 7/API 24 and current Android. Report hardware and sample counts. Do not compare debug vs release. CI JVM tests are not substitutes for these measurements. Baseline and candidate results: **not measured**. No numerical improvement is asserted.


Phase 10B adds stress cases: 50 consecutive catalog invalidations during a pending operation (one follow-up read at most), foreground network changes during gallery import, Activity stop with pending refresh, repeated recreation while a provider read is blocked (bounded gallery queue). Verify no credential fill after invalidation and no storage read launched by stop callback. Report actual measurements separately; provider blocking cannot be forcibly interrupted by cooperative checks.


Phase 10C: test stalled and slow-drip local gateway responses, cancellation during read, slow POST response and repeated Activity recreation. Verify no false confirmation or automatic retry, per-exchange 15s cooperative budget, existing 5s socket timeouts, one running plus one queued gateway job, and independent status evidence. Record actual durations; blocked platform I/O may exceed cooperative budget. No physical network or device measurements yet.


## Phase 24A — startup I/O and resource budget
PR71 passed both jobs in 46918655783 and merged 2dcf0d30b16c996482a9c57e580921557eebd227. Defer noBackupFilesDir resolution/AtomicFile backend creation to the first serialized worker operation; lazy handle only, no plaintext/key cache. Skip queued settings startup reads for disposed owners; accepted preference writes remain FIFO. Bound process-wide storage executor to one running plus four queued tasks with explicit rejection (existing profile/settings failure paths). No caller-runs or silent eviction; no retry of writes. Four JVM regression tests. Automatic startup status/catalog reads and existing audio opt-in behavior remain. Measure cold launch median/p95 and PSS on same hardware/build, rapid recreation with blocked storage and queue pressure, no lost accepted write, visible rejection, and unchanged first usable status. Baseline for this comparison: 2dcf0d30b16c996482a9c57e580921557eebd227. Device measurements: not performed. No claim of measured startup or memory improvement. Next 24B gateway performance.


Consolidated with PR73: bound each regular vault file read to its checked channel size (maximum 256 KiB + 64 bytes), use one exact-sized array and reject inconsistent length/zero progress. Preserve existing cryptographic checks and AtomicFile recovery. Five additional JVM reader tests; nine new tests in the combined PR. Keep the original four-task queue bound and lazy backend tests. No device performance measurements.


## Phase 24B — bounded gateway response I/O
PR72 exact head passed both jobs in 46922443322 and merged 8eed79c26b3862ca3b75b70803b19d4a6dfea9f9. Replace ByteArrayOutputStream plus scratch-buffer copies with direct bounded reads into a growing array, probe one byte at allocation boundaries before growth, return exact-size backing array when full, clear discarded arrays best effort, reject zero/invalid read progress. Oversize stops at 64 KiB plus one byte, independently of Content-Length. Keep 4 KiB maximum read size, 5s socket timeouts, 15s cooperative exchange budget and network revalidation, redirect policy, single POST and independent verification unchanged. Eight JVM regression tests. This reduces per-chunk copy work; does not establish lower elapsed time or PSS. Compare same devices and gateway fixture at 1/4/8/32/64 KiB, oversized and slow-drip responses, login/status/logout, exact evidence and cancellation; record median/p95 and allocation traces. No device results yet. Next 24C camera/audio/image performance.


## Phase 24C — recognition and audio resource budget
PR74 passed both jobs in 46932519261 and merged 0f14acf8f68fc6d48070e4b9ae38898c9d3f03c7. Read compressed gallery image bytes directly into bounded growth arrays instead of ByteArrayOutputStream plus per-chunk scratch copies; check EOF at capacity, reject oversized input at limit plus one byte, clear discarded arrays best effort. Keep 12 MiB compressed limit, 8 KiB maximum bulk read, image dimensions/sample/rotation and one shared recognition lease unchanged. Reject invalid read counts; retain cooperative cancellation. Camera rejected-frame close errors no longer escape analyzer callback; rotation check avoids a transient set. ToneGenerator releases after a 180ms tone with 300ms total release timer; cancel/replacement generation prevents stale cleanup, failed start releases immediately. Six JVM reader tests. No new dependency, permission or router change. Actual native camera/ML/audio teardown and latency/PSS/accuracy measurements remain pending; blocked platform calls cannot be forcibly cancelled. Next 24D package size and compatibility audit.


Phase 24C follow-up: PR75 had no recorded CI run for its original head at review. Keep the same phase and require exact updated-head CI. Own provider stream until successful close, clear completed image buffer on close exception or cancellation during close, preserve bytes only on successful handoff. Four additional JVM tests (ten new in phase 24C total). No change to decode limits or recognition policy. Physical memory/latency evidence still pending.


## Phase 24D — package budget and native compatibility
PR75 exact head passed both jobs in 46938380819 and merged 7029a22a971893f5a6db8ff4b51868cf120f1b00. Prior run artifact ZIP sizes (bytes, stored compression level 0; not raw APK size or installed footprint): debug Full ARM32 26342827, Full ARM64 32324369, Lite ARM32 18106006, Lite ARM64 19794942; unsigned release 22410929, 28392471, 14185830, 15874766 respectively. New release-preflight size-budget.json measures actual APK bytes, SHA-256, compressed/uncompressed DEX/native/assets/resources/metadata/other totals and ZIP/signing overhead for exactly four APKs per mode. Initial upper ceilings in MiB: debug 33/40/23/25, unsigned release 28/35/18/20 in the same order; provisional headroom, not measured shrinkage targets. CI fails on over-budget or missing/unexpected APKs. Strengthen ELF load-range and offset/vaddr congruence checks in addition to existing exact ABI/16KiB checks. Seven Python regression tests. No new dependencies, permissions, R8, model removal or router changes. Runtime 16KiB compatibility, installed footprint, startup and PSS measurements pending. Next Phase 25 security audit after both jobs pass.
