package com.example.scraper

data class postInfo(
    val result: ResultData? = null
)

data class ResultData(
    val items: List<items>? = emptyList(),
    val pageInfo: PostsPageInfo? = null
)

data class PostsPageInfo(
    val hasNextPage: Boolean? = false,
    val maxId: String? = null
)

data class items(
    val id: String? = "",
    val type: String? = "",
    val shortcode: String? = null,
    val permalink: String? = null,
    val caption : String? = " ",
    val takenAt : Long = 0L,
    val commentCount : Int? = 0,
    val likeCount : Int? = null,
    val playCount : Int? = null,
    val likeAndViewCountsDisabled: Boolean? = false,
    val owner: profileInfo? = null,
    val media: List<media>? = emptyList()
)

data class media(
    val url: String? = "",
    val type : String? = "",
    val thumbnailUrl: String? = "",
    val width: Int? = 0,
    val height: Int? = 0,
    val duration: Double? = 0.0,
    val hasAudio: Boolean? = false,
    val audio: audio? = null

)

data class audio(
    val url: String? = "",
    val bitrate: Int? = 0,
    val codec: String? = "",
    val size: Long? = 0L
)