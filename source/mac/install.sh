#!/bin/bash
# Установщик сборки Minecraft для macOS. Берёт свежую версию с GitHub.
# Запуск: открыть Терминал, набрать «bash », перетащить сюда этот файл, нажать Enter.
# Моды скачиваются с modrinth.com и сверяются по контрольной сумме.

REPO="@REPO@"
BASES="${SBORKA_BASE:-https://raw.githubusercontent.com/$REPO/main/ https://cdn.jsdelivr.net/gh/$REPO@main/}"
AGENT="sborka-installer/2.0"
WORK=""

finish() { if [ -n "$WORK" ] && [ -d "$WORK" ]; then rm -r "$WORK"; fi; }

stop() { printf '\n%s\n' "$1"; exit 1; }

looks() {
    for sign in versions options.txt launcher_profiles.json assets saves mods; do
        [ -e "$1/$sign" ] && return 0
    done
    return 1
}

# TLauncher and the official launcher share "minecraft"; Legacy Launcher keeps its own folder.
find_dir() {
    best=""
    lib="$HOME/Library/Application Support"
    for d in "$lib/minecraft" "$lib/tlauncher/legacy/Minecraft/game" "$lib/.tlauncher/legacy/Minecraft/game" "$HOME/.minecraft"; do
        looks "$d" || continue
        if [ -z "$best" ] || [ "$d/options.txt" -nt "$best/options.txt" ]; then best="$d"; fi
    done
    printf '%s' "$best"
}

# A folder dragged into Terminal arrives as text with escaped spaces.
clean_path() {
    printf '%s' "$1" | perl -pe 's/^\s+|\s+$//g; if (/^\x27(.*)\x27$/ || /^"(.*)"$/) { $_ = $1 } else { s/\\(.)/$1/g }'
}

# People often pick a folder one level above or below the right one.
fix_dir() {
    d="${1%/}"
    case "$(basename "$d")" in
        mods|versions|config|shaderpacks) if looks "$(dirname "$d")"; then dirname "$d"; return; fi ;;
    esac
    if ! looks "$d"; then
        for sub in game .minecraft minecraft legacy/Minecraft/game; do
            if looks "$d/$sub"; then printf '%s' "$d/$sub"; return; fi
        done
    fi
    printf '%s' "$d"
}

is_no() { case "$1" in n*|N*|н*|Н*) return 0 ;; esac; return 1; }

# A small file from the pack's repository, first from GitHub, then from its mirror
own() {
    for base in $BASES; do
        curl -fsSL --connect-timeout 10 --max-time 60 -A "$AGENT" -o "$2" "$base$1" 2>/dev/null && return 0
    done
    return 1
}

value() { sed -n "s/^$1=//p" "$2" | head -n 1; }

# Takes the newest pack from GitHub. If it cannot be reached, the copy inside this file is used.
refresh() {
    own latest.txt "$WORK/latest.txt" || return 0
    new="$(value version "$WORK/latest.txt")"
    mine="$(unzip -p "$WORK/pack.zip" info.txt | sed -n 's/^version=//p')"
    [ "$new" -ge "$mine" ] 2>/dev/null || return 0
    own "$(value path "$WORK/latest.txt")" "$WORK/new.zip" || return 0
    perl "$WORK/setup.pl" check "$WORK/new.zip" "$(value size "$WORK/latest.txt")" "$(value sha512 "$WORK/latest.txt")" && mv "$WORK/new.zip" "$WORK/pack.zip"
    return 0
}

