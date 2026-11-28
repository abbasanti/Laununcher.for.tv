package com.santi.launcher;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

import javax.crypto.Cipher;

/**
 * Cliente ADB mínimo para ejecutar comandos en la propia TV a través de la
 * depuración por red. La primera vez, el sistema pide autorizar la conexión.
 */
final class AdbLocal implements Closeable {

    private static final int CNXN = 0x4e584e43;
    private static final int AUTH = 0x48545541;
    private static final int OPEN = 0x4e45504f;
    private static final int OKAY = 0x59414b4f;
    private static final int CLSE = 0x45534c43;
    private static final int WRTE = 0x45545257;
    private static final int STLS = 0x534c5453;

    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_FIRMA = 2;
    private static final int AUTH_CLAVE = 3;

    private static final int MAXIMO = 256 * 1024;

    /** Encabezado que antecede a un hash SHA-1 en una firma RSA. */
    private static final byte[] PREFIJO_SHA1 = {
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private static final class Mensaje {
        int comando;
        int arg0;
        int arg1;
        byte[] datos;
    }

    /** Error con un texto que se le puede mostrar al usuario. */
    static final class Falla extends IOException {
        Falla(String mensaje) {
            super(mensaje);
        }
    }

    private final Socket enchufe = new Socket();
    private DataInputStream entrada;
    private OutputStream salida;
    private int ultimoCanal;

    private AdbLocal() {
    }

    /**
     * Se conecta y se identifica. carpeta: donde se guarda la clave propia.
     * Puede tardar hasta un minuto mientras el usuario acepta el aviso.
     */
    static AdbLocal conectar(String equipo, int puerto, File carpeta)
            throws IOException, GeneralSecurityException {
        KeyPair claves = claves(carpeta);
        AdbLocal adb = new AdbLocal();
        boolean listo = false;
        try {
            try {
                adb.enchufe.connect(new InetSocketAddress(equipo, puerto), 5000);
            } catch (IOException e) {
                throw new Falla("No se pudo conectar. Activá la depuración por red (ADB) en la TV.");
            }
            adb.enchufe.setSoTimeout(10000);
            adb.entrada = new DataInputStream(adb.enchufe.getInputStream());
            adb.salida = adb.enchufe.getOutputStream();
            adb.identificarse(claves);
            listo = true;
            return adb;
        } finally {
            if (!listo) {
                adb.close();
            }
        }
    }

    private void identificarse(KeyPair claves) throws IOException, GeneralSecurityException {
        enviar(CNXN, 0x01000000, 4096, texto("host::\0"));
        boolean firmado = false;
        boolean claveEnviada = false;
        while (true) {
            Mensaje m;
            try {
                m = recibir();
            } catch (SocketTimeoutException e) {
                throw new Falla(claveEnviada
                        ? "No se aceptó la autorización en la TV. Volvé a intentar."
                        : "La TV no respondió.");
            }
            if (m.comando == CNXN) {
                enchufe.setSoTimeout(20000);
                return;
            }
            if (m.comando == STLS) {
                throw new Falla("Esta TV exige depuración cifrada. Habilitá el puerto 5555 "
                        + "desde una computadora (adb tcpip 5555).");
            }
            if (m.comando != AUTH || m.arg0 != AUTH_TOKEN) {
                continue;
            }
            if (!firmado) {
                firmado = true;
                enviar(AUTH, AUTH_FIRMA, 0, firmar(claves.getPrivate(), m.datos));
            } else if (!claveEnviada) {
                claveEnviada = true;
                // La TV muestra "¿Permitir la depuración?": se espera la respuesta.
                enchufe.setSoTimeout(60000);
                String publica = clavePublica((RSAPublicKey) claves.getPublic()) + " milauncher@tv\0";
                enviar(AUTH, AUTH_CLAVE, 0, texto(publica));
            }
        }
    }

    /** Ejecuta un comando y devuelve lo que imprime. */
    String ejecutar(String comando) throws IOException {
        int canal = ++ultimoCanal;
        enviar(OPEN, canal, 0, texto("shell:" + comando + "\0"));
        ByteArrayOutputStream respuesta = new ByteArrayOutputStream();
        boolean abierto = false;
        while (true) {
            Mensaje m = recibir();
            if (m.arg1 != canal) {
                continue;
            }
            if (m.comando == OKAY) {
                abierto = true;
            } else if (m.comando == WRTE) {
                if (respuesta.size() < MAXIMO) {
                    respuesta.write(m.datos);
                }
                enviar(OKAY, canal, m.arg0, new byte[0]);
            } else if (m.comando == CLSE) {
                if (!abierto) {
                    throw new Falla("La TV rechazó el comando.");
                }
                enviar(CLSE, canal, m.arg0, new byte[0]);
                return new String(respuesta.toByteArray(), "UTF-8").trim();
            }
        }
    }

    @Override
    public void close() {
        try {
            enchufe.close();
        } catch (IOException e) {
            // Ya estaba cerrado.
        }
    }

    private void enviar(int comando, int arg0, int arg1, byte[] datos) throws IOException {
        int suma = 0;
        for (byte b : datos) {
            suma += b & 0xff;
        }
        ByteBuffer paquete = ByteBuffer.allocate(24 + datos.length).order(ByteOrder.LITTLE_ENDIAN);
        paquete.putInt(comando).putInt(arg0).putInt(arg1).putInt(datos.length)
                .putInt(suma).putInt(~comando).put(datos);
        salida.write(paquete.array());
        salida.flush();
    }

    private Mensaje recibir() throws IOException {
        byte[] cabecera = new byte[24];
        entrada.readFully(cabecera);
        ByteBuffer b = ByteBuffer.wrap(cabecera).order(ByteOrder.LITTLE_ENDIAN);
        Mensaje m = new Mensaje();
        m.comando = b.getInt();
        m.arg0 = b.getInt();
        m.arg1 = b.getInt();
        int largo = b.getInt();
        if (largo < 0 || largo > 1024 * 1024) {
            throw new Falla("Respuesta no válida de la TV.");
        }
        m.datos = new byte[largo];
        entrada.readFully(m.datos);
        return m;
    }

    private static byte[] texto(String valor) throws IOException {
        return valor.getBytes("UTF-8");
    }

    /** ADB firma el token como si ya fuera un hash SHA-1 (RSA PKCS#1 v1.5). */
    private static byte[] firmar(PrivateKey clave, byte[] token) throws GeneralSecurityException {
        byte[] bloque = new byte[PREFIJO_SHA1.length + token.length];
        System.arraycopy(PREFIJO_SHA1, 0, bloque, 0, PREFIJO_SHA1.length);
        System.arraycopy(token, 0, bloque, PREFIJO_SHA1.length, token.length);
        try {
            Signature firma = Signature.getInstance("NONEwithRSA");
            firma.initSign(clave);
            firma.update(bloque);
            return firma.sign();
        } catch (GeneralSecurityException e) {
            Cipher cifrado = Cipher.getInstance("RSA/ECB/PKCS1Padding");
            cifrado.init(Cipher.ENCRYPT_MODE, clave);
            return cifrado.doFinal(bloque);
        }
    }

    private static KeyPair claves(File carpeta) throws IOException, GeneralSecurityException {
        File privada = new File(carpeta, "adb_privada");
        File publica = new File(carpeta, "adb_publica");
        KeyFactory fabrica = KeyFactory.getInstance("RSA");
        if (privada.exists() && publica.exists()) {
            try {
                return new KeyPair(
                        fabrica.generatePublic(new X509EncodedKeySpec(leer(publica))),
                        fabrica.generatePrivate(new PKCS8EncodedKeySpec(leer(privada))));
            } catch (GeneralSecurityException e) {
                // Archivos dañados: se genera una clave nueva.
            }
        }
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        KeyPair nuevas = generador.generateKeyPair();
        guardar(privada, nuevas.getPrivate().getEncoded());
        guardar(publica, nuevas.getPublic().getEncoded());
        return nuevas;
    }

    private static byte[] leer(File archivo) throws IOException {
        InputStream flujo = new FileInputStream(archivo);
        try {
            ByteArrayOutputStream datos = new ByteArrayOutputStream();
            byte[] tramo = new byte[1024];
            int n;
            while ((n = flujo.read(tramo)) > 0) {
                datos.write(tramo, 0, n);
            }
            return datos.toByteArray();
        } finally {
            flujo.close();
        }
    }

    private static void guardar(File archivo, byte[] datos) throws IOException {
        OutputStream flujo = new FileOutputStream(archivo);
        try {
            flujo.write(datos);
        } finally {
            flujo.close();
        }
    }

    /** Clave pública en el formato binario que usa Android, codificada en base64. */
    static String clavePublica(RSAPublicKey clave) {
        BigInteger n = clave.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger inverso = r32.subtract(n.mod(r32).modInverse(r32)).mod(r32);
        BigInteger rr = BigInteger.ONE.shiftLeft(4096).mod(n);

        ByteBuffer b = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64);
        b.putInt(inverso.intValue());
        b.put(invertido(n));
        b.put(invertido(rr));
        b.putInt(clave.getPublicExponent().intValue());
        return base64(b.array());
    }

    /** Número de 256 bytes con el byte menos significativo primero. */
    private static byte[] invertido(BigInteger numero) {
        byte[] origen = numero.toByteArray();
        byte[] destino = new byte[256];
        for (int i = 0; i < destino.length && i < origen.length; i++) {
            destino[i] = origen[origen.length - 1 - i];
        }
        return destino;
    }

    private static String base64(byte[] datos) {
        String letras = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder texto = new StringBuilder();
        for (int i = 0; i < datos.length; i += 3) {
            int quedan = datos.length - i;
            int grupo = (datos[i] & 0xff) << 16
                    | (quedan > 1 ? (datos[i + 1] & 0xff) << 8 : 0)
                    | (quedan > 2 ? datos[i + 2] & 0xff : 0);
            texto.append(letras.charAt(grupo >> 18));
            texto.append(letras.charAt((grupo >> 12) & 63));
            texto.append(quedan > 1 ? letras.charAt((grupo >> 6) & 63) : '=');
            texto.append(quedan > 2 ? letras.charAt(grupo & 63) : '=');
        }
        return texto.toString();
    }
}
