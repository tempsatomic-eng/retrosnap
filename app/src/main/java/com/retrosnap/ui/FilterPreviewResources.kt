package com.retrosnap.ui

import com.retrosnap.R

/**
 * Direct references (not getIdentifier) so R8/resource shrinking keeps every
 * static filter preview in the release APK.
 */
internal fun filterPreviewRes(presetId: String): Int = when (presetId) {
    "portra400" -> R.drawable.filter_preview_portra400
    "superia400" -> R.drawable.filter_preview_superia400
    "ektar100" -> R.drawable.filter_preview_ektar100
    "velvia50" -> R.drawable.filter_preview_velvia50
    "cinestill800t" -> R.drawable.filter_preview_cinestill800t
    "kodachrome64" -> R.drawable.filter_preview_kodachrome64
    "vista200" -> R.drawable.filter_preview_vista200
    "bw_high" -> R.drawable.filter_preview_bw_high
    "trix400" -> R.drawable.filter_preview_trix400
    "ilfordhp5" -> R.drawable.filter_preview_ilfordhp5
    "ccd2000s" -> R.drawable.filter_preview_ccd2000s
    "polaroid600" -> R.drawable.filter_preview_polaroid600
    "instaxmini" -> R.drawable.filter_preview_instaxmini
    "instantwarm" -> R.drawable.filter_preview_instantwarm
    "sepiafade" -> R.drawable.filter_preview_sepiafade
    "cyandream" -> R.drawable.filter_preview_cyandream
    "polaroid_sx70" -> R.drawable.filter_preview_polaroid_sx70
    "polaroid_faded" -> R.drawable.filter_preview_polaroid_faded
    "polaroid_sunset" -> R.drawable.filter_preview_polaroid_sunset
    "polaroid_cyan" -> R.drawable.filter_preview_polaroid_cyan
    "polaroid_bw" -> R.drawable.filter_preview_polaroid_bw
    "wetplate" -> R.drawable.filter_preview_wetplate
    "daguerreotype" -> R.drawable.filter_preview_daguerreotype
    "ortho" -> R.drawable.filter_preview_ortho
    "ambrotype" -> R.drawable.filter_preview_ambrotype
    "plate_worn" -> R.drawable.filter_preview_plate_worn
    "tlr_classic" -> R.drawable.filter_preview_tlr_classic
    "tlr_reportage" -> R.drawable.filter_preview_tlr_reportage
    "tlr_street" -> R.drawable.filter_preview_tlr_street
    "tlr_lomo" -> R.drawable.filter_preview_tlr_lomo
    "tlr_cyanotype" -> R.drawable.filter_preview_tlr_cyanotype
    "tlr_autochrome" -> R.drawable.filter_preview_tlr_autochrome
    else -> R.drawable.filter_sample
}
