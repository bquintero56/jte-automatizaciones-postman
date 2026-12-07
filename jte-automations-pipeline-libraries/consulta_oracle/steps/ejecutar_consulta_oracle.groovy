// Ejecuta config.consulta en Oracle con sqlplus desde el nodo y devuelve la salida como tabla HTML para el correo.
// {{fechaActual}} en la consulta se reemplaza por la fecha del día (zonaHoraria + formatoFechaActual), como en los endpoints.
// Usuario y clave: credencial Jenkins "Username with password" (config.credentialsId). Solo existen como variables de shell
// dentro del heredoc de sqlplus: no pasan por Groovy, no salen en el log ni en la lista de procesos del nodo.
// Devuelve [ok, filas, tabla, detalle, fecha, fechaActual, baseDatos].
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
TZ='${config.zonaHoraria}' date +'${config.formatoFechaActual ?: '%Y-%m-%d'}'
"""
    ).trim()

    def destino   = "//${config.host}:${config.puerto}/${config.servicio}"
    def baseDatos = config.nombreBD ?: destino

    // La consulta con la fecha del día; sqlplus necesita ; o / al final para ejecutarla
    def consulta = config.consulta.toString().replace('{{fechaActual}}', fechaActual).trim()
    if (!(consulta.endsWith(';') || consulta.endsWith('/'))) {
        consulta += ';'
    }

    echo "Base de datos: ${baseDatos} (${destino}) | Fecha: ${fecha} | {{fechaActual}} = ${fechaActual}"
    echo "Consulta a ejecutar:\n${consulta}"

    // Script de sqlplus: salida en tabla HTML, sin paginar, sin sustitución de & (DEFINE OFF)
    writeFile file: 'consulta_bd.sql', text: """SET MARKUP HTML ON ENTMAP ON PREFORMAT OFF
SET PAGESIZE 50000
SET LINESIZE 32767
SET FEEDBACK OFF
SET VERIFY OFF
SET DEFINE OFF
SET ECHO OFF
${consulta}
EXIT
"""

    // sqlplus: el del PATH del nodo, la ruta de config.sqlplus, o el de la herramienta de Jenkins config.herramientaOracle
    // (Global Tool Configuration: Jenkins la instala en el nodo; se busca sqlplus dentro y sus librerías van en LD_LIBRARY_PATH)
    def sqlplus = config.sqlplus ?: 'sqlplus'
    def entorno = []
    if (config.herramientaOracle) {
        def home = tool(config.herramientaOracle)
        def ruta = sh(
            returnStdout: true,
            script: """#!/bin/sh
find '${home}' -name sqlplus -type f 2>/dev/null | head -1
"""
        ).trim()
        if (ruta) {
            def dir = ruta.substring(0, ruta.lastIndexOf('/'))
            sqlplus = "'${ruta}'"
            entorno = ["LD_LIBRARY_PATH+ORACLE=${dir}"]
            echo "sqlplus de la herramienta '${config.herramientaOracle}': ${ruta}"
        } else {
            sqlplus = "'${home}/sqlplus'"     // no se encontró: la ejecución falla y el correo muestra el motivo
            echo "❌ No se encontró sqlplus dentro de la herramienta '${config.herramientaOracle}' (${home})"
        }
    }

    // WHENEVER antes del CONNECT: si la conexión o la consulta fallan, sqlplus sale con código distinto de 0.
    // La clave va entre comillas dobles para admitir caracteres especiales.
    def codigo = 0
    withEnv(entorno) {
        withCredentials([usernamePassword(credentialsId: config.credentialsId, usernameVariable: 'DB_USER', passwordVariable: 'DB_PASS')]) {
            codigo = sh(
                returnStatus: true,
                script: """#!/bin/sh
rm -f consulta_salida.html
${sqlplus} -S -L /nolog > consulta_salida.html 2>&1 <<FIN
WHENEVER SQLERROR EXIT SQL.SQLCODE
WHENEVER OSERROR EXIT 9
CONNECT \$DB_USER/"\$DB_PASS"@${destino}
@consulta_bd.sql
FIN
"""
            )
        }
    }

    def salida = fileExists('consulta_salida.html') ? readFile(file: 'consulta_salida.html', encoding: 'UTF-8') : ''

    // Errores de Oracle / sqlplus / red (ORA-, SP2-, TNS-) o del shell (ej. sqlplus no instalado)
    def lineasError = salida.readLines().findAll { it ==~ /.*(ORA|SP2|TNS)-\d+.*/ }.collect { it.replaceAll('<[^>]*>', '').trim() }
    def ok = (codigo == 0 && !lineasError)

    // Tabla HTML que genera sqlplus: de la primera <table a la última </table>; filas = <tr> menos la de encabezados
    def ini   = salida.indexOf('<table')
    def fin   = salida.lastIndexOf('</table>')
    def tabla = (ok && ini >= 0 && fin > ini) ? salida.substring(ini, fin + '</table>'.length()) : ''
    def filas = tabla ? Math.max(tabla.split('<tr').length - 2, 0) : 0

    def detalle = ''
    if (!ok) {
        def texto = lineasError ? lineasError.join('\n') : salida.replaceAll('<[^>]*>', '').trim()
        if (texto.length() > 1000) {
            texto = texto.substring(0, 1000) + ' ...'
        }
        detalle = "sqlplus terminó con código ${codigo}" + (texto ? ": ${texto}" : '')
    } else if (filas == 0) {
        detalle = 'La consulta no devolvió filas'
    }

    // Salida en el log como texto (sin etiquetas HTML), recortada
    def textoLog = salida.replaceAll('<[^>]*>', ' ').replaceAll('&nbsp;', ' ').replaceAll('[ \t]+', ' ').replaceAll('\n\\s*\n+', '\n').trim()
    def max = config.maxCaracteresLog ?: 2000
    if (textoLog.length() > max) {
        textoLog = textoLog.substring(0, max) + "\n... (recortado: ${textoLog.length()} caracteres en total)"
    }
    echo "Salida de la consulta:\n${textoLog ?: '(vacía)'}"

    echo "=========== RESUMEN ==========="
    if (ok) {
        echo "✅ Consulta ejecutada en ${baseDatos}: ${filas} fila(s)"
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
        tabla:       tabla,
        detalle:     detalle,
        fecha:       fecha,
        fechaActual: fechaActual,
        baseDatos:   baseDatos
    ]
}
