#!/usr/bin/env sh
set -eu

APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
GRADLE_VERSION=8.14.8
GRADLE_USER_HOME=${GRADLE_USER_HOME:-"$HOME/.gradle"}
GRADLE_INSTALL_ROOT="$GRADLE_USER_HOME/metrograd-bootstrap/distributions"
GRADLE_HOME="$GRADLE_INSTALL_ROOT/gradle-$GRADLE_VERSION"
EXPECTED_SHA256=94da89692fc3ca6d2d0ce6bb48548762ea0f1897ba444286f5c7f3759c7af651

if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
    command -v curl >/dev/null 2>&1 || { echo 'Для первой загрузки нужен curl.' >&2; exit 1; }
    command -v unzip >/dev/null 2>&1 || { echo 'Для первой загрузки нужен unzip.' >&2; exit 1; }
    mkdir -p "$GRADLE_INSTALL_ROOT"
    ARCHIVE="$GRADLE_INSTALL_ROOT/gradle-$GRADLE_VERSION-bin.zip"
    echo "Downloading Gradle $GRADLE_VERSION (first run only)..."
    curl --fail --location --retry 3 --output "$ARCHIVE" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
    if command -v sha256sum >/dev/null 2>&1; then
        echo "$EXPECTED_SHA256  $ARCHIVE" | sha256sum --check --status
    else
        ACTUAL_SHA256=$(shasum -a 256 "$ARCHIVE" | awk '{print $1}')
        [ "$ACTUAL_SHA256" = "$EXPECTED_SHA256" ] || { echo 'Gradle SHA-256 mismatch.' >&2; rm -f "$ARCHIVE"; exit 1; }
    fi
    unzip -q -o "$ARCHIVE" -d "$GRADLE_INSTALL_ROOT"
    rm -f "$ARCHIVE"
fi

exec "$GRADLE_HOME/bin/gradle" -p "$APP_HOME" "$@"
