# PiPolice

[![Paper](https://img.shields.io/badge/Paper-26.2-2f6fb3?style=flat-square)](https://papermc.io/)
![Minecraft](https://img.shields.io/badge/Minecraft-26.2-3fa34d?style=flat-square)
![Java](https://img.shields.io/badge/Java-21-orange?style=flat-square)
![Version](https://img.shields.io/badge/version-2.0.0-blue?style=flat-square)

Полиция на сервере: аресты с наручниками, удержание игрока рядом с офицером и замки на медные сундуки. Визуал наручников выполнен на чистом API, ограничения задержанного и логирование настраиваются.

[Скачать последний релиз](https://github.com/InkVortexOff/PiPolice/releases/latest) · [Все релизы](https://github.com/InkVortexOff/PiPolice/releases) · [Сообщить о проблеме](https://github.com/InkVortexOff/PiPolice/issues)

## Возможности

- **Арест и освобождение** — `/arest`, `/unarest`; задержанный не может далеко отходить от офицера, ломать, ставить, атаковать и телепортироваться.
- **Визуал наручников** — железные прутья в руках, невидимые стойки, без «текущего» визуала.
- **Офицерский набор** — `/pipolice get` выдаёт наручники и ключ.
- **Замки на медные сундуки** — отдельный конфиг `config_PiChest.yml`: предмет-замок, отмычка (шанс 5%), рецепты.
- **Радар, дубинка и слезоточивый газ** — права `pipolice.radar`, `pipolice.baton`, `pipolice.gas`.
- **Иммунитет** — право `pipolice.bypass` защищает от ареста.
- **Логирование** — действия полиции пишутся в лог.
- **Гибкие настройки** — радиус ареста, интервал проверки, звуки, частицы, ограничения, слепота, тайтлы.

## Команды

| Команда | Описание |
| --- | --- |
| `/arest <ник>` | Арестовать игрока |
| `/unarest [ник]` | Снять арест (свой — без аргумента) |
| `/pipolice get` | Получить наручники и ключ |
| `/pipolice reload` | Перезагрузить конфигурацию |

## Права

| Право | Назначение |
| --- | --- |
| `pipolice.arest` | Разрешение на арест |
| `pipolice.unarest` | Снятие своего ареста |
| `pipolice.unarest.others` | Снятие чужого ареста |
| `pipolice.arest.ignore-distance` | Арест без проверки расстояния |
| `pipolice.getitems` | Получить наручники и ключ |
| `pipolice.reload` | Перезагрузить конфигурацию |
| `pipolice.lock` | Запирать сундуки |
| `pipolice.lock.break` | Снимать/взламывать чужие замки |
| `pipolice.bypass` | Игрок не может быть арестован |
| `pipolice.radar` | Использование полицейского радара |
| `pipolice.baton` | Использование дубинки |
| `pipolice.gas` | Использование слезоточивого газа |

## Установка

1. Скачайте `PiPolice-2.0.0.jar` со страницы релизов.
2. Положите jar в папку `plugins/` сервера Paper.
3. Установите библиотеку [PiLib](https://github.com/InkVortexOff/PiLib).
4. Настройте `plugins/PiPolice/config.yml` и `config_PiChest.yml`.

## Конфигурация

```yaml
arest-radius: 3.0
check-interval-seconds: 0.1

restrictions:
  can-break: false
  can-place: false
  can-interact: false
  can-attack: false
  can-drop: false
  can-pickup: false
  can-teleport: false
```

Замки на сундуки настраиваются в `config_PiChest.yml`: предмет-замок, отмычка (`chest-lockpick`, шанс взлома 5%), рецепты.

## Сборка из исходников

```bash
mvn clean package
```

Готовый jar появится в `target/PiPolice.jar`. Перед сборкой установите `pi-lib` (`mvn install`).

## Автор

Разработано студией **InkVortexOff** — автор **f1xal**.

## Лицензия

MIT — см. файл [LICENSE](LICENSE).
