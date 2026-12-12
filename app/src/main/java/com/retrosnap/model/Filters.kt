package com.retrosnap.model

import java.util.Locale

/**
 * Uniform values consumed by both the realtime OpenGL preview shader and the
 * offscreen full-resolution shader. Keeping one model guarantees that what the
 * viewfinder shows is what gets written to the JPEG.
 */
data class FilterSettings(
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0.2f,
    val grain: Float = 0.12f,
    val softFocus: Float = 0f,
    val sepia: Float = 0f,
    val shadowR: Float = 1f,
    val shadowG: Float = 1f,
    val shadowB: Float = 1f,
    val shadowStrength: Float = 0f,
    val highlightWarmth: Float = 0f,
    /** Soft red bloom around very bright highlights, used by CineStill. */
    val halation: Float = 0f,
    /** Radial RGB separation, used by the CCD 2000s look. */
    val aberration: Float = 0f,
    /** Centre hotspot that mimics a small on-camera flash. */
    val flash: Float = 0f,
    /** Barrel (positive) / pincushion (negative) glass distortion. */
    val distortion: Float = 0f,
    /** Corner softness: sharp centre, soft field edges. */
    val fieldSoftness: Float = 0f,
    /** Blend to a weighted monochrome image before saturation. */
    val monochrome: Float = 0f,
    /** 0 = modern Rec.709 luma, 1 = historical orthochromatic response. */
    val orthoMix: Float = 0f,
    /** Low-frequency glass/emulsion mottling. */
    val plateTexture: Float = 0f,
    /** Sparse, soft fold/crease lines with a light/dark edge. */
    val plateCreases: Float = 0f,
    /** Delicate, mostly edge-weighted surface scuffs. */
    val plateScuffs: Float = 0f,
    /** Chemical tide marks and uneven emulsion pour. */
    val plateStains: Float = 0f,
    /** Hairline scratches. */
    val plateScratches: Float = 0f,
    /** Dust and silver specks. */
    val plateDust: Float = 0f,
    /** Dark clumps caused by silver starvation. */
    val silverStarvation: Float = 0f,
    /** Daguerreotype metallic highlight sheen. */
    val metallicSheen: Float = 0f,
    /** Warm edge light leak, mainly for Lomo cross-process. */
    val lightLeak: Float = 0f,
    /** Cross-process green-yellow / purple-blue colour shift. */
    val crossProcess: Float = 0f,
    /** Prussian-blue cyanotype toning. */
    val cyanotype: Float = 0f,
    /** Pastel early-colour autochrome treatment with fine raster grain. */
    val autochrome: Float = 0f
)

enum class FilterFamily(val label: String) {
    COLOR("COLOR"),
    BW("B&W"),
    CCD("CCD"),
    INSTANT("INSTANT"),
    POLAROID("POLAROID"),
    PLATE("PLATE"),
    TLR("TLR")
}

data class FilmPreset(
    val id: String,
    val name: String,
    val shortName: String,
    val mode: CaptureMode,
    val family: FilterFamily,
    val character: String,
    val settings: FilterSettings
)

object FilterCatalog {

