package dev.betterrail.mobile

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class RailDesignTest {
    private val chat = Chat("id", Space("w", "main", false), "Заголовок")

    @Test
    fun inputOutranksExecutionAndPause() {
        val waiting = chat.copy(running = true, paused = true, question = true)
        assertEquals(blue, waiting.signal())
        assertEquals("Ждёт ответа", waiting.phase())
        assertEquals("Пауза", waiting.copy(question = false).phase())
        assertEquals("В очереди", chat.copy(queue = 2).phase())
        assertEquals("В работе", chat.copy(running = true).phase())
        assertEquals("", chat.phase())
    }

    @Test
    fun colorPickerAndGroupPaletteAgree() {
        assertEquals(6, tones.size)
        assertEquals(tones.size, toneNames.distinct().size)
    }

    @Test
    fun bodyColorsContrastOnDarkSurfaces() {
        for (text in tones + listOf(ink, muted)) {
            for (base in listOf(bg, panel, raised)) {
                val contrast = (text.luminance() + .05f) / (base.luminance() + .05f)
                assertTrue("Text $text on $base ($contrast)", contrast >= 4.5f)
            }
        }
    }
}
