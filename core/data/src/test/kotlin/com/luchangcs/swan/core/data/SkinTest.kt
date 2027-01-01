package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.settings.CornerStyle
import com.luchangcs.swan.core.data.settings.FullCoverPage
import com.luchangcs.swan.core.data.settings.LyricsAlign
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.TitleAlign
import com.luchangcs.swan.core.data.settings.ThemeMode
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.data.settings.UiStyle
import com.luchangcs.swan.core.data.skin.Skin
import org.junit.Test

class SkinTest {
    @Test
    fun `a skin only changes what it mentions`() {
        val ui = UiSettings(nowPlayingStyle = NowPlayingStyle.LYRICS, cornerScale = CornerStyle.SMALL.scale)
        val out = Skin("x", "X", theme = "dark", accent = "#c8893a").applyTo(ui)
        assertThat(out.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(out.customAccent).isEqualTo(0xFFC8893AL)
        assertThat(out.coverColors).isFalse()
        assertThat(out.nowPlayingStyle).isEqualTo(NowPlayingStyle.LYRICS)
        assertThat(out.cornerScale).isEqualTo(CornerStyle.SMALL.scale)
    }

    @Test
    fun `exported skin round-trips and matches the look it came from`() {
        val ui = Skin.BUILT_IN.first { it.id == "vinyl" }.applyTo(UiSettings())
        val text = Skin.json.encodeToString(Skin.serializer(), Skin.from(ui, "mine", "Mine", "sunset"))
        val back = Skin.json.decodeFromString(Skin.serializer(), text)
        assertThat(back.matches(ui)).isTrue()
        assertThat(back.icon).isEqualTo("sunset")
        assertThat(Skin.BUILT_IN.first { it.id == "neon" }.matches(ui)).isFalse()
    }

    @Test
    fun `the lyrics alignment travels with the skin`() {
        val ui = UiSettings(lyricsAlign = LyricsAlign.CENTER)
        val text = Skin.json.encodeToString(Skin.serializer(), Skin.from(ui, "c", "C", null))
        val back = Skin.json.decodeFromString(Skin.serializer(), text)
        assertThat(back.applyTo(UiSettings()).lyricsAlign).isEqualTo(LyricsAlign.CENTER)
    }

    @Test
    fun `the title alignment travels with the skin`() {
        val ui = UiSettings(titleAlign = TitleAlign.END)
        val text = Skin.json.encodeToString(Skin.serializer(), Skin.from(ui, "t", "T", null))
        val back = Skin.json.decodeFromString(Skin.serializer(), text)
        assertThat(back.applyTo(UiSettings()).titleAlign).isEqualTo(TitleAlign.END)
    }

    @Test
    fun `flat colors travel with the skin, and skins without the field keep the user's choice`() {
        val text = Skin.json.encodeToString(Skin.serializer(), Skin.from(UiSettings(gradients = false), "g", "G", null))
        val back = Skin.json.decodeFromString(Skin.serializer(), text)
        assertThat(back.applyTo(UiSettings()).gradients).isFalse()
        assertThat(Skin(id = "x", name = "X").applyTo(UiSettings(gradients = false)).gradients).isFalse()
    }

    @Test
    fun `the record's center hole travels with the skin`() {
        val text = Skin.json.encodeToString(Skin.serializer(), Skin.from(UiSettings(vinylHole = false), "v", "V", null))
        val back = Skin.json.decodeFromString(Skin.serializer(), text)
        assertThat(back.applyTo(UiSettings()).vinylHole).isFalse()
        assertThat(Skin(id = "x", name = "X").applyTo(UiSettings(vinylHole = false)).vinylHole).isFalse()
    }

    @Test
    fun `the full-cover page travels with the skin`() {
        val ui = UiSettings(fullCoverPage = FullCoverPage.DARK)
        val text = Skin.json.encodeToString(Skin.serializer(), Skin.from(ui, "d", "D", null))
        val back = Skin.json.decodeFromString(Skin.serializer(), text)
        assertThat(back.applyTo(UiSettings()).fullCoverPage).isEqualTo(FullCoverPage.DARK)
    }

    @Test
    fun `a custom corner size survives export`() {
        val ui = UiSettings(cornerScale = CornerStyle.snap(0.45f))
        val skin = Skin.from(ui, "c", "C", null)
        assertThat(skin.corners).isEqualTo("0.45")
        assertThat(skin.applyTo(UiSettings()).cornerScale).isEqualTo(ui.cornerScale)
    }

    @Test
    fun `unknown fields and values from newer versions are ignored`() {
        val skin = Skin.json.decodeFromString(
            Skin.serializer(),
            """{"id":"n","name":"New","format":9,"style":"HOLOGRAPHIC","sparkles":true,"accent":"not-a-color","theme":"LIGHT"}""",
        )
        val out = skin.applyTo(UiSettings(style = UiStyle.MINIMAL))
        assertThat(out.style).isEqualTo(UiStyle.MINIMAL)
        assertThat(out.themeMode).isEqualTo(ThemeMode.LIGHT)
        assertThat(out.customAccent).isNull()
    }
}
