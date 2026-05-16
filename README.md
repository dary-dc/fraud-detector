# Fraud Detector

On-device Android app that screens incoming phone calls for fraud signals
without sending audio or numbers to any server.

The decision pipeline combines four sources, each emitting `Signal` objects
that a single `DecisionEngine` aggregates into a `Verdict`:

| Source     | What it sees                                        | Where in code                           |
|------------|-----------------------------------------------------|-----------------------------------------|
| Metadata   | E.164 parse, type, country, contacts, call log     | `decision/MetadataRules.kt`             |
| Reputation | Optional pluggable third-party / crowdsourced lookup | `data/repo/ReputationProvider.kt`       |
| Audio      | Synthetic-voice / deepfake TFLite classifier        | `nlp/AntiSpoofClassifier.kt`            |
| NLP        | Vosk ASR + scam-keyword + (optional) text classifier | `nlp/Transcriber.kt`, `nlp/ScamPatternClassifier.kt` |

Two services bracket the call lifecycle:

- `FraudCallScreeningService` — runs **before the phone rings**. Tight time
  budget, so only metadata + reputation. Can BLOCK the call outright if signals
  warrant it.
- `FraudInCallService` + `CallAnalysisService` — run **during** the call as a
  foreground service. Capture mic PCM, transcribe, run anti-spoof and scam-NLP,
  re-decide on each new signal, and post a heads-up notification if the verdict
  crosses into HIGH.

## Build

Requirements: JDK 17, Android SDK 34, an Android 10+ device (the emulator
cannot test call screening end-to-end).

```bash
# First time only — generates the gradle wrapper jar locally
gradle wrapper --gradle-version 8.9

./gradlew assembleDebug
./gradlew installDebug   # device / emulator must be connected
```

### Containerised builds

If you don't want to install the Android SDK on the host:

```bash
# One-time: pin the container UID/GID to your own so files written under the
# bind mount stay owned by you. (Required because $UID is not exported by
# default in bash, so compose can't read it implicitly.)
printf "UID=$(id -u)\nGID=$(id -g)\n" > .env

docker compose build                       # ~1 GB image, downloads Android SDK
docker compose run --rm build              # ./gradlew assembleDebug
docker compose run --rm test               # ./gradlew testDebugUnitTest
docker compose run --rm lint               # ./gradlew lintDebug
docker compose run --rm shell              # interactive bash inside the image
```

Output APKs land in `app/build/outputs/apk/debug/` on the host. Gradle caches
persist in the named volume `gradle-cache` so subsequent runs are fast.

Works with Docker on Linux/macOS and with `podman compose` on Fedora/RHEL.
The workspace bind mount uses `:Z` so SELinux-enforcing hosts (Fedora/RHEL)
can read the relabeled tree out of the box; the flag is a no-op elsewhere.

The container handles **build, unit test, and lint**. It does **not** include
an emulator — running an Android emulator in Docker requires `/dev/kvm`
exposure plus an x86_64 system image, and even then it cannot test live call
screening (the screening pipeline only fires on a device that has actually
received a call and granted us the screener role). A `budtmo/docker-android`
emulator service is sketched under the `emulator` profile in
`docker-compose.yml` for those who want to experiment.

## First-run setup on the device

1. Open the app — the home screen lists every permission still required.
2. Grant runtime permissions: phone state, call log, contacts, mic,
   notifications.
3. Grant **Display over other apps** (used for in-call warning UI).
4. Tap **Default call screening app** and select Fraud Detector. Without this
   role the screening service is never invoked.

## Installing on-device models (optional but recommended)

The app runs without any models — you'll just lose audio + transcription
signals and fall back to metadata + scam-keyword rules. To enable the rest:

```bash
# Vosk small English model (~50 MB). Pick another locale from
# https://alphacephei.com/vosk/models
adb shell run-as com.fraud.detector mkdir -p files/vosk-model
adb push vosk-model-small-en-us-0.15/* /data/local/tmp/vosk/
adb shell run-as com.fraud.detector cp -r /data/local/tmp/vosk/. files/vosk-model/

# Synthetic-voice classifier — you supply this. Expected I/O contract:
#   input:  float32[1, 32000]  PCM in [-1, 1] @ 16 kHz (2 s window)
#   output: float32[1, 1]      probability of synthetic speech
adb push anti_spoof.tflite /data/local/tmp/
adb shell run-as com.fraud.detector cp /data/local/tmp/anti_spoof.tflite files/
```

