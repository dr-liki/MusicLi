package com.drliki.MusicLi.utils.romanize

import com.drliki.MusicLi.utils.MultiLangRomanizer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IndicRomanizerTest {

    @Test
    fun `hindi devanagari handles inherent schwa, schwa deletion, and nukta cleanly`() {
        assertEquals("kamal", IndicRomanizer.romanize("कमल"))
        assertEquals("dil", IndicRomanizer.romanize("दिल"))
        assertEquals("sapnaa", IndicRomanizer.romanize("सपना"))
        assertEquals("kahaanee", IndicRomanizer.romanize("कहानी"))
        assertEquals("prem", IndicRomanizer.romanize("प्रेम"))
        assertEquals("zamaanaa", IndicRomanizer.romanize("ज़माना"))
        assertEquals("na", IndicRomanizer.romanize("न"))
        assertEquals("main", IndicRomanizer.romanize("मैं"))
    }

    @Test
    fun `marathi devanagari supports retroflex l and marathi gy to dny heuristic`() {
        assertEquals("baal dnyaan", IndicRomanizer.romanize("बाळ ज्ञान"))
    }

    @Test
    fun `punjabi gurmukhi handles inherent vowels and addak gemination`() {
        assertEquals("man", IndicRomanizer.romanize("ਮਨ"))
        assertEquals("rabb", IndicRomanizer.romanize("ਰੱਬ"))
        assertEquals("dil", IndicRomanizer.romanize("ਦਿਲ"))
    }

    @Test
    fun `kannada and telugu preserve word-final vowels and assimilate anusvara`() {
        assertEquals("kannada", IndicRomanizer.romanize("ಕನ್ನಡ"))
        assertEquals("manasu", IndicRomanizer.romanize("ಮನಸು"))
        assertEquals("premam", IndicRomanizer.romanize("ಪ್ರೇಮಂ"))

        assertEquals("telugu", IndicRomanizer.romanize("తెలుగు"))
        assertEquals("prema", IndicRomanizer.romanize("ప్రేమ"))
        assertEquals("nenu", IndicRomanizer.romanize("నేను"))
        assertEquals("sangeetam", IndicRomanizer.romanize("సంగీతం"))
    }

    @Test
    fun `tamil and malayalam handle chillu, voicing, and special consonants`() {
        assertEquals("kaadhal", IndicRomanizer.romanize("காதல்"))
        assertEquals("mazhai", IndicRomanizer.romanize("மழை"))
        assertEquals("thangam", IndicRomanizer.romanize("தங்கம்"))
        assertEquals("nee", IndicRomanizer.romanize("நீ"))
        assertEquals("nee", IndicRomanizer.romanize("நீ", RomanizationStyle.COMPACT))
        assertEquals("neeyae", IndicRomanizer.romanize("நீயே"))
        assertEquals("neeyae", IndicRomanizer.romanize("நீயே", RomanizationStyle.COMPACT))
        assertEquals("naeram", IndicRomanizer.romanize("நேரம்"))
        assertEquals("naeram", IndicRomanizer.romanize("நேரம்", RomanizationStyle.COMPACT))
        assertEquals("neenga", IndicRomanizer.romanize("நீங்க"))
        assertEquals("neer", IndicRomanizer.romanize("நீர்", RomanizationStyle.COMPACT))
        assertEquals("meen", IndicRomanizer.romanize("மீன்"))
        assertEquals("veedu", IndicRomanizer.romanize("வீடு", RomanizationStyle.COMPACT))
        assertEquals("ee", IndicRomanizer.romanize("ஈ", RomanizationStyle.COMPACT))
        assertEquals("aen", IndicRomanizer.romanize("ஏன்", RomanizationStyle.COMPACT))
        assertEquals("sinna", IndicRomanizer.romanize("சின்ன"))
        assertEquals("fona", IndicRomanizer.romanize("ஃபோன"))

        assertEquals("malayaalam", IndicRomanizer.romanize("മലയാളം"))
        assertEquals("malayalam", IndicRomanizer.romanize("മലയാളം", RomanizationStyle.COMPACT))
        assertEquals("mazha", IndicRomanizer.romanize("മഴ"))
        assertEquals("avan", IndicRomanizer.romanize("അവൻ"))
        assertEquals("athu", IndicRomanizer.romanize("അതു്"))
    }

    @Test
    fun `mixed english and indic lines preserve english and compact style shortens long vowels`() {
        assertEquals("Baby ninna kannalli", IndicRomanizer.romanize("Baby ನಿನ್ನ ಕಣ್ಣಲ್ಲಿ"))
        assertEquals("sapna", IndicRomanizer.romanize("सपना", RomanizationStyle.COMPACT))
        assertEquals("kahani", IndicRomanizer.romanize("कहानी", RomanizationStyle.COMPACT))

        assertTrue(MultiLangRomanizer.isScriptThatNeedsRomanization("ಕನ್ನಡ"))
        assertTrue(MultiLangRomanizer.isScriptThatNeedsRomanization("தமிழ்"))
        assertTrue(MultiLangRomanizer.isScriptThatNeedsRomanization("తెలుగు"))
        assertTrue(MultiLangRomanizer.isScriptThatNeedsRomanization("മലയാളം"))
        assertTrue(MultiLangRomanizer.isScriptThatNeedsRomanization("हिन्दी"))
        assertTrue(MultiLangRomanizer.isScriptThatNeedsRomanization("ਪੰਜਾਬੀ"))
        assertTrue(MultiLangRomanizer.isScriptThatNeedsRomanization("اردو"))
        assertFalse(MultiLangRomanizer.isScriptThatNeedsRomanization("English Lyrics"))
    }

    @Test
    fun `urdu nastaliq handles common lyrics, aspiration, noon ghunna, and compact style`() {
        assertEquals("dil main mohabbat hai", IndicRomanizer.romanize("دل میں محبت ہے"))
        assertEquals("teri aankhon main", IndicRomanizer.romanize("تیری آنکھوں میں"))
        assertEquals("phool aur chaand", IndicRomanizer.romanize("پھول اور چاند"))
        assertEquals("phul aur chand", IndicRomanizer.romanize("پھول اور چاند", RomanizationStyle.COMPACT))
        assertEquals("Baby mere saath", IndicRomanizer.romanize("Baby میرے ساتھ"))
    }

    @Test
    fun `v132 indic and cjk accuracy improvements handle nasal schwa, exceptions, gurmukhi, tamil, korean, chinese`() {
        // Indic lexicon & anusvara/chandrabindu preservation
        assertEquals("intezaar", IndicRomanizer.romanize("इंतज़ार"))
        assertEquals("zindagi", IndicRomanizer.romanize("ज़िंदगी"))
        assertEquals("mohabbat", IndicRomanizer.romanize("मोहब्बत"))
        assertEquals("aankhein", IndicRomanizer.romanize("आँखें"))

        // Gurmukhi subscript pairin ha & Tamil Grantha Sri
        assertEquals("parhnaa", IndicRomanizer.romanize("ਪੜ੍ਹਨਾ"))
        assertEquals("shree", IndicRomanizer.romanize("ஶ்ரீ"))

        // Korean h-aspiration & nasal assimilation
        assertEquals("jota", MultiLangRomanizer.romanizeKorean("좋다"))
        assertEquals("jongno", MultiLangRomanizer.romanizeKorean("종로"))

        // Chinese bidirectional context polyphones
        val shenme = MultiLangRomanizer.romanizeChinese("什么")
        assertTrue(shenme?.contains("shen") == true && shenme.contains("me"))
        val haishi = MultiLangRomanizer.romanizeChinese("还是")
        assertTrue(haishi?.contains("hai") == true && haishi.contains("shi"))
        val zhangda = MultiLangRomanizer.romanizeChinese("长大")
        assertTrue(zhangda?.contains("zhang") == true && zhangda.contains("da"))
    }
}
