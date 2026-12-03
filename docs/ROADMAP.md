# خطة التطوير
| المرحلة | النطاق | بوابة القبول |
|---|---|---|
| 00 | التأسيس | JVM وLint وبناء APK تجريبي |
| 01 | اكتشاف Wi-Fi والبوابة | بوابات مختلفة؛ عدم إرسال الكروت خارج الشبكة؛ تبديل الشبكات؛ Wi-Fi بلا إنترنت |
| 02 | المصادقة | اسم مستخدم فقط وكلمة مرور منفصلة وCHAP وHTTPS حيث تتاح؛ منع النجاح الوهمي |
| 03 | الأخطاء | تمييز RADIUS timeout والوقت والبيانات والجلسات والصلاحية |
| 04 | OCR والكاميرا | نماذج محلية؛ رفض الإذن؛ أرقام عربية وإنجليزية؛ قياس الدقة |
| 05 | QR والصور | إدخال بموافقة المستخدم؛ لا إرسال خارجي |
| 06 | الجلسة | الحالة والرصيد والوقت حيث تتيحها البوابة؛ خروج مؤكد |
| 07 | الحفظ الآمن | Android Keystore؛ تشفير؛ منع تسريب الأسرار |
| 08 | الواجهات | RTL وأحجام مختلفة والوضع الليلي |
| 09 | الوصول | TalkBack وتوجيه صوتي اختياري لا يقرأ الأسرار افتراضيا |
| 10 | الأداء | قياس الذاكرة والطاقة وزمن القراءة |
| 11 | التوافق | اختبار RouterOS 6/7 وUM وFreeRADIUS ميدانيا |
| 12 | التدقيق | اختبارات تكاملية وأمنية وتنظيف الكود |
| 13 | الإصدار | Full/Lite × ARM64/ARM32 بعد إثبات التوافق، توقيع وSHA-256 |

لا نجاح مصادقة من HTTP 200 أو اتصال الإنترنت وحدهما. لا تغيير لإعدادات الراوتر. مسارا Core وRelease متوازيان؛ الاختبارات قبل البناء. لا دمج عند فشل أو غياب الفحوصات.


## 2026-11-27 — approved scope revision
- Store at most five new saved voucher records globally; no automatic eviction, preserve pre-limit data for explicit deletion. Network profile capacity unchanged.
- Phase 08A: unified Material 3 blue/navy day/night palette, shape system, responsive foundation width and shared header; preserve existing flow and controllers. Phase 08B: staged navigation and screen extraction with explicit state/lifecycle checks. Phase 08C: dashboard/card refinements and device-size verification.

- 2026-11-27 correction: five vouchers per network profile, manual or automatic oldest replacement (profile-specific persistent setting), replacing the previous global limit. Preserve local encryption, explicit save approval, atomicity and separate networks.

## Phase 08B1 — navigation shell
- Three bottom destinations (home/session, login/scanning, saved cards/network profiles). Existing controllers unchanged; shared ephemeral selected profile and form state, no navigation dependency or saved secret back stack. Leaving login clears credentials and consent. Confirmed saved-card selection fills the masked form and opens login without submitting. Camera disposed when section leaves composition; gallery activity keeps login section and navigation locked until finished; navigation locked during active login/session/storage operations. Device and large-font layout testing still pending. Separate settings and refined scan/dashboard screens follow in 08B2/08C.

## Phase 08B2 — component extraction and appearance settings
- Four bottom destinations: home/session, login/scanning, cards/network profiles, settings. Extract home, cards and scan panel from shell without changing auth or storage controllers. Existing form scope and explicit confirmations retained; reset password and per-attempt consent when accepting a scan. Android back returns home when idle; system exit remains possible while busy with Activity lifecycle cancellation.
- System/light/dark mode stored in private non-sensitive preferences, read and committed on serial worker, fallback to system on invalid value; no credentials or consent in preferences. Report read/write failure; apply selected mode only after successful commit. Settings includes factual storage/privacy guidance. Device appearance, large-font layout and lifecycle tests remain pending.
- Added four JVM appearance policy tests. No new dependencies or permissions.

## Phase 08C — responsive dashboard and visual refinement
- Session balance and traffic separated into adaptive one/two-column metric groups using measured content width and font scale; missing values remain unavailable, no inferred quota, percent or countdown. Masked account and status are distinct from internet connectivity.
- Saved cards displayed newest successful save first, oldest labeled explicitly; persisted eviction order unchanged. Show per-profile count and retention mode, preserve all confirmation and transport safeguards. Scan guidance and selected-profile card improve clarity; no automatic login. Short bottom navigation label improves compact width.
- Seven JVM layout policy tests; physical/emulator display validation has not been performed. Check 320/360/390/430/600dp, portrait and landscape, system/forced light/dark, font scales 1.0/1.3/2.0, long values and names, TalkBack focus, keyboard and camera/photo-picker lifecycle. No clipping, horizontal overflow, hidden actions, fabricated metrics or credential leakage accepted. Phase 09 adds accessibility and optional audio; field UI acceptance remains outstanding.

## Phase 09A — accessible controls and optional non-verbal feedback
- Radio/checkbox rows are single accessible touch targets with labels, roles and 48dp minimum height; grouping for scan/protocol/profile/retention/settings. Polite live regions for login, logout and storage messages; raw scan candidates are visually reviewable but replaced with a generic accessibility description. Password fields retain platform password semantics. Full TalkBack validation and explicit accessible private review remain pending; third-party screen readers and IMEs are outside app guarantees.
- Optional short local tones default off, persisted alongside non-sensitive appearance preferences; no replay, background tones, raw credentials, TTS or network audio. Foreground gate pauses/releases audio, confirmation vs caution vs failure distinct; legacy evidence never mapped to confirmed tone. Device audio behavior and Arab-language offline spoken guidance remain Phase 09B acceptance work.
- Eight JVM tests cover policy and foreground gate; no new dependency or permission. Physical accessibility testing still required.

## 2026-11-27 — approved burgundy and white identity
- Day: primary #761C40, background #FFFFFF, surface #FFFBFC, muted rose support. Night: primary #FFB2CA, background #161216, surface #1C171B, burgundy containers. Red error roles separate from brand; text continues to identify errors. Explicit Material 3 roles including surface containers, inverse and tertiary. Same shape and typography rules. Visual device verification outstanding.

## Phase 09B — optional Arabic spoken guidance
- Speech is off by default, separately opted into under audio feedback, using only fixed public phrases for login/logout/accepted scan. Platform TTS must report an installed Arabic voice that does not require a network; no automatic download or cloud fallback. If the engine is not ready or rejects speech, local tone fallback. Third-party engine behavior and actual offline operation depend on device; no credentials, account IDs, images or router messages are passed. Release engine on pause or disable; no queued replay. Package visibility query for TTS service only, no new permission or dependency.
- JVM guidance tests and static color contrast verification; Arabic voice availability, TalkBack, actual audio routing, and device layout remain field acceptance work. No changes to authentication or five-card-per-profile retention.

