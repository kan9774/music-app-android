package com.kan9774.musicapp.ui

enum class MainSection(val label: String, val icon: TvIcon) {
    HOME("Inicio", TvIcon.HOME),
    LIBRARY("Biblioteca", TvIcon.LIBRARY),
    SETTINGS("Ajustes", TvIcon.SETTINGS)
}

/** Destinos de foco que el Scaffold principal puede pedir al navegar o volver. */
sealed interface FocusTarget {
    data class Menu(val section: MainSection) : FocusTarget
    data class Home(val key: String?) : FocusTarget
    data class Library(val trackId: String?) : FocusTarget
    data class Settings(val key: String?) : FocusTarget
    data class Detail(val key: String?) : FocusTarget
    data class Player(val key: String) : FocusTarget
    data object NowPlaying : FocusTarget
}

data class FocusRequest(val target: FocusTarget, val nonce: Int)
