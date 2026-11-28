/*
 * Copyright (c) 2026 Tinta y Nodos / Ismael Muñoz Reyes. All rights reserved.
 * SPDX-License-Identifier: BUSL-1.1
 * See LICENSE file in repository root for full terms.
 */
package com.tintaynodos.dshcompanion;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import android.webkit.CookieManager;

import static com.tintaynodos.dshcompanion.PrefKeys.*;

/**
 * Descubrimiento de bunkers en la red privada (sondeo paralelo).
 */
class Discovery {
    /**
     * Presupuesto total del sondeo. Sin el, con WiFi + datos + VPN el barrido de
     * todas las subredes puede durar decenas de segundos y el callback de la UI
     * (onDiscoveryFinished) no llega nunca: el usuario solo ve el aviso de
     * «Buscando...» y cree que el boton no hizo nada.
     */
    static final long SCAN_BUDGET_MS = 12_000L;

    static void discover(MainActivity a, boolean silent) {
        ConnectionController.markRetrying(a);
        if (!silent) BannerUi.showBanner(a, I18n.t("Buscando computadoras en la red privada..."));

        // Cada sondeo lleva su PROPIO testigo de cancelacion. Antes se ponia el
        // testigo compartido a true y se devolvia a false en la linea siguiente:
        // el hilo interrumpido volvia a leer false, seguia con el barrido
        // completo y, al ser un executor de un solo hilo, el sondeo nuevo
        // esperaba detras. Dos pulsaciones podian triplicar la espera.
        final AtomicBoolean token = new AtomicBoolean(false);
        final AtomicBoolean previous = a.scanCancelled;
        a.scanCancelled = token;
        if (previous != null) previous.set(true);
        if (a.scanFuture != null) a.scanFuture.cancel(true);

        a.scanFuture = a.scanExecutor.submit(() -> {
            List<String> found = Discovery.probeCandidates(Discovery.candidates(a), token);
            a.ui.post(() -> {
                // Un sondeo mas nuevo ya reemplazo a este: su resultado no debe
                // reabrir el Hub ni pisar el que esta en curso.
                if (a.scanCancelled != token) return;
                Discovery.onDiscoveryFinished(a, found);
            });
        });
    }

    static void onDiscoveryFinished(MainActivity a, List<String> found) {
        if (a.isFinishing() || a.isDestroyed() || a.webView == null || found == null) return;

        if (found.isEmpty()) {
            BannerUi.showBanner(a, I18n.t("No se encontró ninguna computadora activa."));
            // El banner vive en la ventana de la Activity y la hoja del Hub es
            // otra ventana encima: sin este aviso el usuario solo ve reaparecer
            // las opciones y concluye que «Explorar red» no hace nada.
            Toast.makeText(a, I18n.t("No se encontró ninguna computadora activa. Revisa la PC y la VPN."),
                    Toast.LENGTH_LONG).show();
            HubSheet.openHub(a);
            return;
        }

        SharedPreferences.Editor editor = a.prefs.edit();
        if (PcRegistryStore.urlForSlot(a, 1).trim().isEmpty()) {
            editor.putString(KEY_URL_1, found.get(0));
            editor.putString(KEY_NAME_1, UrlTools.describe("Bunker 1", found.get(0)));
        }
        if (found.size() > 1 && PcRegistryStore.urlForSlot(a, 2).trim().isEmpty()) {
            editor.putString(KEY_URL_2, found.get(1));
            editor.putString(KEY_NAME_2, UrlTools.describe("Bunker 2", found.get(1)));
        }
        if (PcRegistryStore.urlForSlot(a, a.prefs.getInt(KEY_ACTIVE, 1)).trim().isEmpty()) editor.putInt(KEY_ACTIVE, 1);
        editor.apply();

        BannerUi.hideBanner(a);
        ConnectionController.connectTo(a, found.get(0));
        Toast.makeText(a, I18n.t("Conectado a ") + found.get(0), Toast.LENGTH_SHORT).show();
    }

    static Set<String> candidates(MainActivity a) {
        Set<String> hosts = new LinkedHashSet<>();

        Discovery.addHost(hosts, PcRegistryStore.urlForSlot(a, 1));
        Discovery.addHost(hosts, PcRegistryStore.urlForSlot(a, 2));

        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) continue;

                Enumeration<InetAddress> addresses = iface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    String host = addresses.nextElement().getHostAddress();
                    if (host == null || host.indexOf(':') >= 0) continue;
                    String[] parts = host.split("\\.");
                    if (parts.length != 4) continue;
                    if (host.startsWith("127.") || host.startsWith("169.254.")) continue;

