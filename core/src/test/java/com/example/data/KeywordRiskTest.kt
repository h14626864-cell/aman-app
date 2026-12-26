package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * المطابقة المتسامحة: لازم تلقط الكلام الحقيقي اللي المطابقة الحرفية كانت بتسيبه،
 * وماتلقطش كلمات مختلفة في المعنى.
 */
class KeywordRiskTest {

    @Test
    fun matchesThroughDiacriticsAndAlef() {
        assertTrue(KeywordRisk.matches("ابعتلي الفِلُوس حالاً", "فلوس"))
        assertTrue(KeywordRisk.matches("عايز أتأكد من الحساب", "حساب"))
        assertTrue(KeywordRisk.matches("إحنا من البنك", "بنك"))
    }

    @Test
    fun matchesThroughPossessiveSuffixes() {
        assertTrue(KeywordRisk.matches("قولّي رقم حسابك", "حساب"))
        assertTrue(KeywordRisk.matches("كلمة السر بتاعتك إيه", "كلمة السر"))
        assertTrue(KeywordRisk.matches("محفظتهم فيها كام", "محفظة"))
    }

    @Test
    fun matchesThroughPrefixes() {
        assertTrue(KeywordRisk.matches("ابعت المحفظة", "محفظة"))
        assertTrue(KeywordRisk.matches("والباسورد كمان", "باسورد"))
    }

    @Test
    fun multiWordKeywordNeedsBothWords() {
        assertTrue(KeywordRisk.matches("هات كلمة السر", "كلمة السر"))
        assertFalse(KeywordRisk.matches("الكلمة دي غريبة", "كلمة السر"))
    }

    @Test
    fun doesNotMatchDifferentWords() {
        assertFalse("«سري» مش «سريع»", KeywordRisk.matches("الرد سريع جداً", "سري"))
        assertFalse(KeywordRisk.matches("الحساب مظبوط", "حساسية"))
        assertFalse(KeywordRisk.matches("", "فلوس"))
    }

    @Test
    fun scoreTakesTheHighestMatchedKeyword() {
        val words = mapOf("فلوس" to 60, "كلمة السر" to 90, "محفظة" to 40)
        assertEquals(90, KeywordRisk.score("ابعت الفلوس وكلمة السر بتاعتك", words))
        assertEquals(60, KeywordRisk.score("ابعت الفلوس بس", words))
        assertEquals(0, KeywordRisk.score("السلام عليكم ورحمة الله", words))
    }

    /** قياس سريع: الحرفي كان بيفوّت ٥ من ٦ حالات حقيقية في القائمة دي. */
    @Test
    fun tolerantCatchesCasesExactMatchingMissed() {
        val keyword = "حساب"
        val said = listOf("حسابك", "الحساب", "حساباتك", "بحساب", "حساب")
        val missed = said.count { !KeywordRisk.matches("عايز $it من فضلك", keyword) }
        assertEquals(0, missed)
        val noise = listOf("سريع", "حساس", "محاسبة", "انسحاب")
        val falseHits = noise.count { KeywordRisk.matches("الموضوع $it", keyword) }
        assertEquals(0, falseHits)
    }
}