    val digicamPresets: List<FilmPreset> = listOf(
        FilmPreset(
            id = "portra400",
            name = "Kodak Portra 400",
            shortName = "Portra 400",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.COLOR,
            character = "Тёплые полутона, мягкий контраст, спокойная кожа",
            settings = FilterSettings(
                exposure = 0.04f,
                contrast = 0.92f,
                saturation = 0.94f,
                warmth = 0.20f,
                tint = 0.015f,
                fade = 0.10f,
                vignette = 0.14f,
                grain = 0.22f,
                softFocus = 0.04f,
                highlightWarmth = 0.08f
            )
        ),
        FilmPreset(
            id = "superia400",
            name = "Fuji Superia 400",
            shortName = "Superia 400",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.COLOR,
            character = "Живой дневной цвет, холодноватые зелёные тени",
            settings = FilterSettings(
                exposure = 0.02f,
                contrast = 1.06f,
                saturation = 1.13f,
                warmth = -0.04f,
                tint = 0.05f,
                fade = 0.04f,
                vignette = 0.20f,
                grain = 0.24f,
                shadowR = 0.88f,
                shadowG = 1.02f,
                shadowB = 0.98f,
                shadowStrength = 0.22f
            )
        ),
        FilmPreset(
            id = "ektar100",
            name = "Kodak Ektar 100",
            shortName = "Ektar 100",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.COLOR,
            character = "Насыщенный цвет, глубокий контраст, очень мелкое зерно",
            settings = FilterSettings(
                exposure = -0.01f,
                contrast = 1.22f,
                saturation = 1.34f,
                warmth = 0.02f,
                tint = -0.01f,
                fade = 0.0f,
                vignette = 0.20f,
                grain = 0.08f,
                highlightWarmth = 0.04f
            )
        ),
        FilmPreset(
            id = "velvia50",
            name = "Fuji Velvia 50",
            shortName = "Velvia 50",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.COLOR,
            character = "Слайдовая плотность, высокий контраст и насыщенность",
            settings = FilterSettings(
                exposure = -0.03f,
                contrast = 1.18f,
                saturation = 1.42f,
                warmth = 0.02f,
                tint = -0.01f,
                fade = 0.02f,
                vignette = 0.26f,
                grain = 0.16f
            )
        ),
        FilmPreset(
            id = "cinestill800t",
            name = "CineStill 800T",
            shortName = "CineStill 800T",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.COLOR,
            character = "Холодный tungsten-баланс и красное гало вокруг огней",
            settings = FilterSettings(
                exposure = 0.04f,
                contrast = 0.98f,
                saturation = 1.02f,
                warmth = -0.26f,
                tint = 0.02f,
                fade = 0.08f,
                vignette = 0.30f,
                grain = 0.22f,
                softFocus = 0.05f,
                halation = 0.60f,
                shadowR = 0.82f,
                shadowG = 0.94f,
                shadowB = 1.10f,
                shadowStrength = 0.35f
            )
        ),
        FilmPreset(
            id = "kodachrome64",
            name = "Kodachrome 64",
            shortName = "Kodachrome",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.COLOR,
            character = "Плотные тёплые красные, архивный слайд",
            settings = FilterSettings(
                exposure = 0.0f,
                contrast = 1.12f,
                saturation = 1.16f,
                warmth = 0.26f,
                tint = -0.02f,
                fade = 0.04f,
                vignette = 0.28f,
                grain = 0.18f,
                highlightWarmth = 0.12f
            )
        ),
        FilmPreset(
            id = "vista200",
            name = "Agfa Vista 200",
            shortName = "Vista 200",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.COLOR,
            character = "Прохладный cyan-сдвиг и сочный бытовой цвет",
            settings = FilterSettings(
                exposure = 0.02f,
                contrast = 1.0f,
                saturation = 1.10f,
                warmth = -0.12f,
                tint = 0.05f,
                fade = 0.06f,
                vignette = 0.20f,
                grain = 0.26f
            )
        ),
        FilmPreset(
            id = "bw_high",
            name = "BW High Contrast",
            shortName = "BW High",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.BW,
            character = "Графичный чёрно-белый контраст с крупным зерном",
            settings = FilterSettings(
                exposure = -0.04f,
                contrast = 1.34f,
                saturation = 0f,
                fade = 0f,
                vignette = 0.38f,
                grain = 0.38f
            )
        ),
        FilmPreset(
            id = "trix400",
            name = "Kodak Tri-X 400",
            shortName = "Tri-X 400",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.BW,
            character = "Плотные тени, репортажный контраст, выраженное зерно",
            settings = FilterSettings(
                exposure = -0.04f,
                contrast = 1.28f,
                saturation = 0f,
                fade = 0.01f,
                vignette = 0.35f,
                grain = 0.46f
            )
        ),
        FilmPreset(
            id = "ilfordhp5",
            name = "Ilford HP5 Plus",
            shortName = "Ilford HP5",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.BW,
            character = "Мягкие полутона, классический документальный диапазон",
            settings = FilterSettings(
                exposure = 0.02f,
                contrast = 1.02f,
                saturation = 0f,
                fade = 0.07f,
                vignette = 0.26f,
                grain = 0.34f,
                shadowR = 0.98f,
                shadowG = 0.98f,
                shadowB = 0.98f,
                shadowStrength = 0.10f
            )
        ),
        FilmPreset(
            id = "ccd2000s",
            name = "CCD 2000s",
            shortName = "CCD 2000s",
            mode = CaptureMode.DIGICAM,
            family = FilterFamily.CCD,
            character = "Резкий цифровой контраст, хроматика и эффект вспышки",
            settings = FilterSettings(
                exposure = 0.05f,
                contrast = 1.16f,
                saturation = 0.92f,
                warmth = -0.08f,
                tint = -0.01f,
                fade = 0.01f,
                vignette = 0.14f,
                grain = 0.12f,
                highlightWarmth = 0.06f,
                aberration = 0.55f,
                flash = 0.38f
            )
        )
    )

