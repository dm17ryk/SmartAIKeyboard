package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardLoader
import com.github.dm17ryk.smartaikeyboard.ui.AppIconColors
import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView
import com.github.dm17ryk.smartaikeyboard.ui.theme.BackdropPhoto
import com.github.dm17ryk.smartaikeyboard.ui.theme.BackdropRenderer
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.StylePrefs
import java.lang.ref.WeakReference

/**
 * The app's only screen: a home list of settings categories, each opening its own page (built by
 * [buildPage]). Pages about the look and feel keep a live keyboard pinned at the bottom, like the
 * real one, or at the top (Keys, Lights), so every change shows at once while the options scroll. Changes are saved
 * immediately and the keyboard picks them up the next time it opens.
 */
class SettingsActivity : AppCompatActivity(), SettingsHost {

    override val activity: AppCompatActivity get() = this
    override var style = KeyboardStyle()
        private set

    private lateinit var back: TextView
    private lateinit var heading: TextView
    private lateinit var scroll: ScrollView
    private lateinit var preview: LinearLayout
    private val previewKeyboard by lazy { DynamicKeyboardView(this) { } }
    private val appIconColors by lazy { AppIconColors(this) }

    /** The open category; null is the home list. With [SettingsPage.parent], this is the back stack. */
    private var page: SettingsPage? = null
    private var content: PageContent? = null
    private var homeScrollY = 0
    /** False until the first start: a page just built has already looked at what it shows. */
    private var started = false

    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = goBack()
    }

    /** Back from a page to the page it was opened from, or to the home list. */
    private fun goBack() = show(page?.parent)

    override fun open(page: SettingsPage) = show(page)

    override fun reload() {
        style = StylePrefs.load(this)
        renderPreview()
        show(page)
    }

    /** The system photo picker (#163): no gallery permission, the user hands over one picture. */
    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importPhoto(uri)
    }

    override fun pickPhoto() {
        photoPicker.launch(PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly).build())
    }

    /**
     * Copies the picked photo into the app's own files off the main thread, then puts it behind the
     * keys. The result does not depend on this screen: turning the phone recreates it meanwhile.
     */
    private fun importPhoto(uri: Uri) {
        val app = applicationContext
        BackdropRenderer.work({ BackdropPhoto.save(app, uri) }) { saved -> photoImported(app, saved) }
    }

    /** Shows a style that was saved without this screen (a photo imported across a rotation). */
    private fun showSaved(saved: KeyboardStyle) {
        style = saved
        renderPreview()
        content?.onStyle?.invoke(style)
    }

    override fun onDestroy() {
        if (shown?.get() === this) shown = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebugLog.ensureInit(this) // the keyboard service may not have started in this process yet
        style = StylePrefs.load(this)
        shown = WeakReference(this)
        setContentView(buildScreen())
        onBackPressedDispatcher.addCallback(this, backToHome)
        renderPreview()
        show(SettingsPage.byName(savedInstanceState?.getString(KEY_PAGE) ?: intent.getStringExtra(EXTRA_PAGE)))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PAGE, page?.name)
    }

    override fun onStart() {
        super.onStart()
        if (preview.visibility == View.VISIBLE) previewKeyboard.resumeLights()
        // Back from Recents or another app: the page may have something new to show (a crash card).
        if (started) content?.onStart?.invoke()
        started = true
    }

    override fun onStop() {
        previewKeyboard.pauseLights()
        previewKeyboard.finishEntrance()
        super.onStop()
    }

    override fun update(newStyle: KeyboardStyle) {
        if (newStyle == style) return
        val turnedOn = newStyle.entrance && !style.entrance
        style = newStyle
        StylePrefs.save(this, style)
        renderPreview()
        // Turning the entrance animation on shows it on the keyboard below the page.
        if (turnedOn && preview.visibility == View.VISIBLE) previewKeyboard.playEntrance()
        content?.onStyle?.invoke(style)
    }

    /** Header, the scrolling page, and the pinned keyboard under it. */
    private fun buildScreen(): View {
        back = TextView(this).apply {
            text = "←"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            contentDescription = "Back"
            val ripple = TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true) }
            setBackgroundResource(ripple.resourceId)
            setOnClickListener { goBack() }
        }
        heading = TextView(this).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(12), dp(16), dp(4))
            addView(back, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(heading, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        }
        scroll = ScrollView(this).apply { isFillViewport = true }
        preview = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            elevation = dp(8).toFloat()
        }
        val screen = column {
            addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        // Android 15+ draws apps edge to edge: keep the screen clear of the status and navigation bars.
        ViewCompat.setOnApplyWindowInsetsListener(screen) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        return screen
    }

    /** Opens [target], or the home list when null. */
    private fun show(target: SettingsPage?) {
        if (page == null) homeScrollY = scroll.scrollY
        page = target
        // Which page opened, by name only: the test guide (#223) counts it as that feature tried, also
        // while the keyboard's last field (a password or private one) keeps DebugLog paused.
        if (target != null) DebugLog.textFreeEvent("settings_${target.name.lowercase()}")
        val built = if (target == null) homePage(this) { show(it) } else buildPage(target, this)
        content = built
        scroll.removeAllViews()
        scroll.addView(built.root.apply { setPadding(dp(16), dp(8), dp(16), dp(32)) })
        scroll.post { scroll.scrollTo(0, if (target == null) homeScrollY else 0) }

        back.visibility = if (target == null) View.GONE else View.VISIBLE
        heading.text = target?.title ?: getString(R.string.app_name)
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (target == null) 26f else 22f)
        heading.setPadding(if (target == null) dp(12) else 0, 0, 0, 0)
        placePreview(onTop = target?.previewOnTop == true)
        setPreviewShown(target?.preview == true)
        backToHome.isEnabled = target != null
    }

    /** Pins the live keyboard above the scrolling page or under it (see [SettingsPage.previewOnTop]). */
    private fun placePreview(onTop: Boolean) {
        val screen = preview.parent as? LinearLayout ?: return
        // Both sit in the same screen (see the screen layout); if not, there is no order to change.
        if (scroll.parent !== screen) return
        val above = screen.indexOfChild(preview) < screen.indexOfChild(scroll)
        if (above == onTop) return
        val lp = preview.layoutParams
        screen.removeView(preview)
        if (onTop) screen.addView(preview, screen.indexOfChild(scroll), lp) else screen.addView(preview, lp)
    }

    /**
     * In a short window (landscape, split screen) the keyboard would leave no room for the options:
     * the preview is shown only when the window is tall enough for both. Resizing recreates the screen.
     */
    private fun previewFits(): Boolean = resources.configuration.screenHeightDp >= MIN_HEIGHT_FOR_PREVIEW_DP

    private fun setPreviewShown(wanted: Boolean) {
        val shown = wanted && previewFits()
        preview.visibility = if (shown) View.VISIBLE else View.GONE
        if (shown) {
            previewKeyboard.resumeLights()
        } else {
            previewKeyboard.pauseLights()
            previewKeyboard.finishEntrance() // a hidden keyboard plays no row snaps
        }
    }

    private fun renderPreview() {
        // Drawn as the keyboard shows it: the chosen theme after the light or dark mode (#46).
        val shown = StylePrefs.shown(this, style)
        previewKeyboard.style = shown
        // Here the app being typed in is this one: its own icon shows what "the app's color" does.
        previewKeyboard.appColor = if (style.lighting.usesAppColor) appIconColors.of(packageName) else null
        preview.setBackgroundColor(shown.theme.deck)
        previewKeyboard.buildInto(preview, KeyboardLoader.load(this, R.xml.layout_en_qwerty))
    }

    companion object {
        /** The page to open on, by [SettingsPage] name (the keyboard's panel opens On-device AI). */
        const val EXTRA_PAGE = "page"
        private const val KEY_PAGE = "settings_page"
        /** The tallest preview (keys at 140%) is about 380dp; this leaves room for the options. */
        private const val MIN_HEIGHT_FOR_PREVIEW_DP = 640

        /** The settings screen on show, if any (main thread only). */
        private var shown: WeakReference<SettingsActivity>? = null

        /**
         * A photo import ended: the new photo goes behind the keys in the saved style, which the
         * keyboard and any recreated screen read; the screen on show, if any, follows at once.
         */
        private fun photoImported(app: Context, saved: BackdropPhoto.Saved?) {
            val screen = shown?.get()?.takeUnless { it.isDestroyed }
            if (saved == null) {
                Toast.makeText(app, "Could not open that picture. Try another one.", Toast.LENGTH_LONG).show()
                return
            }
            val style = (screen?.style ?: StylePrefs.load(app)).withNewPhoto(saved.tint, saved.rev)
            StylePrefs.save(app, style)
            screen?.showSaved(style)
        }
    }
}