- Static contrast audit: 11 foreground/background role pairs per theme, all >= 4.5:1; minimum day 6.46:1, night 6.89:1. Primary pairs day 10.45:1, night 8.36:1. This is not a rendered-device accessibility test. The earlier tone-only gate is replaced by a single guidance gate; its tests are migrated.

## Phase 10A — camera and recognition performance
- Baseline code audit: camera bitmap copy and ML Kit candidate extraction previously used main-thread callbacks. Move bitmap copy onto a process-owned serial CameraX executor and pure candidate extraction onto a separate serial executor. Keep CameraX KEEP_ONLY_LATEST, existing 250ms throttle and three independent matching frames, QR restrictions and manual confirmation. Main thread owns recognizer lifecycle, stability and UI publishing; synchronized gate covers copy through final callback, including disposal races. Release CameraX image before ML inference; recycle bitmap on stale or completed result. No new app-owned frame queue; per-session admission, not global inference limit across rapid recreation.
- Limit pre-copy dimensions to 2,073,600 pixels and valid rotation; reject excessive OCR output before constructing a full flattened list, QR list cap remains 16. Seven JVM tests added (concurrent admission/stop and frame bounds). No new library or permission.
- Baseline/after timing, peak PSS, UI jank, CPU and battery are NOT measured yet; see docs/PERFORMANCE.md for device protocol. Keep accuracy and three-frame stability; no claimed acceleration until measured. Actual CameraX/ML Kit lifecycle and low-memory behavior require device tests.

## Phase 10B — bounded local work and lifecycle
- Coalesce profile catalog invalidations during an active operation into at most one follow-up refresh; hold ownership until callback, clear visible catalog immediately, discard stale result/credential fill and cancel pending refresh on stop. Initial discovery triggers one catalog reload; stop callback no longer queues decryption. No plaintext catalog cache or changes to encrypted format, authentication or retention. An atomic write already begun may finish.
- Gallery stream checks cooperative cancellation before/after reads, before decode and after bitmap creation; discard partial input and recycle abandoned bitmap. Cancel gallery on foreground network change, bound process-owned gallery executor to one running plus one queued job; rejection returns existing error state. Cancellation cannot interrupt a provider blocked inside read/open or native decode; no hard timeout claimed. Existing image size and accuracy safeguards unchanged.
- Seven new JVM tests: four catalog lifecycle/coalescing and three cancellation tests. Device performance measurements and actual provider behavior still pending. No new dependency or permission.

## Phase 10C — bounded gateway work
- Add a monotonic 15-second cooperative per-exchange budget checked before and after blocking calls and each response chunk. Retain 5-second connect/read socket timeouts and 64KiB response limit; no hard overall timeout guaranteed for blocked platform calls, no automatic retry. Cancellation during body read discards partial data. Existing login/logout evidence rules, network binding, TLS, HTTP consent and endpoint restrictions unchanged. A POST may already have reached the router on failure; no repeat.
- Bound process-wide serial gateway executor to one active plus one queued operation across Activity recreation. Existing rejection handling returns failure/unverified rather than queueing indefinitely. Six additional JVM transport tests with injected monotonic clock and cancellation. No new dependency, permission, storage format or UI change.
- Phase 10 code improvements ready for CI; actual device performance measurements remain pending. Further storage optimization must be justified by measurements; retain authenticated full-document read and atomic write rather than introducing plaintext caching or compromising verification. Proceed to Phase 11 controlled RouterOS compatibility fixtures after CI passes.

## Phase 11A — portal evidence hardening and compatibility preparation
- Correct session semantics: configured session-timeout is not remaining time; generic balance/traffic labels require an explicit data unit; byte-labelled fields retain raw byte support. Missing or ambiguous values remain unknown. Hidden descendant evidence is rejected for account headings, table values and error markers. Login form must expose a usable username, reject disabled credentials and form overrides; no relaxed TLS, redirect, CHAP or account-verification checks.
- Ten JVM regression tests added. Synthetic template compatibility matrix and lab checklist in docs/ROUTEROS-COMPATIBILITY.md. RouterOS 6/7, User Manager and FreeRADIUS actual deployment testing is NOT yet verified; no configuration modifications authorized or performed. Next stage 11B expands whole-flow synthetic scenarios; field tests remain a release acceptance gate.

- Phase 11A CI correction: run 45959484841 failed both jobs at one regression assertion (369 tests, 1 failure). Validate decoded wholeText rather than normalized text for account identity; preserve original assertion and add three tests. No merge until corrected head passes.

## Phase 11B — whole-flow compatibility regressions
- Revalidate selected Android network after baseline/form/error/status parsing before publishing evidence. Preserve decoded error text to avoid converting zero-width characters into a known rejection; no weakened authentication or save rules. Ten new synthetic integration-style JVM tests exercise all protocols and account authorization, error cases and same-IP network changes. No new dependencies or permissions. Field acceptance still outstanding; no version-specific compatibility claim.

## Phase 12A — local-data security hardening
- Both CI paths passed Phase 11B (45960648346), merged 5e7f0ce159ff499e4178d59510c400b4d09ab507. Field RouterOS acceptance remains outstanding.
- Protect window captures with FLAG_SECURE, redact validation result diagnostics, wipe owned plaintext codec buffers (including growth copies), fail closed on ambiguous legacy duplicate accounts without silent deletion. Four new JVM tests; no new library, permission, format migration or network behavior changes. Real-device screenshot/recents, keyboard/accessibility, AndroidKeyStore and AtomicFile validation pending. See docs/SECURE-STORAGE.md.

## Phase 12B — supply-chain and portal hardening
- Pin CI actions to verified prior-run SHAs, disable checkout token persistence, cap job duration. Inventory resolved runtime/test Maven dependencies and query OSV in Android Core; fail on matches or incomplete scan; report artifacts. Tighten CHAP regex to exact octal lengths and reject multiple hash calls; two new regression tests. No runtime dependency, permission or data format change. Full advisory scan, merged manifest/native artifact verification and device acceptance pending. See docs/SECURITY-AUDIT.md.

## Phase 12C — APK integrity gate
- Verified Phase 12B (45962335216): 131 resolved Maven components, zero OSV matches, both jobs successful. Add actual APK signature, manifest and native library inspection in Release Preflight; 16KB zip and 64-bit ELF alignment, required ARM32/ARM64, sensitive permission and exported-component checks. Six CI-only tests, no runtime dependencies. Actual packaged audit and device acceptance pending. Keep final Full/Lite ARM32/ARM64 packaging for Phase 13.

