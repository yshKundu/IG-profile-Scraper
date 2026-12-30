package com.example.scraper

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.scraper.databinding.FragmentResponseScreenBinding
import kotlinx.coroutines.launch

class Response_screen : Fragment() {

    private val viewModel: Home_ViewModel by activityViewModels()

    private var _viewBinding: FragmentResponseScreenBinding? = null
    val viewBinding get() = _viewBinding!!

    private var skeletonAnimator: ObjectAnimator? = null
    private var wasLoading: Boolean = false
    private var lastOpenedHighlight: StoryItems? = null
    private var lastShownError: String = ""

    private lateinit var postsGridAdapter: postsAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _viewBinding = FragmentResponseScreenBinding.inflate(inflater, container, false)
        return viewBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        postsGridAdapter = postsAdapter { selectedItem ->
            val resolvedItem = resolveMediaIfAvailable(selectedItem)
            viewModel.selectPost(resolvedItem)
            navigateWithAnimation(PostDetailFragment())
        }

        viewBinding.btnLoadMore.setOnClickListener {
            viewModel.loadMoreCurrentCategory()
        }

        viewBinding.responseScreenScroll.setOnScrollChangeListener { v: androidx.core.widget.NestedScrollView, _, scrollY, _, oldScrollY ->
            if (scrollY <= oldScrollY) return@setOnScrollChangeListener
            val child = v.getChildAt(0) ?: return@setOnScrollChangeListener
            val distanceToBottom = child.measuredHeight - v.measuredHeight - scrollY
            if (distanceToBottom <= 350) {
                viewModel.loadMoreCurrentCategory()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                setProfileHeader(state.profileInfo)
                syncSelectedPillUI(state.selectedCategory)

                // Show error toast once per unique error message
                if (state.errMsg.isNotEmpty() && state.errMsg != lastShownError) {
                    lastShownError = state.errMsg
                    Toast.makeText(requireContext(), state.errMsg, Toast.LENGTH_SHORT).show()
                    viewModel.onErrorShown()
                } else if (state.errMsg.isEmpty()) {
                    lastShownError = ""
                }

                // Skeleton loading animation (initial load only, not load-more pagination)
                if (state.isSearching) {
                    wasLoading = true
                    showSkeletonLoading(true)
                    updateLoadMoreFooter(show = false, isLoadingMore = false)
                    return@collect
                } else {
                    showSkeletonLoading(false)
                }

                when (state.selectedCategory) {
                    CategoryType.POSTS -> {
                        val hasPosts = state.postList.isNotEmpty()
                        toggleEmptyState(
                            show = !hasPosts,
                            title = "No posts found",
                            subtitle = "This account has no posts or is private"
                        )
                        if (hasPosts) {
                            if (viewBinding.contentRecycler.adapter !== postsGridAdapter) {
                                viewBinding.contentRecycler.adapter = postsGridAdapter
                            }
                            postsGridAdapter.submitList(state.postList)
                            triggerGridEntranceIfNeeded()
                        } else {
                            viewBinding.contentRecycler.adapter = null
                            postsGridAdapter.submitList(emptyList())
                        }
                        updateLoadMoreFooter(
                            show = hasPosts && (state.postsHasNextPage || state.isLoadingMore),
                            isLoadingMore = state.isLoadingMore
                        )
                    }

                    CategoryType.STORIES -> {
                        updateLoadMoreFooter(show = false, isLoadingMore = false)
                        val storiesData = state.storiesData
                        val hasStories = !storiesData?.items.isNullOrEmpty()
                        toggleEmptyState(
                            show = !hasStories,
                            title = "No active stories",
                            subtitle = "No stories available for the last 24 hours"
                        )
                        if (hasStories) {
                            viewBinding.contentRecycler.adapter =
                                storyCircleAdapter(storiesData) { completeData, clickedPosition ->
                                    viewModel.selectedStory(completeData, clickedPosition)
                                    navigateWithAnimation(storyDetail())
                                }
                            triggerGridEntranceIfNeeded()
                        } else {
                            viewBinding.contentRecycler.adapter = null
                        }
                    }

                    CategoryType.REELS -> {
                        val reelsList = state.reelsList
                        val hasReels = reelsList.isNotEmpty()
                        toggleEmptyState(
                            show = !hasReels,
                            title = "No reels found",
                            subtitle = "No video reels available for this account"
                        )
                        if (hasReels) {
                            if (viewBinding.contentRecycler.adapter !== postsGridAdapter) {
                                viewBinding.contentRecycler.adapter = postsGridAdapter
                            }
                            postsGridAdapter.submitList(reelsList)
                            triggerGridEntranceIfNeeded()
                        } else {
                            viewBinding.contentRecycler.adapter = null
                            postsGridAdapter.submitList(emptyList())
                        }
                        updateLoadMoreFooter(
                            show = hasReels && (state.reelsHasNextPage || state.isLoadingMore),
                            isLoadingMore = state.isLoadingMore
                        )
                    }

                    CategoryType.HIGHLIGHTS -> {
                        updateLoadMoreFooter(show = false, isLoadingMore = false)
                        val highlightList = state.highlightData?.result?.items ?: emptyList()
                        val hasHighlights = highlightList.isNotEmpty()
                        toggleEmptyState(
                            show = !hasHighlights,
                            title = "No highlights found",
                            subtitle = "This account has no story highlights"
                        )
                        if (hasHighlights) {
                            val mappedItems = highlightList.map { highlight ->
                                StoryItem(
                                    id = highlight.id,
                                    thumbnailUrl = highlight.coverImageUrl,
                                    title = highlight.title
                                )
                            }
                            val highlightContainer = StoryItems(items = mappedItems, owner = null)

                            viewBinding.contentRecycler.adapter =
                                storyCircleAdapter(highlightContainer) { clickedHighlight, position ->
                                    val highlightId = clickedHighlight.items?.getOrNull(position)?.id ?: ""
                                    if (highlightId.isNotEmpty()) {
                                        viewModel.getSpecificHighlight(highlightId)
                                    }
                                }
                            triggerGridEntranceIfNeeded()
                        } else {
                            viewBinding.contentRecycler.adapter = null
                        }

                        // Open highlight story only once when new data arrives
                        val highlightData = state.selectedHighlightData
                        if (highlightData != null && highlightData !== lastOpenedHighlight) {
                            lastOpenedHighlight = highlightData
                            viewModel.onHighlightOpened()
                            lastOpenedHighlight = null
                            viewModel.selectedStory(highlightData)
                            navigateWithAnimation(storyDetail())
                        }
                    }

                    CategoryType.PROFILE -> {
                        updateLoadMoreFooter(show = false, isLoadingMore = false)
                        toggleEmptyState(
                            show = true,
                            title = "Select a category above",
                            subtitle = "Tap Stories, Posts, Reels, or Highlights to load media"
                        )
                        viewBinding.contentRecycler.adapter = null
                    }
                }
            }
        }

