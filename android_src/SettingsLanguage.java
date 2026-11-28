/*
 * Copyright (c) 2026 Tinta y Nodos / Ismael Muñoz Reyes. All rights reserved.
 * SPDX-License-Identifier: BUSL-1.1
 * See LICENSE file in repository root for full terms.
 */
package com.tintaynodos.dshcompanion;

import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import static com.tintaynodos.dshcompanion.PrefKeys.KEY_LANG;

/**
 * Seccion de idioma de Ajustes: Sistema, Espanol o English. Se guarda en
 * preferencias y se aplica al reiniciar la app.
 */
final class SettingsLanguage {
    private SettingsLanguage() {
    }

    static void addSection(MainActivity a, LinearLayout form) {
        form.addView(UiKit.sectionHeader(a, I18n.t("IDIOMA")));

        LinearLayout langRow = new LinearLayout(a);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams langParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        langParams.bottomMargin = ThemePalette.dp(a, 14);
        langRow.setLayoutParams(langParams);

        String curLang = a.prefs.getString(KEY_LANG, "en");
        Button btnLangSys = UiKit.actionCompact(a, I18n.t("Sistema"), "system".equals(curLang), () -> setLanguage(a, "system"));
        Button btnLangEs = UiKit.actionCompact(a, I18n.t("Español"), "es".equals(curLang), () -> setLanguage(a, "es"));
        Button btnLangEn = UiKit.actionCompact(a, I18n.t("English"), "en".equals(curLang), () -> setLanguage(a, "en"));

        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(ThemePalette.dp(a, 4));
        btnLangSys.setLayoutParams(lp1);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMarginStart(ThemePalette.dp(a, 2));
        lp2.setMarginEnd(ThemePalette.dp(a, 2));
        btnLangEs.setLayoutParams(lp2);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp3.setMarginStart(ThemePalette.dp(a, 4));
        btnLangEn.setLayoutParams(lp3);
        langRow.addView(btnLangSys);
        langRow.addView(btnLangEs);
        langRow.addView(btnLangEn);
        form.addView(langRow);

        TextView langHint = new TextView(a);
        langHint.setText(I18n.t("Se aplica al reiniciar la app."));
        langHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        langHint.setTextColor(ThemePalette.inkDim(a));
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.bottomMargin = ThemePalette.dp(a, 12);
        langHint.setLayoutParams(hintParams);
        form.addView(langHint);
    }

    /** Guarda el idioma elegido y avisa de que se aplica al reiniciar. */
    private static void setLanguage(MainActivity a, String code) {
        a.prefs.edit().putString(KEY_LANG, code).apply();
        Toast.makeText(a, I18n.t("Idioma cambiado. Reinicia la app para verlo en todas las pantallas."), Toast.LENGTH_LONG).show();
        if (a.settingsDialog != null && a.settingsDialog.isShowing()) a.settingsDialog.dismiss();
    }
}