    val instantPresets: List<FilmPreset> = listOf(
        FilmPreset(
            id = "polaroid600",
            name = "Polaroid Color 600",
            shortName = "Polaroid 600",
            mode = CaptureMode.INSTANT,
            family = FilterFamily.INSTANT,
            character = "Пастель, приподнятые тени, глубокая виньетка",
            settings = FilterSettings(
                exposure = 0.08f,
                contrast = 0.82f,
                saturation = 0.86f,
                warmth = 0.13f,
                tint = 0.01f,
                fade = 0.22f,
                vignette = 0.55f,
                grain = 0.18f,
                softFocus = 0.28f,
                shadowR = 0.82f,
                shadowG = 0.94f,
                shadowB = 1.08f,
                shadowStrength = 0.34f
            )
        ),
        FilmPreset(
            id = "instaxmini",
            name = "Instax Mini",
            shortName = "Instax Mini",
            mode = CaptureMode.INSTANT,
            family = FilterFamily.INSTANT,
            character = "Светлая пастель, прохладный чистый цвет",
            settings = FilterSettings(
                exposure = 0.18f,
                contrast = 0.88f,
                saturation = 1.04f,
                warmth = -0.05f,
                tint = 0.04f,
                fade = 0.16f,
                vignette = 0.32f,
                grain = 0.12f,
                softFocus = 0.18f,
                shadowR = 0.92f,
                shadowG = 1.02f,
                shadowB = 1.03f,
                shadowStrength = 0.18f
            )
        ),
        FilmPreset(
            id = "instantwarm",
            name = "Instant Warm",
            shortName = "Instant Warm",
            mode = CaptureMode.INSTANT,
            family = FilterFamily.INSTANT,
            character = "Тёплая бумага, мягкий фокус и приподнятый чёрный",
            settings = FilterSettings(
                exposure = 0.12f,
                contrast = 0.88f,
                saturation = 0.98f,
                warmth = 0.22f,
                tint = 0.02f,
                fade = 0.22f,
                vignette = 0.42f,
                grain = 0.15f,
                softFocus = 0.22f,
                shadowR = 1.04f,
                shadowG = 0.94f,
                shadowB = 0.83f,
                shadowStrength = 0.18f,
                highlightWarmth = 0.08f
            )
        ),
        FilmPreset(
            id = "sepiafade",
            name = "Sepia Fade",
            shortName = "Sepia Fade",
            mode = CaptureMode.INSTANT,
            family = FilterFamily.INSTANT,
            character = "Выцветшая сепия с мягкими краями",
            settings = FilterSettings(
                exposure = 0.04f,
                contrast = 0.80f,
                saturation = 0.42f,
                warmth = 0.18f,
                fade = 0.25f,
                vignette = 0.50f,
                grain = 0.26f,
                softFocus = 0.16f,
                sepia = 0.82f,
                shadowR = 1.02f,
                shadowG = 0.91f,
                shadowB = 0.76f,
                shadowStrength = 0.22f
            )
        ),
        FilmPreset(
            id = "cyandream",
            name = "Cyan Dream",
            shortName = "Cyan Dream",
            mode = CaptureMode.INSTANT,
            family = FilterFamily.INSTANT,
            character = "Холодная бирюза, синие тени и сладкая пастель",
            settings = FilterSettings(
                exposure = 0.10f,
                contrast = 0.86f,
                saturation = 0.74f,
                warmth = -0.36f,
                tint = -0.05f,
                fade = 0.20f,
                vignette = 0.46f,
                grain = 0.20f,
                softFocus = 0.20f,
                shadowR = 0.76f,
                shadowG = 0.93f,
                shadowB = 1.12f,
                shadowStrength = 0.40f
            )
        )
    )

