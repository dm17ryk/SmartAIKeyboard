package com.github.dm17ryk.smartaikeyboard.screenshots

import com.github.dm17ryk.smartaikeyboard.settings.FontDownloads
import com.github.dm17ryk.smartaikeyboard.settings.FontPreviews
import org.junit.rules.ExternalResource

/**
 * The font gallery as on a phone with Play services (#324): every font has a card, and the cloud
 * fonts' previews are on their way, so their cards show the placeholder. Tests have no provider and
 * no network; nothing is fetched. Cleared after each image.
 */
class FontPreviewsPending : ExternalResource() {
    override fun before() {
        FontPreviews.reset()
        FontDownloads.providerForTests = true
        FontPreviews.source = FontPreviews.Source { _, _, _, _ -> }
    }

    override fun after() {
        FontDownloads.providerForTests = null
        FontPreviews.reset()
    }
}
