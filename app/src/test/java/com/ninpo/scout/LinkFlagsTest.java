package com.ninpo.scout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class LinkFlagsTest {

    private final Context app = ApplicationProvider.getApplicationContext();

    private List<String> flags(String text) {
        return LinkFlags.of(app, IndicatorParser.parse(text).get(0));
    }

    private static boolean any(List<String> flags, String part) {
        return flags.stream().anyMatch(f -> f.contains(part));
    }

    @Test
    public void ordinaryLinksHaveNoWarnings() {
        assertTrue(flags("https://www.paypal.com/signin").isEmpty());
        assertTrue(flags("https://accounts.google.com/x").isEmpty());
        assertTrue(flags("example.co.uk").isEmpty());
        assertTrue(LinkFlags.of(app, new Indicator(Indicator.Type.FILE_HASH, "d41d8cd98f00b204e9800998ecf8427e")).isEmpty());
    }

    @Test
    public void brandNameOnSomeoneElsesSite() {
        List<String> f = flags("https://paypal.com.account-verify.top/login");
        assertTrue(f.toString(), any(f, "PayPal") && any(f, "account-verify.top"));
        assertTrue(any(f, ".top"));
        assertTrue(any(flags("usps-redelivery.com"), "USPS"));
        assertTrue("words only, not parts of words", flags("https://groups.example.com").isEmpty());
    }

    @Test
    public void hiddenAddressAfterAnAtSign() {
        assertTrue(any(flags("https://www.bank.com@evil.example/login"), "evil.example"));
    }

    @Test
    public void bareIpAddressLinks() {
        assertEquals(1, flags("http://203.0.113.9/login").size());
    }

    @Test
    public void lookalikeLettersAreSpelledOut() {
        // xn--pypal-4ve.com is "pаypal.com" with a Cyrillic а.
        assertTrue(any(flags("https://xn--pypal-4ve.com/"), "pаypal.com"));
    }

    @Test
    public void shortenedLinks() {
        assertTrue(any(flags("https://bit.ly/3abcd"), "shortened"));
    }

    @Test
    public void registrableDomain() {
        assertEquals("evil.top", LinkFlags.registrable("paypal.com.evil.top"));
        assertEquals("example.co.uk", LinkFlags.registrable("www.example.co.uk"));
    }
}