    val polaroidPresets: List<FilmPreset> = listOf(
        FilmPreset(
            id = "polaroid_sx70",
            name = "Classic SX-70 / 600",
            shortName = "Classic SX-70",
            mode = CaptureMode.OLD_POLAROID,
            family = FilterFamily.POLAROID,
            character = "Мягкий контраст, тёплые телесные тона и выцветшие тени",
            settings = FilterSettings(
                exposure = 0.06f,
                contrast = 0.86f,
                saturation = 0.92f,
                warmth = 0.18f,
                tint = 0.01f,
                fade = 0.24f,
                vignette = 0.34f,
                grain = 0.14f,
                softFocus = 0.22f,
                shadowR = 1.02f,
                shadowG = 0.96f,
                shadowB = 0.86f,
                shadowStrength = 0.18f,
                highlightWarmth = 0.06f
            )
        ),
        FilmPreset(
            id = "polaroid_faded",
            name = "Faded Vintage",
            shortName = "Faded Vintage",
            mode = CaptureMode.OLD_POLAROID,
            family = FilterFamily.POLAROID,
            character = "Просроченный картридж: песочные и зеленовато-бирюзовые тени",
            settings = FilterSettings(
                exposure = 0.10f,
                contrast = 0.78f,
                saturation = 0.68f,
                warmth = 0.03f,
                tint = 0.06f,
                fade = 0.32f,
                vignette = 0.40f,
                grain = 0.22f,
                softFocus = 0.16f,
                shadowR = 0.88f,
                shadowG = 1.02f,
                shadowB = 0.98f,
                shadowStrength = 0.30f
            )
        ),
        FilmPreset(
            id = "polaroid_sunset",
            name = "Warm Sunset / Golden",
            shortName = "Warm Sunset",
            mode = CaptureMode.OLD_POLAROID,
            family = FilterFamily.POLAROID,
            character = "Тёплый закатный баланс, мягкие блики и уютная плотность",
            settings = FilterSettings(
                exposure = 0.04f,
                contrast = 0.94f,
                saturation = 1.06f,
                warmth = 0.34f,
                tint = 0.02f,
                fade = 0.12f,
                vignette = 0.28f,
                grain = 0.15f,
                softFocus = 0.08f,
                highlightWarmth = 0.13f,
                shadowR = 1.04f,
                shadowG = 0.95f,
                shadowB = 0.82f,
                shadowStrength = 0.20f
            )
        ),
        FilmPreset(
            id = "polaroid_cyan",
            name = "Cool Cyan / Shadow",
            shortName = "Cool Cyan",
            mode = CaptureMode.OLD_POLAROID,
            family = FilterFamily.POLAROID,
            character = "Прохладная циановая химия в тенях при светлых светах",
            settings = FilterSettings(
                exposure = 0.04f,
                contrast = 0.90f,
                saturation = 0.82f,
                warmth = -0.30f,
                tint = -0.02f,
                fade = 0.20f,
                vignette = 0.36f,
                grain = 0.18f,
                softFocus = 0.14f,
                shadowR = 0.78f,
                shadowG = 0.98f,
                shadowB = 1.14f,
                shadowStrength = 0.38f
            )
        ),
        FilmPreset(
            id = "polaroid_bw",
            name = "B&W Instant",
            shortName = "B&W Instant",
            mode = CaptureMode.OLD_POLAROID,
            family = FilterFamily.POLAROID,
            character = "Серебристый винтажный монохром с мягким контрастом",
            settings = FilterSettings(
                exposure = 0.05f,
                contrast = 0.90f,
                saturation = 0f,
                fade = 0.20f,
                vignette = 0.32f,
                grain = 0.34f,
                softFocus = 0.10f,
                shadowR = 0.98f,
                shadowG = 0.98f,
                shadowB = 0.98f,
                shadowStrength = 0.08f
            )
        )
    )

