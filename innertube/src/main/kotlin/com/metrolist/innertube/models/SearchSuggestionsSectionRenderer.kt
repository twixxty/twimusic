package com.metrolist.innertube.models

import kotlinx.serialization.Serializable

@Serializable
data class SearchSuggestionsSectionRenderer(
    val contents: List<Content>,
) {
    @Serializable
    data class Content(
        val searchSuggestionRenderer: SearchSuggestionRenderer? = null,
        val historySuggestionRenderer: HistorySuggestionRenderer? = null,
        val musicResponsiveListItemRenderer: MusicResponsiveListItemRenderer? = null,
    ) {
        @Serializable
        data class SearchSuggestionRenderer(
            val suggestion: Runs,
            val navigationEndpoint: NavigationEndpoint,
        )

        @Serializable
        data class HistorySuggestionRenderer(
            val suggestion: Runs,
            val navigationEndpoint: NavigationEndpoint? = null,
            val serviceEndpoint: ServiceEndpoint? = null,
        )

        @Serializable
        data class ServiceEndpoint(
            val feedbackEndpoint: FeedbackEndpoint? = null,
        )

        @Serializable
        data class FeedbackEndpoint(
            val feedbackToken: String? = null,
        )
    }
}
