package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface LayarTvRoute {
    @Serializable
    data object Splash : LayarTvRoute

    @Serializable
    data object Login : LayarTvRoute

    @Serializable
    data object Dashboard : LayarTvRoute

    @Serializable
    data object MediaManager : LayarTvRoute

    @Serializable
    data object Settings : LayarTvRoute

    @Serializable
    data object LiveDisplay : LayarTvRoute
}
