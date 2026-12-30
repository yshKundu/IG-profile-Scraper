package com.example.scraper

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.bumptech.glide.Glide
import android.util.Log
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

class PostDetailFragment() : Fragment() {

    private val viewModel: Home_ViewModel by activityViewModels()
    private val selectedPost: items?
        get() = viewModel.uiState.value.selectedPost

    private var exoPlayer: ExoPlayer? = null
    private var currentSlideIndex = 0
    private var pinchZoomHandler: PinchZoomHandler? = null
    private var currentVideoToggleAction: (() -> Unit)? = null

    private var pendingDownloadAction: (() -> Unit)? = null

    private val storagePermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ){isGranted ->
        if (isGranted){
            pendingDownloadAction?.invoke()
        }else{
            Toast.makeText(requireContext(), "Storage permission required", Toast.LENGTH_SHORT).show()
        }
        pendingDownloadAction = null
    }

    private fun startDownload(url : String?, isVideo : Boolean, username : String?){
        if (android.os.Build.VERSION.SDK_INT<android.os.Build.VERSION_CODES.Q){
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                requireContext(),
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED

            if (!granted){
                pendingDownloadAction = {
                    MediaDownloader.download(requireContext(), url, isVideo, username)
                }
                storagePermissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                return
            }
        }
        MediaDownloader.download(requireContext(), url, isVideo, username)

    }
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_post_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 1. Back Button Click Listener
        view.findViewById<ImageView>(R.id.btn_back)?.setOnClickListener {
            if (parentFragmentManager.backStackEntryCount > 0) {
                parentFragmentManager.popBackStack()
            }
        }

        // 2. Profile Avatar & Username
        val profileInfo = viewModel.uiState.value.profileInfo
        val usernameText = profileInfo?.username ?: viewModel.activeUser
        view.findViewById<TextView>(R.id.username)?.text = usernameText

        val avatarView = view.findViewById<ImageView>(R.id.avatar)
        if (avatarView != null) {
            Glide.with(this)
                .load(profileInfo?.avatarUrl)
                .placeholder(R.drawable.ic_spy_hat_glasses)
                .error(R.drawable.ic_spy_hat_glasses)
                .into(avatarView)
        }

        // 3. Post Image / Carousel & Video Setup
        val mediaContainer = view.findViewById<View>(R.id.media_container)
        val postImage = view.findViewById<ImageView>(R.id.post_image)
        val playerView = view.findViewById<PlayerView>(R.id.player_view)
        if (mediaContainer != null) {
            pinchZoomHandler = PinchZoomHandler(
                hostView = mediaContainer,
                targets = listOfNotNull(postImage, playerView),
                onSingleTap = {
                    if (pinchZoomHandler?.isZoomed != true) {
                        currentVideoToggleAction?.invoke()
                    }
                }
            ).also { it.attach() }
        }

        val mediaList = selectedPost?.media ?: emptyList()
        currentSlideIndex = 0
        if (mediaList.isNotEmpty()) {
            showSlide(view, mediaList)
        }

        view.findViewById<View>(R.id.btn_next_slide)?.setOnClickListener {
            if (currentSlideIndex < mediaList.size - 1) {
                currentSlideIndex++
                showSlide(view, mediaList)
            }
        }

        view.findViewById<View>(R.id.btn_prev_slide)?.setOnClickListener {
            if (currentSlideIndex > 0) {
                currentSlideIndex--
                showSlide(view, mediaList)
            }
        }

        // 5. Metrics (Likes & Comments)
        val likes = selectedPost?.likeCount ?: 0
        val comments = selectedPost?.commentCount ?: 0
        view.findViewById<TextView>(R.id.likes_count)?.text = if (likes > 0) likes.toString() else "0"
        view.findViewById<TextView>(R.id.comments_count)?.text = if (comments > 0) comments.toString() else "0"

        // 6. Caption
        val captionText = selectedPost?.caption ?: ""
        view.findViewById<TextView>(R.id.caption)?.text = captionText.ifEmpty { "No caption" }

        // 7. Download Button
        view.findViewById<View>(R.id.btn_download)?.setOnClickListener {
            val currentMedia = mediaList.getOrNull(currentSlideIndex) ?: return@setOnClickListener
            val mediaType = currentMedia.type?.lowercase()?.ifBlank { selectedPost?.type?.lowercase() }
                ?: selectedPost?.type?.lowercase()
            val hasPlayableVideoUrl = mediaType == "video" && !currentMedia.url.isNullOrBlank()
            val downloadUrl : String? = currentMedia.url?.ifBlank { currentMedia.thumbnailUrl }
                ?: currentMedia.thumbnailUrl

            startDownload(downloadUrl, hasPlayableVideoUrl, usernameText)
        }
    }

    private fun showSlide(view: View, mediaList: List<media>) {
        if (currentSlideIndex !in mediaList.indices) return

        val currentMedia = mediaList[currentSlideIndex]
        val mediaType = currentMedia.type?.lowercase()?.ifBlank { selectedPost?.type?.lowercase() }
            ?: selectedPost?.type?.lowercase()
        val videoUrl = currentMedia.url ?: ""

        val postImage = view.findViewById<ImageView>(R.id.post_image)
        val playerView = view.findViewById<PlayerView>(R.id.player_view)
        val btnPlay = view.findViewById<View>(R.id.btn_play)
        val btnPrevSlide = view.findViewById<View>(R.id.btn_prev_slide)
        val btnNextSlide = view.findViewById<View>(R.id.btn_next_slide)
        val slideCount = view.findViewById<TextView>(R.id.slide_count)

        pinchZoomHandler?.resetZoom(animate = false)

        exoPlayer?.release()
        exoPlayer = null
        playerView?.player = null
        playerView?.visibility = View.GONE
        postImage?.visibility = View.VISIBLE

        // Thumbnail image load
        val thumbnailUrl = if (mediaType == "video") {
            currentMedia.thumbnailUrl?.ifBlank { currentMedia.url } ?: ""
        } else {
            currentMedia.url?.ifBlank { currentMedia.thumbnailUrl } ?: currentMedia.thumbnailUrl ?: ""
        }

        if (postImage != null) {
            Glide.with(this)
                .load(thumbnailUrl)
                .placeholder(R.drawable.ic_spy_hat_glasses)
                .error(R.drawable.ic_spy_hat_glasses)
                .into(postImage)
        }

        if (mediaType == "video" && videoUrl.isNotBlank()) {
            btnPlay?.visibility = View.VISIBLE

            val playToggle = {
                togglePlayPause(postImage, playerView, btnPlay, videoUrl)
            }
            currentVideoToggleAction = playToggle
            btnPlay?.setOnClickListener { playToggle() }
        } else {
            btnPlay?.visibility = View.GONE
            currentVideoToggleAction = null
            btnPlay?.setOnClickListener(null)
        }

        if (mediaList.size > 1) {
            slideCount?.visibility = View.VISIBLE
            slideCount?.text = "${currentSlideIndex + 1} / ${mediaList.size}"
            btnPrevSlide?.visibility = if (currentSlideIndex > 0) View.VISIBLE else View.GONE
            btnNextSlide?.visibility = if (currentSlideIndex < mediaList.size - 1) View.VISIBLE else View.GONE
        } else {
            slideCount?.visibility = View.GONE
            btnPrevSlide?.visibility = View.GONE
            btnNextSlide?.visibility = View.GONE
        }
    }

    private fun togglePlayPause(
        postImage: ImageView?,
        playerView: PlayerView?,
        btnPlay: View?,
        videoUrl: String
    ) {
        if (exoPlayer == null) {
            // First tap: start video from beginning
            btnPlay?.visibility = View.GONE
            postImage?.visibility = View.INVISIBLE
            playerView?.visibility = View.VISIBLE
            playVideo(playerView, videoUrl)
        } else if (exoPlayer?.isPlaying == true) {
            // Currently playing: pause video and show play button overlay
            exoPlayer?.pause()
            btnPlay?.visibility = View.VISIBLE
        } else {
            // Currently paused: resume playing from current position
            exoPlayer?.play()
            btnPlay?.visibility = View.GONE
        }
    }

    @OptIn(UnstableApi::class)
    private fun playVideo(playerView: PlayerView?, videoUrl: String) {
        if (playerView == null || videoUrl.isBlank()) return

        exoPlayer?.release()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)

        val player = ExoPlayer.Builder(requireContext())
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .build()

        exoPlayer = player
        playerView.player = player

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.e("VIDEO_DEBUG", "Video Error: ${error.errorCodeName} - ${error.message}", error)
                Toast.makeText(requireContext(), "Video error: ${error.errorCodeName}", Toast.LENGTH_SHORT).show()
            }
        })

        player.repeatMode = Player.REPEAT_MODE_ONE
        player.setMediaItem(MediaItem.fromUri(videoUrl))
        player.prepare()
        player.play()
    }

    override fun onPause() {
        super.onPause()
        exoPlayer?.pause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        pinchZoomHandler = null
        currentVideoToggleAction = null
        exoPlayer?.release()
        exoPlayer = null
    }
}