                    String prefix = parts[0] + "." + parts[1] + "." + parts[2] + ".";
                    for (int last = 1; last <= 254; last++) {
                        hosts.add(prefix + last);
                    }
                }
            }
        } catch (Exception ignored) {
        }

        hosts.add("127.0.0.1");
        return hosts;
    }

    static List<String> probeCandidates(Set<String> hosts, AtomicBoolean cancelled) {
        List<String> found = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(32);
        ExecutorCompletionService<String> completion = new ExecutorCompletionService<>(pool);

        for (final String host : hosts) {
            completion.submit(() ->
                    Discovery.probe("http://" + host + ":" + PORT + "/dsh-companion/status") ? host : null);
        }

        // Tope global: el barrido se corta aunque queden hosts por probar. Antes
        // solo existia el timeout por socket (450 ms) y el numero de subredes
        // (hasta 254 hosts por interfaz) no tenia limite: en un telefono con
        // WiFi, datos y VPN el sondeo podia pasar de 30 s sin devolver nada.
        final long deadline = System.currentTimeMillis() + SCAN_BUDGET_MS;
        for (int index = 0; index < hosts.size(); index++) {
            if (cancelled != null && cancelled.get()) break;
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0L) break;
            try {
                Future<String> result = completion.poll(Math.min(remaining, 250L), TimeUnit.MILLISECONDS);
                if (result == null) continue;
                String host = result.get();
                if (host != null && !found.contains("http://" + host + ":" + PORT)) {
                    found.add("http://" + host + ":" + PORT);
                    if (found.size() >= 2) break;
                }
            } catch (Exception ignored) {
            }
        }

        pool.shutdownNow();
        return cancelled != null && cancelled.get() ? java.util.Collections.emptyList() : found;
    }

    static void addHost(Set<String> hosts, String url) {
        if (url == null || url.trim().isEmpty()) return;
        try {
            String host = Uri.parse(url).getHost();
            if (host != null && !host.isEmpty()) hosts.add(host);
        } catch (Exception ignored) {
        }
    }

    private static final String COMPANION_SERVICE = "dsh-companion";

    static boolean probe(String statusUrl) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(statusUrl).openConnection();
            connection.setConnectTimeout(450);
            connection.setReadTimeout(450);
            connection.setRequestMethod("GET");
            connection.setUseCaches(false);

            // El sondeo recorre la red privada completa: no lleva credenciales.
            // Mandar aquí la clave de acceso la difundía a cada host probado
            // (red compartida, hotel, cafetería) sin ninguna necesidad.

            int code = connection.getResponseCode();

            // P5/D6: cualquier host que devolviera 200 se auto-conectaba. Se
            // exige un JSON real que se identifique como el puente; antes valia
            // una simple subcadena "dsh-companion" en el cuerpo, que un portal
            // cautivo o cualquier pagina de la LAN podia contener.
            boolean looksLikeCompanion = false;
            if (code == 200) {
                try (java.io.InputStream is = connection.getInputStream()) {
                    java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                    byte[] chunk = new byte[1024];
                    int read;
                    int total = 0;
                    // El estado sin autorizar es compacto (~1 KB). Se lee hasta
                    // 32 KB para no truncar el JSON de un equipo ya emparejado;
                    // un cuerpo mayor se descarta porque no se puede validar.
                    while (total < 32768 && (read = is.read(chunk)) != -1) {
                        int keep = Math.min(read, 32768 - total);
                        buffer.write(chunk, 0, keep);
                        total += keep;
                    }
                    String body = buffer.toString("UTF-8");
                    looksLikeCompanion = Discovery.isCompanionStatus(body);
                } catch (Exception ignored) {
                }
            }

            // El puente empareja la primera vez: guarda la credencial en el mismo
            // almacen de cookies que usa el WebView para no volver a pedir nada.
            String setCookie = connection.getHeaderField("Set-Cookie");
            if (setCookie != null && !setCookie.isEmpty()) {
                try {
                    android.webkit.CookieManager.getInstance().setCookie(statusUrl, setCookie);
                } catch (Throwable ignored) {
                }
            }

            return looksLikeCompanion;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    /**
     * D6: valida el cuerpo de /dsh-companion/status sin coincidencia por
     * subcadena. Exige un objeto JSON con service == "dsh-companion" y, si trae
     * version, con forma de version. Sin JSON valido no se acepta el host.
     */
    static boolean isCompanionStatus(String body) {
        if (body == null) return false;
        String json = body.trim();
        if (json.isEmpty() || json.charAt(0) != '{') return false;
        try {
            org.json.JSONObject status = new org.json.JSONObject(json);
            if (!COMPANION_SERVICE.equals(status.optString("service", "").trim())) return false;
            String version = status.optString("version", "").trim();
            return version.isEmpty() || version.matches("\\d+(\\.\\d+){1,3}([-+][0-9A-Za-z.-]+)?");
        } catch (Exception notJson) {
            return false;
        }
    }
}
