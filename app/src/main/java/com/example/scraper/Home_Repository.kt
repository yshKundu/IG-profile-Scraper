package com.example.scraper

// import kotlinx.coroutines.delay
import retrofit2.Response

class Home_Repository {

    suspend fun getProfile(username: String): Response<ProfileResponse> {
//        delay(3000)
         return ClientAPI.instagramAPI.getProfile(userRequest(username))
//
//        val mockProfile = profileInfo(
//            username = username,
//            fullName = "$username Official",
//            avatarUrl = "",
//            biography = "Testing search animations without wasting API calls ✨",
//            postsCount = 1230,
//            followersCount = 459800,
//            followingCount = 18560,
//            externalUrl = "instagram.com/$username"
//        )
//        return Response.success(ProfileResponse(result = mockProfile))
    }

    suspend fun getStories(username: String): Response<storiesInfo> {
//        delay(2000)
         return ClientAPI.instagramAPI.getStories(userRequest(username))
//        return Response.success(storiesInfo(result = StoryItems(items = emptyList())))
    }

    suspend fun getPosts(username: String, maxId: String? = null): Response<postInfo> {
//        delay(2000)
         return ClientAPI.instagramAPI.getPosts(userRequest(username, maxId))
//        return Response.success(postInfo(result = ResultData(items = emptyList())))
    }

    suspend fun getReels(username: String, maxId: String? = null): Response<postInfo> {
         return ClientAPI.instagramAPI.getReels(userRequest(username, maxId))
    }

    suspend fun getHighlightList(username: String): Response<highlightInfo> {
//        delay(2000)
         return ClientAPI.instagramAPI.getHighlights(userRequest(username))
//        return Response.success(highlightInfo(result = HighlightListResult(items = emptyList())))
    }

    suspend fun getSpecificHighlight(highlightId: String): Response<specificHighlightInfo> {
//        delay(2000)
         return ClientAPI.instagramAPI.getSpecificHighlight(highlightStoriesRequest(highlightId))
//        return Response.success(specificHighlightInfo(result = SpecificHighlightResult(items = emptyList())))
    }
}