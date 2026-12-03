# Field acceptance — mandatory before distribution

Status: NOT EXECUTED. Use dedicated test devices and test vouchers, isolated lab or authorized test networks. Never store credentials, customer data, keys or unredacted screenshots. Record date, exact Git commit, artifact SHA-256, Android/ABI/RouterOS/backend versions, expected and observed result, and pass/fail evidence. Use the same signed candidate bytes intended for distribution; any code change requires regression review and new artifacts.

| Gate | Required evidence | Status |
|---|---|---|
| ARM32 Android 7+ and ARM64 modern Android | Install, launch, navigation, no crashes, exact architecture | Pending |
| ARM64 16KB runtime | Actual device/emulator page size 16384; startup, OCR, QR, session and vault | Pending |
| Full offline OCR/QR | Airplane mode with lab Wi-Fi, first use, manual confirmation, camera/gallery | Pending |
| Lite first-use OCR | Model unavailable, no Play services, download on supported device, offline reuse, QR/manual fallback | Pending |
| RouterOS 6.49.x + UM v6 | Login, logout, status, quota/time/session rejection, timeout distinction | Pending |
| RouterOS 7.x + UM v7 | Same scenarios with supported PAP/CHAP/HTTPS and valid TLS | Pending |
| RouterOS 6/7 + FreeRADIUS | Accept/reject/timeout/accounting, no inferred success | Pending |
| Security/network switching | Same gateway across separate Wi-Fi networks, VPN, redirects, invalid TLS, no credential replay, no unexpected network requests | Pending |
| Encrypted vault | Five per profile, manual/auto, restart, interrupted writes, denied/failed auth, no loss of other profiles | Pending |
| UI/accessibility/performance | 320–600dp, font scale, TalkBack, dark/light, camera cycles, startup/PSS/battery/thermal; record real measurements | Pending |
| Signed artifact verification | Four matching payloads, expected owner certificate, alignment, SHA-256 | Pending |
| Distribution authorization | Owner-selected license and signing identity, field acceptance review | Pending |

Do not alter production router or customer configurations. No automatic release publication. A failed or missing required gate blocks production distribution. See ROUTEROS-COMPATIBILITY.md, PERFORMANCE.md, SECURITY-AUDIT.md, RELEASE.md.

## Voice feature acceptance (Phase 14A)
All pending: Android 12+ device with installed Arabic local recognition (digits with leading zeros, ambiguity, timeout, denied/revoked permission, no model, airplane mode with lab Wi-Fi), microphone indicator stops on timeout/cancel/navigation/background, no candidate auto-submits, selected login mode preserved when using voice/OCR/QR, Android 7–11 fallback, local Arabic TTS summary only on user request with existing opt-in, stop spoken summary on network/session change, no account number or password read aloud. Inspect actual egress and memory/CPU on each edition/ABI; third-party recognition/TTS engine behavior not independently verified.

Field follow-up: test startup already-authenticated on each actual supplied archive over HTTP, no credential POST on startup, one HTTPS fallback for unavailable/unknown, Wi-Fi switch and background clearing. Test Arabic/English local voice, older device system provider consent and refusal, permission/language/timeout diagnostics, multiple candidates and manual confirmation. No guarantee that system provider honors offline preference; explicit warning and no automatic fallback. No actual field result yet.

Field diagnostic: on failed automatic status read, copy the displayed protocol, HTTP code and category (no card credentials). Test HTTP JSON, HTTPS fallback, VPN block, network switch, cancellation, unsupported endpoint, malformed JSON and absence of router reply. Check total usage matches exact received counters, missing/rounded/overflow remains unavailable. Actual field state remains pending.


## Phase 20C — camera/gallery acceptance matrix (all pending)
Test Full ARM32/ARM64 first-use offline OCR and QR; Lite ARM32/ARM64 with unavailable model, no Play services and installed model reused offline; ensure QR and manual entry remain usable. Use synthetic non-subscriber cards with leading zeros, Arabic/Persian/Western digits, conflicting/fragmented numbers, dark/bright/glare, rotation and JPEG/PNG input at size boundaries. Verify picker cancellation, return after network change, Activity recreation, camera close/reopen while inference drains, simultaneous gallery request while camera drains, stale confirmation, permission revoke and no auto-submit. Record exact match, wrong candidate, no candidate, time to suggestion, peak PSS, crash/ANR and actual egress separately for each variant; do not store real voucher images. No results claimed. Production gates remain unchanged.


