package dev.ikrar.sulo.core.sipakamase

public const val SIPAKAMASE_ORIGIN: String = "https://sipakamase.unhas.ac.id"

/**
 * The only addresses Sulo may ask. The site changes data with plain GETs (deleting an activity, logging out), so
 * nothing is ever built from a link in a page. /home and /ckonversimhs/detail are left out because they show the
 * student's personal data.
 */
public val SIPAKAMASE_READ_PATHS: List<String> = listOf(
    "/caktifitasmahasiswa/content",
    "/caktifitas/content",
    "/ckonversimhs/matakuliah",
    "/cklaim/content",
    "/ckonversimhs/rekappoin",
)
