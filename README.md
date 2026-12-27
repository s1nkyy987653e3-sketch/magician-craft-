# Magician's Craft

Мод для **Minecraft 1.20.1 (Forge)** с фундаментом дерева навыков:
серверное хранение прогресса, синхронизация и клиентский GUI.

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

## Дерево навыков
- capability игрока хранит открытые ID узлов, очки навыков и XP/уровни четырёх
  категорий (`COMBAT`, `MANA`, `CHARACTER`, `MINING`) в NBT;
  данные копируются при death и End-return клонировании игрока;
- откройте инвентарь и нажмите кнопку **S** в его верхнем правом углу;
  в GUI панорамирование выполняется WASD, а масштаб — колесом мыши;
- нижние индикаторы показывают XP и уровень каждой категории, tooltip содержит
  текущее XP и необходимое для следующего уровня;
- для отладки используйте `/magician skills add_points 10`,
  `/magician skills add_mana_xp 100` или
  `/magician skills add_xp combat 100`;
- сервер проверяет родительский узел и стоимость перед открытием навыка;
- реализованы модификаторы скорости, урона, добычи и атрибутов маны;
  прыжок, способности и hardness/tier пока являются заглушками.

## Проверка сборки
Локальная песочница не имеет JDK/Gradle и не может достучаться до хостов
Minecraft/Forge/Maven, поэтому компиляция и unit-тесты выполняются через
GitHub Actions. В CI дополнительно проверяется целостность
`build/libs/magician-craft-1.0.0.jar`, наличие класса
`magiciancraft/MagicianCraft.class` и `META-INF/mods.toml`.
Готовый файл доступен как артефакт `magician-craft-jar` на странице последнего
запуска **Build Mod** в разделе **Actions** этого репозитория.

Запуск в Minecraft пока не выполнялся; GUI и сетевое взаимодействие проверены
компиляцией и unit-тестами, но требуют игровой проверки на клиенте и сервере.

## Структура
```
build.gradle / gradle.properties / settings.gradle   — конфигурация Forge 1.20.1
gradle/wrapper/                                     — настройки обёртки Gradle
src/main/java/magiciancraft/MagicianCraft.java       — точка входа @Mod
src/main/resources/META-INF/mods.toml                — метаданные мода
src/main/resources/pack.mcmeta                       — метаданные ресурс-пака
```
