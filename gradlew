#!/bin/sh
# Обёртка сборки Magician's Craft.
# Предпочтителен gradlew из официального Forge 1.20.1 MDK.
# Либо установите Gradle 8.1+ и используйте `gradle <task>`.
set -e
DIR=$(cd "$(dirname "$0")" && pwd)
WRAPPER_JAR="$DIR/gradle/wrapper/gradle-wrapper.jar"
if [ -f "$WRAPPER_JAR" ]; then
    exec java -jar "$WRAPPER_JAR" "$@"
elif command -v gradle >/dev/null 2>&1; then
    exec gradle "$@"
else
    echo "Gradle не найден." >&2
    echo "Скопируйте gradlew и gradle-wrapper.jar из Forge 1.20.1 MDK," >&2
    echo "либо установите Gradle 8.1+ и выполните: gradle build" >&2
    exit 1
fi
