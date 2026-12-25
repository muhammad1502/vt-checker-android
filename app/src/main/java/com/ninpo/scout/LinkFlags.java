package com.ninpo.scout;

import android.content.Context;

import androidx.annotation.NonNull;

import java.net.IDN;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Warning signs in a link or domain, worked out on the phone with no lookup:
 * the tricks scam texts use to hide where a link really goes. They are hints,
 * not a verdict; VirusTotal's report is the check.
 */
final class LinkFlags {

    /** Common link shorteners: the real address is hidden behind them. */
    private static final Set<String> SHORTENERS = new HashSet<>(Arrays.asList(
            "bit.ly", "tinyurl.com", "t.co", "goo.gl", "is.gd", "ow.ly", "buff.ly", "rebrand.ly",
            "cutt.ly", "shorturl.at", "tiny.cc", "rb.gy", "s.id", "t.ly", "bl.ink", "short.io", "v.gd"));

    /**
     * Endings with persistently high abuse (Spamhaus domain reputation reports,
     * 2025). Many honest sites use them too, so this is only a hint.
     */
    private static final Set<String> RISKY_TLDS = new HashSet<>(Arrays.asList(
            "top", "xyz", "click", "buzz", "cfd", "sbs", "icu", "rest", "zip", "mov", "cyou", "bond", "lol"));

    /** Brands scam texts imitate most, and the domains that really are theirs. */
    private static final Map<String, String[]> BRANDS = new TreeMap<>();

    static {
        BRANDS.put("paypal", new String[] {"paypal.com", "paypal.me"});
        BRANDS.put("apple", new String[] {"apple.com"});
        BRANDS.put("icloud", new String[] {"icloud.com"});
        BRANDS.put("google", new String[] {"google.com", "google.co.uk", "google.com.pk"});
        BRANDS.put("microsoft", new String[] {"microsoft.com"});
        BRANDS.put("outlook", new String[] {"outlook.com", "live.com"});
        BRANDS.put("office365", new String[] {"office.com", "microsoft.com"});
        BRANDS.put("amazon", new String[] {"amazon.com", "amazon.co.uk", "amazon.de", "amazon.ae"});
        BRANDS.put("netflix", new String[] {"netflix.com"});
        BRANDS.put("facebook", new String[] {"facebook.com", "fb.com"});
        BRANDS.put("instagram", new String[] {"instagram.com"});
        BRANDS.put("whatsapp", new String[] {"whatsapp.com", "whatsapp.net", "wa.me"});
        BRANDS.put("dhl", new String[] {"dhl.com", "dhl.de"});
        BRANDS.put("fedex", new String[] {"fedex.com"});
        BRANDS.put("usps", new String[] {"usps.com"});
        BRANDS.put("ups", new String[] {"ups.com"});
        BRANDS.put("chase", new String[] {"chase.com"});
        BRANDS.put("wellsfargo", new String[] {"wellsfargo.com"});
        BRANDS.put("binance", new String[] {"binance.com"});
        BRANDS.put("coinbase", new String[] {"coinbase.com"});
    }

    private LinkFlags() {}

    /** Plain-language warnings for this item; empty for hashes and clean-looking links. */
    @NonNull
    static List<String> of(@NonNull Context context, @NonNull Indicator item) {
        List<String> flags = new ArrayList<>();
        String host;
        String value = item.value;
        if (item.type == Indicator.Type.URL) {
            int start = value.indexOf("://");
            String rest = start < 0 ? value : value.substring(start + 3);
            int end = 0;
            while (end < rest.length() && "/?#".indexOf(rest.charAt(end)) < 0) end++;
            String authority = rest.substring(0, end);
            int at = authority.lastIndexOf('@');
            host = authority.substring(at + 1);
            if (host.startsWith("[")) {
                host = host.substring(0, Math.max(1, host.indexOf(']') + 1));
            } else if (host.indexOf(':') >= 0) {
                host = host.substring(0, host.indexOf(':'));
            }
            if (at >= 0) flags.add(context.getString(R.string.flag_userinfo, host));
            if (host.startsWith("[") || host.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
                flags.add(context.getString(R.string.flag_ip_link));
                return flags;
            }
        } else if (item.type == Indicator.Type.DOMAIN) {
            host = value;
        } else {
            return flags;
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);

        if (host.startsWith("xn--") || host.contains(".xn--") || !isAscii(host)) {
            String shown;
            try {
                shown = IDN.toUnicode(host, IDN.ALLOW_UNASSIGNED);
            } catch (IllegalArgumentException e) {
                shown = host;
            }
            flags.add(context.getString(R.string.flag_lookalike, shown));
        }
        if (SHORTENERS.contains(host) || SHORTENERS.contains(stripWww(host))) {
            flags.add(context.getString(R.string.flag_shortener));
        }
        for (Map.Entry<String, String[]> brand : BRANDS.entrySet()) {
            if (mentions(host, brand.getKey()) && !ownedBy(host, brand.getValue())) {
                flags.add(context.getString(R.string.flag_brand, displayName(brand.getKey()), registrable(host)));
                break;
            }
        }
        String tld = host.substring(host.lastIndexOf('.') + 1);
        if (RISKY_TLDS.contains(tld)) flags.add(context.getString(R.string.flag_tld, "." + tld));
        return flags;
    }

    /** The brand is a whole word in the address, as in paypal.secure-login.top or paypal-help.com. */
    private static boolean mentions(String host, String brand) {
        for (String word : host.split("[.\\-_]")) {
            if (word.equals(brand)) return true;
        }
        return false;
    }

    private static boolean ownedBy(String host, String[] domains) {
        for (String domain : domains) {
            if (host.equals(domain) || host.endsWith("." + domain)) return true;
        }
        return false;
    }

    /**
     * The name someone registered: the last two labels, or three under a two-letter
     * country ending with a short second label (example.co.uk).
     * shortcut: no public suffix list, so rare endings may show one label too few; bundle the list if that matters.
     */
    @NonNull
    static String registrable(@NonNull String host) {
        String[] labels = host.split("\\.");
        int n = labels.length;
        if (n <= 2) return host;
        boolean countrySecondLevel = labels[n - 1].length() == 2 && labels[n - 2].length() <= 3;
        int keep = countrySecondLevel ? 3 : 2;
        return String.join(".", Arrays.copyOfRange(labels, Math.max(0, n - keep), n));
    }

    private static String stripWww(String host) {
        return host.startsWith("www.") ? host.substring(4) : host;
    }

    private static boolean isAscii(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 127) return false;
        return true;
    }

    /** How the brand writes its own name. */
    private static String displayName(String brand) {
        switch (brand) {
            case "paypal": return "PayPal";
            case "icloud": return "iCloud";
            case "office365": return "Office 365";
            case "whatsapp": return "WhatsApp";
            case "fedex": return "FedEx";
            case "wellsfargo": return "Wells Fargo";
            case "dhl": case "ups": case "usps": return brand.toUpperCase(Locale.ROOT);
            default: return Character.toUpperCase(brand.charAt(0)) + brand.substring(1);
        }
    }
}
