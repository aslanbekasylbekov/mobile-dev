package com.aslanbek.fitclub.exercises

import com.aslanbek.fitclub.data.remote.HtmlText
import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlTextTest {

    @Test
    fun `paragraphs and line breaks become new lines`() {
        assertEquals(
            "Stand straight.\nFeet apart.\nBend your knees.",
            HtmlText.toPlainText("<p>Stand straight.<br>Feet apart.</p>\n<p>Bend   your knees.</p>")
        )
    }

    @Test
    fun `list items become bullets`() {
        assertEquals(
            "Steps:\n\n• One\n• Two",
            HtmlText.toPlainText("<p>Steps:</p><ul><li>One</li><li class=\"x\">Two</li></ul>")
        )
    }

    @Test
    fun `entities are decoded once`() {
        assertEquals(
            "5 – 10 reps, 90° & \"slow\" <tempo> é &lt;",
            HtmlText.toPlainText("5&nbsp;&ndash; 10 reps, 90&deg; &amp; &quot;slow&quot; &lt;tempo&gt; &#233; &amp;lt;")
        )
    }

    @Test
    fun `blank description stays empty`() {
        assertEquals("", HtmlText.toPlainText("   "))
        assertEquals("", HtmlText.toPlainText("<p></p>"))
    }
}
