package com.example.scraper

import com.google.gson.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST

data class userRequest(
    val username : String,
    val maxId: String? = null
)

data class highlightStoriesRequest(
    val highlightId: String
)

interface API {
    @POST("instagram-scraper/userInfo")
    suspend fun getProfile(
        @Body response : userRequest
    ): Response<ProfileResponse>

    @POST("instagram-scraper/posts")
    suspend fun getPosts(
        @Body response: userRequest
    ): Response<postInfo>

    @POST("instagram-scraper/reels")
    suspend fun getReels(
        @Body response: userRequest
    ): Response<postInfo>

    @POST("instagram-scraper/stories")
    suspend fun getStories(
        @Body response: userRequest
    ): Response<storiesInfo>

    @POST("instagram-scraper/highlights")
    suspend fun getHighlights(
        @Body response: userRequest
    ): Response<highlightInfo>

    @POST("instagram-scraper/highlightStories")
    suspend fun getSpecificHighlight(
        @Body request: highlightStoriesRequest
    ): Response<specificHighlightInfo>
}