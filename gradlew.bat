@echo off
setlocal
set DIR=%~dp0
if exist "%DIR%gradle\wrapper\gradle-wrapper.jar" (
  java -jar "%DIR%gradle\wrapper\gradle-wrapper.jar" %*
) else if defined GRADLE_HOME (
  "%GRADLE_HOME%\bin\gradle" %*
) else (
  echo Gradle not found. Copy gradlew/gradle-wrapper.jar from Forge 1.20.1 MDK or install Gradle 8.1+.
  exit /b 1
)
