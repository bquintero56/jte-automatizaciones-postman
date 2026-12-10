// Ejecuta config.consulta en Oracle desde el nodo con Java + el driver JDBC (ojdbc*.jar) de la herramienta de Jenkins
// config.herramientaOracle (Oracle Instant Client Basic), y devuelve la salida como tabla HTML para el correo.
// {{fechaActual}} en la consulta se reemplaza por la fecha del día (zonaHoraria + formatoFechaActual), como en los endpoints,
// {{fechaManana}} por el día siguiente y {{ultimoDiaAnio}} por el 31 de diciembre del año en curso (mismo formato).
// Las fechas se calculan con LC_ALL=C: con %b / %^b el mes sale en inglés (JAN, DEC), sin importar el idioma del nodo.
// mostrarConsulta / mostrarRespuesta (opcionales, true por defecto) deciden si el log muestra el SQL y su resultado.
// Usuario y clave: credencial Jenkins "Username with password" (config.credentialsId). Llegan al programa Java como variables de
// entorno (DB_USER / DB_PASS): no pasan por Groovy, no salen en el log ni en la línea de comandos.
// config.consulta puede tener varias sentencias separadas por ; (se ejecutan en orden, en la misma conexión). Las líneas
// -- comentario antes de una sentencia son su título en el correo. Si una falla, las demás se ejecutan igual.
// Devuelve [ok, filas (total), consultas, tabla, detalle, fecha, fechaActual, baseDatos].
Map call() {
    // Fecha de la ejecución (correo) y fecha del día para {{fechaActual}}, en la zona horaria de la config
    def fecha = sh(
        returnStdout: true,
        script: """#!/bin/sh
TZ='${config.zonaHoraria}' date +'%Y-%m-%d %H:%M'
"""
    ).trim()

    def fechaActual = sh(
        returnStdout: true,
        script: """#!/bin/sh
LC_ALL=C TZ='${config.zonaHoraria}' date +'${config.formatoFechaActual ?: '%Y-%m-%d'}'
"""
    ).trim()

    // Último día del año en curso para {{ultimoDiaAnio}} (año de la fecha de hoy en zonaHoraria + 12-31), en el mismo formato.
    // Ej.: ejecutado el 2026-12-07 → 2026-12-31; ejecutado el 2027-01-01 → 2027-12-31
    def ultimoDiaAnio = sh(
        returnStdout: true,
        script: """#!/bin/sh
anio=\$(TZ='${config.zonaHoraria}' date +'%Y')
LC_ALL=C date -d "\${anio}-12-31" +'${config.formatoFechaActual ?: '%Y-%m-%d'}'
"""
    ).trim()

    // Día siguiente para {{fechaManana}} (fecha de hoy en zonaHoraria + 1 día), en el mismo formato.
    // Ej.: ejecutado el 2026-12-09 → 2026-12-10; el 2026-12-31 → 2027-01-01
    def fechaManana = sh(
        returnStdout: true,
        script: """#!/bin/sh
hoy=\$(TZ='${config.zonaHoraria}' date +'%Y-%m-%d')
LC_ALL=C date -d "\${hoy} +1 day" +'${config.formatoFechaActual ?: '%Y-%m-%d'}'
"""
    ).trim()

    def destino   = "//${config.host}:${config.puerto}/${config.servicio}"
    def baseDatos = config.nombreBD ?: destino
    def timeout   = config.timeoutSegundos ?: 300

    // Qué se muestra en el log (por defecto todo, como antes): el texto de la consulta y su resultado
    def mostrarConsulta  = (config.mostrarConsulta != null) ? config.mostrarConsulta : true
    def mostrarRespuesta = (config.mostrarRespuesta != null) ? config.mostrarRespuesta : true

    // La consulta con las fechas del día (el ; o / final lo quita el programa Java: JDBC no lo acepta)
    def consulta = config.consulta.toString()
        .replace('{{fechaActual}}', fechaActual)
        .replace('{{fechaManana}}', fechaManana)
        .replace('{{ultimoDiaAnio}}', ultimoDiaAnio)
        .trim()

    echo "Base de datos: ${baseDatos} (${destino}) | Fecha: ${fecha} | {{fechaActual}} = ${fechaActual} | {{fechaManana}} = ${fechaManana} | {{ultimoDiaAnio}} = ${ultimoDiaAnio}"
    if (mostrarConsulta) {
        echo "Consulta a ejecutar:\n${consulta}"
    } else {
        echo 'Consulta a ejecutar: (oculta en el log: mostrarConsulta = false)'
    }

    // Driver JDBC: Jenkins instala la herramienta en el nodo y se busca el ojdbc*.jar dentro (ojdbc8 antes que ojdbc11: sirve con Java 8+)
    def home   = tool(config.herramientaOracle)
    def driver = sh(
        returnStdout: true,
        script: """#!/bin/sh
find '${home}' -name 'ojdbc*.jar' -type f 2>/dev/null | sort | tail -1
"""
    ).trim()

    // Java: el de config.herramientaJava (JDK de Jenkins), el de config.java (ruta) o el del PATH del nodo. Requiere Java 11+ (JDK)
    def java = config.java ?: 'java'
    if (config.herramientaJava) {
        java = "${tool(config.herramientaJava)}/bin/java"
    }

    def codigo = 0
    def salida = ''
    if (!driver) {
        codigo = 1
        salida = "No se encontró el driver JDBC (ojdbc*.jar) dentro de la herramienta '${config.herramientaOracle}' (${home})"
    } else {
        echo "Driver JDBC: ${driver} | Java: ${java}"

        writeFile file: 'consulta_bd.sql', text: consulta
        writeFile file: 'ConsultaOracle.java', text: programaJava()

        // java Archivo.java (Java 11+) compila y ejecuta en un paso. La tabla queda en consulta_salida.html; los errores, en la salida
        withCredentials([usernamePassword(credentialsId: config.credentialsId, usernameVariable: 'DB_USER', passwordVariable: 'DB_PASS')]) {
            codigo = sh(
                returnStatus: true,
                script: """#!/bin/sh
rm -f consulta_salida.html consulta_log.txt
'${java}' -cp '${driver}' ConsultaOracle.java 'jdbc:oracle:thin:@${destino}' consulta_bd.sql consulta_salida.html ${timeout} \\
    > consulta_log.txt 2>&1
"""
            )
        }
        salida = fileExists('consulta_log.txt') ? readFile(file: 'consulta_log.txt', encoding: 'UTF-8').trim() : ''
    }

    // El HTML se lee aunque alguna consulta falle: trae la tabla de las que sí funcionaron y el error de las que no
    def tabla = fileExists('consulta_salida.html') ? readFile(file: 'consulta_salida.html', encoding: 'UTF-8').trim() : ''
    def ok    = (codigo == 0)

    // El programa Java imprime una línea por sentencia: FILAS=n, FILAS_AFECTADAS=n o ERROR_CONSULTA=título: mensaje
    def filas     = 0
    def consultas = 0
    def errores   = []
    def lineas    = salida.readLines()
    for (int i = 0; i < lineas.size(); i++) {
        def l = lineas[i].trim()
        if (l.startsWith('FILAS=')) {
            filas += l.substring(6).toInteger()
            consultas++
        } else if (l.startsWith('FILAS_AFECTADAS=')) {
            consultas++
        } else if (l.startsWith('ERROR_CONSULTA=')) {
            errores << l.substring(15)
            consultas++
        }
    }

    def detalle = ''
    if (!ok && errores) {
        detalle = "${errores.size()} de ${consultas} consulta(s) con error:\n" + errores.join('\n')
    } else if (!ok) {
        def texto = salida.length() > 1000 ? salida.substring(0, 1000) + ' ...' : salida
        detalle = "La consulta terminó con código ${codigo}" + (texto ? ": ${texto}" : '')
    } else if (filas == 0) {
        detalle = (consultas > 1) ? 'Las consultas no devolvieron filas' : 'La consulta no devolvió filas'
    }

    // Salida en el log como texto (sin etiquetas HTML), recortada; con mostrarRespuesta = false no se imprime (sí va en el correo)
    if (mostrarRespuesta) {
        def textoLog = tabla.replaceAll('</t[hd]>', ' | ').replaceAll('<[^>]*>', '').replaceAll('&lt;', '<').replaceAll('&gt;', '>')
            .replaceAll('&amp;', '&').replaceAll('\n\\s*\n+', '\n').trim()
        def max = config.maxCaracteresLog ?: 2000
        if (textoLog.length() > max) {
            textoLog = textoLog.substring(0, max) + "\n... (recortado: ${textoLog.length()} caracteres en total)"
        }
        echo "Salida de la consulta:\n${textoLog ?: (salida ?: '(vacía)')}"
    } else {
        echo 'Salida de la consulta: (oculta en el log: mostrarRespuesta = false; va en el correo)'
    }

    echo "=========== RESUMEN ==========="
    if (ok) {
        echo "✅ ${consultas} consulta(s) ejecutada(s) en ${baseDatos}: ${filas} fila(s)"
    } else {
        echo "❌ La consulta falló en ${baseDatos}: ${detalle}"

        // No se usa error(): el pipeline debe seguir hasta enviar el correo
        switch (config.estadoSiFallan) {
            case 'FAILURE':
                echo 'La consulta falló: el build se marca como FAILURE'
                currentBuild.result = 'FAILURE'
                break
            case 'UNSTABLE':
                unstable('La consulta falló')
                break
            default:
                break
        }
    }

    return [
        ok:          ok,
        filas:       filas,
        consultas:   consultas,
        tabla:       tabla,
        detalle:     detalle,
        fecha:       fecha,
        fechaActual: fechaActual,
        baseDatos:   baseDatos
    ]
}