    val largeFormatPresets: List<FilmPreset> = listOf(
        FilmPreset(
            id = "wetplate",
            name = "Wet Plate / Tintype",
            shortName = "Wet Plate",
            mode = CaptureMode.LARGE_FORMAT,
            family = FilterFamily.PLATE,
            character = "Коллодион: кремовые света, шоколадные тени, неровный залив эмульсии",
            settings = FilterSettings(
                exposure = 0f,
                contrast = 1.20f,
                saturation = 0f,
                fade = 0.05f,
                vignette = 0.52f,
                grain = 0.30f,
                softFocus = 0.12f,
                sepia = 0.30f,
                shadowR = 1.06f,
                shadowG = 0.96f,
                shadowB = 0.82f,
                shadowStrength = 0.32f,
                highlightWarmth = 0.10f,
                halation = 0.08f,
                distortion = 0.012f,
                fieldSoftness = 0.30f,
                monochrome = 1f,
                orthoMix = 0.85f,
                plateTexture = 0.55f,
                plateStains = 0.45f,
                plateScratches = 0.30f,
                plateDust = 0.35f,
                silverStarvation = 0.15f,
                metallicSheen = 0.05f
            )
        ),
        FilmPreset(
            id = "daguerreotype",
            name = "Daguerreotype",
            shortName = "Daguerreotype",
            mode = CaptureMode.LARGE_FORMAT,
            family = FilterFamily.PLATE,
            character = "Серебряная пластина: холодные блики, зеркальный блеск, глубокая плотность",
            settings = FilterSettings(
                exposure = -0.04f,
                contrast = 1.32f,
                saturation = 0f,
                fade = 0.02f,
                vignette = 0.46f,
                grain = 0.08f,
                softFocus = 0.06f,
                sepia = 0.08f,
                shadowR = 0.84f,
                shadowG = 0.92f,
                shadowB = 1.08f,
                shadowStrength = 0.50f,
                halation = 0.15f,
                distortion = 0.008f,
                fieldSoftness = 0.16f,
                monochrome = 1f,
                orthoMix = 0.55f,
                plateTexture = 0.25f,
                plateStains = 0.08f,
                plateScratches = 0.12f,
                plateDust = 0.22f,
                silverStarvation = 0.10f,
                metallicSheen = 0.65f
            )
        ),
        FilmPreset(
            id = "ortho",
            name = "Orthochromatic",
            shortName = "Ortho",
            mode = CaptureMode.LARGE_FORMAT,
            family = FilterFamily.PLATE,
            character = "Ортохром: красный проваливается в чёрный, голубое небо светлеет",
            settings = FilterSettings(
                exposure = 0f,
                contrast = 1.28f,
                saturation = 0f,
                fade = 0.03f,
                vignette = 0.30f,
                grain = 0.42f,
                softFocus = 0.05f,
                sepia = 0f,
                distortion = 0.005f,
                fieldSoftness = 0.10f,
                monochrome = 1f,
                orthoMix = 1f,
                plateTexture = 0.15f,
                plateStains = 0.05f,
                plateScratches = 0.05f,
                plateDust = 0.10f,
                silverStarvation = 0.05f,
                metallicSheen = 0f
            )
        ),
        FilmPreset(
            id = "ambrotype",
            name = "Ambrotype / Sepia",
            shortName = "Ambrotype",
            mode = CaptureMode.LARGE_FORMAT,
            family = FilterFamily.PLATE,
            character = "Амбротип: тёплая сепия, молочные света, сильная виньетка",
            settings = FilterSettings(
                exposure = 0.06f,
                contrast = 0.94f,
                saturation = 0f,
                fade = 0.16f,
                vignette = 0.48f,
                grain = 0.24f,
                softFocus = 0.24f,
                sepia = 0.62f,
                shadowR = 1.04f,
                shadowG = 0.92f,
                shadowB = 0.74f,
                shadowStrength = 0.38f,
                highlightWarmth = 0.18f,
                halation = 0.05f,
                distortion = 0.014f,
                fieldSoftness = 0.38f,
                monochrome = 1f,
                orthoMix = 0.75f,
                plateTexture = 0.42f,
                plateStains = 0.30f,
                plateScratches = 0.22f,
                plateDust = 0.28f,
                silverStarvation = 0.20f,
                metallicSheen = 0f
            )
        ),
        FilmPreset(
            id = "plate_worn",
            name = "Worn Antique / Scuffs and Creases",
            shortName = "Worn Antique",
            mode = CaptureMode.LARGE_FORMAT,
            family = FilterFamily.PLATE,
            character = "Gentle emulsion creases and scuffs, with a clean center",
            settings = FilterSettings(
                exposure = 0.03f,
                contrast = 0.98f,
                saturation = 0f,
                fade = 0.08f,
                vignette = 0.22f,
                grain = 0.14f,
                softFocus = 0.06f,
                sepia = 0.22f,
                shadowR = 1.02f,
                shadowG = 0.96f,
                shadowB = 0.86f,
                shadowStrength = 0.18f,
                highlightWarmth = 0.06f,
                distortion = 0.002f,
                fieldSoftness = 0.10f,
                monochrome = 1f,
                orthoMix = 0.35f,
                plateTexture = 0.10f,
                plateCreases = 0.30f,
                plateScuffs = 0.28f,
                plateStains = 0.06f,
                plateScratches = 0.02f,
                plateDust = 0.02f,
                silverStarvation = 0.04f,
                metallicSheen = 0f
            )
        )
    )