## Phase 13A — four debug preflight variants
- Phase 12C passed both paths (45963075073): 131 components/0 OSV matches, APK 4 permissions/20 native libraries/0 audit findings. Merge 34152f54db111cb3b8ec576793d3f78d87aaf17c.
- Full/Lite × ARM32/ARM64 product flavors, shared code, full bundled OCR, lite Google Play services OCR 19.0.2, shared bundled QR. Arabic edition guidance, no claim of Lite first-use offline OCR. Test/lint all four, scan all resolved runtime and test graphs, build and inspect four debug APKs after verification. Two CI audit tests added. Same package ID; no production signing or publication. See docs/RELEASE.md. Field gates remain required.

## Phase 13B — release build verification
- Phase 13A passed 45963895362, 134 Maven components with zero OSV matches, all four debug APKs passed artifact audit and checksums. Merge d7e7e3e9530dc7798079f14c9e94fbbeeca36a8e.
- Verify all debug and release unit tests and lint before assembling, scan release unit-test classpaths, generate four unsigned non-debug release candidates alongside debug preflight. Audit release SDK levels, debuggable/testOnly flags, exact ABI and alignment; separate checksum artifacts. Two audit regression tests. Handle recognizer initialization failure without crashing the camera/gallery flow (including Lite without supported services). No production keys, no publication, no runtime dependency change. Physical device/RouterOS and owner signing/license remain mandatory release gates.

## Phase 13C — signing integrity and field acceptance gate
- Phase 13B verified 45964841827, 134 components/0 OSV matches, eight APKs passed applicable audits and hashes; merge af113744075b43dd68f0fc2b3ab43fb603908ca9. Four release candidates remain unsigned.
- Add offline final signed-artifact verifier: exact four candidates, unsigned checksums, trusted owner certificate, signature, unchanged payload, ABI/manifest/alignment re-audit, signed checksums and complete-only report. Six CI-only tests; no keys or publication. Explicit field acceptance checklist remains entirely pending. Implementation of signing verification does not authorize release.

- 13C follow-up: require verified signature scheme v2, revalidate all candidate hashes before report publication, add one negative unit test and an actual apksigner smoke test on four disposable test-signed copies. Test wrong certificate rejection. Temporary test key and signed copies never uploaded. Same PR 37, fresh CI required; no production release/signing.

## Phase 13D — user-requested independent downloads and app icon
- 13C verified 45967205345 and merged 6b4e99ba83912c3a13b986b98edccea99c937161: 134 Maven components, zero OSV matches; eight APKs audited, four disposable signatures verified and wrong certificate rejected.
- Replace grouped APK downloads with eight single-APK Actions artifacts (four Debug and four explicitly unsigned Release) and two checksum artifacts. Preserve all pre-upload gates and local final-signature verification. Add shared original burgundy/white vector launcher icon (legacy, adaptive and themed), manifest references, one audit regression test. No new runtime dependency, permission or production signing. Device visual/field acceptance pending.

## Field feedback correction — login and existing session
- User reported failed login and missing card/session data after already joining a network. Confirmed code limitations: manual status refresh only, HTTPS default, only 3xx local redirect as logged-out baseline, named login form and limited heading/Arabic fields. Add foreground/initial network HTTPS status read (no polling), explicit read-only HTTP confirmation, and HTTPS confirmed-login refresh. No silent downgrade or HTTP credential submission. Recognize immediate same-origin HTML login redirect or supported local form as logged-out evidence, extend form identity and localized status evidence; retain strict scripts, external destination rejection and exact account matching. Eleven JVM regression tests. Actual field template and protocol not yet known; need sanitized login/status response and exact displayed error if persists. No changes to router or subscriber configuration.

- Additional regression: local immediate HTML redirect may include a local manual login link, never an external link; recheck network after both logged-out and active evidence parsing. Twelve new JVM tests in total.

## Najm reference compatibility and credential UI
- PR39 passed 45974905126 and merged f803a1ade77e588b324fbcc25a77c52b09449506. Reviewed actual Najmhotspot main 044cde9e8b0d3aa04e8da5bc90ecc37c4f1d7a9d (login/status/alogin/fstatus/logout/index/portal.core.js). Root code mismatch: JSON callback contract versus HTML-only app. Implement fixed callback GET /status?var=callBack, POST /login?var=callBack and callback logout, username-only omits password, separate password supported. Exact status identity, no duplicate POST, bounded confirmation reads, original error preferred. Keep traditional HTML fallback before POST, CHAP not silently treated as PAP. Show username always, password hidden by default with explicit show/hide, successful login returns to home with status refresh under same attempt consent. Nine added regression methods plus existing tests. No source-page design copied, new dependencies, router changes or production signing. Field retest required.

- Preserve old duration bounds while supporting reference clock formats; update existing regression expectations and reject invalid minute/second ranges. Existing active account result navigates home and reads its status using only the protocol/approval of that explicit attempt, without new credentials or persistent consent.

## Callback confirmation and status display follow-up
- PR40 exact head 0327bfb41bb411f2e2a0f1cca2d02e506ca19e5d passed both jobs in 45976976889; merged e0062f7eb91657cef5ee3ad78b1ddfa4635c94d1. Four individual debug artifacts available.
- Restrict traditional HTML fallback to actual HTML, redirects or 404/405; invalid callback JSON and exchange failures stop instead of doubling network attempts. Callback confirmation after explicit acknowledgement now allows at most five read-only queries, cooperative 18s budget, transient read failure handling, no duplicate POST, exact identity and network rechecks. Format exact byte values in binary units without changing stored counters or guessing missing quota. Six new regression tests. No new dependencies or permissions, no router changes. Real device validation pending.

## Phase 14A — explicit login modes and local voice accessibility
PR41 passed both jobs in 45980615593; merged 2f313f137f2f76903ecd0b9a41224485712fdf46. User requested explicit username-only and username/password modes, voice input and reading. Two radio choices preserve selected mode during scanning, username visible, password hidden by default and toggle retained. Voice input supports digit-only candidate from on-device Android SpeechRecognizer API 31+, only after explicit tap and optional microphone runtime permission; 12-second watchdog, no cloud fallback, no audio file, no password dictation, conflicting alternatives rejected, review and manual login mandatory. Older devices and unavailable Arabic model use manual/OCR/QR. Session read-aloud uses existing opted-in local Arabic TTS and typed metrics only, no credentials or account ID. Added five JVM tests and optional microphone manifest audit regression. New RECORD_AUDIO permission explicitly authorized for voice feature; no new library. Field voice and network validation pending.

## Field correction — supplied portal archives and automatic status
PR42 verified in 45982910596 and merged e6186f51218ed4c41bd4a4504ceed8ab63e6ff53. User still reports failure, no voice, no initial status. Inspected three actual uploaded archives (password, speeds, ordinary). All use boot GET /status?var=callBack&t=..., POST /login?var=callBack, status JSON fields, optional password in password edition. Automatic status now reads local HTTP without credential submission, falls back to HTTPS only for unavailable/unknown read, legacy status marked untrusted. Coalesce automatic reads after cancelled network refresh, clear queued work on background. Default explicit login protocol HTTP PAP for supplied portals, consent still required for credential submission. Read status after uncertain explicit attempt without confirming/saving credentials; explicit read-aloud can initialize local TTS independent of automatic guidance preference. Support one-digit clock fields in callback only. Five added tests. Field confirmation pending.

