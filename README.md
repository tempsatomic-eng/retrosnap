# RetroSnap

Винтажная камера для Android на **Camera2 API**, Kotlin, MVVM и Jetpack Compose.
Приложение полностью автономно: в манифесте **нет** `INTERNET`, аналитики,
рекламных SDK и сетевых трекеров.

![Иконка RetroSnap](retrosnap_icon_preview.png)

> Состояние проекта: `assembleDebug`, `lintDebug` и `testDebugUnitTest`
> проходят успешно; шейдеры проверены `glslangValidator`.
> Debug-APK: [`RetroSnap-debug.apk`](RetroSnap-debug.apk).
> Полный UI/UX-разбор и таблица фильтров: [`docs/UI_REDESIGN.md`](docs/UI_REDESIGN.md).
> Проверка на физическом устройстве не выполнялась — в среде сборки нет
> подключённого Android-устройства.

---

## Установка

Версия **1.0.1**.

Последний подписанный APK: [GitHub Releases](https://github.com/tempsatomic-eng/retrosnap/releases/latest).

Репозиторий: [tempsatomic-eng/retrosnap](https://github.com/tempsatomic-eng/retrosnap).

## 1. Что умеет приложение

- **Прямой Camera2**: собственный `CameraDevice`, `CameraCaptureSession`,
  `CaptureRequest`, `ImageReader`; никаких сторонних камерных обёрток.
- **Автоопределение оптики**: опрос `CameraManager.cameraIdList`,
  `getPhysicalCameraIds()` для логических мультикамер, расчёт реального
  35-мм эквивалента по `SENSOR_INFO_PHYSICAL_SIZE` и
  `LENS_INFO_AVAILABLE_FOCAL_LENGTHS`.
- **Динамическая полоса объективов**: только реальные модули (`0.5x`, `1x`,
  `2.9x` и т.д.); под коэффициентом зумирования показано фокусное расстояние
  в миллиметрах (`13 mm`, `24 mm`, `70 mm`). Выбор объектива переключается без
  cross-fade подложки: старый акцент исчезает сразу, неактивные чипы остаются
  на плотной тёмной подложке.
- **Переключение логических/физических модулей**: `OutputConfiguration`
  с `setPhysicalCameraId()`; при неподдерживаемой OEM-конфигурации —
  безопасный цифровой fallback.
- **Real-time OpenGL ES 2.0 превью на TextureView**: EGL-поток,
  `GL_TEXTURE_EXTERNAL_OES`, плёночные шейдеры: зерно, контраст, баланс
  белого, fade, виньетка, soft focus, сепия, halation, хроматическая
  аберрация и эффект прямой вспышки.
- **Превью фильтров (вариант B)**: все карточки — статичные эталонные
  WebP-изображения (32 шт.), поэтому скролл не зависит от камеры. Только
  выбранный фильтр получает live-ячейку GPU 128×128, 5 fps; при недоступности
  GL — статичная картинка. Основной видоискатель остаётся полностью live.
- **Full Resolution JPEG**: максимальный поддерживаемый 4:3 JPEG; тот же
  GLSL-фильтр применяется к полному кадру headless GPU-рендерером с
  тайлингом. При недоступности EGL — CPU-fallback.
- **Пять режимов и 32 пресета**:
  - **DIGICAM** — `COLOR` (7), `B&W` (3), `CCD` (1);
  - **INSTANT** — 5 плёночных пресетов;
  - **OLD POLAROID** — 5 Polaroid-пресетов, WYSIWYG-кадр `1:1`/`1.25:1`,
    ЭФР `35 / 40 / 50 мм` и бумажная карточка;
  - **LARGE FORMAT / PLATE** — 5 исторических процессов, книжные
    `3:4`/`4:5`, ЭФР `55 / 85 / 135 мм`, матовое стекло
    и магниевая анимация; на фронтальной камере — фиксированные 35 мм;
  - **TLR / Плёнка** — 6 пресетов, `1:1`/`4:3`/`3:2`, TLR-видоискатель
    с хромом, ЭФР `24 / 35 / 58 мм`, LEAK/PAPER и быстрый
    механический цикл; на фронтальной камере — фиксированные 35 мм.
  - Режим, пресет, семейство, Polaroid/Large Format параметры и seed
    сохраняются в `SharedPreferences`.
- **Дата как единая система, но с разным характером**: `DATE ON / DATE OFF`
  в шапке работает во всех режимах. DIGICAM — оранжевый LED-штамп,
  INSTANT — машинописная дата в нижнем поле, Polaroid — рукописная дата,
  LARGE FORMAT — каллиграфическая подпись Great Vibes, TLR — курсивная
  дата на плёночном поле. В LARGE FORMAT аппаратная вспышка скрыта.
- **Брендовые водяные знаки**: в INSTANT и OLD POLAROID подпись `Instax` /
  `Polaroid` можно отдельно включить или выключить; она меняется в превью,
  анимации и итоговом JPEG.
- **Единая яркость**: отдельного `VF`-переключателя нет. Видоискатель,
  карточки фильтров и JPEG используют одни и те же `renderSettings`;
  яркость превью PLATE/TLR больше не поднимается отдельно.
- **Дата по нажатию**: тап по водяному знаку открывает три прокручиваемых
  столбика `день / месяц / год` в шрифте и палитре текущего режима.
  `СЕГОДНЯ` сбрасывает override, `ПРИМЕНИТЬ` фиксирует дату. Меняется только
  водяной знак; EXIF DateTime остаётся реальным временем съёмки.
- **Рамка моментального снимка**: квадратный кадр в белой рамке с утолщённым
  нижним полем, подписью `Instax` и датой.
- **Старый Polaroid**: видоискатель показывает только реальное окно кадра —
  всё вне его затемнено до чёрного; окно и финальная карточка используют одну
  геометрию. Рамку и дату можно выключить, формат переключается `1:1 ↔ 1.25:1`.
- **Polaroid-оптика**: при входе в режим автоматически выбирается подходящий
  модуль под 40 мм ЭФР, затем доступны шаги `35 / 40 / 50 мм`; цифровой crop
  учитывается в EXIF `FocalLengthIn35mmFilm`.
- **Анимация проявки**: тёплая засветка 170 мс → проявка 850 мс → улёт карточки
  в миниатюру 330 мс. Анимация не ждёт full-res сохранение, а следующий кадр
  можно снимать сразу после JPEG-callback.
- **Старинное фото / Large Format**: книжное окно `3:4`/`4:5` с честным
  WYSIWYG, матовое стекло с сеткой, оптика `1x 80 / 1.5x 120 / 2x 150 мм`
  (35-мм эквивалент, цифровой crop до 4x), четыре монохромных/сепийных
  процесса. Финальный JPEG — чистый кроп пластины без Polaroid-рамки.
- **Магниевая анимация**: неровная вспышка 300 мс, проявка из негатива
  950 мс, механическое извлечение пластины 380 мс. Shake выполняется
  шейдером, не сдвигает layout и WYSIWYG-окно.
- **TLR / Плёнка**: квадрат `1:1` по умолчанию, опциональные `4:3`/`3:2`,
  сетка матового стекла, ручной выбор ЭФР `24 / 35 / 58 мм`,
  цифровой crop до 4x, LEAK/PAPER, шесть пресетов и быстрый цикл
  «щелчок → полёт»
  (110 + 300 мс) без химической проявки.
- **DIGICAM / INSTANT**: отдельные быстрые анимации. DIGICAM — 90 мс
  импульс, 96 мс scanline и полёт 300 мс (≈396 мс). INSTANT — 120 мс
  импульс, белая instant-рамка с проявкой 470 мс и полётом 300 мс
  (≈890 мс); обе не ждут сохранения полного кадра.
- **MediaStore**: сохранение в `Pictures/RetroSnap` (Scoped Storage на
  Android 10+, legacy-ветка для Android 8–9).
- **EXIF**: `DateTime`, `DateTimeOriginal`, `Make = RetroSnap`,
  `Model = Build.MODEL`, `FocalLength`, `FocalLengthIn35mmFilm`, `Software`,
  `Orientation = 1`, опционально GPS.
- **Фронтальная камера**: зеркальное превью, нормальный (немаркированный)
  JPEG, корректный `JPEG_ORIENTATION`/EXIF.
- **Жизненный цикл**: камера закрывается в `onPause()`, surface освобождается
  при уничтожении `TextureView`; при возврате камера открывается заново.
- **Мятная иконка**: приложенный градиентный фотоаппарат на мягком мятном
  фоне, с отступами от краёв и monochrome-версией для Android 13+.

---

## 2. UI/UX после переработки

Подробная спецификация — в [`docs/UI_REDESIGN.md`](docs/UI_REDESIGN.md).

### Верхняя панель

- Слева — wordmark `RETROSNAP` с акцентной точкой цвета режима.
- Справа — только осмысленные элементы:
  - `FLASH AUTO / ON / OFF` с иконкой;
  - `DATE ON / DATE OFF` с цветным статусом.
- Смена камеры — круглая кнопка справа от затвора.
- Непонятный индикатор батареи удалён.

### Видоискатель

- Верхний и нижний scrim-градиенты усилены для читаемости на светлом кадре.
- **DIGICAM**: `YYYY.MM.DD` в правом нижнем углу, с мягкой тёмной подложкой,
  только при `DATE ON`.
- **INSTANT**: квадратная бумажная рамка с толстым нижним полем, `Instax`
  (можно отключить) и машинописной датой; вне окна кадра превью затемнено
  и обрезано по рамке.
- **OLD POLAROID**: единственное видимое окно кадра в молочной карточке; вне
  окна — чёрное поле. `Polaroid` можно отключить, дата — рукописная. При
  `FRAME OFF` остаётся окно кадра и опциональная рукописная дата; формат
  `1:1` или `1.25:1` меняет и окно, и финальный JPEG.
- **LARGE FORMAT**: портретное окно `3:4`/`4:5` в латунной кромке, вокруг —
  матовое стекло с зерном/виньеткой, опциональная сетка 3×3; никакой белой
  карточки. Всё вне окна — затемнённая матовая поверхность.
- **TLR / Плёнка**: `1:1`/`4:3`/`3:2`, тёмный капюшон с хромом, красной
  точкой и микро-призмой; сетка, LEAK/PAPER; курсивная дата на кадре.
- **PLATE/TLR без отдельного lift**: видоискатель, карточка активного
  фильтра и JPEG используют один `renderSettings`; яркость не расходится.
- **PLATE / TLR / POLAROID**: один ряд фокусных, сверху кратность относительно
  24 мм, снизу ЭФР; объектив подбирается автоматически и доводится цифровым
  зумом до точного угла обзора. Нативные `0.5x/1x/2.9x` остаются только в
  DIGICAM/INSTANT.
- **Фронтальная камера PLATE/TLR**: ряды фокусных/объективов скрыты,
  используется один компактный чип `35 MM` (или фактический ЭФР, если
  фронтальный модуль не позволяет 35). Тыловые селекторы не меняются.

### Нижняя зона

1. Строка метаданных: текущая сторона `REAR / FRONT` и счётчик
   `FRAME 00` или `1:1 · PACK 00`.
2. Чипы объективов: `0.5x` / `13 mm`, `1x` / `24 mm`, `2.9x` / `70 mm`.
   В Polaroid-режиме вместо них — фокусные шаги `35 mm / 40 mm / 50 mm`;
   в Large Format — `1x 80 mm / 1.5x 120 mm / 2x 150 mm`.
3. Контрастный переключатель `DIGICAM / INSTANT / POLAROID / PLATE / TLR`.
4. Для DIGICAM — группы `COLOR / B&W / CCD`; для Polaroid — `1:1`,
   `1.25:1`, `FRAME ON/OFF` и `POLAROID`; для INSTANT — `INSTAX`;
   для Large Format — `3:4`, `4:5`, `GRID ON/OFF`; для TLR — `1:1`,
   `4:3`, `3:2`, `GRID`, `LEAK`, `PAPER`.
5. Горизонтальная лента **живых превью** фильтров.
6. Миниатюра последнего снимка, крупный затвор, без дублирующей подписи
   `24mm FILM`; справа — смена камеры.

Активный фильтр выделяется акцентной рамкой, галочкой и лёгким масштабом.
Неактивные карточки не имеют светлых рамок и приглушены.

### Вспышка

- `OFF` — LED принудительно выключен.
- `AUTO` — LED выключен в превью, строб вспыхивает по решению AE при съёмке.
- `ON` — LED сразу включается как torch в повторяющемся preview-запросе и
  остаётся включённым для кадра. Повторное переключение в `AUTO/OFF` гасит LED
  немедленно.
- Доступность вспышки для физического модуля берётся с логической камеры,
  поэтому переключение на ультраширик больше не отключает кнопку вспышки.

### Цветовые акценты

- **DIGICAM**: янтарный `#E7B56D`, кремовый, оранжевая дата `#FFB84D`.
- **INSTANT**: мятный `#BFE6D5` / `#8DD4B7`, бумага `#F7F3EA`,
  чернила `#5C5346`.
- **OLD POLAROID**: тёплый бумажный `#E2C399`, карточка `#F1E7D5` /
  `#E5D6BF`, чернила `#5C5243`.
- **LARGE FORMAT**: латунь `#C8B08A`, матовое стекло `#14140F`,
  серебро `#B9C0C4`, тёмно-красная safe-light `#5A1410`.
- **TLR**: хром `#C9C4B8`, красный `#B44A3A`, почти чёрный `#0B0C0A`.

---

## 3. Архитектура

```text
UI (Jetpack Compose)
      │  StateFlow<CameraUiState>
      ▼
CameraViewModel (MVVM)
      │  команды/Listener
      ├──────────────► CameraInventoryProvider
      │                  CameraManager + physical IDs
      ├──────────────► Camera2Controller
      │                  HandlerThread, open/session/capture
      ├──────────────► PhotoProcessor
      │                  decode → GPU/CPU look → frame/date
      └──────────────► PhotoSaver
                         MediaStore + EXIF
```

`GlesCameraPreview` не знает о ViewModel: отдаёт Camera2 `Surface` через
колбэк, принимает параметры фильтра/трансформации и раз в 3 секунды отдаёт
нейтральный FBO-снимок для живых превью фильтров.

### 3.1. Обнаружение реальной оптики

Для каждой камеры:

1. Определяется `LENS_FACING` (тыл/фронт).
2. Для логической мультикамеры запрашиваются
   `CameraCharacteristics.getPhysicalCameraIds()`.
3. Для каждого физического сенсора отдельно читаются
   `SENSOR_INFO_PHYSICAL_SIZE` и `LENS_INFO_AVAILABLE_FOCAL_LENGTHS`.
4. Эквивалент 35 мм:

```text
диагональ сенсора = hypot(sensorWidth, sensorHeight)
cropFactor        = 43.266615 / диагональ
ЭФР               = реальное фокусное * cropFactor
```

5. За опорный объектив принимается модуль, ближайший к 26 мм.
6. Относительный зум: `ЭФР(модуля) / ЭФР(опорного)`.
7. Дубликаты по полю зрения удаляются; физические дети логической камеры
   показываются только при реально отличающемся поле зрения.
8. Список сортируется по зуму. Если физического 0.5x нет, кнопки 0.5x нет.

### 3.2. Переключение объективов

- Если физический ID можно открыть напрямую, открывается он.
- Иначе открывается логическая камера, а `OutputConfiguration` превью и JPEG
  помечаются `setPhysicalCameraId(physicalId)`.
- При ошибке конфигурации сессия пересоздаётся на логической камере, включается
  цифровой fallback: `CONTROL_ZOOM_RATIO` (API 30+) или `SCALER_CROP_REGION`.
- Пользователю показывается уведомление, если оптический модуль недоступен.
- Старая сессия всегда закрывается перед открытием новой.

### 3.3. Превью на TextureView

```text
Camera2 ──► Surface(SurfaceTexture OES)
                │  updateTexImage()
                ▼
        EGL-поток: film shader
                │  eglSwapBuffers()
                ▼
        Surface(TextureView SurfaceTexture) ──► экран
```

Фильтр применяется к каждому кадру на GPU без CPU-копий. Дополнительно
рендерится маленький FBO-снимок для ленты фильтров.

### 3.4. Трансформация превью

`SurfaceTexture.getTransformMatrix()` уже содержит поворот сенсора
(`SENSOR_ORIENTATION`) и горизонтальное зеркало фронтальной камеры, поэтому
приложение не повторяет их. В шейдере компенсируется только поворот UI;
`contentRotationDegrees` используется для корректного crop-to-fill.

### 3.5. Full-res пайплайн

1. `ImageReader` максимального 4:3 JPEG.
2. `TEMPLATE_STILL_CAPTURE` + `JPEG_ORIENTATION` + вспышка/AF.
3. JPEG декодируется в ARGB_8888, применяется EXIF-ориентация.
4. Фильтр рендерится через headless EGL pbuffer:
   - тайлы до 2048 px с перекрытием 24 px;
   - те же uniforms, что в превью;
   - `glReadPixels` → сборка итогового Bitmap.
5. При ошибке EGL — детерминированный CPU-fallback.
6. Дата-штамп (DIGICAM), белая рамка (INSTANT), WYSIWYG-карточка Polaroid,
   чистый кроп пластины Large Format или TLR-кроп `1:1`/`4:3`/`3:2`.
7. JPEG quality 94, запись EXIF, `MediaStore`. Для Polaroid/Large Format в
   `FocalLengthIn35mmFilm` пишется фактический ЭФР после цифрового crop.
   Large Format кропает кадр **до** фильтра, чтобы химические края
   соответствовали финальной пластине.
8. Финальный URI отдаётся в UI для миниатюры и просмотра.

---

## 4. Каталог фильтров

### DIGICAM / COLOR

| Пресет | Характер |
|---|---|
| Kodak Portra 400 | Тёплые полутона, мягкий контраст, спокойная кожа |
| Fuji Superia 400 | Живой дневной цвет, холодноватые зелёные тени |
| Kodak Ektar 100 | Насыщенный цвет, глубокий контраст, мелкое зерно |
| Fuji Velvia 50 | Слайдовая плотность, высокая насыщенность |
| CineStill 800T | Холодный tungsten, красное гало вокруг огней |
| Kodachrome 64 | Плотные тёплые красные, архивный слайд |
| Agfa Vista 200 | Прохладный cyan-сдвиг и сочный бытовой цвет |

### DIGICAM / B&W

| Пресет | Характер |
|---|---|
| BW High Contrast | Графичный контраст, крупное зерно |
| Kodak Tri-X 400 | Плотные тени, репортажный контраст |
| Ilford HP5 Plus | Мягкие полутона, классический диапазон |

### DIGICAM / CCD

| Пресет | Характер |
|---|---|
| CCD 2000s | Резкость, хроматическая аберрация, эффект прямой вспышки |

### INSTANT

| Пресет | Характер |
|---|---|
| Polaroid Color 600 | Пастель, приподнятые тени, глубокая виньетка |
| Instax Mini | Светлая пастель, прохладный чистый цвет |
| Instant Warm | Тёплая бумага, мягкий фокус, приподнятый чёрный |
| Sepia Fade | Выцветшая сепия с мягкими краями |
| Cyan Dream | Холодная бирюза, синие тени, сладкая пастель |

### OLD POLAROID

| Пресет | Характер |
|---|---|
| Classic SX-70 / 600 | Мягкий контраст, тёплые телесные тона, выцветшие тени |
| Faded Vintage | Просроченный картридж: песочные и зеленовато-бирюзовые тени |
| Warm Sunset / Golden | Закатный баланс, мягкие блики, уютная плотность |
| Cool Cyan / Shadow | Прохладная циановая химия в тенях при светлых светах |
| B&W Instant | Серебристый винтажный монохром с мягким контрастом |

### LARGE FORMAT / PLATE

| Пресет | Характер |
|---|---|
| Wet Plate / Tintype | Коллодион: кремовые света, шоколадные тени, неровный залив эмульсии |
| Daguerreotype | Серебряная пластина: холодные блики, зеркальный блеск, глубокая плотность |
| Orthochromatic | Красный проваливается в чёрный, голубое небо светлеет |
| Ambrotype / Sepia | Тёплая сепия, молочные света, сильная виньетка |
| Worn Antique / Scuffs and Creases | Редкие мягкие заломы, деликатные потёртости по краям, чистый центр |

### TLR / Плёнка

| Пресет | Характер |
|---|---|
| TLR Classic | Мягкий благородный контраст, объёмные средние тона |
| Reportage Mono | Плотные тени, читаемые света, плёночное зерно |
| 35mm Street / Film | Естественный цвет, спокойный контраст, деликатное зерно |
| Lomo Cross-Process | Кросс-процесс, зелёно-жёлтые света и фиолетово-синие тени |
| Cyanotype | Прусский синий, глубокие тени, светлые голубые света |
| Autochrome | Пастельный ранний цвет с растровой фактурой |

Числовые параметры каждого пресета — в
[`model/Filters.kt`](app/src/main/java/com/retrosnap/model/Filters.kt) и
[`docs/UI_REDESIGN.md`](docs/UI_REDESIGN.md).

---

## 5. Структура проекта

```text
.
├── README.md
├── docs/UI_REDESIGN.md
├── retrosnap_icon_preview.png
├── icon_camera_source.webp
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
├── gradle/wrapper/
├── local.properties            # sdk.dir для текущей среды
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/
        │   ├── drawable/ic_launcher_background.xml
        │   ├── drawable-nodpi/filter_sample.webp
        │   ├── mipmap-*/ic_launcher_foreground.png
        │   ├── mipmap-*/ic_launcher_monochrome.png
        │   ├── mipmap-anydpi*/ic_launcher*.xml
        │   ├── values/{colors,themes,strings}.xml
        │   └── xml/{backup_rules,data_extraction_rules}.xml
        └── java/com/retrosnap/
            ├── MainActivity.kt
            ├── camera/
            │   ├── CameraInventoryProvider.kt
            │   └── Camera2Controller.kt
            ├── gl/
            │   ├── FilterShader.kt
            │   ├── GlesCameraPreview.kt
            │   ├── GpuFilterProcessor.kt
            │   └── CpuFilterProcessor.kt
            ├── model/
            │   ├── CameraModels.kt
            │   ├── Filters.kt
            │   ├── PolaroidOptics.kt
            │   ├── PlateModels.kt
            │   ├── PlateGeometry.kt
            │   ├── PlateOptics.kt
            │   ├── PlateLimits.kt
            │   ├── LargeFormatMath.kt
            │   └── TlrModels.kt
            ├── photo/
            │   ├── PhotoProcessor.kt
            │   ├── PhotoSaver.kt
            │   ├── PhotoNaming.kt
            │   ├── PolaroidCardRenderer.kt
            │   ├── PlateRenderer.kt
            │   └── LocationProvider.kt
            └── ui/
                ├── CameraScreen.kt
                ├── CameraViewModel.kt
                ├── PolaroidUi.kt
                ├── LargeFormatUi.kt
                ├── TlrUi.kt
                ├── FastCaptureUi.kt
                └── theme/Theme.kt
```

---

## 6. Сборка

Требования: JDK 17+, Android SDK Platform 35, Build-Tools 34+.

```bash
# при необходимости поправьте local.properties
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Проверка статики:

```bash
./gradlew :app:lintDebug
./gradlew :app:testDebugUnitTest
```

Gradle 8.7, AGP 8.6.1, Kotlin 2.0.21, Compose BOM 2024.09.03.

---

## 7. Разрешения

| Разрешение | Зачем |
|---|---|
| `CAMERA` | обязательное, Camera2 |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | сохранение в Android 8–9 |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | только для GPS в EXIF; приложение не запрашивает их автоматически |

GPS — осознанно опциональный. Если разрешение выдано через системные
настройки, в EXIF добавляется последняя известная точка. Без разрешения
геометки нет.

`INTERNET` отсутствует. Приложение работает полностью офлайн.

---

## 8. Известные ограничения

1. **OEM-мультикамеры.** Часть прошивок рекламирует физические ID, но не даёт
   открыть их отдельно или создать `OutputConfiguration` с физическим ID.
   Контроллер пересоздаёт логическую сессию и применяет цифровой fallback.
2. **Очень большие сенсоры.** Максимальный JPEG декодируется целиком; при
   OOM выполняется повторное декодирование с `inSampleSize=2`. GPU-пайплайн
   тайлится.
3. **Редкие GPU.** Если headless EGL недоступен, включается CPU-фильтр.
4. **GPS.** Используется последняя известная точка; отдельный GPS-запрос во
   время съёмки не делается, чтобы не задерживать затвор.
5. **Проверка на реальном железе.** В среде разработки не было Android-
   устройства; проверены сборка, unit-тесты, подпись APK, GLSL-валидация и
   Android Lint. Совпадение WYSIWYG-окна и финального JPEG, тайминги
   магниевой анимации и поведение конкретных OEM-камер нужно подтвердить
   на устройстве.
6. **Очень большая Polaroid-карточка.** При нехватке памяти карточка
   сохраняется как cropped-кадр без рамки, чтобы не потерять снимок.
7. **Large Format / TLR CPU-fallback.** При недоступности EGL цвет, сепия,
   ortho, cyanotype, autochrome, cross-process, light leak, зерно и бумажная
   текстура сохраняются; геометрическая дисторсия и field blur остаются
   GPU-only, как и soft focus в текущем fallback.
8. **image_1.png.** Референс отсутствует в рабочем дереве; палитры четырёх
   процессов построены по текстовому описанию. При приложении файла
   корректируются только значения пресетов.
9. **TLR / Плёнка.** Метки `4:3`/`3:2` означают портретные кропы `3:4`/`2:3`
   (как на портретном телефоне); `LEAK`/`PAPER` — необязательные
   render-модификаторы, а не отдельные пресеты. Дата в TLR выжигается
   курсивом на кадре. Интерфейс и тайминги проверены сборкой, тестами и
   GLSL, но не на физическом устройстве.
10. **32-й пресет.** TLR использует enhanced-путь шейдера и тот же
    `plateMutex`, что и Large Format; два тяжёлых кадра обрабатываются
    последовательно.
11. **Единая яркость.** Отдельного preview-only подъёма больше нет:
    видоискатель, карточки фильтров и итоговый JPEG используют одни
    `renderSettings`. Для очень тёмной сцены остаётся системная экспозиция
    камеры.
12. **Шрифты водяных знаков.** Great Vibes (OFL) и Homemade Apple
    (Apache 2.0) лежат в `res/font`; лицензии — в `assets/licenses`.
13. **Экраны и плотности.** Интерфейс рассчитан на портретную ориентацию
    (зафиксирована в manifest), использует `dp/sp`, safe insets, компактный
    режим вкладок при увеличенном шрифте, `FlowRow` для опций и
    прокручиваемый ряд фокусных PLATE. Декодирование всех режимов ограничено
    по heap. Проверено на 320/360/411 dp статически; физические устройства
    с вырезом/планшеты/48 МП нужно проверить вживую.

---

## 9. Соответствие требованиям

| Требование | Реализация |
|---|---|
| Camera2 API, без сторонних камер | `Camera2Controller.kt` |
| Физические ID + логические камеры | `CameraInventoryProvider.kt` |
| 35-мм ЭФР из метаданных | `CameraInventoryProvider.createLens()` |
| Динамические 0.5x/1x/3x | `LensSelector` + `finalizeLenses()` |
| Плавное закрытие/открытие сессии | `Camera2Controller.openInternal()` + scrim |
| Real-time GLES-превью TextureView | `GlesCameraPreview.kt` |
| Превью фильтров | 32 static WebP + live GPU cell 128×128, 5 fps для выбранного |
| Вспышка ON/OFF | `FLASH_MODE_TORCH` в preview + мгновенное обновление repeating request |
| Смена камеры справа от затвора | `CaptureRow` → `Cameraswitch` button |
| Full-res GPU-фильтр | `GpuFilterProcessor.kt` |
| «Мыльница», «Моментальная», «Старый Polaroid», «Старинное фото», «TLR» | `CaptureMode`, `FilterCatalog` |
| Цветная / B&W / CCD / Instant / Polaroid / Plate / TLR | `FilterFamily`, `FilterFamilyTabs` |
| 32 пресета | `FilterCatalog` |
| CineStill halation, CCD aberration/flash | `FilterShader.kt` |
| Оранжевый DATE-штамп DIGICAM | `PhotoProcessor.applyDateStampIfNeeded()` |
| Per-mode даты PLATE/TLR | `DateWatermarkRenderer`, `PlateDateOverlay`, `TlrDateOverlay` |
| Рукописная дата Polaroid | `DateWatermarkRenderer.polaroidTypeface()`, `PolaroidScript` |
| Единая яркость видоискателя/карточек | `renderSettings` в `GlesCameraPreview` и `FilterCard` |
| Водяные знаки Instax/Polaroid | `instantBrandWatermark`, `polaroidBrandWatermark` |
| Белая рамка instant | `PhotoProcessor.buildInstantFrame()` |
| `DATE ON/OFF` и превью даты | `DatePill`, `DateStampOverlay`, `InstantFrameOverlay` |
| Счётчик кадров | `CameraMetaRow`, `CameraUiState.shotCount` |
| WYSIWYG Polaroid-кадр | `PolaroidUi.kt`, `GlesCameraPreview.setFramingRect()`, `glViewport` |
| Polaroid 35/40/50 мм | `PolaroidOptics.kt`, `Camera2Controller.setZoomRatio()` |
| Polaroid-рамка/дата | `PolaroidCardRenderer.kt`, `PolaroidViewfinderOverlay` |
| Анимация проявки | `PolaroidCaptureOverlay` + `PolaroidDevelopingCard` |
| Large Format WYSIWYG | `LargeFormatUi.kt`, `LargeFormatViewfinderOverlay`, `GroundGlassBackdrop` |
| Large Format оптика 55/85/135 | `PlateOptics.kt`, `Camera2Controller.setZoomRatio()` |
| Магниевая анимация | `LargeFormatCaptureOverlay` + `PlateDevelopCard` |
| 5 исторических процессов | `FilterCatalog.largeFormatPresets`, `FilterShader.applyLargeFormat` |
| TLR WYSIWYG/капюшон | `TlrUi.kt`, `TlrHoodBackdrop`, `TlrViewfinderOverlay` |
| TLR оптика 24/35/58 | `TlrModels.kt`, `TlrOptics`, `Camera2Controller.setZoomRatio()` |
| Превью PLATE/TLR | эталонные кадры из ТЗ, 32 WebP + live выбранного |
| Фронтальные PLATE/TLR 35 мм | `FrontOptics`, `CameraUiState.plateEffectiveTargetMm/tlrEffectiveTargetMm`, `FrontFocalPill` |
| TLR шесть пресетов | `FilterCatalog.tlrPresets`, `uTlrA` в `FilterShader` |
| Быстрый цикл TLR | `TlrCaptureOverlay` (110 + 300 мс) |
| Анимация DIGICAM | `FastCaptureOverlay` / `DigitalFlightCard` (90 + 96 + 300 мс) |
| Анимация INSTANT | `FastCaptureOverlay` / `InstantFlightCard` (120 + 470 + 300 мс) |
| Минималистичный UI | `CameraScreen.kt` |
| CAMERA permission | `CameraRoute` |
| MediaStore `Pictures/RetroSnap` | `PhotoSaver.saveScoped()` |
| EXIF Make/Model/Date/Focal/GPS | `PhotoSaver.writeExif()` |
| Фронт: зеркало в превью, нормальный JPEG | SurfaceTexture transform + `JPEG_ORIENTATION` |
| Закрытие камеры в onPause | `CameraViewModel.onPaused()` → `controller.stop()` |
| Автономность / без трекеров | нет `INTERNET`, нет сторонних SDK |
| Мятная иконка с отступами | `ic_launcher_background.xml` + `ic_launcher_foreground.png` |


## Обновления

Приложение проверяет последний публичный релиз GitHub:

`https://github.com/tempsatomic-eng/retrosnap/releases`

Проверка выполняется не чаще раза в 12 часов. При наличии новой версии
показывается диалог со ссылкой на APK/релиз. Автоматической установки нет:
файл скачивается браузером. Для проверки нужен `INTERNET`; аналитики и
трекеров нет.

Публикация нового релиза — тег `vX.Y.Z`; GitHub Actions соберёт подписанный
APK и приложит его к релизу. Инструкция: `docs/RELEASE.md`.
