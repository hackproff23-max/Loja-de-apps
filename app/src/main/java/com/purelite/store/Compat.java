package com.purelite.store;

import android.os.Build;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compatibilidade de versões com o Android e a arquitetura deste aparelho. */
public class Compat {
    private static final Pattern ANDROID = Pattern.compile("Android\\s*(\\d+(?:\\.\\d+)?)\\s*\\+?", Pattern.CASE_INSENSITIVE);
    private static final Pattern API = Pattern.compile("(?:API|SDK)\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final String[] ABIS = {"arm64-v8a", "armeabi-v7a", "armeabi", "x86_64", "x86"};

    /** Lê "Android 5.0+" e devolve o nível de API (-1 se não achar). */
    public static int sdkFromText(String t) {
        Matcher m = ANDROID.matcher(t);
        if (m.find()) return apiFor(Double.parseDouble(m.group(1)));
        m = API.matcher(t);
        if (m.find()) return Integer.parseInt(m.group(1));
        return -1;
    }

    static int apiFor(double v) {
        if (v >= 15) return 35;
        if (v >= 14) return 34;
        if (v >= 13) return 33;
        if (v >= 12.1) return 32;
        if (v >= 12) return 31;
        if (v >= 11) return 30;
        if (v >= 10) return 29;
        if (v >= 9) return 28;
        if (v >= 8.1) return 27;
        if (v >= 8) return 26;
        if (v >= 7.1) return 25;
        if (v >= 7) return 24;
        if (v >= 6) return 23;
        if (v >= 5.1) return 22;
        if (v >= 5) return 21;
        if (v >= 4.4) return 19;
        if (v >= 4.3) return 18;
        if (v >= 4.2) return 17;
        if (v >= 4.1) return 16;
        return 14;
    }

    public static boolean sdkOk(int minSdk) {
        return minSdk < 0 || minSdk <= Build.VERSION.SDK_INT;
    }

    /** Se o texto cita arquiteturas, pelo menos uma precisa ser suportada pelo aparelho. */
    public static boolean abiOk(String text) {
        String low = text.toLowerCase();
        boolean mentioned = false;
        for (String abi : ABIS) {
            if (Pattern.compile("\\b" + Pattern.quote(abi) + "\\b").matcher(low).find()) {
                mentioned = true;
                for (String mine : Build.SUPPORTED_ABIS) {
                    if (mine.equalsIgnoreCase(abi)) return true;
                }
            }
        }
        return !mentioned;
    }

    /** Nome amigável do Android a partir do nível de API. */
    public static String androidName(int api) {
        switch (api) {
            case 35: return "15";
            case 34: return "14";
            case 33: return "13";
            case 32: return "12L";
            case 31: return "12";
            case 30: return "11";
            case 29: return "10";
            case 28: return "9";
            case 27: return "8.1";
            case 26: return "8.0";
            case 25: return "7.1";
            case 24: return "7.0";
            case 23: return "6.0";
            case 22: return "5.1";
            case 21: return "5.0";
            case 19: return "4.4";
            default: return "(API " + api + ")";
        }
    }
}
