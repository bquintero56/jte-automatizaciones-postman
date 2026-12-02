// Valida cada endpoint de config.endpoints con curl y compara el código HTTP con el esperado.
// tokens: lo que devuelve obtener_tokens_oauth() (nombre de la autenticación → [archivo, ok, codigo, detalle]).
// proxy: opciones de curl que entrega con_proxy ('' = sin proxy); usarProxy: false en el endpoint lo omite.
// Devuelve una lista; por endpoint: [nombre, metodo, url, esperado, codigo, tiempoMs, estatus, detalle, fecha].
List call(Map tokens = [:], String proxy = '') {
    def resultados = []
    def errores    = []

    // Fecha y hora de la ejecución en la zona horaria configurada (para el correo)
    def fecha = sh(
        returnStdout: true,
        script: """#!/bin/sh
TZ='${config.zonaHoraria}' date +'%Y-%m-%d %H:%M'
"""
    ).trim()

    // Fecha del día para el marcador {{fechaActual}} de url y body (ej. "soldAt": "{{fechaActual}}"), con formatoFechaActual
    def fechaActual = sh(
        returnStdout: true,
        script: """#!/bin/sh
TZ='${config.zonaHoraria}' date +'${config.formatoFechaActual ?: '%Y-%m-%d'}'
"""
    ).trim()

    echo "Fecha: ${fecha} | {{fechaActual}} = ${fechaActual} | Endpoints a validar: ${config.endpoints.size()} | Timeout: ${config.timeoutSegundos} s"

    for (int i = 0; i < config.endpoints.size(); i++) {
        def ep       = config.endpoints[i]
        def url      = ep.url.toString().replace('{{fechaActual}}', fechaActual)
        def body     = ep.body ? ep.body.toString().replace('{{fechaActual}}', fechaActual) : ''
        def metodo   = (ep.metodo ?: 'GET').toString().toUpperCase()
        def esperado = (ep.esperado ?: config.codigoEsperado) as Integer
        def opcProxy = (ep.usarProxy == false) ? "--noproxy '*'" : proxy

        // Certificado HTTPS: -k si se ignora (el endpoint puede sobrescribir el valor general); si no, --cacert con la CA corporativa
        def ignorar  = (ep.ignorarCertificado != null) ? ep.ignorarCertificado : config.ignorarCertificado
        def opcTls   = ignorar ? '-k' : (config.certificadoCA ? "--cacert '${config.certificadoCA}'" : '')

        // Cabeceras: una opción -H por cada una
        def headers = ''
        if (ep.headers) {
            for (def k in ep.headers.keySet()) {
                headers += " -H '${k}: ${ep.headers[k]}'"
            }
        }

        // OAuth 2.0: el sh lee el token del archivo, así no pasa por Groovy ni aparece en el log
        def detalleAuth  = ''
        def archivoToken = ''
        if (ep.auth) {
            def t = tokens[ep.auth]
            if (!t) {
                detalleAuth = "Autenticación '${ep.auth}' no definida en autenticaciones"
            } else if (!t.ok) {
                detalleAuth = t.detalle
            } else {
                archivoToken = t.archivo
                headers += " -H \"Authorization: Bearer \$(cat ${t.archivo})\""
            }
        }

        // Respuesta en el log (trazabilidad): el endpoint puede sobrescribir el valor general
        def mostrar = (ep.mostrarRespuesta != null) ? ep.mostrarRespuesta : config.mostrarRespuesta

        // Si la respuesta trae el token (ej. un endpoint que devuelve los headers), se reemplaza por **** antes de leerla
        def ocultarToken = ''
        if (archivoToken) {
            ocultarToken = """if [ -s endpoint_respuesta.txt ]; then
    awk -v t="\$(cat ${archivoToken})" '{ while (t != "" && (i = index(\$0, t)) > 0) \$0 = substr(\$0, 1, i - 1) "****" substr(\$0, i + length(t)); print }' \\
        endpoint_respuesta.txt > endpoint_respuesta.tmp && mv endpoint_respuesta.tmp endpoint_respuesta.txt
fi"""
        }

        // El cuerpo va a un archivo para no tener problemas con comillas dentro del JSON
        def data = ''
        if (body) {
            writeFile file: 'endpoint_body.txt', text: body
            data = '--data-binary @endpoint_body.txt'
        }

        // -w imprime "codigo tiempo"; si no hay respuesta (DNS, conexión, timeout) curl devuelve 000.
        // Tras "|" va el mensaje de error de curl (explica el 000). Sin token no se llama al endpoint: queda en ERROR con el motivo.
        // El cuerpo de la respuesta queda en endpoint_respuesta.txt (se borra antes para no mostrar el del endpoint anterior).
        def salida = '000 0|'
        if (!detalleAuth) {
            salida = sh(
                returnStdout: true,
                script: """#!/bin/sh
rm -f endpoint_respuesta.txt
resultado=\$(curl -sS -o endpoint_respuesta.txt -w '%{http_code} %{time_total}' -X ${metodo} ${opcProxy} ${opcTls} ${headers} ${data} \\
    --max-time ${config.timeoutSegundos} '${url}' 2>endpoint_error.txt || true)
${ocultarToken}
mensaje=\$(head -c 300 endpoint_error.txt | tr '\\n' ' ')
rm -f endpoint_error.txt
echo "\$resultado|\$mensaje"
"""
            ).trim()
        }

        def errCurl  = (salida.indexOf('|') >= 0) ? salida.substring(salida.indexOf('|') + 1).trim() : ''
        def partes   = ((salida.indexOf('|') >= 0) ? salida.substring(0, salida.indexOf('|')) : salida).trim().split(' ')
        def codigo   = partes[0]
        def tiempoMs = (partes.size() > 1) ? Math.round(partes[1].toDouble() * 1000) : 0
        def ok       = (codigo == esperado.toString())
        def detalle  = detalleAuth
        if (!detalle && codigo == '000') {
            detalle = 'Sin respuesta (DNS, conexión o timeout)' + (errCurl ? " → ${errCurl}" : '')
        }

        if (ok) {
            echo "✅ [${metodo}] ${ep.nombre} → ${codigo} (${tiempoMs} ms)"
        } else {
            echo "❌ [${metodo}] ${ep.nombre} → ${codigo}, se esperaba ${esperado} (${tiempoMs} ms) ${detalle}".trim()
            errores << "${ep.nombre} (${codigo})"
        }

        if (mostrar && !detalleAuth) {
            if (body) {
                echo "   Body enviado a ${ep.nombre}:\n${body}"
            }
            def cuerpo = fileExists('endpoint_respuesta.txt') ? readFile(file: 'endpoint_respuesta.txt', encoding: 'UTF-8').trim() : ''
            def max    = config.maxCaracteresRespuesta ?: 2000
            if (cuerpo.length() > max) {
                cuerpo = cuerpo.substring(0, max) + "\n... (recortado: ${cuerpo.length()} caracteres en total)"
            }
            echo "   Respuesta de ${ep.nombre}:\n${cuerpo ?: '(vacía)'}"
        }

        resultados << [
            nombre:   ep.nombre,
            metodo:   metodo,
            url:      url,
            esperado: esperado,
            codigo:   codigo,
            tiempoMs: tiempoMs,
            estatus:  ok ? 'OK' : 'ERROR',
            detalle:  detalle,
            fecha:    fecha
        ]
    }

    echo "=========== RESUMEN ==========="
    echo "OK:     ${resultados.size() - errores.size()} de ${resultados.size()}"
    echo "Error:  ${errores.size()} de ${resultados.size()}"

    if (errores) {
        echo "Con error:\n - ${errores.join('\n - ')}"

        // No se usa error(): el pipeline debe seguir hasta enviar el correo
        switch (config.estadoSiFallan) {
            case 'FAILURE':
                echo "Fallaron ${errores.size()} endpoint(s): el build se marca como FAILURE"
                currentBuild.result = 'FAILURE'
                break
            case 'UNSTABLE':
                unstable("Fallaron ${errores.size()} endpoint(s)")
                break
            default:
                break
        }
    } else {
        echo "Todos los endpoints respondieron lo esperado"
    }

    return resultados
}