        viewBinding.cardStories.setOnClickListener {
            bouncePill(it)
            viewModel.selectCategory(CategoryType.STORIES)
            viewModel.getStories()
        }

        viewBinding.cardPosts.setOnClickListener {
            bouncePill(it)
            viewModel.selectCategory(CategoryType.POSTS)
            viewModel.getPosts()
        }

        viewBinding.cardReels.setOnClickListener {
            bouncePill(it)
            viewModel.selectCategory(CategoryType.REELS)
            viewModel.getReels()
        }

        viewBinding.cardHighlights.setOnClickListener {
            bouncePill(it)
            viewModel.selectCategory(CategoryType.HIGHLIGHTS)
            viewModel.getHighlightList()
        }

        viewBinding.btnBack.setOnClickListener {
            if (parentFragmentManager.backStackEntryCount > 0) {
                parentFragmentManager.popBackStack()
            } else {
                parentFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, Home_fragment())
                    .commit()
            }
        }
    }

    private fun resolveMediaIfAvailable(item: items): items {
        val hasPlayableUrl = item.media?.any { !it.url.isNullOrBlank() } == true
        if (hasPlayableUrl) return item

        val matchingPost = viewModel.uiState.value.postList.firstOrNull { post ->
            (!item.id.isNullOrBlank() && post.id == item.id) ||
                (!item.shortcode.isNullOrBlank() && post.shortcode == item.shortcode)
        }
        return if (matchingPost?.media?.any { !it.url.isNullOrBlank() } == true) {
            item.copy(
                media = matchingPost.media,
                caption = item.caption?.ifBlank { matchingPost.caption ?: "" } ?: matchingPost.caption
            )
        } else {
            item
        }
    }

    private fun updateLoadMoreFooter(show: Boolean, isLoadingMore: Boolean) {
        if (!show) {
            viewBinding.loadMoreContainer.visibility = View.GONE
            viewBinding.progressLoadMore.visibility = View.GONE
            viewBinding.btnLoadMore.visibility = View.GONE
            return
        }
        viewBinding.loadMoreContainer.visibility = View.VISIBLE
        viewBinding.progressLoadMore.visibility = if (isLoadingMore) View.VISIBLE else View.GONE
        viewBinding.btnLoadMore.visibility = if (isLoadingMore) View.GONE else View.VISIBLE
    }

    private fun navigateWithAnimation(fragment: Fragment) {
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                R.anim.slide_in_right,
                R.anim.slide_out_left,
                R.anim.slide_in_left,
                R.anim.slide_out_right
            )
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    private fun showSkeletonLoading(show: Boolean) {
        if (show) {
            viewBinding.emptyStateContainer.visibility = View.GONE
            viewBinding.contentRecycler.visibility = View.GONE
            viewBinding.loadMoreContainer.visibility = View.GONE
            viewBinding.progressLoading.visibility = View.GONE
            viewBinding.skeletonGridContainer.visibility = View.VISIBLE

            if (skeletonAnimator == null) {
                skeletonAnimator = ObjectAnimator.ofFloat(
                    viewBinding.skeletonGridContainer, View.ALPHA, 0.35f, 0.85f
                ).apply {
                    duration = 750
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    start()
                }
            }
        } else {
            skeletonAnimator?.cancel()
            skeletonAnimator = null
            viewBinding.skeletonGridContainer.visibility = View.GONE
            viewBinding.progressLoading.visibility = View.GONE
        }
    }

    private fun toggleEmptyState(show: Boolean, title: String, subtitle: String) {
        if (show) {
            viewBinding.emptyStateContainer.visibility = View.VISIBLE
            viewBinding.contentRecycler.visibility = View.GONE
            viewBinding.tvEmptyTitle.text = title
            viewBinding.tvEmptySubtitle.text = subtitle
        } else {
            viewBinding.emptyStateContainer.visibility = View.GONE
            viewBinding.contentRecycler.visibility = View.VISIBLE
        }
    }

    private fun triggerGridEntranceIfNeeded() {
        if (wasLoading) {
            wasLoading = false
            viewBinding.contentRecycler.scheduleLayoutAnimation()
        }
    }

    private fun syncSelectedPillUI(selectedCategory: CategoryType) {
        viewBinding.cardStories.isSelected = selectedCategory == CategoryType.STORIES
        viewBinding.cardPosts.isSelected = selectedCategory == CategoryType.POSTS
        viewBinding.cardReels.isSelected = selectedCategory == CategoryType.REELS
        viewBinding.cardHighlights.isSelected = selectedCategory == CategoryType.HIGHLIGHTS
    }

    private fun bouncePill(pill: View) {
        pill.animate()
            .scaleX(0.92f)
            .scaleY(0.92f)
            .setDuration(80)
            .withEndAction {
                pill.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180)
                    .setInterpolator(OvershootInterpolator(2f))
                    .start()
            }
            .start()
    }

    private fun formatCount(count: Int): String {
        return when {
            count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0).replace(".0M", "M")
            count >= 1_000 -> String.format("%.1fK", count / 1_000.0).replace(".0K", "K")
            else -> count.toString()
        }
    }

    fun setProfileHeader(profileInfo: profileInfo?) {
        Glide.with(this)
            .load(profileInfo?.avatarUrl)
            .placeholder(R.drawable.ic_spy_app_logo)
            .error(R.drawable.ic_spy_app_logo)
            .into(viewBinding.profilePicture)

        val verifiedMark = if (profileInfo?.isVerified == true) " ✓" else ""
        viewBinding.tvHeaderUsername.text = (profileInfo?.username ?: "") + verifiedMark

        viewBinding.postsCount.text = formatCount(profileInfo?.postsCount ?: 0)
        viewBinding.followersCount.text = formatCount(profileInfo?.followersCount ?: 0)
        viewBinding.followingCount.text = formatCount(profileInfo?.followingCount ?: 0)

        viewBinding.fullName.text = profileInfo?.fullName ?: ""

        val bioText = profileInfo?.biography?.trim() ?: ""
        viewBinding.bio.visibility = if (bioText.isEmpty()) View.GONE else View.VISIBLE
        viewBinding.bio.text = bioText

        val linkText = profileInfo?.externalUrl?.trim() ?: ""
        if (linkText.isEmpty()) {
            viewBinding.externalLink.visibility = View.GONE
        } else {
            viewBinding.externalLink.visibility = View.VISIBLE
            viewBinding.externalLink.text = "🔗 $linkText"
            viewBinding.externalLink.setOnClickListener {
                val url = if (linkText.startsWith("http")) linkText else "https://$linkText"
                startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
            }
        }
    }

    private fun formatCount(count: Int?): String {
        if (count == null || count <= 0) return "0"
        return when {
            count >= 1_000_000_000 -> String.format(java.util.Locale.US, "%.1fB", count / 1_000_000_000.0).replace(".0B", "B")
            count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
            count >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", count / 1000.0).replace(".0K", "K")
            else -> count.toString()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        skeletonAnimator?.cancel()
        skeletonAnimator = null
        _viewBinding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        val activity = activity ?: return
        if (!activity.isChangingConfigurations && (isRemoving || activity.isFinishing)) {
            viewModel.clearProfileData()
        }
    }
}