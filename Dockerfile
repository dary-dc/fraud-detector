# Build / unit-test environment for Fraud Detector.
#
# Includes: JDK 17, Android SDK (platform-34, build-tools 34.0.0, platform-tools),
# system Gradle 8.9. First invocation bootstraps the project's Gradle wrapper.
#
# What this image CAN do:   ./gradlew assembleDebug, testDebugUnitTest, lint
# What this image CANNOT do: run an Android emulator. That needs /dev/kvm and
#   x86_64 system images; see docker-compose.yml's `emulator` profile for a
#   sketch of that setup.

FROM eclipse-temurin:17-jdk-jammy

ARG ANDROID_CMDLINE_VERSION=11076708
ARG ANDROID_PLATFORM=android-34
ARG ANDROID_BUILD_TOOLS=34.0.0
ARG GRADLE_VERSION=8.9

ENV ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    GRADLE_HOME=/opt/gradle \
    GRADLE_USER_HOME=/home/builder/.gradle \
    PATH=/opt/gradle/bin:/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:$PATH

RUN apt-get update && apt-get install -y --no-install-recommends \
        ca-certificates curl unzip git \
    && rm -rf /var/lib/apt/lists/*

# --- Gradle (used to bootstrap the project's gradle wrapper on first run) ---
RUN curl -fsSL "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" -o /tmp/gradle.zip \
    && unzip -q /tmp/gradle.zip -d /opt \
    && mv "/opt/gradle-${GRADLE_VERSION}" /opt/gradle \
    && rm /tmp/gradle.zip

# --- Android SDK ---
RUN mkdir -p "${ANDROID_HOME}/cmdline-tools" \
    && curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_CMDLINE_VERSION}_latest.zip" \
        -o /tmp/cmdline-tools.zip \
    && unzip -q /tmp/cmdline-tools.zip -d "${ANDROID_HOME}/cmdline-tools" \
    && mv "${ANDROID_HOME}/cmdline-tools/cmdline-tools" "${ANDROID_HOME}/cmdline-tools/latest" \
    && rm /tmp/cmdline-tools.zip

RUN yes | sdkmanager --licenses >/dev/null \
    && sdkmanager --install \
        "platform-tools" \
        "platforms;${ANDROID_PLATFORM}" \
        "build-tools;${ANDROID_BUILD_TOOLS}" >/dev/null

# --- Non-root user so files written to the mounted project keep host ownership ---
ARG UID=1000
ARG GID=1000
RUN groupadd -g ${GID} builder \
    && useradd -m -u ${UID} -g ${GID} -s /bin/bash builder \
    && mkdir -p /workspace ${GRADLE_USER_HOME} \
    && chown -R builder:builder /workspace ${GRADLE_USER_HOME} ${ANDROID_HOME}

USER builder
WORKDIR /workspace

USER root
COPY docker/entrypoint.sh /usr/local/bin/entrypoint.sh
RUN chmod +x /usr/local/bin/entrypoint.sh
USER builder

ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
CMD ["assembleDebug"]