- Voice follow-up: local Arabic ar-SA or English en-US selection; optional system recognizer only after separate warning that provider may transmit audio/card digits externally; no automatic remote fallback, no password dictation. Explicit user selection from valid distinct candidates, no guessing or auto-submit. Diagnostic messages for language, permission, network and busy errors. First explicit status-read tap initializes TTS and reads only still-current snapshot if local Arabic voice becomes available; cancellation on navigation/session change/background. Added one regression test. External engine behavior remains unverified.

## Field follow-up — diagnostics and exact usage
PR43 passed both jobs in 45987720860 and merged c657595a44ddc0cea8fbf8ab9faf66074a37d543. Reopened all three supplied ZIPs; their live status/account values are substituted by RouterOS and cannot establish actual device connectivity. Add bounded, ephemeral status diagnostic (protocol, HTTP code, response category, VPN/route issue), explicit copy for support without username/password/raw body/URL; discard on cancellation and network changes. Network refresh also rereads status when route unchanged. Exact total usage only from two known nonnegative byte counters with overflow protection, read aloud on request. Use recognized translated error only when original unrecognized. Four JVM regression tests. No new runtime library or permission; no manual gateway override, no config change. Field verification pending.

## Credential and response integrity follow-up
PR44 verified and merged a83fe00c3347b9e42f8f5a3396b68b2e50d23c12 (run 46079866756). Reject malformed UTF-16 before credential encoding, supplementary invisible FORMAT code points and replacement characters in username; preserve valid Unicode and spaces in passwords; share password validation between UI and transport. Strict bounded UTF-8 decoding for callback, HTML, error and redirect evidence. HTTPS login success refresh remains HTTPS; after cancelled login drains, read current network status without replaying credentials. Five new JVM tests. No permission/dependency changes. Field acceptance pending; periodic refresh and CHAP callback remain separate follow-up work.


## Phase 15A — approved professional roadmap and baseline (2026-11-28)
PR45 merged at 911888d371cdaf167811ea1e7b11e361fb6b2413; exact head 86be4d16fc19cb5b5c3ed5c938ff27f473625036 passed both jobs in run 46081153673. No field success implied.
Baseline tree inventory: 136 tracked files, 65 production Kotlin files, 33 JVM test files, 13 documentation files, zero androidTest files. Kotlin/Compose, API 24 minimum, target/compile 35, four Full/Lite ARM32/ARM64 variants. Existing debug APKs are test-signed; four release candidates are unsigned.
- Historical failure evidence (failure runs returned by API): 45889444306 SDK provisioning exit 127; 45889717478 Maven Central HTTP 429 resolving Gradle dependencies; 45891453836 API 30 clearCapabilities called with min API 24 (Lint NewApi); 45959484841 normalized invisible characters in account evidence (368/369 passed). Existing guards: SDK setup and prerequisite checks, bounded 429-only retry, all-variant Lint, raw identity regression tests. No failures waived.
- New evidence gate after Gradle tests/Lint in both jobs: require all eight JVM XML report directories, nonzero executed tests, zero failures/errors/skips and consistent case counts. Seven synthetic Python unit tests cover gate success, missing, empty, failed/skipped, malformed and inconsistent evidence. No runtime dependencies or app changes. Fresh CI pending. This gate does not prove coverage or replace actual device tests.
- Remaining risks: P0 field startup/auth/session on actual RouterOS 6.49.x + UM v6; P0 cross-network/cancellation/HTTP credential safety; P1 custom CHAP callback needs actual fixture; P1 voice providers and model availability; P1 emulator/device lifecycle and 16KB; P1 reproducible Gradle wrapper and build-plugin/native dependency security; P2 MainActivity responsibilities and measured performance. No code removal without evidence; no production router changes.
- Performance baseline not measured; use PERFORMANCE.md with same device/build/ABI and sanitized synthetic cards, record median/p95, memory, scan accuracy and battery. No target claimed achieved. Field and signature/license gates remain pending.

### Approved continuation (phases 15–28)
| Phase | Deliverable / acceptance gate |
|---|---|
| 15 | Baseline, failure/risk register, enforce test evidence; CI and record unresolved measurements |
| 16 | Network discovery: actual Wi-Fi selection, same-IP network isolation, VPN, lifecycle and no stale requests |
| 17 | Auth: explicit modes, JSON/HTML/CHAP/HTTPS, no duplicate POST, independent exact session confirmation |
| 18 | Session: automatic read, exact counters, no fabricated quota, bounded foreground refresh |
| 19 | Typed failures and redacted diagnostics with regression cases |
| 20 | Camera/OCR/QR/gallery accuracy and bounded resource use, Full/Lite fallback |
| 21 | Voice: explicit consent, local availability, no secrets spoken or automatic login |
| 22 | Encrypted per-network five-card retention, atomicity and upgrade recovery |
| 23 | Incremental architecture/UI separation, RTL and accessibility, no behavior regression |
| 24 | Measured performance and old/modern Android compatibility, 16KB runtime |
| 25 | MASVS-aligned security, supply chain, permissions, transport and license review |
| 26 | Actual signed candidate device/router acceptance matrix; lab vouchers only |
| 27 | Reproducible builds, exact variant audits, signatures and SHA-256; tests before packaging |
| 28 | Owner-approved stable release after all required gates, no automatic publication |
Android Core and Release Preflight remain parallel; no merge if any required check fails or is missing. NetPass/Najm references retained in REFERENCE-REVIEW.md; independent implementation, license review before incorporating external code. No new project documentation files necessary.

## Phase 16A — consistent network selection and VPN state
PR46 verified run 46158250188 and merged abc70da645a99842988e8b45dd1aa449cc770a13. Correct mismatch between UI discovery Ready and transport VPN block; explicit state prevents login/session start while blocked, unstable default snapshot rejected, duplicate handles rejected and equal IP across distinct networks remains isolated in route selection. Five JVM policy tests; no new dependency or permission. Actual Android callback timing, VPN modes and profile identity remain follow-up work; field acceptance pending. See NETWORK-DISCOVERY.md.

## Phase 16B — monitoring lifetime isolation
PR47 passed both jobs in 46162884954 and merged 11eea135a462b84d6674edcb5ab717940286dd39. Fresh listeners per foreground lifetime, bounded coalescing and stale callback rejection, independent registration and cleanup, current selection published before controller notifications. Six JVM regression tests; no runtime library, permission, router or credential policy changes. Actual platform callback delivery and device acceptance pending. Next: profile isolation (16C). See NETWORK-DISCOVERY.md.