    val tlrPresets: List<FilmPreset> = listOf(
        FilmPreset(
            id = "tlr_classic",
            name = "TLR Classic",
            shortName = "TLR Classic",
            mode = CaptureMode.TLR_FILM,
            family = FilterFamily.TLR,
            character = "Мягкий благородный контраст и объёмная пластика средних тонов",
            settings = FilterSettings(
                exposure = 0.02f,
                contrast = 0.94f,
                saturation = 0.92f,
                warmth = 0.10f,
                tint = 0.01f,
                fade = 0.05f,
                vignette = 0.28f,
                grain = 0.18f,
                softFocus = 0.18f,
                shadowR = 1.02f,
                shadowG = 0.98f,
                shadowB = 0.92f,
                shadowStrength = 0.12f,
                highlightWarmth = 0.05f,
                distortion = 0.003f,
                fieldSoftness = 0.15f
            )
        ),
        FilmPreset(
            id = "tlr_reportage",
            name = "Reportage Mono",
            shortName = "Reportage",
            mode = CaptureMode.TLR_FILM,
            family = FilterFamily.TLR,
            character = "Плотные тени, читаемые света и крупное плёночное зерно",
            settings = FilterSettings(
                exposure = 0f,
                contrast = 1.28f,
                saturation = 0f,
                fade = 0.02f,
                vignette = 0.32f,
                grain = 0.42f,
                softFocus = 0.05f,
                monochrome = 1f,
                orthoMix = 0.20f,
                shadowR = 0.98f,
                shadowG = 0.98f,
                shadowB = 1.02f,
                shadowStrength = 0.25f,
                distortion = 0.002f,
                fieldSoftness = 0.10f
            )
        ),
        FilmPreset(
            id = "tlr_street",
            name = "35mm Street / Film",
            shortName = "Street",
            mode = CaptureMode.TLR_FILM,
            family = FilterFamily.TLR,
            character = "Естественный плёночный цвет, спокойный контраст, деликатное зерно",
            settings = FilterSettings(
                exposure = 0.01f,
                contrast = 1.02f,
                saturation = 0.98f,
                warmth = 0.02f,
                tint = 0.01f,
                fade = 0.03f,
                vignette = 0.16f,
                grain = 0.22f,
                softFocus = 0.04f,
                distortion = 0.002f,
                fieldSoftness = 0.08f
            )
        ),
        FilmPreset(
            id = "tlr_lomo",
            name = "Lomo Cross-Process",
            shortName = "Lomo X-Pro",
            mode = CaptureMode.TLR_FILM,
            family = FilterFamily.TLR,
            character = "Кросс-процесс: зелёно-жёлтые света, фиолетово-синие тени",
            settings = FilterSettings(
                exposure = 0.02f,
                contrast = 1.18f,
                saturation = 1.25f,
                warmth = 0.04f,
                fade = 0.02f,
                vignette = 0.55f,
                grain = 0.28f,
                softFocus = 0.06f,
                crossProcess = 0.85f,
                distortion = 0.008f,
                fieldSoftness = 0.18f
            )
        ),
        FilmPreset(
            id = "tlr_cyanotype",
            name = "Cyanotype",
            shortName = "Cyanotype",
            mode = CaptureMode.TLR_FILM,
            family = FilterFamily.TLR,
            character = "Прусский синий: глубокие тени и светлые голубые света",
            settings = FilterSettings(
                exposure = 0.01f,
                contrast = 0.95f,
                saturation = 0f,
                fade = 0.03f,
                vignette = 0.38f,
                grain = 0.18f,
                softFocus = 0.08f,
                monochrome = 1f,
                cyanotype = 0.95f,
                distortion = 0.003f,
                fieldSoftness = 0.12f
            )
        ),
        FilmPreset(
            id = "tlr_autochrome",
            name = "Autochrome",
            shortName = "Autochrome",
            mode = CaptureMode.TLR_FILM,
            family = FilterFamily.TLR,
            character = "Пастельный ранний цвет с деликатной растровой фактурой",
            settings = FilterSettings(
                exposure = 0.03f,
                contrast = 0.88f,
                saturation = 0.62f,
                warmth = 0.04f,
                fade = 0.08f,
                vignette = 0.35f,
                grain = 0.26f,
                softFocus = 0.22f,
                autochrome = 0.90f,
                distortion = 0.003f,
                fieldSoftness = 0.15f
            )
        )
    )

