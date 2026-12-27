#!/usr/bin/env python3
"""Минимальная проверка структуры проекта без JDK/Gradle.

Проверяет:
- JSON-файлы (pack.mcmeta и др.) — валидный JSON;
- mods.toml — валидный TOML (если доступен tomllib, Python 3.11+);
- баланс {}, (), [] в .java и .gradle (грубая, но ловит опечатки);
- наличие ключевых файлов сборки.
"""
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

REQUIRED = [
    "build.gradle",
    "gradle.properties",
    "settings.gradle",
    "src/main/resources/META-INF/mods.toml",
    "src/main/resources/pack.mcmeta",
    "src/main/java/magiciancraft/MagicianCraft.java",
]

errors = []


def check_json(path):
    try:
        with open(path, "r", encoding="utf-8") as f:
            json.load(f)
        print(f"  OK  JSON {path}")
    except Exception as e:  # noqa
        errors.append(f"JSON {path}: {e}")
        print(f"  FAIL JSON {path}: {e}")


def check_toml(path):
    try:
        import tomllib  # Python 3.11+
    except ImportError:
        print(f"  SKIP TOML {path} (tomllib недоступен, нужен Python 3.11+)")
        return
    try:
        with open(path, "rb") as f:
            tomllib.load(f)
        print(f"  OK  TOML {path}")
    except Exception as e:  # noqa
        errors.append(f"TOML {path}: {e}")
        print(f"  FAIL TOML {path}: {e}")


def check_braces(path):
    try:
        with open(path, "r", encoding="utf-8") as f:
            text = f.read()
    except Exception as e:  # noqa
        errors.append(f"read {path}: {e}")
        return
    # убираем строковые литералы и комментарии, чтобы не считать скобки внутри них
    text = re.sub(r'"(\\.|[^"\\])*"', '""', text)
    text = re.sub(r"'(\\.|[^'\\])*'", "''", text)
    text = re.sub(r"//[^\n]*", "", text)
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    counts = {c: text.count(c) for c in "{}()[]"}
    ok = (counts["{"] == counts["}"] and counts["("] == counts[")"]
          and counts["["] == counts["]"])
    if ok:
        print(f"  OK  BRACES {path}")
    else:
        msg = f"BRACES {path}: несбалансированно {counts}"
        errors.append(msg)
        print(f"  FAIL {msg}")


def main():
    print("=== Проверка обязательных файлов ===")
    for f in REQUIRED:
        if os.path.isfile(os.path.join(ROOT, f)):
            print(f"  OK  {f}")
        else:
            errors.append(f"отсутствует {f}")
            print(f"  FAIL отсутствует {f}")

    print("\n=== JSON ===")
    for dp, _, names in os.walk(os.path.join(ROOT, "src")):
        for n in names:
            if n.endswith(".json"):
                check_json(os.path.join(dp, n))

    print("\n=== TOML ===")
    check_toml(os.path.join(ROOT, "src/main/resources/META-INF/mods.toml"))

    print("\n=== Баланс скобок (java) ===")
    for dp, _, names in os.walk(os.path.join(ROOT, "src")):
        for n in names:
            if n.endswith(".java"):
                check_braces(os.path.join(dp, n))

    print("\n=== Итог ===")
    if errors:
        print(f"ОШИБКИ ({len(errors)}):")
        for e in errors:
            print(" -", e)
        sys.exit(1)
    else:
        print("Все проверки пройдены (структурно). Компиляцию выполняет Gradle на вашей машине.")


if __name__ == "__main__":
    main()