## Phase 16C — network-bound UI actions and saved profiles
PR48 verified run 46167161055 and merged a3b664fb5154bdc98caa30861a0023e44ea06fbe. Capture rendered network and input generation for profile operations and login, reject stale callbacks and recheck before filling saved credentials. Observed foreground network transitions reset form/profile/consent, even when the original handle and IP return before recomposition. Manual re-selection, five-card retention, vault format and encrypted records preserved; no new permissions/dependencies. Five JVM tests. This does not authenticate a network identity; field acceptance pending. Next Phase 17: authentication compatibility and independent confirmation.

## Phase 17A — traditional login ambiguity recovery
PR49 passed both jobs in 46168689706 and merged 0102fa7a54924a88543add83cddb971842460f77. Align traditional HTML login handling with the independent status evidence principle already used in Najm callback. After a single credential POST with lost or oversized response, allow one same-route read-only /status request; exact matching identity is required, explicit rejection remains terminal, route change/unsupported submission prevents further reads, no POST retry, no protocol change or redirect following. Six additional JVM cases and one updated regression. No new permissions/dependencies. This does not establish causal authentication or HTTPS identity for HTTP. Field acceptance pending; next investigate explicit CHAP callback compatibility against Najimspeed reference without weakening challenge validation.

Phase 17A verification correction: both jobs failed in 46185281854, two stale fake-transport response queues (CompatibilityMatrixTest and LegacyLoginFlowTest, NoSuchElementException). Correct both test sequences and add 24 cross-protocol outcome combinations covering matching evidence, mismatch, logged-out and unavailable status after ambiguous POST. No runtime changes or relaxed assertions. Do not merge until corrected head passes both jobs.


## Phase 17B — explicit CHAP callback compatibility
PR50 corrected head passed both jobs in 46357085604 and merged ce94a90386c942c917a71d005e4aec1065ffec1a. Fixed credential-free Najimspeed challenge GET, bounded byte decoding, one digest POST and independent account verification. Invalid/disabled challenge stops, no downgrade. Preserve empty vs explicit password choice, ASCII CHAP restriction, no speed/domain or extra permissions. Seven JVM tests. Field verification pending; next 17C authentication matrix and confirmation consistency.


## Phase 17C — cross-contract authentication audit
PR51 passed 46371289496 and merged 9e8c3d478e5fbbce96d0a5834282ebfa230a5905. Shared per-attempt POST guard and post-response verification policy; preserve protocol/consent and bounded confirmation, add eight cross-contract regression tests covering all three modes. No new permission/dependency or router change. Field acceptance pending. Next Phase 18: automatic session status and exact card metrics.


## Phase 18A — exact status metrics and format consistency
PR52 passed 46382884038 and merged 2671af4e2296be2fc301af61ce513766ea69b760. Harden raw HTML metric evidence, support explicit Arabic byte units, unify short clock formats, accept only canonical numeric primitives for known JSON metrics without losing account identity or inventing overflow values. Six JVM regression tests. No additional network requests, permission/dependency or router change. Next 18B: lifecycle-aware bounded automatic session refresh. Field acceptance pending.


## Phase 18B — foreground-only bounded periodic session status
PR53 passed 46388988641 and merged c5d5ffa4e666ef7671a6cf2fc5cd04eecc6a5c3e. One 60-second delayed read per coherent active Home snapshot, same protocol, no periodic fallback/retry after non-active status. Stop timer off Home, on pause, confirmation or busy state, gate dispatch against current network generation and exact active snapshot. Five JVM tests; no new permissions/dependencies or router changes. Real lifecycle and load acceptance pending. Next 18C: audit session identity, stale data and logout consistency.


## Phase 18C — session identity and logout audit
PR54 passed 46397697582 and merged e51ca30ebff0243b5662d0d07e812734a523076b. Pin logout preflight contract for submission and confirmation, reject unsupported/changed routes and contradictory protocol evidence, gate stale UI actions. Ten JVM tests, no permissions/dependencies or router change. Field acceptance pending. Next Phase 19: typed error classification and sanitized diagnostics.


## Phase 19A — exact error classification
PR55 passed 46461827041 and merged 6bd1fe3e4a26b7a1a38d451203eca9dacb6e905e. Extend exact reference-derived synonyms, preserve generic rejection rather than guessing expiry, block misleading translation of generic/malformed originals, fail closed on contradictory callback rejection, normalize with Locale.ROOT. Six regression tests; no new dependencies, permission or router changes. Next 19B: Arabic error presentation and safe diagnostics. Field verification pending.


## Phase 19B — Arabic action guidance and sanitized support copy
PR56 passed 46465203596 and merged 80a190b094473cc77313b2bb25244e708a390f50. Exhaustive typed guidance, clarified server/session errors, fixed versioned result/action report copied only on explicit user interaction. Five JVM tests. No new permission/dependency, network request or router change. UI and field verification pending. Next 19C: audit error handling and diagnostic lifecycle consistency.


## Phase 19C — error and diagnostic lifetime audit
PR57 passed 46477747984 and merged 0e9e69d84e77d5c417c003b0dc8899024e0d7784. Clear stale outcomes on lifecycle/network invalidation, suppress late results, bind copy to exact rendered state and current network generation; status diagnostic publication gated by loading. Eight JVM tests. No new dependency/permission or router change. Field acceptance pending. Next Phase 20: camera/OCR compatibility and offline recognition.


## Phase 20A — OCR candidate precision and engine comparison
PR58 passed 46498401627 and merged 6fc8bf6003252b746f17cc59a17e1912875ec616. Compare existing bundled/unbundled ML Kit Latin OCR, bundled QR, ZXing and Tesseract Arabic models; retain pinned dependencies pending real benchmarks. Reject competing damaged numeric evidence, recognize additional whole card labels, preserve leading zeros, prevent silent control trimming, keep QR/manual entry and three-frame confirmation. Seven JVM tests. Arabic image recognition and performance remain unverified. Next 20B camera quality/resource lifecycle. No router changes.


## Phase 20B — camera quality and bounded resources
PR59 passed 46501693055 and merged d9af983a9d6ccce732b0e7fbda8c50063cae5d20. Camera-only cross-generation frame lease, side/pixel limits, bounded Y-plane extreme-lighting check before bitmap copy, Arabic advice and stability reset. Nine JVM tests; no dependency/permission/router changes. Provisional thresholds and physical inference/lifecycle/performance acceptance pending. Next 20C OCR lifecycle audit.


## Phase 20C — OCR/QR lifetime and resource audit
PR60 passed 46504811692 and merged d71ac7d650bd649ad08dffde0292839a4c8ee12f. Share camera/gallery image lease, reserve cancelled picker callback slot, gate exact candidate and current foreground selection, handle provider close failures, expand four-variant field checklist. Six JVM tests. No new permission/dependency or router change. Native recognition, offline model availability, latency and memory field evidence pending. Next Phase 21: voice input and guidance.


