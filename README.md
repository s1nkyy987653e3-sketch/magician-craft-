# Magician's Craft

Заготовка мода для **Minecraft 1.20.1 (Forge)**. Пока содержит только каркас
сборки и минимальную точку входа `@Mod` для проверки компиляции.
Игровая механика будет добавляться позже.

## Как собрать (на вашей машине)
Требуется: **JDK 17**. Gradle 8.1.1 подтянется сам через обёртку.

```bash
./gradlew build
```

Либо сборка выполняется автоматически в GitHub Actions при каждом push
(см. `.github/workflows/build.yml`), готовый JAR забирается как артефакт
`magician-craft-jar` со страницы запуска.

Готовый JAR: `build/libs/magician-craft-1.0.0.jar` → в папку `mods`.

Запуск клиента для проверки:
```bash
./gradlew runClient
```

Если версия Forge отличается от `47.2.0`, поменяйте `forge_version`
в `gradle.properties`.

## Проверка сборки
Локальная песочница не имеет JDK/Gradle и не может достучаться до хостов
Minecraft/Forge/Maven, поэтому компиляция выполняется через GitHub Actions.
В CI дополнительно проверяется целостность
`build/libs/magician-craft-1.0.0.jar`, наличие класса
`magiciancraft/MagicianCraft.class` и `META-INF/mods.toml`.
Готовый файл доступен как артефакт `magician-craft-jar` на странице последнего
запуска **Build Mod** в разделе **Actions** этого репозитория.

Запуск в Minecraft пока не выполнялся: проект содержит только каркас мода,
а не игровую механику.

## Структура
```
build.gradle / gradle.properties / settings.gradle   — конфигурация Forge 1.20.1
gradle/wrapper/                                     — настройки обёртки Gradle
src/main/java/magiciancraft/MagicianCraft.java       — точка входа @Mod
src/main/resources/META-INF/mods.toml                — метаданные мода
src/main/resources/pack.mcmeta                       — метаданные ресурс-пака
```
