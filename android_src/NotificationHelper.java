/*
 * Copyright (c) 2026 Tinta y Nodos / Ismael Muñoz Reyes. All rights reserved.
 * SPDX-License-Identifier: BUSL-1.1
 * See LICENSE file in repository root for full terms.
 */
package com.tintaynodos.dshcompanion;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;

/**
 * Gestor de notificaciones de DSH Companion.
 *
 * Canales dedicados:
 * 1. Aprobaciones y peticiones de herramientas (informativa: indica donde aprobar).
 * 2. Tareas y respuestas completadas (Prioridad normal).
 * 3. Alertas de desconexión prolongada (>10 minutos).
 */
public final class NotificationHelper {

    public static final String CHANNEL_APPROVALS = "dsh_channel_approvals";
    public static final String CHANNEL_TASKS = "dsh_channel_tasks";
    public static final String CHANNEL_CONNECTION = "dsh_channel_connection";
    public static final String CHANNEL_PC = "dsh_channel_pc";
    public static final String CHANNEL_SERVICE = "dsh_channel_service";
    public static final String CHANNEL_CRITICAL = "dsh_channel_critical";

    public static final int NOTIFICATION_ID_DISCONNECTION = 9001;
    public static final int NOTIFICATION_ID_TASK = 8001;
    public static final int NOTIFICATION_ID_PC_SERVICE = 7001;
    public static final int NOTIFICATION_ID_PC_RESPONSE = 7002;
    public static final int NOTIFICATION_ID_CRITICAL = 7003;
    public static final int NOTIFICATION_ID_PC_WATCHDOG = 7004;

    private static final long[] VIBRATE_DISCONNECT = new long[]{0, 400, 200, 400};

    private NotificationHelper() {
    }

    /** Los canales viven en NotificationChannels; aqui se delega por compatibilidad. */
    public static void initChannels(Context context) {
        NotificationChannels.create(context);
    }

    static int notificationIdForKey(String key) {
        return Math.abs(key.hashCode() % 10000) + 1000;
    }