## Phase 21A — explicit spoken-digit review
PR61 exact head passed both jobs in 46521006658 and merged 8dc48492156f43fa2a10992f232c8b0fd273c7d6. Extend exact Arabic single-digit spelling variants, normalize locale independently, reject malformed UTF-16/control/format input, allow ordinary and nonbreaking space token separators. No homophone guessing, compound number expansion or password dictation. Wrap valid alternatives in one identity-scoped review; accept only exact currently displayed review/index in resumed enabled UI, then gate against current login section and network/form lifetime. Clarify differing alternatives in Arabic. Six JVM tests. Existing 4–32 digit scan bounds and explicit system-provider consent remain. No new permissions, dependencies or router changes. Actual speech inference, Arabic model support, accessibility and latency require field evidence. Next 21B: Arabic spoken guidance and typed session summaries.


## Phase 21B — typed Arabic spoken guidance and session summaries
PR62 exact head passed both jobs in 46528939682 and merged bf4478cae9223da250ef9145958598482513c2c5. Distinct fixed Arabic phrases for explicit data/time/expiry/RADIUS/network/session/profile errors, existing/legacy/unverified sessions and logout; only matching HTTPS confirmation receives confirmed tone. Unverified/unknown outcomes give caution without inventing causes. Explicit metric summaries qualify HTTP evidence, approximate scaled amounts, unknown zero timeout and unavailable/overflow totals. Distinguish metric speech from fixed guidance so ordinary follow-up status refresh stops old metrics without cutting the fixed cue; stop old guidance on login lifecycle changes. Six JVM tests. No new permission/dependency/router change, no new requests. Actual Android TTS voice, audibility, asynchronous playback and accessibility field acceptance pending. Next 21C: audio lifecycle/privacy audit.


## Phase 21C — audio lifetime and privacy audit
PR63 exact head passed both jobs in 46536385352 and merged fd68afa1c21c005bfcc5c3e98bc88a2d7a69b82e. Owner-scoped microphone lease suppresses both automatic feedback and explicit metric speech until matching cancellation/destroy completion; no replay. Cancel capture and silence old audio on observed network change and pause. Bind system-provider consent to exact dialog identity and revoke on disable/disposal/language changes. Mask candidate number in voice option accessibility labels, preserve visual review. Local TTS initialization bounded to 5s, failed engine disposed; explicit session metrics require a fresh tap after readiness, never queued for later speech. Five JVM policy tests. No new permissions, dependencies, router changes or auto fallback. Platform service teardown, TalkBack behavior, TTS and audio egress remain field gates. Next Phase 22: encrypted vault and retention audit.


## Phase 22A — authenticated vault mutation and format validation
PR64 passed 46543122489 and merged 52a57ebb079226b89c7ab77dcda15ce63398e272. Recheck prior ciphertext before commit, reauthenticate with current key without key regeneration, reject orphan ID gateway reassignment, enforce canonical UUID and boolean encoding for all supported document versions. Six JVM tests. Existing canonical encrypted data remains readable; no format migration, new permission/dependency or router change. Actual Keystore/AtomicFile and performance tests pending. Next 22B retention and confirmed-save policy.


## Phase 22B — confirmed save replay and retention audit
PR65 passed 46590174751 and merged 68e591cfab7bc16f7509c20a6768c33630c6a332. Consume confirmed-save approval once, revoke queued cancellations and rejected submissions, reject unrelated ID collision, avoid no-op mode writes. Preserve five-per-profile retention and exact order across reopen with eight JVM regression tests. No schema/permission/dependency/router change. Device persistence and interrupted-write tests pending. Next 22C storage/delete audit.


## Phase 22C — verified storage commit and selection audit
PR66 passed 46592435261 and merged 4eb71ad9839fe2cc92e491c7a61c21b3612fd31c. Bind saved card operations to authenticated ciphertext revision, verify committed bytes for every backend, distinguish uncertain write without automatic rollback, seven JVM regression tests. Existing schema and retention unchanged, no dependency/permission/router changes. Physical Android storage interruption and recovery gates pending. Next Phase 23 gradual architecture and UI improvements.


## Phase 23A — isolate settings state and persistence
PR67 exact head passed both jobs in 46643050153 and merged 2a73c675666d6ea496ef7e7c2e4ee55005e74ed4. Extract preference I/O and owner-thread state transitions into SettingsStore/SettingsController and immutable credential-free SettingsState. MainActivity retains lifecycle/audio wiring and delegates settings commands. Existing preference file/keys/defaults and visual screen contract remain unchanged. Handle executor rejection without stuck saving/loading, suppress disposed-owner publication, retain fail-silent feedback and explicit speech opt-in. Seven JVM tests. This is a first state-holder extraction, not a full AndroidX ViewModel migration. Next 23B: consolidate screen state and actions with UDF, preserving credential lifetime. No new dependencies/permissions/router changes. UI and physical tests pending.


## Phase 23B — explicit login form state and operation policy
PR68 passed 46644875932 and merged ad85e22c9dc7a806a66035daeee4a7e47cc8f8ce. Replace independent Compose credential/approval variables with transient immutable form state and explicit transitions, consolidate shared busy policy, preserve controller guards. Nine JVM tests. No persisted credentials, new dependencies, permission or router changes. Android UI/lifecycle acceptance pending. Next 23C Arabic adaptive UI.


## Phase 23C — responsive Arabic UI
PR69 passed 46698994273 and merged f17770be1576c87366533922b9dc7f0ff1ae5263. Adaptive navigation and paired action layouts, clearer headings/selection semantics, bidi input direction, full-width session actions and disabled network refresh during conflicting operation. Four JVM layout tests. Existing theme and functionality preserved. No measured rendering/performance or physical accessibility evidence yet. Next 23D integration and lifecycle audit.


## Phase 23D — current-state action and cancellation audit
PR70 passed 46914167969 and merged ffea9a330daeb5c5281fe3e53f1d2a4fbeb99e2b. Recompute interactive foreground/network/form lifetime and conflicts at dispatch, bind cancel/clear to current rendered work, preserve offline scanning and own-operation exits. Seven JVM tests. Existing automatic discovery and transport behavior unchanged; device UI integration not yet proven. Next Phase 24 performance and compatibility.


## Phase 24A — startup I/O and bounded storage resources
PR71 passed 46918655783 and merged 2dcf0d30b16c996482a9c57e580921557eebd227. Move vault directory resolution to serialized worker, skip obsolete queued settings startup reads, bound storage worker to one running plus four queued tasks and retain explicit rejection/accepted write ordering. Four JVM tests. No new dependency, permission, schema or router change. Actual startup/PSS measurements pending. Next 24B gateway performance.

Combined the exact-size ciphertext reader and five regression tests from PR73 into PR72, retaining the original four-task queue and obsolete startup-read handling. Nine new tests total. Only PR72 is the canonical merge candidate.


## Phase 24B — gateway response allocation and boundary audit
PR72 passed 46922443322 and merged 8eed79c26b3862ca3b75b70803b19d4a6dfea9f9. Read gateway responses directly into bounded growth buffers, verify actual EOF, reject oversized or zero-progress bodies, wipe discarded scratch arrays best effort. Eight JVM tests; request count, timeouts, network checks and login proof unchanged. No new permissions/dependencies/router change. Physical gateway latency and allocation measurements pending. Next 24C camera/audio performance.


