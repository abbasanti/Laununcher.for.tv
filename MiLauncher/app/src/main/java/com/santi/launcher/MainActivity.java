package com.santi.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pantalla de inicio: apps favoritas, todas las apps y accesos al sistema. */
public class MainActivity extends Activity {

    private static final String PREF_FAVORITAS = "favoritas";
    private static final int COLUMNAS = 6;
    private static final int ACENTO = 0xFF1FB6FF;
    private static final int FONDO_BOTON = 0xA6081C36;
    private static final int SELECCIONADO = 0xFF0A72BD;

    /** Favoritas iniciales (solo se muestran las que estén instaladas). */
    private static final String[] SUGERIDAS = {
            "com.google.android.youtube.tv",
            "com.netflix.ninja",
            "com.disney.disneyplus",
            "com.android.vending",
            "com.amazon.amazonvideo.livingroom",
            "com.wbd.stream"
    };

    private static final class App {
        String paquete;
        String nombre;
        String categoria;
        ComponentName componente;
        Drawable icono;
    }

    /** Proporción respecto del diseño original de 1280 x 720. */
    private float escala;
    private boolean verTodas;
    private String ultimaApp;
    private final Map<String, App> apps = new LinkedHashMap<String, App>();

    private FrameLayout contenido;
    private View velo;
    private View botonFavoritas;
    private View botonTodas;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        int ancho = getResources().getDisplayMetrics().widthPixels;
        int alto = getResources().getDisplayMetrics().heightPixels;
        escala = Math.min(Math.max(ancho, alto) / 1280f, Math.min(ancho, alto) / 720f);

        FrameLayout raiz = new FrameLayout(this);
        raiz.setClipChildren(false);

        ImageView fondo = new ImageView(this);
        fondo.setImageResource(R.drawable.fondo);
        fondo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        raiz.addView(fondo, new FrameLayout.LayoutParams(-1, -1));

        velo = new View(this);
        velo.setBackgroundColor(0xB8041022);
        raiz.addView(velo, new FrameLayout.LayoutParams(-1, -1));

        contenido = new FrameLayout(this);
        contenido.setClipChildren(false);
        raiz.addView(contenido, new FrameLayout.LayoutParams(-1, -1));

