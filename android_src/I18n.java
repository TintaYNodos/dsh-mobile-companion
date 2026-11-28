/*
 * Copyright (c) 2026 Tinta y Nodos / Ismael Muñoz Reyes. All rights reserved.
 * SPDX-License-Identifier: BUSL-1.1
 * See LICENSE file in repository root for full terms.
 */
package com.tintaynodos.dshcompanion;

import android.content.Context;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Tabla central de textos del shell nativo (Java). El codigo sigue escrito en
 * espanol y cada texto visible pasa por {@link #t(String)}: por defecto se
 * devuelve la traduccion inglesa (en-US); solo si el usuario elige espanol se
 * devuelve el texto original.
 *
 * <p>No usa recursos de Android a proposito: el proyecto se compila con aapt2 +
 * javac sin Gradle y una tabla en Java evita tocar el contexto de cada pantalla.
 */
final class I18n {

    /** Prefijo del idioma que se queda con el texto original. */
    private static final String SPANISH = "es";

    /** Traducciones espanol -> ingles de los textos que pasan por t(). */
    private static final Map<String, String> ENGLISH = new HashMap<>();

    static {
        I18nEnglish1.fill(ENGLISH);
        I18nEnglish2.fill(ENGLISH);
    }

    /** Preferencia del usuario: null = idioma del telefono, TRUE = ingles, FALSE = espanol. */
    private static Boolean override = Boolean.TRUE;

    /** Idioma del sistema, detectado una vez. */
    private static final boolean SYSTEM_TRANSLATE = detectTranslate();

    /** Lee la preferencia de idioma. Se llama al arrancar la actividad. */
    static void init(Context context) {
        try {
            String value = context.getSharedPreferences(PrefKeys.PREFS, 0)
                    .getString(PrefKeys.KEY_LANG, "en");
            if ("es".equals(value)) override = Boolean.FALSE;
            else if ("system".equals(value)) override = null;
            else override = Boolean.TRUE;
        } catch (Throwable ignored) {
            override = Boolean.TRUE;
        }
    }

    private I18n() {
    }

    private static boolean detectTranslate() {
        try {
            String language = Locale.getDefault().getLanguage();
            if (language == null) return false;
            return !language.toLowerCase(Locale.ROOT).startsWith(SPANISH);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Traduce un texto espanol de la interfaz. Devuelve el mismo texto si el
     * usuario eligio espanol, si no hay traduccion o si llega null. Sin
     * preferencia guardada la app arranca en ingles.
     */
    public static String t(String es) {
        if (es == null || !isEnglish()) return es;
        String en = ENGLISH.get(es);
        return en != null ? en : es;
    }

    /** true si la interfaz se esta mostrando en ingles ahora mismo. */
    static boolean isEnglish() {
        return override != null ? override : SYSTEM_TRANSLATE;
    }
}