main() {
    printf '\n  Сборка Minecraft\n  Fabric, моды, шейдер, настройки и бинды. Старое сохранится в отдельной папке.\n\n'
    for tool in perl curl tar awk unzip; do
        command -v "$tool" >/dev/null 2>&1 || stop "В системе нет программы $tool, установить не получится."
    done
    trap finish EXIT
    WORK="$(mktemp -d)" || stop "Не получилось создать временную папку."
    awk 'f { print } /^__PAYLOAD__$/ { f = 1 }' "$0" | perl -MMIME::Base64 -0777 -ne 'print decode_base64($_)' | tar -xzf - -C "$WORK"
    [ -f "$WORK/pack.zip" ] || stop "Файл установщика повреждён. Скачай его ещё раз."
    printf 'Ищу свежую версию сборки…\n'
    refresh
    unzip -q -o "$WORK/pack.zip" -d "$WORK" || stop "Файл установщика повреждён. Скачай его ещё раз."
    perl "$WORK/setup.pl" list || stop "Сборка на GitHub повреждена."
    printf 'Версия %s\n\n' "$(value version "$WORK/info.txt")"

    if command -v pgrep >/dev/null 2>&1 && pgrep -f 'KnotClient|net\.minecraft\.client\.main' >/dev/null 2>&1; then
        stop "Minecraft сейчас запущен. Закрой игру и запусти установку ещё раз."
    fi

    found="$(find_dir)"
    if [ -n "$found" ]; then
        printf 'Нашёл папку Minecraft:\n  %s\n\nНажми Enter, чтобы установить сюда,\nили перетащи в это окно другую папку и нажми Enter: ' "$found"
    else
        found="$HOME/Library/Application Support/minecraft"
        printf 'Не нашёл папку Minecraft. Запусти игру через TLauncher хотя бы раз\nили перетащи папку Minecraft в это окно и нажми Enter: '
    fi
    read -r answer
    if [ -n "$answer" ]; then DIR="$(fix_dir "$(clean_path "$answer")")"; else DIR="$found"; fi
    [ -d "$DIR" ] || stop "Такой папки нет: $DIR"
    if ! looks "$DIR"; then
        printf '\nЭто не похоже на папку Minecraft:\n  %s\nВсё равно установить? Напиши да или нет: ' "$DIR"
        read -r answer
        case "$answer" in y*|Y*|д*|Д*) ;; *) stop "Отменено." ;; esac
    fi

    printf '\nГрафика:\n  1 — с шейдером, 12 чанков\n  2 — без шейдера, 8 чанков (если тормозит)\nНажми Enter для первого варианта или напиши 2: '
    read -r answer
    SHADER=1
    [ "$answer" = "2" ] && SHADER=0

    foreign=0
    for f in "$DIR"/mods/*.jar; do
        [ -e "$f" ] || continue
        grep -qF "$(printf 'mods/%s\t' "$(basename "$f")")" "$WORK/files.tsv" || foreign=$((foreign + 1))
    done
    if [ "$foreign" -gt 0 ]; then
        printf '\nВ папке mods уже есть другие моды: %s. Я перенесу их в папку backup-sborka, ничего не удалится.\nНажми Enter, чтобы продолжить, или напиши нет: ' "$foreign"
        read -r answer
        is_no "$answer" && stop "Отменено."
    fi

    # Everything is downloaded and checked first. Until this is done nothing of the player's is touched.
    TEMP="$DIR/.sborka-download"
    mkdir -p "$TEMP" || stop "Нет доступа к папке $DIR"
    total="$(grep -c . "$WORK/files.tsv")"
    n=0
    printf '\n'
    while IFS="$(printf '\t')" read -r path url size sha <&3; do
        n=$((n + 1))
        name="$(basename "$path")"
        printf '[%2d/%d] %s' "$n" "$total" "$name"
        if perl "$WORK/setup.pl" check "$DIR/$path" "$size" "$sha" || perl "$WORK/setup.pl" check "$TEMP/$name" "$size" "$sha"; then
            printf ' — уже есть\n'
            continue
        fi
        printf '\n'
        # the pack's own mods travel inside this file too, so installing works even when GitHub is blocked
        for own_jar in sborka.jar sueta-tela.jar zhitel.jar truba.jar; do
            if perl "$WORK/setup.pl" check "$WORK/$own_jar" "$size" "$sha"; then cp "$WORK/$own_jar" "$TEMP/$name"; continue 2; fi
        done
        ok=0
        for try in 1 2 3; do
            case "$url" in
                gh:*) own "${url#gh:}" "$TEMP/$name" ;;
                *) curl -fsSL --connect-timeout 20 --speed-limit 500 --speed-time 25 -A "$AGENT" -o "$TEMP/$name" "$url" ;;
            esac
            if [ -f "$TEMP/$name" ] && perl "$WORK/setup.pl" check "$TEMP/$name" "$size" "$sha"; then ok=1; break; fi
            sleep "$try"
        done
        [ "$ok" = 1 ] || stop "Не получилось скачать $name.
Проверь интернет. Если modrinth.com не открывается, включи VPN и запусти установку ещё раз:
уже скачанное не потеряется. Твои моды и настройки не изменены."
    done 3<"$WORK/files.tsv"

    printf '\nСтавлю моды и настройки…\n'
    memory="$(sysctl -n hw.memsize 2>/dev/null || echo 0)"
    perl "$WORK/setup.pl" install "$DIR" "$SHADER" "$memory" || stop "Установка не закончена. Закрой игру и лаунчер и запусти её ещё раз."

    printf '\nГотово!\n'
    printf '  1. Перезапусти лаунчер.\n  2. Выбери версию %s.\n  3. Запусти игру. Первый запуск дольше обычного.\n\n' "$(perl "$WORK/setup.pl" fabric)"
    printf 'Бег — Shift, присед — Ctrl. Если Ctrl + Пробел переключает язык, отключи это:\n'
    printf 'Системные настройки → Клавиатура → Сочетания клавиш → Источники ввода.\n\n'
}

main "$@"; exit
__PAYLOAD__