## Phase 21A — voice candidate acceptance (pending on physical devices)
Verify Arabic spelling variants and separately spoken digits with leading zeros, Western/Arabic/Persian digits, English upper/lowercase, multiple alternatives, unsupported homophones and compound numbers. Verify explicit selection only; stale review after language change, repeat listening, pause, network change or navigation must not populate login. Retain local/system provider separation and no password dictation. Check Arabic and English model availability, latency, accuracy and actual audio egress per device/variant. No field results yet.


## Phase 21B — spoken guidance acceptance (pending)
Test local Arabic voice on physical devices: distinct explicit quota/time/expiry/RADIUS/network rejection phrases, generic rejection without a guessed cause, HTTPS matching session without internet claim, legacy and unverified caution, already-active/ended state and logout. Check follow-up status Loading/Snapshot does not interrupt fixed guidance, but cancels old metric speech. Explicit metrics read must qualify insecure evidence, rounded values, unknown remaining time and unavailable total; no username/password or raw error spoken. Validate accessibility, engine fallback, device audio routing and egress. All actual tests pending.


## Phase 21C — audio lifetime/privacy acceptance (pending)
Test mic capture versus asynchronous login/logout cues and explicit metric read, cancellation on observed network change, pause/stop, permission denial/revocation, timeout and repeated starts. Confirm no replay of suppressed events and no stale consent after dismiss, language change or disable. Test local engine readiness/failure/5s initialization timeout, retry by explicit tap and absence of delayed metric read. Verify TalkBack masks candidate number in voice option labels (not a claim that all device accessibility services are private); use manual input if unable to visually compare candidates. Verify API24–30 system provider only with explicit per-attempt consent, API31+ local model, no automatic external fallback. Inspect actual provider microphone release and audio egress; app cancellation cannot guarantee instantaneous external service shutdown. All pending; no real device evidence claimed.


## Phase 22A — vault continuity acceptance (pending)
On dedicated devices use synthetic credentials only. Verify existing canonical v1/v2/v3 vaults, missing or invalidated AndroidKeyStore key, interrupted AtomicFile replacement, ciphertext modification, same gateway different explicit UUIDs, and no automatic reset or new key over existing ciphertext. Record exact artifact SHA, observed result, and storage operation latency for 1, 5, 100 records. JVM fault injection is not device proof; no recovery promise for lost keys or forensic deletion. All field results pending.


## Phase 22B — retention acceptance (pending)
With synthetic vouchers test five cards per selected profile, manual full rejection, explicitly enabled oldest replacement, same username refresh across protocols, reopening process with correct saved order, same gateway distinct profiles, failure before write, queued cancellation and late completion. Verify no replay of prior approval after deletion, failed write or newer credentials; require new approved matching login before saving again. Verify no unexpected eviction from another profile. Android device and native storage evidence pending.


## Phase 22C — storage interruption and selection acceptance (pending)
On authorized isolated test devices, verify stale selection after intervening save/delete/mode change, refresh and reselect, delete only selected local voucher, and other profiles remain intact. Interrupt writes before and after commit and restart; compare recovered authenticated catalog, distinguish unconfirmed outcome from confirmed deletion, never auto-restore old bytes. Exercise missing key, corrupt file and legacy AtomicFile backup recovery without overwriting unreadable data. Record exact artifact and test evidence. No actual device interruption or forensic-erasure result claimed.


## Phase 23C — adaptive UI acceptance (pending)
Check four destinations, selected contrast, no clipped action labels, RTL reading order and headings in light/dark/system modes on 320/360/600dp content widths, font scales 1.0/1.3/2.0, portrait/landscape, keyboard visible and screen reader navigation. Verify adaptive saved-card and language actions preserve selection, dialogs and cancellation. Inspect actual credential direction without exposing real card values. Confirm network refresh disabled during conflicting operations but cancel remains available. JVM layout thresholds are not screenshot or TalkBack evidence. All physical checks pending.


## Phase 23D — integration acceptance (pending)
Exercise rapid repeated taps, old cancellation callbacks after a new attempt, gallery confirmation/cancel during picker return, offline voice and scan, network A–B–A, pause/resume, conflicting login/status/profile/voice actions and refresh. Verify no stale action can launch a conflicting request or clear newer status, no credential replay, and current-operation cancellation remains available. Actual Compose and Android lifecycle evidence pending.


## Phase 24A — startup and storage resource acceptance (pending)
Compare same-variant release builds on ARM32/ARM64: cold start median/p95, first usable home/status latency, idle/after-reopen PSS, empty and synthetic 1/5/100-record vault reads. Verify worker-only directory/file access, AtomicFile recovery, short/oversized/growing file rejection, and bounded serial queue on repeated recreation. Overload must surface an unavailable/failure state, never run on UI or claim save success. No device measurements performed.


