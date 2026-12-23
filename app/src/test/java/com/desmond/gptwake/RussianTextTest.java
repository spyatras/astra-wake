package com.desmond.gptwake;
import static org.junit.Assert.*;
import org.junit.Test;
public class RussianTextTest {
    @Test public void acceptsArbitraryRussianPhrases() {
        assertTrue(WakeWordTokenizer.convertRussian("Астра, красотка").ok);
        assertTrue(WakeWordTokenizer.convertRussian("Астра, миллион рублей").ok);
        assertTrue(WakeWordTokenizer.convertRussian("Астра").ok);
        assertFalse(WakeWordTokenizer.convertRussian("hey Astra").ok);
        assertFalse(WakeWordTokenizer.convertRussian("123").ok);
    }
    @Test public void matchesCompletePhraseOnly() {
        assertTrue(RussianText.matches("АСТРА привет", "Астра, привет!"));
        assertTrue(RussianText.matches("елка", "Ёлка"));
        assertFalse(RussianText.matches("алло астра привет", "Астра привет"));
        assertFalse(RussianText.matches("не астра", "Астра"));
        assertFalse(RussianText.matches("просто привет", "Астра привет"));
        assertFalse(RussianText.matches("", ""));
    }
}
