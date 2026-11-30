# Phase 03 — explicit RouterOS and RADIUS error classification
Reference: https://help.mikrotik.com/docs/spaces/ROS/pages/87162881/Hotspot%20customisation
RouterOS exposes error and error-orig in login pages; errors.txt may translate the original strings. NetPass is a behavioral reference only; no broad substring matching or copied source.
- Classify only the response to the current POST, bounded to 64 KiB, on unchanged selected gateway. Require a valid same-origin POST login form and explicit visible error marker. Never interpret status-only HTTP or transport failure as expiry.
- Exact normalized allowlist of English and approved Arabic messages; unknown/custom or conflicting explicit errors get neutral rejection, never an invented reason. Hidden/template or incidental text is not evidence. No raw gateway text in UI/logs.
- Independent outcomes for username not found, invalid password, ambiguous credentials, data limit, online time, account expiry, session limit, already logged in, device restriction, RADIUS timeout and missing profile.
- Fixtures are synthetic; customized templates, encodings and dynamic messages not yet recognized safely remain neutral. HTTP evidence is untrusted on insecure networks. Field testing on ROS6/7, UM and FreeRADIUS remains required.
- No new dependencies. Keep existing CI and minSdk24. Tests cover each mapping in English and Arabic, ambiguity, hidden content, origin, limits and flow integration.


Phase 11A: reject error markers containing hidden descendants, including uppercase aria-hidden values, rather than joining concealed text into a specific error. External stylesheet visibility is not evaluated; field templates still require validation.


## Phase 19A — exact reference aliases and ambiguous rejection safety
PR55 passed both jobs in 46461827041 and merged 6bd1fe3e4a26b7a1a38d451203eca9dacb6e905e. Re-read pinned Najmhotspot/Najimspeed login.html and portal.core.js. Extend exact allowlist with explicit synonyms for all existing specific rejection classes; no substring matching or raw gateway output. Generic RADIUS rejection, unspecified credit/quota and limits remain neutral rather than being treated as expiry or data depletion. When the original callback error is an explicitly generic rejection or malformed URL escape, do not infer a specific reason from translation. Recognized original remains preferred, unknown but well-formed original can still use recognized translation. Contradictory onLoginError login flags produce neutral terminal rejection rather than a confirmation read. Locale-independent normalization. Six JVM tests with synthetic reference-derived cases; no new requests, dependencies, permissions or router changes. Actual RouterOS v6/UM v6/FreeRADIUS message captures remain necessary. No new balance or IP-pool classification until typed UI semantics are defined.


## Phase 19B — Arabic guidance and safe login support report
PR56 exact head passed both jobs in 46465203596 and merged 80a190b094473cc77313b2bb25244e708a390f50. Map every typed login outcome to explicit Arabic guidance. Unverified/mismatched/already-active session directs the user to read status before another login. Distinguish RADIUS availability from expiry and allowance exhaustion; clarify session-limit reports. Add explicit local copy action for a versioned three-line support envelope built solely from result/action enums, with no account, credentials, network identifier, IP, URL, timestamp, raw response, or protocol inference. No automatic upload, requests, retries or changes to authentication. Five JVM tests. Compose interaction, Arabic usability and physical RouterOS v6/UM v6 field validation pending. This is a classified last-attempt outcome, not a server root-cause report.