    /**

    /**
     * Muestra la notificacion informativa de autorizacion de nuevo dispositivo.
     * P3: sin botones Aceptar/Rechazar; el aviso dice donde se autoriza.
     */
    public static void notifyDevicePairing(Context context, String deviceId, String code, String agent, String address) {
        if (!MainActivity.shouldShowNotification(context)) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        int notifId = notificationIdForKey("device:" + deviceId);

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, notifId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        String title = I18n.t("Dispositivo pide acceso (Código ") + code + ")";
        String summary = address + " · " + (agent != null ? agent : I18n.t("Dispositivo"));

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_APPROVALS);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_HIGH);
        }

        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(summary)
                .setStyle(new Notification.BigTextStyle().bigText(I18n.t("Código en pantalla: ") + code + "\n" + summary + I18n.t("\n\nApruébalo desde el panel de la computadora.")))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                // H-7: criterio único de visibilidad en pantalla bloqueada. Las
                // aprobaciones y el emparejamiento muestran datos sensibles
                // (código, herramienta, IP), así que son SECRET tanto aquí como
                // en el canal (NotificationChannels.create).
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setColor(Color.parseColor("#0EA5E9"));

        nm.notify(notifId, builder.build());
    }

    /**
     * Notifica cuando Harness termina de generar la respuesta.
     */
    public static void notifyGenerationComplete(Context context, String title, String preview) {
        if (!MainActivity.shouldShowNotification(context)) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, NOTIFICATION_ID_TASK, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        String notifTitle = I18n.t("DSH: Respuesta lista");
        if (title != null && !title.trim().isEmpty() && !title.equalsIgnoreCase(context.getString(R.string.app_name))) {
            notifTitle = I18n.t("Respuesta lista · ") + title;
        }

        String body = (preview != null && !preview.trim().isEmpty()) ? preview : I18n.t("El trabajo de generación ha finalizado.");

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_TASKS);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_DEFAULT);
        }

        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(notifTitle)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(Color.parseColor("#0EA5E9"));

        nm.notify(NOTIFICATION_ID_TASK, builder.build());
    }

    /**
     * Notifica cuando un trabajo o tarea en segundo plano finaliza.
     */
    public static void notifyJobComplete(Context context, String jobId, String jobName, String status) {
        if (!MainActivity.shouldShowNotification(context)) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        int notifId = notificationIdForKey("job:" + jobId);

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, notifId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        String notifTitle = I18n.t("DSH: Trabajo finalizado (") + status + ")";
        String body = (jobName != null && !jobName.trim().isEmpty()) ? jobName : (I18n.t("Trabajo ID: ") + jobId);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_TASKS);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_DEFAULT);
        }

        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(notifTitle)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body + I18n.t("\nEstado: ") + status))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(Color.parseColor("#0EA5E9"));

        nm.notify(notifId, builder.build());
    }

    /**
     * Notifica si la conexion con la computadora se perdio por mas de 10 minutos.
     */
    public static void notifyDisconnection(Context context, long disconnectedMinutes, String bunkerLabel) {
        // H-6: este era el único aviso que se saltaba el interruptor maestro y
        // la regla de "solo fuera de la app"; ahora es consistente con
        // notifyGenerationComplete y notifyPcEventsStalled.
        if (!MainActivity.shouldShowNotification(context)) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, NOTIFICATION_ID_DISCONNECTION, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        String target = (bunkerLabel != null && !bunkerLabel.trim().isEmpty()) ? bunkerLabel : I18n.t("la computadora");
        String title = I18n.t("Conexión perdida con ") + target;
        String body = I18n.t("Sin conexión con DSH desde hace más de ") + disconnectedMinutes
                + I18n.t(" minutos. Verifica que la PC y la red VPN sigan encendidas.");

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_CONNECTION);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_HIGH);
            builder.setVibrate(VIBRATE_DISCONNECT);
        }

        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(Color.parseColor("#D97706"));

        nm.notify(NOTIFICATION_ID_DISCONNECTION, builder.build());
    }

    public static void notifyAppUpdateAvailable(Context context, String newVersion) {
        // Interruptor maestro y visibilidad, igual que el resto de avisos: si el
        // usuario apago las notificaciones o esta usando la app, no se avisa.
        if (context == null) return;
        if (!MainActivity.shouldShowNotification(context)) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        int notifId = 9999;
        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        openIntent.putExtra("trigger_update", true);
        // P18: firma el extra privilegiado para que MainActivity lo acepte.
        IntentGuard.sign(context, openIntent);
        PendingIntent openPending = PendingIntent.getActivity(
                context, notifId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_TASKS);
        } else {
            builder = new Notification.Builder(context);
        }

        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(I18n.t("Actualización disponible (v") + newVersion + ")")
                .setContentText(I18n.t("Toca para descargar e instalar la nueva versión."))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setColor(Color.parseColor("#1F6FEB"));

        nm.notify(notifId, builder.build());
    }

    public static void cancelApproval(Context context, String key) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.cancel(notificationIdForKey(key));
    }

    /**
     * Aviso honesto del vigilante de PcEventsService: el servicio lleva 5 min
     * sin recuperar la escucha tras reiniciarla, asi que los avisos "respuesta
     * terminada" estan detenidos. Dice el problema y que abrir la app reconecta;
     * no lleva botones que no funcionen. Se cancela solo cuando vuelve la
     * conexion o se apaga el servicio.
     */
    public static void notifyPcEventsStalled(Context context) {
        if (context == null) return;
        // Interruptor maestro y visibilidad: este aviso tampoco debe saltarse el
        // ajuste general de notificaciones.
        if (!MainActivity.shouldShowNotification(context)) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        String body = I18n.t("Los avisos de la PC están detenidos: no se pudo reconectar. Abre la aplicación para reconectar.");

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, NOTIFICATION_ID_PC_WATCHDOG, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_CONNECTION);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_HIGH);
            builder.setVibrate(VIBRATE_DISCONNECT);
        }

        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(I18n.t("Avisos de la PC detenidos"))
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(Color.parseColor("#D97706"));

        nm.notify(NOTIFICATION_ID_PC_WATCHDOG, builder.build());
    }

    /** Retira el aviso de "avisos detenidos" cuando la escucha vuelve. */
    public static void cancelPcEventsStalled(Context context) {
        if (context == null) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.cancel(NOTIFICATION_ID_PC_WATCHDOG);
    }

    public static void cancelDisconnection(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.cancel(NOTIFICATION_ID_DISCONNECTION);
    }

    /**
     * Avisos criticos (kill switch, revocaciones): se muestran siempre, aunque
     * la aplicacion este en primer plano, porque son confirmaciones de una
     * accion de seguridad que el usuario debe ver.
     */
    public static void notifyCritical(Context context, String title, String text) {
        if (context == null) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_CRITICAL);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_MAX);
        }

        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                // Tinte del icono de la notificacion (no es texto, no aplica AA);
                // el rojo de texto usa ThemePalette.danger() con contraste 6,04:1.
                .setColor(Color.parseColor("#EF4444"));

        nm.notify(NOTIFICATION_ID_CRITICAL, builder.build());
    }
}
