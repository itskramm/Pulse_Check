package com.example.pulsecheck

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

class onboarding : AppCompatActivity() {

    private lateinit var viewPager: ViewPager2
    private lateinit var indicatorLayout: LinearLayout
    private lateinit var btnContinue: Button
    private lateinit var adapter: OnboardingAdapter

    private val bgImages = intArrayOf(
        R.drawable.splash,
        R.drawable.bg_white_blob,
        R.drawable.splash
    )

    private val fgImages = intArrayOf(
        R.drawable.fritened_woman,
        R.drawable.pulselogo,
        R.drawable.couple_walking
    )

    private val titles = arrayOf(
        "Fear is a human defense system for self-preservation",
        "PulseCheck was made for this exact reason",
        "PulseCheck fulfills a lot more than other emergency apps"
    )

    private val descriptions = arrayOf(
        "We feel a lot safer when we know we are around people we trust, so when in danger, one of the things we think about is how we are able to alert them about your situation so they can help",
        "PulseCheck is a smart personal safety app that detects unusual movement patterns and allows users to send emergency alerts to trusted contacts with their live location.",
        "Existing emergency apps lack intelligent motion detection and automatic alerts."
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        viewPager = findViewById(R.id.onboardingViewPager)
        indicatorLayout = findViewById(R.id.indicatorLayout)
        btnContinue = findViewById(R.id.btnContinue)

        adapter = OnboardingAdapter(titles, descriptions, bgImages, fgImages)
        viewPager.adapter = adapter

        setupIndicators()
        updateIndicators(0)

        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                updateIndicators(position)
                if (position == adapter.itemCount - 1) {
                    btnContinue.text = "Get Started"
                } else {
                    btnContinue.text = "Continue"
                }
            }
        })

        btnContinue.setOnClickListener {
            if (viewPager.currentItem + 1 < adapter.itemCount) {
                viewPager.currentItem = viewPager.currentItem + 1
            } else {
                SessionManager(this).setOnboardingDone(true)
                startActivity(Intent(this, Welcome::class.java))
                finish()
            }
        }
    }

    private fun setupIndicators() {
        indicatorLayout.removeAllViews()
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(8, 0, 8, 0)

        for (i in 0 until adapter.itemCount) {
            val dot = ImageView(applicationContext)
            dot.setImageDrawable(getDrawable(R.drawable.dot_inactive))
            dot.layoutParams = params
            indicatorLayout.addView(dot)
        }
    }

    private fun updateIndicators(position: Int) {
        for (i in 0 until indicatorLayout.childCount) {
            val dot = indicatorLayout.getChildAt(i) as ImageView
            dot.setImageDrawable(
                getDrawable(if (i == position) R.drawable.dot_active else R.drawable.dot_inactive)
            )
        }
    }

    // --- Inner Adapter ---
    inner class OnboardingAdapter(
        private val titles: Array<String>,
        private val descriptions: Array<String>,
        private val bgImages: IntArray,
        private val fgImages: IntArray
    ) : RecyclerView.Adapter<OnboardingAdapter.OnboardingViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OnboardingViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.activity_onboarding_slide, parent, false)
            return OnboardingViewHolder(view)
        }

        override fun onBindViewHolder(holder: OnboardingViewHolder, position: Int) {
            holder.tvTitle.text = titles[position]
            holder.tvDescription.text = descriptions[position]
            holder.ivBackground.setImageResource(bgImages[position])
            holder.ivForeground.setImageResource(fgImages[position])
        }

        override fun getItemCount(): Int = titles.size

        inner class OnboardingViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val tvTitle: TextView = itemView.findViewById(R.id.tvSlideTitle)
            val tvDescription: TextView = itemView.findViewById(R.id.tvSlideDescription)
            val ivBackground: ImageView = itemView.findViewById(R.id.ivSlideBackground)
            val ivForeground: ImageView = itemView.findViewById(R.id.ivSlideForeground)
        }
    }
}
