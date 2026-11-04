// Obtiene un token OAuth 2.0 por cada entrada de config.autenticaciones (lo mismo que "Get New Access Token" en Postman).
// Client ID y Client Secret salen de una credencial de Jenkins "Username with password" (credentialsId) y viajan en un
// header Basic Auth (curl -u). El token queda en un archivo del workspace (lo borra clean_job_workspace) y nunca se imprime.
// proxy: opciones de curl que entrega con_proxy ('' = sin proxy); usarProxy: false en la autenticación lo omite.
// Devuelve un mapa: nombre de la autenticación → [archivo, ok, codigo, detalle].
Map call(String proxy = '') {
    def tokens          = [:]
    def autenticaciones = config.autenticaciones ?: []

    for (int i = 0; i < autenticaciones.size(); i++) {
        def a = autenticaciones[i]
        if (!a.nombre || !a.tokenUrl || !a.credentialsId) {
            error "Autenticación #${i + 1} incompleta en la configuración: nombre, tokenUrl y credentialsId son obligatorios"
        }

        def grantType = a.grantType ?: 'client_credentials'
        def archivo   = "oauth_token_${i + 1}.txt"
        def scope     = a.scope ? "--data-urlencode 'scope=${a.scope}'" : ''
        def opcProxy  = (a.usarProxy == false) ? "--noproxy '*'" : proxy

        // Certificado HTTPS: -k si se ignora (la autenticación puede sobrescribir el valor general); si no, --cacert con la CA corporativa
        def ignorar   = (a.ignorarCertificado != null) ? a.ignorarCertificado : config.ignorarCertificado
        def opcTls    = ignorar ? '-k' : (config.certificadoCA ? "--cacert '${config.certificadoCA}'" : '')

        // Los secretos se usan como variables de shell (\$OAUTH_...), no se interpolan en Groovy.
        // Salida: "codigo|SI o NO|mensaje de error de curl" (el mensaje explica un 000: DNS, conexión, proxy, certificado...)
        def salida = ''
        withCredentials([usernamePassword(credentialsId: a.credentialsId,
                                          usernameVariable: 'OAUTH_CLIENT_ID',
                                          passwordVariable: 'OAUTH_CLIENT_SECRET')]) {
            salida = sh(
                returnStdout: true,
                script: """#!/bin/sh
codigo=\$(curl -sS -o oauth_respuesta.json -w '%{http_code}' -X POST ${opcProxy} ${opcTls} \\
    -u "\$OAUTH_CLIENT_ID:\$OAUTH_CLIENT_SECRET" \\
    --data-urlencode 'grant_type=${grantType}' ${scope} \\
    --max-time ${config.timeoutSegundos} '${a.tokenUrl}' 2>oauth_error.txt || true)
sed -n 's/.*"access_token"[[:space:]]*:[[:space:]]*"\\([^"]*\\)".*/\\1/p' oauth_respuesta.json > ${archivo} 2>/dev/null
rm -f oauth_respuesta.json
mensaje=\$(head -c 300 oauth_error.txt | tr '\\n' ' ')
rm -f oauth_error.txt
if [ -s ${archivo} ]; then echo "\$codigo|SI|\$mensaje"; else echo "\$codigo|NO|\$mensaje"; fi
"""
            ).trim()
        }

        def partes  = salida.split('\\|', 3)
        def codigo  = partes[0]
        def ok      = (partes.size() > 1 && partes[1] == 'SI')
        def errCurl = (partes.size() > 2) ? partes[2].trim() : ''
        def detalle = ''
        if (!ok) {
            detalle = (codigo == '000')
                ? "No se obtuvo token OAuth '${a.nombre}': sin respuesta de ${a.tokenUrl}"
                : "No se obtuvo token OAuth '${a.nombre}' (el servidor respondió ${codigo})"
            if (errCurl) {
                detalle += " → ${errCurl}"
            }
        }

        echo ok ? "✅ Token OAuth '${a.nombre}' obtenido (${codigo})" : "❌ ${detalle}"

        tokens[a.nombre] = [archivo: archivo, ok: ok, codigo: codigo, detalle: detalle]
    }

    return tokens
}