    fun presetsFor(mode: CaptureMode): List<FilmPreset> = when (mode) {
        CaptureMode.DIGICAM -> digicamPresets
        CaptureMode.INSTANT -> instantPresets
        CaptureMode.OLD_POLAROID -> polaroidPresets
        CaptureMode.LARGE_FORMAT -> largeFormatPresets
        CaptureMode.TLR_FILM -> tlrPresets
    }

    fun presetsFor(mode: CaptureMode, family: FilterFamily): List<FilmPreset> =
        presetsFor(mode).filter { it.family == family }

    fun familiesFor(mode: CaptureMode): List<FilterFamily> = when (mode) {
        CaptureMode.DIGICAM -> listOf(FilterFamily.COLOR, FilterFamily.BW, FilterFamily.CCD)
        CaptureMode.INSTANT -> listOf(FilterFamily.INSTANT)
        CaptureMode.OLD_POLAROID -> listOf(FilterFamily.POLAROID)
        CaptureMode.LARGE_FORMAT -> listOf(FilterFamily.PLATE)
        CaptureMode.TLR_FILM -> listOf(FilterFamily.TLR)
    }

    fun preset(mode: CaptureMode, id: String?): FilmPreset {
        val presets = presetsFor(mode)
        return presets.firstOrNull { it.id == id } ?: presets.first()
    }

    fun familyFor(mode: CaptureMode, id: String?): FilterFamily =
        preset(mode, id).family

    fun defaultPresetId(mode: CaptureMode): String = presetsFor(mode).first().id

    fun formatZoom(factor: Float): String {
        val rounded = (factor * 10f).toInt() / 10f
        return if (kotlin.math.abs(rounded - rounded.toInt()) < 0.05f) {
            "${rounded.toInt()}x"
        } else {
            String.format(Locale.US, "%.1fx", rounded)
        }
    }
}