## Phase 24C — gallery allocation and audio resource audit
PR74 passed 46932519261 and merged 0f14acf8f68fc6d48070e4b9ae38898c9d3f03c7. Bounded direct image reads, clear abandoned buffers, safe rejected frame cleanup, release idle tone resource. Six JVM regression tests. Existing image limits, OCR/QR model and frame interval retained; no measured speed/accuracy improvement yet. Next 24D package size and compatibility.


Phase 24C follow-up: provider stream ownership and completed-buffer cleanup on close failure or cancellation; four additional regression tests. No workflow weakening or change to image limits. Require both jobs on the updated head before phase 24D.


## Phase 24D — package size and native compatibility
PR75 passed 46938380819 and merged 7029a22a971893f5a6db8ff4b51868cf120f1b00. Measure raw APK size/hash and category breakdown, enforce exact four per mode and provisional ceilings; strengthen ELF segment bounds/congruence. Seven Python regression tests. Existing ABI/16KiB/signature checks retained, no R8 or model changes. Physical measurements pending. Next Phase 25 comprehensive security audit.


## Phase 25A — MASVS-oriented manifest security audit
PR76 passed 46952629078 and merged 2b6c7428b862d3244c985ed6fc0c336f63af9811. Packaged manifest permission allowlist, signature-scoped internal receiver permission, exact launcher filter, exported receiver protection, optional camera hardware and backup/shared UID/task affinity checks. Seven Python regression tests. No application runtime/permission/dependency change. Static controls are not MASVS certification. Next 25B network/authentication review after successful CI.


## Phase 25B — transport boundary and evidence ownership
PR77 passed 46960446010 and merged 71fb997997a2a153f82a9f9ec285a9980e520e45. Revalidate network after output stream acquisition and final cleanup, clear rejected response buffers, map provider failures without retry, enforce digest shape in both CHAP routes. Seven JVM regression tests. Existing legacy consent, default TLS trust and independent session proof unchanged. Device packet/portal tests pending. Next 25C storage/privacy.


## Phase 25C — storage and backup privacy
PR78 passed 46965340678 and merged e89b94455fc9b2388c412ae8e24b19b97c411256. Explicit legacy backup and API31+ cloud/device-transfer exclusions complement existing no-backup encrypted vault. Six Python regression checks for source policy and packaged manifest references. No schema/key/permission change; actual device transfer and backup enforcement pending. Next 25D dependency and supply-chain review.


## Phase 25D — supply-chain evidence
PR79 passed 46980536047 and merged 0c505025c919df65aee1d3e9a3d2799e73708560. Expand Maven advisory inventory to root/app buildscript classpaths and per-scope evidence, fail closed on incomplete/malformed OSV responses and stale reports; eight Python tests. No dependency upgrades or repository changes. Locking/checksum/provenance and native/action coverage remain open. Next 25E security evidence review after CI passes.


Phase 25D remediation 1: run 46985799454 found 50 advisory matches across 281 components; no merge. Updated candidate buildscript security versions and Kotlin plugins, disabled shared Gradle/build caching for this remediation. Full expanded OSV and existing test/build gates remain mandatory. No transition to 25E until verified.


## Phase 25E — security evidence review
PR80 passed 47052399172 and merged c1409c6b7269c6a41edd0cbd6387621e25666688: 281 Maven components / zero OSV matches, 637 JVM tests per variant/build. Bind scan report to inventory and scope SHA-256; verify complete exact scope coverage, union and clean count; eight Python tests. Remove unreachable Kotlin null branch warning. Record residual risks in SECURITY-AUDIT.md. No claim of signed provenance, field acceptance or full MASVS compliance. Next 26 physical acceptance after successful CI.


## Phase 26A — field preflight preparation
PR81 passed both paths in 47083621651; merged d5f15f1ab675a1cd53df08d8835921d35ee4c624. Main push 47090890487 also passed both jobs. Phase 25E Core: 281 Maven components, 17 scopes, zero OSV matches, 637 JVM tests per build combination. Correct stale Kotlin version in README. Add local read-only field preflight (trusted APK digest, supported SDK/ABI and page size), seven regression tests in Core and Release discovery, and first field batch F01–F06 in existing FIELD-ACCEPTANCE.md. No new app dependency, permission, router change, installation or signing. Preflight is not signature verification or runtime acceptance. All field gates remain pending; no transition to 27 until actual acceptance.

## Phase 26B — device evidence consistency
PR82 passed both jobs in 47110735440 and merged e1153708648c22b02846b8dab2bc5a1e45ba7b6b; 637 JVM tests per build combination, seven preflight tests, 281 Maven components/zero OSV matches. Collect SDK, ABI and page size from one noninteractive read-only ADB shell rather than three independent transports; reject partial or extra output and fail without exposing provider error text. Four additional regression tests. No application runtime or permission changes. Field acceptance remains pending; no transition to 27.

## Phase 26C — installed candidate identity
PR83 passed both jobs in 47115231348 and merged fa0f5578315bffd5f6128e43177ea6b6241b6bf4. Core: 637 JVM tests per build combination, 11 preflight tests, 281 Maven components/zero OSV matches. Add optional read-only --installed check of the exact base APK digest for com.najim.android, Android user 0, in the same ADB transport as device metadata. Reject missing, split, unreadable or mismatched evidence; never install, change permissions, invoke root or declare field acceptance. Five additional regression tests. Actual device verification remains pending; no transition to 27.

## Phase 26 — field failure remediation
PR84 passed 47118252886, merged 30f5a22e204d97e9ad31e87589052d7cff5fa83f; main push 47127319210 succeeded. Owner reported eight failed field scenarios; exact candidate and diagnostic evidence missing. Fix local interaction lock during read-only status and capture sanitized actual traditional fallback result; three additional JVM regression tests. No automatic credential retry, TLS bypass, storage verification bypass or router changes. Actual root causes and field recovery remain unverified. Do not proceed to 27.

## Phase 26-R2 — active Wi-Fi route selection
PR85 passed 47131916048 and merged a1e34b975b91b16a6a7526d803aae713d68f17bb; 640 JVM tests per build combination, zero OSV matches. Use the directly observed active Wi-Fi network instead of enumerating all networks when it is the default; fail closed if known active Wi-Fi is absent from the candidate snapshot. Retain captive Wi-Fi discovery with cellular default, default-route stability and VPN blocking. Three additional JVM regression tests. No credentials, new permissions, router changes, or actual field acceptance. No transition to 27.

