package com.example.scraper

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.scraper.databinding.FragmentHomeFragmentBinding
import kotlinx.coroutines.launch

class Home_fragment : Fragment() {

    private val viewModel: Home_ViewModel by activityViewModels()

    private var viewBinding: FragmentHomeFragmentBinding? = null
    private val binding get() = viewBinding!!

    private var searchPulseAnimator: ObjectAnimator? = null
    private var statusPulseAnimator: ObjectAnimator? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        viewBinding = FragmentHomeFragmentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                val darkMode = state.dark_mode ?: return@collect
                setThemeToggleState(darkMode)
                applyTheme(darkMode)
            }
        }

        // 1. Show/Hide Clear Button while typing
        binding.searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.btnClearSearch.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        binding.btnClearSearch.setOnClickListener {
            binding.searchInput.text?.clear()
        }

// 2. Trigger Search directly from Keyboard "Search" key
        binding.searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                binding.searchButton.performClick()
                true
            } else false
        }

// 3. 1-Tap Quick-Try Sample Chips
        listOf(binding.chipSample1, binding.chipSample2, binding.chipSample3).forEach { chip ->
            chip.setOnClickListener {
                val sample = chip.text.toString().replace("@", "")
                binding.searchInput.setText(sample)
                binding.searchInput.setSelection(sample.length)
                viewModel.getProfile(sample)
            }
        }




        playEntranceAnimation()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.isOnline.collect { online ->
                    updateNetworkStatus(online)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                updateSearchingAnimation(state.isSearching)
                binding.tvStatLatency.text = state.lastResponseTimeMs?.let {
                    String.format(java.util.Locale.US, "⚡ %.1fs", it / 1000.0)
                } ?: "⚡ --"

                if (state.errMsg.isNotEmpty()) {
                    Toast.makeText(requireContext(), state.errMsg, Toast.LENGTH_SHORT).show()
                    viewModel.onErrorShown()
                }

                if (state.shouldNavigate) {
                    viewModel.onNavigated()
                    parentFragmentManager.beginTransaction()
                        .setCustomAnimations(
                            R.anim.slide_in_right,
                            R.anim.slide_out_left,
                            R.anim.slide_in_left,
                            R.anim.slide_out_right
                        )
                        .replace(R.id.fragment_container, Response_screen())
                        .addToBackStack(null)
                        .commit()
                }
            }
        }

        val historyAdapter = HistoryAdapter(
            onItemClick = { items ->
                binding.searchInput.setText(items.username)
                binding.searchInput.setSelection(items.username.length)
                viewModel.getProfile(items.username)
            },
            onDeleteClick = { items ->
                viewModel.deleteHistory(items.username)
            }
        )

        var latestUsername: String? = null
        binding.historyRecycler.layoutManager = LinearLayoutManager(requireContext())
        binding.historyRecycler.adapter = historyAdapter
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.searchHistory.collect { historyList ->
                val hasHistory = historyList.isNotEmpty()
                binding.historyRecycler.visibility = if (hasHistory) View.VISIBLE else View.GONE
                binding.emptyHistoryLayout.visibility = if (hasHistory) View.GONE else View.VISIBLE
                binding.btnClearHistory.visibility = if (hasHistory) View.VISIBLE else View.GONE
                latestUsername = historyList.firstOrNull()?.username
                binding.tvStatSaved.text = historyList.size.toString()
                binding.tvStatLastUser.text = latestUsername?.let { "@$it" } ?: "--"
                historyAdapter.submitList(historyList)
            }
        }

        binding.btnThemeToggle.setOnClickListener {
            val currentDarkMode = viewModel.uiState.value.dark_mode ?: return@setOnClickListener
            viewModel.setDark_mode(!currentDarkMode)
        }

        binding.tileLastProfile.setOnClickListener {
            val target = latestUsername
            if (target.isNullOrBlank()) {
                Toast.makeText(requireContext(), "No recent profile to scan", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.searchInput.setText(target)
            binding.searchInput.setSelection(target.length)
            viewModel.getProfile(target)
        }



        binding.btnClearHistory.setOnClickListener {
            viewModel.clearAllHistory()
        }

        binding.searchButton.setOnClickListener { button ->
            // Tactile spring press feedback
            button.animate()
                .scaleX(0.88f)
                .scaleY(0.88f)
                .setDuration(90)
                .withEndAction {
                    button.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(180)
                        .setInterpolator(OvershootInterpolator(2f))
                        .start()
                }
                .start()

            val cleanUsername = binding.searchInput.text.toString().trim()
            if (cleanUsername.isEmpty()) {
                binding.searchInput.error = "Enter a username"
                shakeView(binding.searchBar) // Subtle error shake
                return@setOnClickListener
            }
            viewModel.getProfile(cleanUsername)
        }
    }

    private fun playEntranceAnimation() {
        val viewsToAnimate = listOf(
            binding.liveStatsContainer,
            binding.searchBar,
            binding.historyContainer
        )
        viewsToAnimate.forEachIndexed { index, target ->
            target.alpha = 0f
            target.translationY = 36f
            target.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(index * 70L)
                .setDuration(360)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun updateSearchingAnimation(isSearching: Boolean) {
        if (isSearching) {
            binding.searchButton.isEnabled = false
            binding.searchInput.isEnabled = false

            // Smooth crossfade: search icon -> spinner
            binding.imgSearchIcon.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).setDuration(150)
                .withEndAction { binding.imgSearchIcon.visibility = View.GONE }.start()

            binding.progressSearch.apply {
                alpha = 0f
                scaleX = 0.5f
                scaleY = 0.5f
                visibility = View.VISIBLE
                animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
            }

            binding.progressSearchHorizontal.visibility = View.VISIBLE

            // Show pulsing scanning label
            val query = binding.searchInput.text.toString().trim().replace("@", "")
            binding.tvSearchStatus.text = "Scanning @$query..."
            binding.tvSearchStatus.visibility = View.VISIBLE

            if (statusPulseAnimator == null) {
                statusPulseAnimator = ObjectAnimator.ofFloat(binding.tvSearchStatus, View.ALPHA, 1f, 0.35f).apply {
                    duration = 650
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    start()
                }
            }

            if (searchPulseAnimator == null) {
                searchPulseAnimator = ObjectAnimator.ofFloat(binding.searchBar, View.ALPHA, 1f, 0.78f).apply {
                    duration = 700
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    start()
                }
            }
        } else {
            binding.searchButton.isEnabled = true
            binding.searchInput.isEnabled = true

            stopSearchAnimators()
            binding.searchBar.alpha = 1f
            binding.tvSearchStatus.visibility = View.GONE
            binding.progressSearchHorizontal.visibility = View.GONE

            binding.progressSearch.visibility = View.GONE
            binding.imgSearchIcon.apply {
                visibility = View.VISIBLE
                animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
            }
        }
    }

    private fun shakeView(target: View) {
        ObjectAnimator.ofFloat(target, View.TRANSLATION_X, 0f, -14f, 14f, -10f, 10f, -5f, 5f, 0f)
            .setDuration(350)
            .start()
    }

    private fun updateNetworkStatus(isOnline: Boolean) {
        val colorRes = if (isOnline) R.color.accent_emerald else R.color.accent_pink
        val color = ContextCompat.getColor(requireContext(), colorRes)
        binding.statusDot.backgroundTintList = ColorStateList.valueOf(color)
        binding.tvStatusLabel.setTextColor(color)
        binding.tvStatusLabel.text = if (isOnline) "ONLINE" else "OFFLINE"
    }

    fun setThemeToggleState(isDarkMode: Boolean) {
        binding.imgThemeIcon.setImageResource(
            if (isDarkMode) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon
        )
        val tintRes = if (isDarkMode) R.color.accent_amber else R.color.accent_purple_bright
        binding.imgThemeIcon.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(requireContext(), tintRes)
        )
        binding.btnThemeToggle.contentDescription =
            if (isDarkMode) "Switch to light mode" else "Switch to dark mode"
    }

    fun applyTheme(isDarkMode: Boolean) {
        val targetMode = if (isDarkMode) {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }
        if (AppCompatDelegate.getDefaultNightMode() != targetMode) {
            AppCompatDelegate.setDefaultNightMode(targetMode)
        }
    }

    private fun stopSearchAnimators() {
        searchPulseAnimator?.cancel()
        searchPulseAnimator = null
        statusPulseAnimator?.cancel()
        statusPulseAnimator = null
    }




    override fun onDestroyView() {
        super.onDestroyView()
        stopSearchAnimators()
        viewBinding = null
    }
}