## Phase 24C — recognition/audio resource acceptance (pending)
Compare same-device Full/Lite builds with identical synthetic JPEG/PNG and QR fixtures (including 8/12 MiB boundaries, oversized and cancelled provider streams). Measure peak PSS, decode/recognition median/p95, success/miss/false candidate counts and repeated camera/gallery lifecycle. Verify tone audible for intended duration, idle native resource release, rapid replacement, pause and microphone capture; verify rejected frame cleanup and no crash. No physical tests performed. No accuracy guarantee from JVM byte-reader tests.


## Phase 24D — package/runtime acceptance (pending)
Record actual APK bytes and hash from size-budget.json for all variants; record installed footprint separately. Test installation, launch and QR/OCR (Full offline, Lite with/without model), voice and local portal behavior on ARM32/API24 and ARM64 including a 16KiB-page device. Static ELF/ZIP alignment and segment-range checks do not establish runtime acceptance. No device results claimed.


## Phase 25A — platform security acceptance (pending)
Review packaged permission inventory across all variants; verify no unexpected exported entry points, custom permission escalation or unintended launch routes; test ordinary launcher and optional camera/mic availability. Validate backup and device transfer behavior on supported versions separately; static manifest gate does not prove OEM behavior. No actual device or penetration test performed.


## Phase 25B — network security acceptance (pending)
Use synthetic accounts on an isolated authorized test network. Verify no credential body written when selection changes during connection establishment; no accepted status after selection changes during response cleanup; no automatic POST replay or downgrade. Confirm invalid/untrusted/mismatched HTTPS certificates fail, legacy HTTP warnings and consent remain explicit, CHAP emits digest only, redirects are not followed, and no external destination receives app credentials. Compare RouterOS6/7 and supported portal fixtures. JVM simulation is not device packet-capture evidence. No production network changes.


## Phase 25C — backup privacy acceptance (pending)
Use disposable test accounts and devices; verify cloud backup/restore and device-to-device transfer on API24–30 and API31+ OEM implementations do not restore vault or application settings. Verify app upgrades using the same signature retain local records, no data loss on ordinary restart, and unreadable/missing key fails closed. No production cards, keys, or device reset. Source rules and packaged references are not proof of runtime OEM enforcement.


## Phase 25E — residual security acceptance (pending)
Static gates are prerequisites, not substitutes for physical tests. Record exact APK hash, device/OS, RouterOS and portal version, synthetic account, expected/observed outcome and sanitized evidence for each case. Test TLS failures, network switching and no replay, legacy consent, encrypted vault and upgrade/restart, OEM backup/transfer, audio privacy and lifecycle, optional permissions and screen protection. Do not use actual subscriber credentials or alter production routers. Artifact provenance/verification, license review and production signing remain release gates.


## Phase 26A — تجهيز الفحص الميداني (لا يمثل اعتماداً)
1. استخدم جهاز اختبار وشبكة مختبر مصرحاً بها وكروتاً اصطناعية فقط. لا تنشر سجلات تحتوي على معرف جهاز أو كرت أو كلمة مرور أو عنوان شبكة خاص.
2. اختر APK واحداً وبصمته من نفس التشغيل الناجح عبر GitHub الموثوق. للتجربة الأولية استخدم Debug؛ للاعتماد النهائي استخدم Release موقعاً من المالك ومدققاً بالأداة القائمة verify_signed_release.py. لا تثبت Release غير موقع. لا تعتمد بصمة ملف ZIP بدلاً من بصمة APK.
3. فعّل ADB على جهاز الاختبار فقط ووصل جهازاً واحداً مصرحاً به. تحقق من التوقيع عبر apksigner verify --verbose --print-certs، وقارن شهادة Release بتسجيل المالك المستقل. لا تحذف نسخة قائمة أو بياناتها لتجاوز تعارض التوقيع.
4. نفذ من جذر المستودع (استبدل القيمة ببصمة APK الحقيقية):
```sh
python3 .github/scripts/field_preflight.py /path/to/Najim-full-arm64-debug.apk --sha256 EXPECTED_APK_SHA256
```
الأداة تتحقق من اسم النسخة وبصمتها، SDK >= 24 وABI المدعوم وحجم الصفحة 4096/16384 عبر أوامر ADB للقراءة فقط. لا تثبت ولا تشغل التطبيق، ولا تقرأ رقم الجهاز أو سجلات التطبيق. النتيجة preflight-only لا تثبت سلامة التوقيع أو محتوى APK أو التطبيق المثبت أو نجاح أي وظيفة. إذا تعذر الوصول للجهاز أو اختلفت البصمة أو المعمارية، توقف وعالج السبب.
5. بعد التحقق من التوقيع والبصمة، ثبت النسخة يدوياً على جهاز الاختبار فقط. سجل التاريخ والـ commit ورقم التشغيل والبصمة ونسخة Android والمعمارية وحجم الصفحة ونسخة RouterOS/البوابة، دون معرفات شخصية.