## Phase 26-R3 — bounded traditional login confirmation
PR86 passed 47147447073, merged 7ae924a693a8640f6fdf841d64ba9b9737669e7b. 643 JVM tests per combination; zero OSV matches. Source review found the traditional login path checked status only once, unlike the callback path. Add one bounded read-only verification after explicit logged-out or transient transport failure; preserve one credential POST, protocol consent, exact account, route checks and fail-closed behavior. Six additional JVM tests covering delay, both credential modes, PAP/CHAP, network switch, unknown response and time budget. Field reproduction still pending; no phase 27.

Phase 26-R3 remediation: run 47151554979 failed both CI jobs (646/649 in initial test variant). Three CompatibilityMatrixTest fixtures exhausted their synthetic response queue after the newly permitted second status GET. Extend only retry-eligible cases with the second explicit logged-out or transport-failure response, use deterministic clock/pause, assert exact call sequence or count and drained queue, preserve no-save and no-resubmission checks. No production code change in this remediation; no merge until both jobs succeed.

## Phase 26-R4 — localized session metrics
PR87 corrected run 47153173301 succeeded and merged ace3586a4309bc94934e0f689cd7d91881dac731; 649 JVM tests per combination, zero OSV matches. Support Arabic-Indic and Eastern Arabic-Indic metric digits, Arabic decimal separator and explicit Arabic byte-unit spellings. Recognize explicit callback remain_bytes_in/out fields without deriving a total. Do not normalize identity, grouping separators, concealed characters, ambiguous money, conflicting metrics or infer expiry. Four additional JVM regression tests. Field status still pending; no router change or transition to phase 27.

## Phase 26-R5 — Arabic voice recovery
PR88 passed 47163400034 and merged c60ca24e05817efff2ccea3658ee1bd1592916d8; 653 JVM tests per combination, zero OSV matches. Try eligible installed offline Arabic TTS candidates in ranked order rather than aborting on the first failed activation. Verify active voice on every selection; no network-required voices. Normalize ordinary Arabic vowel marks only on spoken Arabic words, support explicit dialect variants, preserve review and leading zeros. Read explicit directional balances and improve recognition error explanations. Six additional JVM tests. Device engine/model availability and physical audio still unverified; no automatic external provider or phase 27.

## Phase 26-R6 — local vault availability and save feedback
PR89 passed 47167796068 and merged 7d4df384d2159b605c3560ddbead727bc373db8d; 659 JVM tests per combination, zero OSV matches. Source review found card management still blocked by read-only session loading; distinguish local profile gate from credential transport gate. Require live foreground Wi-Fi lifetime and existing vault/profile/card preconditions; reject conflicting login/logout/cancellation/capture/storage. Expose confirmed-save outcome on home after successful login navigation. Existing encrypted storage, manual deletion and explicit auto-oldest policy unchanged. Two additional JVM tests including controller-level five-card limit, explicit replacement and deletion. Physical acceptance pending.

## 2026-12-03 — owner-requested hotspot-first product direction
PR90 passed 47178196191 (661 JVM tests per combination, 281 components, zero OSV matches), merged daeb13f9798e6f0389f477d42eb5e3649f945354. The owner requests a native hotspot experience: direct login/logout, professional expanded card status, retain voice/camera and other input methods, network-owner-managed ads and alerts for subscribers, and functional ideas from established references. This is an additive scope revision, not acceptance of previous field failures.
- 26-R7A: prioritize login and active-card status/actions, move technical gateway and refresh controls below primary content, avoid redundant primary login CTA when an active session is displayed. Preserve safe route/account checks, explicit confirmations and navigation. Two JVM tests. Real UI and router validation pending.
- 26-R7B: verify logout and network transitions against the exact active session, review real Najm HTML/JSON contracts, no repeated mutation or external credential destinations. Keep active-session evidence separate from internet connectivity.
- 26-R8: field acceptance on the actual phone and network, all eight previously failed cases. No claim that richer UI resolves field failures.
- 26-H1: professional session dashboard polish; only report real counters, optional richer package/expiry fields when owner service explicitly supplies them. Native RTL burgundy/white and dark mode; voice, camera/OCR, QR, gallery and encrypted five-card profiles retained.
- 26-H2: owner-provided public network information (prices/packages, points of sale, help/support), then ads and service notices. Design a bounded typed content contract, no arbitrary scripts/WebView, no credential sharing, no third-party ad SDK by default. Public read-only client access scoped to network; authenticated owner administration separately with server-enforced authorization, network isolation, create/edit/publish/expiry and audit history. Public read before login requires owner-authorized local service or walled-garden HTTPS reachability. Background push is a separate opt-in design with permissions and internet requirements; in-app notices first. Backend host, owner identity/provisioning, notification delivery and content format require design approval before deployment; no live router or cloud changes authorized here. No credentials in public content endpoints.
- 26-H3: end-to-end testing of subscriber flows and owner content authorization, cross-network leakage, offline/expired content, layout and signing; preserve existing release gates. Phase 27/28 remain gated on actual acceptance and owner approval.

## Phase 26-R7B — explicit hotspot quota parity
Owner reiterates exact hotspot login/logout and status semantics, voice and camera, owner-controlled ads, and relevant application-reference additions. PR91 merged 86bc0d9192f86d86f600600c05a8d60490febe2a, run 47182173165 successful. Re-read Najmhotspot/Najimspeed pinned index.html and portal.core.js. Both distinguish an explicit unlimited marker; the Najmhotspot reference does not infer unlimited from empty or --- (Najimspeed differs). Native JSON and HTML parsing, UI and speech now carry explicit total/time unlimited flags, with no inference from missing/zero/ambiguous/conflicting fields, no new permission, no router/backend changes. Four regression tests. This is a quota-display parity step only; actual network compatibility still requires field evidence. Prioritize functional parity before deploying advertising or admin services.

## Phase 26-R7C — integrated transport and quota parity
PR92, PR93 and PR94 passed individually (47186129703, 47186407208, 47188960957). PR93 selected for narrower time-bounded callback-only recovery (300 ms, first failure under 2 s); merged 859f915666d74d3fd83bc515a1ff8944644127a5, 674 JVM tests per combination, 281 components, zero OSV matches. PR92 broader retry is not merged; avoid stacking retries. PR94 overlaps in NajmCallback.kt and docs; integrate its explicit quota semantics on merged PR93 base, preserve its four regression tests and PR93 preflight recovery. Combined CI required. No field acceptance or router/backend change.

## Phase 26-R7D — native hotspot session refresh action
PR95 passed 47192329551 (679 JVM tests per combination, 281 Maven components, zero OSV matches), merged fac3dd67ccff9d42e92fdca5aa121c7303c8225b. Existing active-session UI presented HTTPS refresh first even for active HTTP-only hotspots. Use a single ordinary refresh action for an active coherent snapshot; route it through existing exact-snapshot periodic refresh authorization, preserving selected network, protocol, read-only behavior, foreground and busy gating. Explicit protocol recovery remains available without an active snapshot. Logout retains explicit account/route verification and single submission. Two new JVM policy tests, existing controller tests cover protocol retention and stale/network/logout exclusion. No actual device validation or backend deployment. PR92/94 not merged separately.
