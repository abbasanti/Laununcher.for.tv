package com.santi.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.List;

/** Deshabilita o habilita el launcher de fábrica mediante comandos ADB. */
final class LauncherOriginal {

    /** Google TV, Android TV y la versión antigua de Android TV. */
    private static final String[] PAQUETES = {
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher"
    };

    private LauncherOriginal() {
    }

    /** Launchers originales presentes en este equipo. */
    static List<String> instalados(Context contexto) {
        List<String> lista = new ArrayList<String>();
        for (String paquete : PAQUETES) {
            if (informacion(contexto, paquete) != null) {
                lista.add(paquete);
            }
        }
        return lista;
    }

    static String estado(Context contexto) {
        List<String> lista = instalados(contexto);
        if (lista.isEmpty()) {
            return "No se encontró en este equipo";
        }
        for (String paquete : lista) {
            if (habilitado(contexto, paquete)) {
                return "Estado actual: habilitado";
            }
        }
        return "Estado actual: deshabilitado";
    }

    private static ApplicationInfo informacion(Context contexto, String paquete) {
        try {
            return contexto.getPackageManager().getApplicationInfo(paquete, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private static boolean habilitado(Context contexto, String paquete) {
        ApplicationInfo info = informacion(contexto, paquete);
        return info != null && info.enabled;
    }

    /**
     * Deja Mi Launcher como inicio y deshabilita el original. Si algo falla,
     * lanza una excepción con la respuesta de la TV. No usar en el hilo principal.
     */
    static void deshabilitar(Context contexto, AdbLocal adb) throws Exception {
        String propio = new ComponentName(contexto, MainActivity.class).flattenToString();
        // En Android antiguo este comando no existe; no impide continuar.
        adb.ejecutar("cmd package set-home-activity " + propio);
        for (String paquete : instalados(contexto)) {
            if (!habilitado(contexto, paquete)) {
                continue;
            }
            String respuesta = adb.ejecutar("pm disable-user --user 0 " + paquete);
            if (!respuesta.contains("new state: disabled")) {
                throw new AdbLocal.Falla("La TV no permitió deshabilitarlo.\n" + respuesta);
            }
        }
    }

    /** Habilita el launcher original y lo vuelve a dejar como inicio. */
    static void habilitar(Context contexto, AdbLocal adb) throws Exception {
        List<String> lista = instalados(contexto);
        for (String paquete : lista) {
            String respuesta = adb.ejecutar("pm enable " + paquete);
            if (!respuesta.contains("new state: enabled")) {
                throw new AdbLocal.Falla("La TV no permitió habilitarlo.\n" + respuesta);
            }
        }
        // Se elige el primero de la lista que tenga pantalla de inicio.
        for (String paquete : lista) {
            Intent inicio = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .setPackage(paquete);
            List<ResolveInfo> pantallas = contexto.getPackageManager().queryIntentActivities(inicio, 0);
            if (!pantallas.isEmpty()) {
                String componente = paquete + "/" + pantallas.get(0).activityInfo.name;
                // Se escapa el signo $ que usan algunas clases internas.
                adb.ejecutar("cmd package set-home-activity '" + componente + "'");
                return;
            }
        }
    }
}