### أول دفعة اختبارات وظيفية
| المعرف | الخطوة | شرط النجاح | الحالة |
|---|---|---|---|
| F01 | فتح التطبيق على شبكة المختبر وجلسة موجودة | تظهر حالة الجلسة الصحيحة دون POST تلقائي | Pending |
| F02 | دخول باسم المستخدم فقط | نتيجة متوافقة مع حساب الاختبار دون تكرار POST | Pending |
| F03 | دخول باسم المستخدم وكلمة المرور | تحقق الجلسة المستقل ورفض البيانات غير الصالحة | Pending |
| F04 | قراءة الرصيد والاستهلاك والوقت | مطابقة القيم الفعلية؛ المجهول لا يتحول إلى صفر | Pending |
| F05 | إدخال صوتي عربي بأصفار بادئة | مراجعة يدوية صحيحة، لا إرسال تلقائي، معالجة غياب النموذج/الإذن | Pending |
| F06 | خروج وتبديل الشبكة | لا بيانات جلسة قديمة ولا إعادة إرسال اعتماد | Pending |

لكل حالة سجل المتوقع والمشاهد وPASS/FAIL/BLOCKED ومرجع دليل منزوع الأسرار. اختبارات Debug استكشافية فقط؛ أعد الحالات المطلوبة على الحزم النهائية الموقعة. لا تحل الدفعة الأولى محل مصفوفة القبول الكاملة أعلاه. لا انتقال إلى 27 قبل اعتماد 26 الفعلي. الأداة نفسها لا تكتب سجل قبول ولا تمنح اعتماداً.

### Phase 26B — اتساق دليل الجهاز
تقرأ أداة الفحص الخصائص الثلاث في جلسة ADB واحدة دون طرفية تفاعلية، وتمنع قبول نتائج جزئية أو زائدة أو فاشلة. لا تجمع نتائج جلسات مختلفة، ولا تعني هذه القراءة أن الجهاز بقي متصلاً بعد الفحص؛ أعد التحقق إذا تغير الجهاز قبل التثبيت أو الاختبار. سجّل نتيجة الفحص فقط ولا تحفظ مخرجات ADB الخام. لم تُنفذ اختبارات ميدانية فعلية.

### Phase 26C — مطابقة النسخة المثبتة
بعد تثبيت النسخة المصرح بها يدوياً، أعد تنفيذ أمر الفحص السابق مع إضافة الخيار `--installed`. يقرأ الخيار بصمة APK المثبتة لحزمة com.najim.android للمستخدم الأساسي Android user 0 ضمن جلسة ADB نفسها، ويقارنها ببصمة الملف المحلي الموثوق. يدعم APK واحداً (base.apk) وليس الحزم المجزأة أو ملفات APK غير القابلة للقراءة. في حال اختلاف البصمة أو غياب التطبيق أو رفض القراءة، توقف ولا تحذف التطبيق أو تغير صلاحيات الجهاز لتجاوز الفشل. لا يستخدم root أو يثبت أو يشغل التطبيق. أعد الفحص قبل وبعد مجموعة الاختبارات الميدانية؛ النتيجة لحظية وليست إثباتاً لاستمرار حالة الجهاز، ولا تمنح اعتماداً وظيفياً أو توقيعاً موثوقاً. لا تحفظ مسار التثبيت أو مخرجات ADB الخام.

## Phase 26 — owner-reported field failures (2026-12-03)
Owner reported FAIL for startup active status, both credential modes, metrics, Arabic recognition, spoken session metrics, five-card storage, and logout/network switch. Exact tested APK, device/OS, portal protocol, error text and network/backend not supplied. Treat as reported failures, not independently reproduced. Do not mark any gate passed. Source review found read-only startup/periodic status unnecessarily blocked local navigation, typing and recognition; also traditional fallback result was missing from diagnostic history. Separate read-only status from local interaction while preserving serialization of login/logout and credential safety; record actual traditional status classification and HTTP code without bodies or credentials. Retest using a lab account, record gateway discovery state, sanitized status and login support report, selected protocol, voice error and storage notice. Storage still requires a matching verified login and explicit save. Voice availability still requires a supported engine/model. No production router change.

