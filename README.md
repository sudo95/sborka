# Сборка Minecraft 26.4.1

Fabric, моды, анимации мобов и шейдер BSL: почти ванильная игра, только красивее, быстрее и удобнее.

Здесь лежит всё, что нужно для обновлений. При запуске игра сама проверяет `latest.txt`
и предлагает обновиться, если вышла новая версия.

- `latest.txt` — номер последней версии и что в ней нового
- `packs/` — настройки, бинды и список модов каждой версии
- `mods/` — наши моды: один показывает обновления и переносит старую карту Xaero в атлас, другой дополняет Laid to Rest, третий показывает товары жителей, четвёртый даёт подзорной трубе удобное управление (это обычные .jar, просто с расширением .zip)
- `source/` — исходный код установщиков и этих модов

Сами моды здесь не хранятся, они скачиваются с [Modrinth](https://modrinth.com) и сверяются по контрольной сумме.
Права на них принадлежат их авторам. Полный список с адресами загрузки есть в каждом архиве из `packs/`, в файле `files.tsv`.

Отдельное спасибо: [Laid to Rest](https://modrinth.com/mod/laid-to-rest) (LegendarySpy), [Peptic's Atlas Map](https://modrinth.com/mod/peptics-atlas-map) (HelluPeptic), [Fresh Animations](https://modrinth.com/resourcepack/fresh-animations) (FreshLX),
[Remove Reloading Screen](https://modrinth.com/mod/rrls) (dima_dencep), [BSL Shaders](https://modrinth.com/shader/bsl-shaders) (Capt Tatsu).