// Programa Java que ejecuta la(s) consulta(s) por JDBC y escribe el resultado como HTML (un título y una tabla por sentencia).
// Argumentos: url JDBC, archivo con la consulta, archivo de salida HTML, timeout en segundos. Usuario/clave: DB_USER / DB_PASS.
// Separa las sentencias por ; (fuera de textos entre comillas); los -- comentario antes de una sentencia son su título.
// Imprime por sentencia FILAS=n, FILAS_AFECTADAS=n o ERROR_CONSULTA=título: mensaje (ORA-xxxxx); si alguna falla, o falla la
// conexión, sale con código 1. (Sin barras invertidas: va dentro de un texto Groovy; por eso (char) 10 y (char) 39.)
String programaJava() {
    return '''
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class ConsultaOracle {
    static final char NL = (char) 10;      // salto de línea
    static final char COMILLA = (char) 39; // comilla simple

    public static void main(String[] args) {
        try {
            String texto = new String(Files.readAllBytes(Paths.get(args[1])), StandardCharsets.UTF_8);
            List<String[]> sentencias = separar(texto);
            if (sentencias.isEmpty()) {
                System.out.println("ERROR: la consulta de la configuración no tiene ninguna sentencia SQL");
                System.exit(1);
            }
            boolean varias = sentencias.size() > 1;
            boolean fallo = false;
            int timeout = Integer.parseInt(args[3]);
            DriverManager.setLoginTimeout(timeout);

            try (Connection c = DriverManager.getConnection(args[0], System.getenv("DB_USER"), System.getenv("DB_PASS"));
                 PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(args[2]), StandardCharsets.UTF_8))) {
                for (int k = 0; k < sentencias.size(); k++) {
                    String titulo = sentencias.get(k)[0];
                    String sql = sentencias.get(k)[1];
                    if (titulo.isEmpty() && varias) {
                        titulo = "Consulta " + (k + 1);
                    }
                    if (!titulo.isEmpty()) {
                        out.println("<p><b>" + esc(titulo) + "</b></p>");
                    }
                    try (Statement st = c.createStatement()) {
                        st.setQueryTimeout(timeout);
                        if (!st.execute(sql)) {
                            int n = st.getUpdateCount();
                            out.println("<p>Filas afectadas: " + n + "</p>");
                            System.out.println("FILAS_AFECTADAS=" + n);
                            continue;
                        }
                        try (ResultSet rs = st.getResultSet()) {
                            int filas = tabla(rs, out);
                            if (filas == 0 && varias) {
                                out.println("<p>Sin filas.</p>");
                            }
                            System.out.println("FILAS=" + filas);
                        }
                    } catch (SQLException e) {
                        fallo = true;
                        String msg = String.valueOf(e.getMessage()).replace(NL, ' ').trim();
                        out.println("<p style='color:#c62828;'><b>ERROR:</b> " + esc(msg) + "</p>");
                        System.out.println("ERROR_CONSULTA=" + (titulo.isEmpty() ? "Consulta" : titulo) + ": " + msg);
                    }
                }
            }
            if (fallo) {
                System.exit(1);
            }
        } catch (Exception e) {
            System.out.println(e.getClass().getSimpleName() + ": " + e.getMessage());
            System.exit(1);
        }
    }

    // Escribe el ResultSet como <table> (encabezados = columnas) y devuelve el número de filas
    static int tabla(ResultSet rs, PrintWriter out) throws SQLException {
        ResultSetMetaData md = rs.getMetaData();
        int n = md.getColumnCount();
        out.println("<table>");
        out.print("<tr>");
        for (int i = 1; i <= n; i++) {
            out.print("<th>" + esc(md.getColumnLabel(i)) + "</th>");
        }
        out.println("</tr>");
        int filas = 0;
        while (rs.next()) {
            out.print("<tr>");
            for (int i = 1; i <= n; i++) {
                String v = rs.getString(i);
                out.print("<td>" + (v == null ? "" : esc(v)) + "</td>");
            }
            out.println("</tr>");
            filas++;
        }
        out.println("</table>");
        return filas;
    }

    // Separa el texto en sentencias por ; (fuera de comillas). Devuelve [título, sql] por sentencia; el título son las
    // líneas -- comentario que van antes de que empiece la sentencia. Los comentarios -- se quitan del SQL.
    static List<String[]> separar(String texto) {
        List<String[]> lista = new ArrayList<>();
        StringBuilder sql = new StringBuilder();
        StringBuilder titulo = new StringBuilder();
        boolean enTexto = false;
        int i = 0;
        while (i < texto.length()) {
            char ch = texto.charAt(i);
            if (enTexto) {
                sql.append(ch);
                if (ch == COMILLA) {
                    enTexto = false;
                }
                i++;
            } else if (ch == COMILLA) {
                enTexto = true;
                sql.append(ch);
                i++;
            } else if (ch == '-' && i + 1 < texto.length() && texto.charAt(i + 1) == '-') {
                int fin = texto.indexOf(NL, i);
                if (fin < 0) {
                    fin = texto.length();
                }
                if (sql.toString().trim().isEmpty()) {
                    String comentario = texto.substring(i + 2, fin).trim();
                    if (!comentario.isEmpty()) {
                        titulo.append(titulo.length() > 0 ? " " : "").append(comentario);
                    }
                }
                sql.append(' ');
                i = fin;
            } else if (ch == ';') {
                agregar(lista, titulo, sql);
                i++;
            } else {
                sql.append(ch);
                i++;
            }
        }
        agregar(lista, titulo, sql);
        return lista;
    }

    static void agregar(List<String[]> lista, StringBuilder titulo, StringBuilder sql) {
        String s = sql.toString().trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        if (!s.isEmpty()) {
            lista.add(new String[] { titulo.toString(), s });
        }
        titulo.setLength(0);
        sql.setLength(0);
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
'''
}