### Phase 26-R2 — اختيار اتصال Wi-Fi
اختبر اتصال Wi-Fi الفعلي عند كونه المسار الافتراضي، وعندما تبقى بيانات الجوال هي المسار الافتراضي قبل المصادقة، وعند تبديل الشبكة أثناء اكتشافها. يقرأ التطبيق Wi-Fi الافتراضي مباشرة بدلاً من الاعتماد على تعداد جميع الشبكات عند توفره؛ إذا اختفى أو تبدل أثناء اللقطة يرفض الاختيار ولا يرسل الاعتماد إلى شبكة بديلة. لا تغيير لسياسة VPN ولا بوابة ثابتة ولا صلاحيات إضافية. مرجع Android: https://developer.android.com/reference/android/net/ConnectivityManager#getAllNetworks(). نتائج الهاتف لا تزال غير مثبتة.

### Phase 26-R3 — تأخر تأكيد تسجيل الدخول
اختبر اسم المستخدم فقط واسم المستخدم وكلمة المرور عبر PAP وCHAP وفق إعداد الشبكة الفعلي. في مسار HTML التقليدي يسمح التطبيق بقراءة حالة إضافية واحدة بعد 950 مللي ثانية إذا كانت الجلسة غير متصلة صراحةً أو تعذرت القراءة مؤقتاً. لا يكرر طلب الدخول، ولا يغير البروتوكول، ولا يقبل حساباً مختلفاً أو استجابة مجهولة. مهلة التحقق التعاونية 18 ثانية مع حدود النقل القائمة. لم يثبت أن تأخر المحاسبة هو السبب الفعلي لفشل الهاتف.

### Phase 26-R4 — بيانات الجلسة
اختبر قراءة الرصيد والرفع والتنزيل ومدة الاتصال والوقت المتبقي عند عرضها بالأرقام العربية أو الإنجليزية. يدعم المحلل الآن الأرقام العربية والهندية الشرقية والفاصل العشري العربي ووحدات البيانات العربية الصريحة. يعرض الرصيد المنفصل للرفع والتنزيل عندما توفره استجابة JSON صراحةً، ولا يستنتج الرصيد الإجمالي من القيم الناقصة أو المقربة. لا يغير هوية الكرت ولا يعتبر مهلة صفرية انتهاءً مؤكداً. البيانات الفعلية للهاتف والراوتر لم تتوفر بعد.

### Phase 26-R5 — الصوت العربي
اختبر الإدخال المحلي مع السماح للميكروفون وتوفر نموذج عربي، ومزود النظام بعد الموافقة الصريحة فقط. انطق الأرقام منفردة بما فيها الأصفار. يراجع المستخدم النتيجة قبل قبولها، ولا ينطق كلمة المرور. جرب قراءة الجلسة عند توفر صوت عربي محلي مثبت؛ يختبر المحرك البدائل المحلية عند رفض الصوت الأول، ويقرأ الرصيد المنفصل إذا توفر دون استنتاج الإجمالي. لا تنزيل تلقائياً ولا إرسال خارجي تلقائياً. دوّن رسالة خطأ الصوت ونتيجة سماع النطق فعلياً، دون إرسال رقم الكرت.

### Phase 26-R6 — حفظ الكروت المحلية
اختبر فتح شاشة الكروت أثناء قراءة حالة الجلسة، وإنشاء ملف شبكة واختياره، وحفظ خمسة كروت بعد تأكيد الدخول والموافقة، ورفض السادس في الوضع اليدوي، وحذف كرت محدد، وتفعيل الاستبدال التلقائي صراحةً ثم التأكد من استبدال الأقدم فقط. تظهر نتيجة الحفظ في الرئيسية بعد الانتقال إليها من تسجيل الدخول. لا تخزين دون موافقة أو جلسة مطابقة؛ لا تغيير للتشفير ولا إرسال بيانات جديدة للراوتر من عمليات إدارة الكروت. اختبر ثبات الحفظ بعد إعادة تشغيل التطبيق وعزل الملفات ذات البوابات المتماثلة. القبول الفعلي معلق.

### Phase 26-R7D — تحديث بيانات الكرت مثل الهوتسبوت
عند ظهور جلسة نشطة، اضغط تحديث بيانات الجلسة وتحقق من استمرار قراءة الرصيد والوقت بنفس بروتوكول الجلسة دون إعادة المصادقة. اختبر HTTP المحلي وHTTPS المتاح، ثم تبديل Wi-Fi أثناء القراءة والتحديث المتزامن مع طلب الخروج. لا تُقبل حالة قديمة أو طلب خروج متكرر. اختبر ظهور وسائل الاستعادة عند تعذر قراءة الحالة. هذه اختبارات هاتف وراوتر فعلية، لم تنفذ في CI.
