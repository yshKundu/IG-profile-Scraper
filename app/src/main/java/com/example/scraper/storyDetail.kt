package com.example.scraper

import android.annotation.SuppressLint
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.VideoView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target

class storyDetail() : Fragment() {


    companion object {
        private const val IMAGE_STORY_DURATION_MS = 5000L
        private const val PROGRESS_TICK_MS = 30L
    }

    private val viewModel: Home_ViewModel by activityViewModels()
    private var currentIndex: Int = 0
    private var storyList: List<StoryItem> = emptyList()
    private var isCurrentStoryVideo: Boolean = false
    private var isVideoPrepared: Boolean = false
    private var isStoryPaused: Boolean = false
    private var pausedByZoom: Boolean = false

    private val progressHandler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null
    private var progressSegments: List<ProgressBar> = emptyList()
    private var pinchZoomHandler: PinchZoomHandler? = null

    private var imageElapsedMs: Long = 0L
    private var imageStartTimeMs: Long = 0L

    private var pendingDownloadAction: (() -> Unit)? = null

    private val storagePermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            pendingDownloadAction?.invoke()
        } else {
            android.widget.Toast.makeText(
                requireContext(),
                "Storage permission required",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        pendingDownloadAction = null
    }


    private fun startDownload(url: String?, isVideo: Boolean, username: String?) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                requireContext(),
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED

            if (!granted) {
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
        return inflater.inflate(R.layout.stories_screen, container, false)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {

        val selectedStory = viewModel.uiState.value.selectedStory
        val initialPosition = viewModel.uiState.value.storyInitialPosition

        super.onViewCreated(view, savedInstanceState)

        storyList = selectedStory?.items ?: emptyList()
        currentIndex = if (storyList.isNotEmpty()) {
            initialPosition.coerceIn(0, storyList.lastIndex)
        } else {
            0
        }

        val owner = selectedStory?.owner
        view.findViewById<TextView>(R.id.tv_story_username)?.text = owner?.username ?: ""

        val avatarView = view.findViewById<ImageView>(R.id.img_story_avatar)
        if (avatarView != null) {
            Glide.with(this)
                .load(owner?.avatarUrl)
                .placeholder(R.drawable.ic_spy_hat_glasses)
                .error(R.drawable.ic_spy_hat_glasses)
                .into(avatarView)
        }

        // Close 'X' Button
        view.findViewById<View>(R.id.btn_close_story)?.setOnClickListener {
            if (parentFragmentManager.backStackEntryCount > 0) {
                parentFragmentManager.popBackStack()
            }
        }

        val pauseButton = view.findViewById<FrameLayout>(R.id.btn_center_play_pause)
        pauseButton?.setOnClickListener {
            togglePlayPause(view)
        }

        setupProgressSegments(view)

        val imageView = view.findViewById<ImageView>(R.id.story_image_view)
        val videoView = view.findViewById<VideoView>(R.id.story_video_view)
        pinchZoomHandler = PinchZoomHandler(
            hostView = view,
            targets = listOfNotNull(imageView, videoView),
            onSingleTap = { e ->
                if (pinchZoomHandler?.isZoomed != true) {
                    val width = view.width.takeIf { it > 0 } ?: return@PinchZoomHandler
                    when {
                        e.x < width * 0.25f -> goToPreviousStory(view)
                        e.x > width * 0.75f -> goToNextStory(view)
                        else -> togglePlayPause(view)
                    }
                }
            },
            onZoomStateChanged = { zoomed ->
                handleZoomStateChange(view, zoomed)
            }
        ).also { it.attach() }

        if (storyList.isNotEmpty()) {
            displayStoryAtIndex(currentIndex, view)
        }

        view.findViewById<View>(R.id.btn_download_video)?.setOnClickListener {
            val currentItem = storyList.getOrNull(currentIndex) ?: return@setOnClickListener
            val isVideo = currentItem.type?.lowercase() == "video" ||
                    (currentItem.duration ?: 0.0) > 0.0
            val downloadUrl = currentItem.url?.takeIf { it.isNotBlank() }
                ?: currentItem.versions?.firstOrNull { !it.url.isNullOrBlank() }?.url
                ?: currentItem.thumbnailUrl?.takeIf { it.isNotBlank() }

            startDownload(downloadUrl, isVideo, owner?.username)
        }
    }

    private fun setupProgressSegments(view: View) {
        val container = view.findViewById<LinearLayout>(R.id.story_progress_bar_container) ?: return
        val count = storyList.size
        if (count <= 1) {
            progressSegments = listOfNotNull(view.findViewById(R.id.story_progress_1))
            return
        }

        container.removeAllViews()
        val gapPx = (4 * resources.displayMetrics.density).toInt()
        val segments = ArrayList<ProgressBar>(count)

        for (i in 0 until count) {
            val bar = ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = 0
                progressDrawable = ContextCompat.getDrawable(
                    requireContext(),
                    R.drawable.bg_story_progress_track
                )
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                ).apply {
                    if (i < count - 1) marginEnd = gapPx
                }
            }
            container.addView(bar)
            segments.add(bar)
        }
        progressSegments = segments
    }

    private fun syncProgressSegments(activeIndex: Int) {
        progressSegments.forEachIndexed { index, bar ->
            bar.progress = when {
                index < activeIndex -> 100
                else -> 0
            }
        }
    }

    private fun currentProgressBar(): ProgressBar? = progressSegments.getOrNull(currentIndex)

    private fun goToPreviousStory(view: View) {
        if (currentIndex > 0) {
            currentIndex--
            displayStoryAtIndex(currentIndex, view)
        } else {
            displayStoryAtIndex(currentIndex, view)
        }
    }

    private fun goToNextStory(view: View) {
        if (currentIndex < storyList.size - 1) {
            currentIndex++
            displayStoryAtIndex(currentIndex, view)
        } else if (parentFragmentManager.backStackEntryCount > 0) {
            stopProgressUpdates()
            parentFragmentManager.popBackStack()
        }
    }

    private fun handleZoomStateChange(view: View, zoomed: Boolean) {
        if (zoomed) {
            if (!isStoryPaused) {
                pausedByZoom = true
                isStoryPaused = true
                stopProgressUpdates()
                if (isCurrentStoryVideo) {
                    view.findViewById<VideoView>(R.id.story_video_view)?.pause()
                } else {
                    imageElapsedMs += SystemClock.elapsedRealtime() - imageStartTimeMs
                }
            }
        } else if (pausedByZoom) {
            pausedByZoom = false
            isStoryPaused = false
            view.findViewById<FrameLayout>(R.id.btn_center_play_pause)?.visibility = View.GONE
            if (isCurrentStoryVideo) {
                val videoView = view.findViewById<VideoView>(R.id.story_video_view)
                if (videoView != null && isVideoPrepared) {
                    videoView.start()
                    startVideoProgressUpdates(videoView)
                }
            } else {
                startImageProgressUpdates(view, resume = true)
            }
        }
    }

    private fun togglePlayPause(view: View) {
        pausedByZoom = false
        val pauseButton = view.findViewById<FrameLayout>(R.id.btn_center_play_pause)
        if (isCurrentStoryVideo) {
            val videoView = view.findViewById<VideoView>(R.id.story_video_view) ?: return
            if (isStoryPaused || !videoView.isPlaying) {
                isStoryPaused = false
                pauseButton?.visibility = View.GONE
                if (isVideoPrepared) {
                    videoView.start()
                    startVideoProgressUpdates(videoView)
                }
            } else {
                isStoryPaused = true
                videoView.pause()
                stopProgressUpdates()
                pauseButton?.visibility = View.VISIBLE
            }
        } else {
            if (isStoryPaused) {
                isStoryPaused = false
                pauseButton?.visibility = View.GONE
                startImageProgressUpdates(view, resume = true)
            } else {
                isStoryPaused = true
                imageElapsedMs += SystemClock.elapsedRealtime() - imageStartTimeMs
                stopProgressUpdates()
                pauseButton?.visibility = View.VISIBLE
            }
        }
    }

    private fun startVideoProgressUpdates(videoView: VideoView) {
        stopProgressUpdates()
        val progressBar = currentProgressBar() ?: return
        val activeIndex = currentIndex
        val runnable = object : Runnable {
            override fun run() {
                if (!isAdded || isStoryPaused || activeIndex != currentIndex) return
                val duration = videoView.duration
                val currentPosition = videoView.currentPosition
                if (duration > 0) {
                    progressBar.progress = ((currentPosition * 100L) / duration).toInt().coerceIn(0, 100)
                }
                if (isVideoPrepared && !isStoryPaused) {
                    progressHandler.postDelayed(this, PROGRESS_TICK_MS)
                }
            }
        }
        progressRunnable = runnable
        progressHandler.post(runnable)
    }

    private fun startImageProgressUpdates(view: View, resume: Boolean = false) {
        stopProgressUpdates()
        if (!resume) {
            imageElapsedMs = 0L
        }
        imageStartTimeMs = SystemClock.elapsedRealtime()
        val progressBar = currentProgressBar()
        val activeIndex = currentIndex

        val runnable = object : Runnable {
            override fun run() {
                if (!isAdded || isStoryPaused || activeIndex != currentIndex) return
                val totalElapsed = imageElapsedMs + (SystemClock.elapsedRealtime() - imageStartTimeMs)
                val progress = ((totalElapsed * 100L) / IMAGE_STORY_DURATION_MS).toInt().coerceIn(0, 100)
                progressBar?.progress = progress

                if (totalElapsed >= IMAGE_STORY_DURATION_MS) {
                    goToNextStory(view)
                } else {
                    progressHandler.postDelayed(this, PROGRESS_TICK_MS)
                }
            }
        }
        progressRunnable = runnable
        progressHandler.post(runnable)
    }

    private fun stopProgressUpdates() {
        progressRunnable?.let { progressHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    /**
     * Display specific index's stori from the complete list
     */
    private fun displayStoryAtIndex(index: Int, view: View) {
        if (index !in storyList.indices) return

        val currentItem = storyList[index]

        // Reset playback & progress state
        stopProgressUpdates()
        isVideoPrepared = false
        isStoryPaused = false
        pausedByZoom = false
        imageElapsedMs = 0L
        pinchZoomHandler?.resetZoom(animate = false)
        view.findViewById<FrameLayout>(R.id.btn_center_play_pause)?.visibility = View.GONE
        syncProgressSegments(index)

        // Timestamp Set Karein
        val timeAgoText = formatTimeAgo(currentItem.takenAt)
        view.findViewById<TextView>(R.id.tv_story_time)?.text = timeAgoText

        // Media Load Karein (Image vs Video)
        val mediaUrl = currentItem.url?.takeIf { it.isNotBlank() }
            ?: currentItem.versions?.firstOrNull { !it.url.isNullOrBlank() }?.url
            ?: currentItem.thumbnailUrl?.takeIf { it.isNotBlank() }
            ?: ""
        val imageView = view.findViewById<ImageView>(R.id.story_image_view)
        val videoView = view.findViewById<VideoView>(R.id.story_video_view)
        val isVideo = currentItem.type?.lowercase() == "video" ||
            (currentItem.duration ?: 0.0) > 0.0
        isCurrentStoryVideo = isVideo && mediaUrl.isNotEmpty()

        videoView?.stopPlayback()

        if (isCurrentStoryVideo) {
            imageView?.visibility = View.GONE
            videoView?.visibility = View.VISIBLE
            videoView?.setOnErrorListener { _, _, _ ->
                if (!isAdded || index != currentIndex) return@setOnErrorListener true
                isCurrentStoryVideo = false
                stopProgressUpdates()
                view.findViewById<FrameLayout>(R.id.btn_center_play_pause)?.visibility = View.GONE
                videoView.visibility = View.GONE
                imageView?.visibility = View.VISIBLE
                val fallbackThumb = currentItem.thumbnailUrl?.takeIf { it.isNotBlank() }
                if (imageView != null && fallbackThumb != null) {
                    loadStoryImageAndAutoplay(imageView, fallbackThumb, index, view)
                } else {
                    startImageProgressUpdates(view)
                }
                true
            }
            videoView?.setOnCompletionListener {
                if (!isAdded || index != currentIndex) return@setOnCompletionListener
                stopProgressUpdates()
                currentProgressBar()?.progress = 100
                goToNextStory(view)
            }
            videoView?.setVideoURI(Uri.parse(mediaUrl))
            videoView?.setOnPreparedListener { mp ->
                if (!isAdded || index != currentIndex) return@setOnPreparedListener
                mp.isLooping = false
                isVideoPrepared = true
                if (isStoryPaused) {
                    videoView.pause()
                    view.findViewById<FrameLayout>(R.id.btn_center_play_pause)?.visibility = View.VISIBLE
                } else {
                    videoView.start()
                    view.findViewById<FrameLayout>(R.id.btn_center_play_pause)?.visibility = View.GONE
                    startVideoProgressUpdates(videoView)
                }
            }
        } else {
            videoView?.visibility = View.GONE
            imageView?.visibility = View.VISIBLE
            if (imageView != null && mediaUrl.isNotEmpty()) {
                loadStoryImageAndAutoplay(imageView, mediaUrl, index, view)
            } else {
                startImageProgressUpdates(view)
            }
        }
    }

    private fun loadStoryImageAndAutoplay(
        imageView: ImageView,
        imageUrl: String,
        storyIndex: Int,
        rootView: View
    ) {
        Glide.with(this)
            .load(imageUrl)
            .placeholder(R.drawable.ic_spy_hat_glasses)
            .error(R.drawable.ic_spy_hat_glasses)
            .listener(object : RequestListener<Drawable> {
                override fun onLoadFailed(
                    e: GlideException?,
                    model: Any?,
                    target: Target<Drawable>,
                    isFirstResource: Boolean
                ): Boolean {
                    if (isAdded && storyIndex == currentIndex && !isCurrentStoryVideo && !isStoryPaused) {
                        startImageProgressUpdates(rootView)
                    }
                    return false
                }

                override fun onResourceReady(
                    resource: Drawable,
                    model: Any,
                    target: Target<Drawable>?,
                    dataSource: DataSource,
                    isFirstResource: Boolean
                ): Boolean {
                    if (isAdded && storyIndex == currentIndex && !isCurrentStoryVideo && !isStoryPaused) {
                        startImageProgressUpdates(rootView)
                    }
                    return false
                }
            })
            .into(imageView)
    }

    override fun onPause() {
        super.onPause()
        val root = view ?: return
        if (isCurrentStoryVideo) {
            val videoView = root.findViewById<VideoView>(R.id.story_video_view)
            if (videoView?.isPlaying == true) {
                isStoryPaused = true
                videoView.pause()
                stopProgressUpdates()
                root.findViewById<FrameLayout>(R.id.btn_center_play_pause)?.visibility = View.VISIBLE
            }
        } else if (!isStoryPaused) {
            isStoryPaused = true
            imageElapsedMs += SystemClock.elapsedRealtime() - imageStartTimeMs
            stopProgressUpdates()
            root.findViewById<FrameLayout>(R.id.btn_center_play_pause)?.visibility = View.VISIBLE
        }
    }

    override fun onDestroyView() {
        stopProgressUpdates()
        pinchZoomHandler = null
        view?.findViewById<VideoView>(R.id.story_video_view)?.stopPlayback()
        super.onDestroyView()
    }

    private fun formatTimeAgo(takenAt: Long?): String {
        if (takenAt == null || takenAt <= 0L) return ""
        val timestampMs = if (takenAt < 10_000_000_000L) takenAt * 1000L else takenAt
        val diffMs = System.currentTimeMillis() - timestampMs
        if (diffMs < 0) return "Just now"

        val minutes = diffMs / (1000 * 60)
        val hours = minutes / 60
        val days = hours / 24

        return when {
            days > 0 -> "${days}d ago"
            hours > 0 -> "${hours}h ago"
            minutes > 0 -> "${minutes}m ago"
            else -> "Just now"
        }
    }
}