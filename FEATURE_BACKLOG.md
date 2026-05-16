# Feature backlog

Running list of ideas surfaced during sessions. Not committed work — pick
from here when planning next sprint. Each entry: what + why + open questions
+ legal/ethical flags.

---

## 1. Log blocked-at-screening calls in app History

**Status:** SHIPPED 2026-05-16. `was_blocked` column added (Room v2),
screening service flags blocked rows, History UI renders them distinctly.

**What:** `FraudCallScreeningService` currently rejects/silences calls but
does not insert a `call_record`. Only calls that reach `CallAnalysisService`
land in our History UI. Add a write in the screening service so blocked
calls show up too, flagged `wasBlocked = true`.

**Why:** user wants to see *who tried to reach me* even when the call never
rang. Rescue false positives (real doctor mis-flagged) and confirm true
positives ("yes that scammer hit me again Tuesday 2pm").

**Sketch:**
- Add `wasBlocked: Boolean` + `verdictBand` + `signalsJson` columns to
  `call_record` (Room migration v2).
- Insert row from `FraudCallScreeningService.onScreenCall` after verdict.
- History screen: red row for blocked, with per-row "Unblock + allowlist"
  button.

**Effort:** small. ~1 day incl. tests + migration.

---

## 2. AI auto-answer + intent harvesting ("honeypot mode")

**Status:** DROPPED 2026-05-16 — legal exposure too high.

Two-party consent states (CA, FL, IL, MD, MA, WA, PA, NH, MT) + EU
ePrivacy/GDPR + EU AI Act Art. 50 disclosure all stack against this.
Default-on would create criminal + civil liability per call in those
jurisdictions. Even an opt-in jurisdiction-gated build would carry
ongoing legal-review cost per launch market. Not worth it for a side
project. Revisit only if a real company w/ legal team picks it up.

---

## 3. Post-call HITL review (no auto-blocklist additions)

**Status:** SHIPPED 2026-05-16. `PostCallReview` notification fires after
HIGH/BLOCKED calls; tap opens new `ReviewScreen` with 4 explicit actions
(Blocklist / Allowlist / Report / Forget) + Ignore.

**What:** After any call ends with HIGH or BLOCKED verdict, push a
notification: *"Call from +1-555-... ended. Risk: HIGH. Review evidence."*
Tap opens a review screen showing:

- Number + call duration + verdict band + total score
- Each `Signal` that fired (scam phrase hit, foreign country, spoof, ...)
- Transcript snippet if Vosk was available
- Four actions: **[Add to blocklist]** **[Add to allowlist]** **[Just
  report]** **[Ignore]**

Default action if user does nothing: Ignore. Means **every blocklist add
is explicitly chosen by the human with full evidence in front of them.**

**Why:**
- Reduces friction vs current flow (copy number, open NumberListScreen,
  paste, save).
- Keeps the system trustworthy — no silent automation building up state
  the user didn't authorize.
- Surfaces the evidence so the user learns what the app is reacting to.

**Open questions:**
- Show the review screen as a full activity, a notification w/ action
  buttons, or both? Notif first; activity for "see details".
- Should HIGH-only get the notif, or ELEVATED too? Probably HIGH+ only
  to avoid notification fatigue.
- Auto-dismiss after N hours so notifs don't pile up.

**Effort:** small-medium. ~1-2 days incl. tests.

**Pairs with:** #1 (need blocked-call records to drive the review for
calls that didn't go through analysis) and #4 (reset to undo mistakes).

---

## 4. "Reset number" / clean-slate action

**Status:** SHIPPED 2026-05-16 as "Forget". `NumberAdminRepository.forget()`
wipes lists + history + reports for an E.164. Reachable from History row
button and Review screen.

**What:** Per-number action in History (and on detail screen) that wipes
all penalty state for that E.164:

- Delete all `report` rows for the number.
- Delete all `call_record` rows for the number (or just the verdict/signal
  history — keep timestamps if user prefers).
- Remove from blocklist if present.
- Remove from allowlist if present.
- Result: next call treated as if number is brand-new to the system.

UI: long-press a row or open detail -> "Reset this number" w/ confirmation
dialog. Confirmation must spell out what gets cleared.

**Why:**
- User testing the app w/ a few real numbers (own second SIM, friend's
  phone) needs a way to undo accidental reports / blocklist adds without
  uninstalling the app.
- General privacy hygiene — "forget this number" matches GDPR right-to-
  erasure intuition.
- Removes friction from experimenting w/ aggressive settings.

**Open questions:**
- "Reset" vs "Forget" naming? Forget reads more privacy-y, Reset reads
  more testing-y. User-facing word matters.
- Should there be a global "reset all data" button in Settings too? Yes
  — easy add once the per-number version exists.
- Audit log: keep a "this number was reset on DATE" breadcrumb, or full
  amnesia? Lean full amnesia to match user mental model.

**Effort:** small. ~half day incl. tests. Trivial once #1 is in.

**Pairs with:** #1 (need blocked-call rows to exist before reset is
meaningful).

---

## 5. Anti-spoof TFLite/PyTorch model

**Status:** DEFERRED 2026-05-16 — scaffolding stays, no implementation.

`nlp/AntiSpoofClassifier.kt` already loads a TFLite model from
`filesDir/anti_spoof.tflite` and silently no-ops when absent. We keep this
wrapper in place for the future. Decision is to **not** train, distill, or
ship a model — not even a beta — for the foreseeable horizon.

**Reasoning:**
- **Addressable slice is small today.** AI voice-clone scams are growing
  but still a fraction of total fraud volume (~2-5%). Human call-center
  scams and robocalls dominate; both handled cheaper by patterns + velocity
  + STIR/SHAKEN.
- **False-positive trust collapse.** Research models claim 99% on
  ASVspoof studio audio but drop to 70-85% on 8kHz codec'd phone audio.
  Wrongly flagging grandma 2-3 times destroys trust in all warnings.
- **Maintenance burden.** Voice synthesis improves monthly (ElevenLabs,
  OpenAI voice, F5-TTS). A 2026 detector is partially blind by 2027.
  Ongoing retraining cost is hobby-killing for an unmonetized personal app.
- **Cheaper features dominate on ROI:** more scam-pattern locales,
  velocity rules, STIR/SHAKEN attestation parsing, crowdsourced sync.

**Revisit triggers:**
1. User sees AI-clone scams in their own area (local prevalence signal).
2. A reputable open-source model w/ telephone-band calibration ships
   (Google Pixel "Scam Detection" OSS release or similar).
3. Project distributes commercially — adds marketing value.

**Legal note:** on-device inference + immediate buffer discard is low
risk in nearly all jurisdictions (functionally like a noise-cancellation
filter). EU AI Act Art. 50 disclosure may apply if shipped to EU users —
revisit at that point.

---

## 6. (Slot for future ideas)

Add new entries above this line. Keep format: What / Why / Open questions /
Effort or Flags.
