/*
 * Copyright (c) 2026 Tinta y Nodos / Ismael Muñoz Reyes. All rights reserved.
 * SPDX-License-Identifier: BUSL-1.1
 * See LICENSE file in repository root for full terms.
 */
package com.tintaynodos.dshcompanion;

import android.view.View;

/**
 * Geometria de la pildora flotante: area util de la ventana, barras del
 * sistema y limites de arrastre. Vive aparte de PillUi para que la logica de
 * posicion se pueda comprobar sin construir la vista.
 */
final class PillGeometry {
    private PillGeometry() {
    }

    /** Pildora fija: se queda donde esta y no se puede arrastrar. La posicion
     * se ancla abajo a la derecha, dentro del area util (nunca bajo la barra de
     * navegacion del telefono). */
    static boolean isFixed(MainActivity a) {
        return a.prefs != null && a.prefs.getBoolean(PrefKeys.KEY_PILL_FIXED, false);
    }

    /** Area util real de la ventana (sin barras del sistema). `heightPixels`
     * incluye la barra de navegacion y dejaba la pildora debajo de ella. */
    static int[] contentSize(MainActivity a) {
        int w = 0;
        int h = 0;
        try {
            View decor = a.getWindow().getDecorView();
            w = decor.getWidth();
            h = decor.getHeight();
        } catch (Exception ignored) {
        }
        if (w <= 0) w = a.getResources().getDisplayMetrics().widthPixels;
        if (h <= 0) h = a.getResources().getDisplayMetrics().heightPixels;
        return new int[]{w, h};
    }

    /** Limites de pantalla para que la pildora no se salga por ningun borde. */
    static float clampX(MainActivity a, float x, int width) {
        int[] bars = systemBars(a);
        int[] size = contentSize(a);
        int screen = size[0];
        float margin = ThemePalette.dp(a, 8);
        float left = Math.max(margin, bars[2] + margin);
        float rightLimit = screen - width - bars[3] - margin;
        return Math.max(left, Math.min(x, Math.max(left, rightLimit)));
    }

    /** Insets de las barras del sistema: el area util de arrastre es la que
     * queda entre la barra de estado y la de navegacion, no la pantalla entera. */
    private static int[] systemBars(MainActivity a) {
        int top = 0;
        int bottom = 0;
        int left = 0;
        int right = 0;
        try {
            android.view.WindowInsets insets = a.getWindow().getDecorView().getRootWindowInsets();
            if (insets != null) {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                    top = bars.top;
                    bottom = bars.bottom;
                    left = bars.left;
                    right = bars.right;
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                    left = insets.getSystemWindowInsetLeft();
                    right = insets.getSystemWindowInsetRight();
                }
            }
        } catch (Exception ignored) {
        }
        return new int[]{top, bottom, left, right};
    }

    static float clampY(MainActivity a, float y, int height) {
        int[] bars = systemBars(a);
        int[] size = contentSize(a);
        int screen = size[1];
        float margin = ThemePalette.dp(a, 8);
        float top = Math.max(margin, bars[0] + margin);
        // Con el teclado abierto la ventana visible es mas baja: se usa su
        // borde inferior para no tapar la pildora con el teclado.
        try {
            android.graphics.Rect visible = new android.graphics.Rect();
            a.getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
            if (visible.height() > 0 && visible.bottom > 0) screen = Math.min(screen, visible.bottom);
        } catch (Exception ignored) {
        }
        float bottomLimit = screen - height - Math.max(bars[1], 0) - margin;
        return Math.max(top, Math.min(y, Math.max(top, bottomLimit)));
    }
}