## Limitations and platform realities

- **iOS is intentionally not supported.** Apple does not give third-party apps
  access to live in-call audio under any API. The most a Call Directory
  extension can do is caller-ID lookup and blocklists — no transcription,
  no anti-spoof, no NLP.
- **In-call audio access on Android is OEM-dependent.** `MediaRecorder.AudioSource.VOICE_CALL`
  works only for privileged / system apps on most stock builds; the pipeline
  falls back through `VOICE_COMMUNICATION` → `VOICE_RECOGNITION` → `MIC`. On
  the user's side that still picks up the caller through the earpiece, but
  fidelity varies.
- **Anti-spoof model is BYO.** No public TFLite synthetic-voice model is
  bundled — train or distill one and drop it at the path above.
- **Reputation provider is a no-op.** Add an implementation of
  `ReputationProvider` and bind it in `ServiceLocator` to enable network
  lookups. The pipeline already times out gracefully if it's slow.

## Layout

```
app/src/main/kotlin/com/fraud/detector/
├── FraudDetectorApp.kt          # Application + notification channels
├── ServiceLocator.kt            # manual DI
├── MainActivity.kt              # Compose entry
├── decision/                    # pure domain — no Android deps
│   ├── Domain.kt                # Signal, Verdict, CallContext
│   ├── DecisionEngine.kt        # weight aggregation + banding
│   ├── MetadataRules.kt         # libphonenumber + contacts → signals
│   └── MlClassifier.kt          # interface for TFLite-backed classifiers
├── data/
│   ├── db/                      # Room: number_list, call_record, report
│   └── repo/                    # repositories + ReputationProvider
├── service/
│   ├── FraudCallScreeningService.kt   # pre-ring screening
│   ├── FraudInCallService.kt          # bridges to analysis service
│   ├── CallAnalysisService.kt         # foreground service for live analysis
│   └── ScreeningContext.kt            # passes screening verdict to in-call
├── audio/
│   ├── AudioCapturePipeline.kt  # AudioRecord → SharedFlow<ShortArray>
│   └── EnergyVad.kt
├── nlp/
│   ├── Transcriber.kt           # Vosk wrapper, gracefully degrades
│   ├── ScamPatternClassifier.kt # keyword/regex layer (always on)
│   └── AntiSpoofClassifier.kt   # TFLite wrapper, gracefully degrades
├── ui/                          # Compose screens
└── util/                        # contact lookup, region detection
```

## Tests

```bash
./gradlew :app:testDebugUnitTest
```

Covers:
- `DecisionEngineTest` — allowlist short-circuiting, blocklist forcing, weight summation, explanation building.
- `MetadataRulesTest` — caller-ID parsing, foreign-country detection, unknown-number heuristic, user-report scaling.
- `ScamPatternClassifierTest` — English + Spanish impersonation, payment-request, urgency, scam-phrase patterns; highest-weight wins on multi-match.

CI runs the same suite on every push (see `.github/workflows/ci.yml`).

## User reports & USER_REPORTED signal

Every row in **History** has a *Report* button. Tapping it opens a category
picker (Scam / Spam / Robocall / Impersonation / Other) and writes a row into
the local `report` table. The next time the same E.164 calls, pre-ring
screening counts those reports and emits a `USER_REPORTED` signal whose
weight scales with the count (1=15, 2=25, 3+=40). It works as a personal soft
blocklist until a federated reputation provider replaces it.

## Release builds

`assembleRelease` is wired with R8 + resource shrinking and ProGuard rules
covering Room, libphonenumber, TFLite, Vosk/JNA, and coroutines internals.
Signing is opt-in: drop a keystore somewhere outside the repo and add to
`~/.gradle/gradle.properties`:

```properties
FRAUD_KEYSTORE=/abs/path/to/release.keystore
FRAUD_KEYSTORE_PASSWORD=…
FRAUD_KEY_ALIAS=…
FRAUD_KEY_PASSWORD=…
```

Without those properties `assembleRelease` still succeeds — the APK is just
unsigned, which is what CI wants.
