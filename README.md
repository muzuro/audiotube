# AudioTube

Android-приложение, которое играет **только звук** с видео YouTube — как музыкальный плеер.

## Возможности

- «Поделиться» из приложения YouTube → сразу играет аудио
- Вставка ссылки вручную (youtube.com/watch, youtu.be, shorts, live, music.youtube.com)
- Фоновое воспроизведение с медиа-уведомлением (play/pause/seek)
- Звук играет при выключенном экране
- Буфер 5 минут вперёд — при обрыве сети звук продолжает играть
- Автовосстановление после истечения ссылки на поток (googlevideo-ссылки живут ~6 часов)
- Пауза при отключении наушников, аудио-фокус

## Как это работает

- [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) — метаданные и прямой URL аудиопотока (M4A/Opus, максимальный битрейт)
- [Media3 / ExoPlayer](https://developer.android.com/media/media3) + `MediaSessionService` — воспроизведение и foreground-уведомление
- Один OkHttp-клиент на всё: извлечение, плеер, обложки
- Jetpack Compose (Material 3), Kotlin

## Сборка

```bash
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Требуется Android SDK 36, JDK 17. Min SDK 26 (Android 8.0).

## Тесты

```bash
./gradlew :app:testDebugUnitTest
```

## Лицензия и использование

Проект использует NewPipe Extractor (GPLv3). Приложение предназначено для личного использования; извлечение потоков нарушает ToS YouTube — не публикуйте APK в магазинах приложений.