        crearBarraSuperior(raiz);
        setContentView(raiz);
    }

    @Override
    protected void onResume() {
        super.onResume();
        cargarApps();
        mostrar(true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // El botón Inicio siempre vuelve a las favoritas.
        verTodas = false;
        ultimaApp = null;
        // onResume() se ejecuta a continuación y redibuja la pantalla.
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Un launcher no se cierra con "Atrás".
        if (verTodas) {
            cambiarVista(false, true);
        }
    }

    // ---------------------------------------------------------------- Barra superior

    private void crearBarraSuperior(FrameLayout raiz) {
        LinearLayout izquierda = fila();

        TextClock reloj = new TextClock(this);
        reloj.setFormat12Hour("HH:mm");
        reloj.setFormat24Hour("HH:mm");
        reloj.setTextColor(Color.WHITE);
        texto(reloj, 40);
        reloj.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        izquierda.addView(reloj, margen(-2, -2, 0, 28));

        View tienda = boton("Abrir Play Store", 56, FONDO_BOTON, R.drawable.ic_tienda);
        tienda.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                abrirTienda();
            }
        });
        izquierda.addView(tienda, margen(px(56), px(56), 0, 20));

        View usuarios = boton("Ver usuarios del dispositivo", 56, FONDO_BOTON, R.drawable.ic_usuario);
        usuarios.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                abrirPrimero(new Intent("android.settings.USER_SETTINGS"),
                        new Intent(Settings.ACTION_SYNC_SETTINGS),
                        new Intent(Settings.ACTION_SETTINGS));
            }
        });
        izquierda.addView(usuarios, new LinearLayout.LayoutParams(px(56), px(56)));

        FrameLayout.LayoutParams posIzq = new FrameLayout.LayoutParams(-2, px(56), Gravity.TOP | Gravity.LEFT);
        posIzq.setMargins(px(48), px(28), 0, 0);
        raiz.addView(izquierda, posIzq);

        LinearLayout derecha = fila();

        LinearLayout selector = fila();
        selector.setBackground(forma(FONDO_BOTON, 0, 0));
        botonFavoritas = boton("Apps favoritas", 100, Color.TRANSPARENT, R.drawable.ic_estrella);
        botonFavoritas.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cambiarVista(false, false);
            }
        });
        selector.addView(botonFavoritas, new LinearLayout.LayoutParams(px(100), px(56)));
        botonTodas = boton("Todas las apps", 100, Color.TRANSPARENT, R.drawable.ic_grilla);
        botonTodas.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cambiarVista(true, false);
            }
        });
        selector.addView(botonTodas, new LinearLayout.LayoutParams(px(100), px(56)));
        derecha.addView(selector, margen(-2, px(56), 0, 16));

        // Configuración y wifi forman un único botón.
        View ajustes = boton("Configuración y wifi", 138, FONDO_BOTON,
                R.drawable.ic_ajustes, R.drawable.ic_wifi);
        ajustes.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                abrirPrimero(new Intent(Settings.ACTION_SETTINGS));
            }
        });
        derecha.addView(ajustes, new LinearLayout.LayoutParams(px(138), px(56)));

        FrameLayout.LayoutParams posDer = new FrameLayout.LayoutParams(-2, px(56), Gravity.TOP | Gravity.RIGHT);
        posDer.setMargins(0, px(28), px(48), 0);
        raiz.addView(derecha, posDer);
    }

    private View boton(String descripcion, int ancho, int color, int... iconos) {
        LinearLayout b = fila();
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.setContentDescription(descripcion);

        StateListDrawable fondo = new StateListDrawable();
        fondo.addState(new int[]{android.R.attr.state_focused}, forma(ACENTO, Color.WHITE, px(3)));
        fondo.addState(new int[]{android.R.attr.state_selected}, forma(SELECCIONADO, 0, 0));
        fondo.addState(new int[]{}, forma(color, 0, 0));
        b.setBackground(fondo);

        for (int i = 0; i < iconos.length; i++) {
            ImageView imagen = new ImageView(this);
            imagen.setImageResource(iconos[i]);
            b.addView(imagen, margen(px(30), px(30), i == 0 ? 0 : 20, 0));
        }
        return b;
    }

    private GradientDrawable forma(int color, int borde, int grosor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(28));
        if (grosor > 0) {
            d.setStroke(grosor, borde);
        }
        return d;
    }

    // ---------------------------------------------------------------- Apps

    private void cargarApps() {
        PackageManager pm = getPackageManager();
        Map<String, App> encontradas = new LinkedHashMap<String, App>();
        // Primero las versiones para TV; luego las que solo tienen versión móvil.
        for (String categoria : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent consulta = new Intent(Intent.ACTION_MAIN).addCategory(categoria);
            for (ResolveInfo info : pm.queryIntentActivities(consulta, 0)) {
                String paquete = info.activityInfo.packageName;
                if (paquete.equals(getPackageName()) || encontradas.containsKey(paquete)) {
                    continue;
                }
                App app = new App();
                app.paquete = paquete;
                app.categoria = categoria;
                app.nombre = String.valueOf(info.loadLabel(pm));
                app.componente = new ComponentName(paquete, info.activityInfo.name);
                app.icono = info.loadIcon(pm);
                encontradas.put(paquete, app);
            }
        }
        List<App> ordenadas = new ArrayList<App>(encontradas.values());
        final Collator comparador = Collator.getInstance();
        Collections.sort(ordenadas, new Comparator<App>() {
            @Override
            public int compare(App a, App b) {
                return comparador.compare(a.nombre, b.nombre);
            }
        });
        apps.clear();
        for (App app : ordenadas) {
            apps.put(app.paquete, app);
        }
    }

    private SharedPreferences preferencias() {
        return getSharedPreferences("launcher", MODE_PRIVATE);
    }

    private List<String> favoritas() {
        String guardadas = preferencias().getString(PREF_FAVORITAS, null);
        List<String> lista = new ArrayList<String>();
        if (guardadas == null) {
            for (String paquete : SUGERIDAS) {
                if (apps.containsKey(paquete)) {
                    lista.add(paquete);
                }
            }
        } else if (guardadas.length() > 0) {
            lista.addAll(Arrays.asList(guardadas.split("\n")));
        }
        return lista;
    }

    private void guardar(List<String> lista) {
        preferencias().edit().putString(PREF_FAVORITAS, TextUtils.join("\n", lista)).apply();
    }

    // ---------------------------------------------------------------- Contenido

    private void cambiarVista(boolean todas, boolean enfocarApp) {
        verTodas = todas;
        ultimaApp = null;
        mostrar(enfocarApp);
    }

    private void mostrar(boolean enfocarApp) {
        contenido.removeAllViews();
        velo.setVisibility(verTodas ? View.VISIBLE : View.GONE);
        botonFavoritas.setSelected(!verTodas);
        botonTodas.setSelected(verTodas);

        List<App> visibles = new ArrayList<App>();
        if (verTodas) {
            visibles.addAll(apps.values());
        } else {
            for (String paquete : favoritas()) {
                if (apps.containsKey(paquete)) {
                    visibles.add(apps.get(paquete));
                }
            }
        }

        View destino = verTodas ? mostrarGrilla(visibles) : mostrarFavoritas(visibles);

        if (destino == null) {
            botonTodas.requestFocus();
        } else if (enfocarApp) {
            final View foco = destino;
            foco.post(new Runnable() {
                @Override
                public void run() {
                    foco.requestFocus();
                }
            });
        }
    }

    /** Fila inferior. Devuelve la app que debe recibir el foco. */
    private View mostrarFavoritas(List<App> lista) {
        if (lista.isEmpty()) {
            TextView ayuda = new TextView(this);
            ayuda.setText("Todavía no hay favoritas.\nEntrá a Todas las apps y mantené presionado OK sobre una.");
            ayuda.setTextColor(Color.WHITE);
            ayuda.setGravity(Gravity.CENTER);
            ayuda.setShadowLayer(px(6), 0, px(2), Color.BLACK);
            texto(ayuda, 22);
            FrameLayout.LayoutParams pos = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            pos.setMargins(px(48), 0, px(48), px(110));
            contenido.addView(ayuda, pos);
            return null;
        }
        HorizontalScrollView desplazable = new HorizontalScrollView(this);
        desplazable.setHorizontalScrollBarEnabled(false);
        desplazable.setClipToPadding(false);

        LinearLayout fila = fila();
        fila.setClipChildren(false);
        fila.setClipToPadding(false);
        fila.setPadding(px(16), px(16), px(16), 0);

        View destino = null;
        for (int i = 0; i < lista.size(); i++) {
            View celda = celda(lista.get(i));
            fila.addView(celda, margen(px(169), -2, 0, i == lista.size() - 1 ? 0 : 34));
            if (destino == null || lista.get(i).paquete.equals(ultimaApp)) {
                destino = celda.findViewWithTag(lista.get(i).paquete);
            }
        }
        desplazable.addView(fila);

        FrameLayout.LayoutParams pos = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        pos.setMargins(px(32), 0, px(32), px(34));
        contenido.addView(desplazable, pos);
        return destino;
    }

    private View mostrarGrilla(List<App> lista) {
        TextView titulo = new TextView(this);
        titulo.setText("Todas las apps");
        titulo.setTextColor(Color.WHITE);
        titulo.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        texto(titulo, 28);
        FrameLayout.LayoutParams posTitulo = new FrameLayout.LayoutParams(-2, -2);
        posTitulo.setMargins(px(48), px(104), 0, 0);
        contenido.addView(titulo, posTitulo);

        ScrollView desplazable = new ScrollView(this);
        desplazable.setVerticalScrollBarEnabled(false);

        LinearLayout columna = new LinearLayout(this);
        columna.setOrientation(LinearLayout.VERTICAL);
        columna.setClipChildren(false);
        columna.setPadding(px(16), px(16), px(16), px(24));

        View destino = null;
        LinearLayout fila = null;
        for (int i = 0; i < lista.size(); i++) {
            if (i % COLUMNAS == 0) {
                fila = fila();
                fila.setClipChildren(false);
                columna.addView(fila, new LinearLayout.LayoutParams(-2, -2));
            }
            View celda = celda(lista.get(i));
            fila.addView(celda, margen(px(169), -2, 0, i % COLUMNAS == COLUMNAS - 1 ? 0 : 34));
            if (destino == null || lista.get(i).paquete.equals(ultimaApp)) {
                destino = celda.findViewWithTag(lista.get(i).paquete);
            }
        }
        desplazable.addView(columna);

        FrameLayout.LayoutParams pos = new FrameLayout.LayoutParams(-1, -1);
        pos.setMargins(px(32), px(148), px(32), 0);
        contenido.addView(desplazable, pos);
        return destino;
    }

    /** Ícono cuadrado con el nombre debajo, visible al recibir el foco. */
    private View celda(final App app) {
        LinearLayout celda = new LinearLayout(this);
        celda.setOrientation(LinearLayout.VERTICAL);
        celda.setClipChildren(false);

        final TextView nombre = new TextView(this);
        nombre.setText(app.nombre);
        nombre.setTextColor(Color.WHITE);
        nombre.setGravity(Gravity.CENTER);
        nombre.setSingleLine(true);
        nombre.setEllipsize(TextUtils.TruncateAt.END);
        nombre.setShadowLayer(px(6), 0, px(2), Color.BLACK);
        texto(nombre, 17);
        nombre.setVisibility(View.INVISIBLE);

        TileView icono = new TileView(this, app.icono, escala);
        icono.setTag(app.paquete);
        icono.setContentDescription(app.nombre);
        icono.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean conFoco) {
                nombre.setVisibility(conFoco ? View.VISIBLE : View.INVISIBLE);
                float zoom = conFoco ? 1.06f : 1f;
                v.animate().scaleX(zoom).scaleY(zoom).setDuration(150).start();
                if (conFoco) {
                    ultimaApp = app.paquete;
                }
                v.invalidate();
            }
        });
        icono.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent lanzar = new Intent(Intent.ACTION_MAIN)
                        .addCategory(app.categoria)
                        .setComponent(app.componente)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                abrirPrimero(lanzar);
            }
        });
        icono.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                mostrarOpciones(app);
                return true;
            }
        });

        celda.addView(icono, new LinearLayout.LayoutParams(px(169), px(169)));
        LinearLayout.LayoutParams posNombre = new LinearLayout.LayoutParams(px(169), px(30));
        posNombre.topMargin = px(8);
        celda.addView(nombre, posNombre);
        return celda;
    }

    private void mostrarOpciones(final App app) {
        final List<String> lista = favoritas();
        final boolean esFavorita = lista.contains(app.paquete);
        final List<String> opciones = new ArrayList<String>();
        if (!esFavorita) {
            opciones.add("Agregar a favoritas");
        } else {
            if (!verTodas) {
                opciones.add("Mover a la izquierda");
                opciones.add("Mover a la derecha");
            }
            opciones.add("Quitar de favoritas");
        }
        opciones.add("Información de la app");

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.nombre)
                .setItems(opciones.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogo, int indice) {
                        String opcion = opciones.get(indice);
                        if (opcion.startsWith("Información")) {
                            abrirPrimero(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", app.paquete, null)));
                            return;
                        }
                        if (opcion.startsWith("Agregar")) {
                            lista.add(app.paquete);
                        } else if (opcion.startsWith("Quitar")) {
                            lista.remove(app.paquete);
                        } else {
                            mover(lista, app.paquete, opcion.endsWith("izquierda") ? -1 : 1);
                        }
                        guardar(lista);
                        ultimaApp = app.paquete;
                        mostrar(true);
                    }
                })
                .show();
    }

    /** Intercambia con la favorita vecina que esté instalada. */
    private void mover(List<String> lista, String paquete, int paso) {
        int origen = lista.indexOf(paquete);
        for (int i = origen + paso; i >= 0 && i < lista.size(); i += paso) {
            if (apps.containsKey(lista.get(i))) {
                Collections.swap(lista, origen, i);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- Sistema

    private void abrirTienda() {
        PackageManager pm = getPackageManager();
        abrirPrimero(pm.getLeanbackLaunchIntentForPackage("com.android.vending"),
                pm.getLaunchIntentForPackage("com.android.vending"),
                new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=tv")));
    }

    /** Prueba cada intent en orden hasta que uno funcione. */
    private void abrirPrimero(Intent... intentos) {
        for (Intent intento : intentos) {
            if (intento == null) {
                continue;
            }
            try {
                startActivity(intento);
                return;
            } catch (RuntimeException e) {
                // No disponible en este equipo: se prueba el siguiente.
            }
        }
        Toast.makeText(this, "No disponible en este dispositivo", Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- Utilidades

    private int px(int valor) {
        return Math.round(valor * escala);
    }

    private void texto(TextView vista, int tamano) {
        vista.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px(tamano));
    }

    private LinearLayout fila() {
        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        return fila;
    }

    /** Medidas en píxeles; márgenes laterales en unidades del diseño. */
    private LinearLayout.LayoutParams margen(int ancho, int alto, int izquierda, int derecha) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ancho == -2 ? ViewGroup.LayoutParams.WRAP_CONTENT : ancho, alto);
        p.leftMargin = px(izquierda);
        p.rightMargin = px(derecha);
        return p;
    }
}
