jte {
    allow_scm_jenkinsfile = false
    pipeline_template = 'validar-endpoints/validar_endpoints.groovy'   // AJUSTAR a la ruta real de tu template
}

// El template usa execution.time, execution.units y jenkins_agent_label
keywords {
    execution {
        time  = 15
        units = 'MINUTES'
    }
    jenkins_agent_label = 'linux-pro'                                 // AJUSTAR: nodo con curl y salida a los endpoints
}

libraries {
    validar_endpoints {
        zonaHoraria     = 'America/Santiago'     // cron y fecha del correo
        hora            = '08:00'                // AJUSTAR: ejecución diaria (HH:mm en zonaHoraria)
        ejecucionesAGuardar = 20       // desechar ejecuciones antiguas: Jenkins guarda solo las últimas 20
        codigoEsperado  = 200                    // código HTTP que se considera OK (cada endpoint puede sobrescribirlo)
        timeoutSegundos = 30                     // tiempo máximo por petición; si se supera, el código es 000 (ERROR)
        estadoSiFallan  = 'UNSTABLE'             // SUCCESS, UNSTABLE o FAILURE: color del build si algún endpoint falla

        // Proxy para el token y los endpoints. Usuario/clave del proxy NO van aquí: credencial Jenkins "Username with password".
        // Un endpoint o autenticación con usarProxy: false sale directo (sin proxy).
        proxy              = 'http://proxy.empresa.com:8080'   // AJUSTAR; '' = sin proxy
        proxyCredentialsId = ''                                // AJUSTAR si el proxy pide usuario (ej. 'proxy-corporativo'); '' = sin usuario

        // Certificados HTTPS (error curl 60: el proxy o el servidor usa un certificado de una CA que el nodo no conoce).
        // Lo correcto: certificadoCA con la ruta en el nodo al certificado de la CA corporativa. Atajo: ignorarCertificado = true (-k).
        certificadoCA      = ''                                // AJUSTAR (ej. '/etc/pki/ca-trust/source/anchors/ca-empresa.pem'); '' = CA del sistema
        ignorarCertificado = false                             // true = no valida el certificado (cada endpoint/autenticación puede sobrescribirlo)

        // Trazabilidad: cuerpo de la respuesta de cada endpoint en el log (si trae el token, se ve como ****)
        mostrarRespuesta       = true                          // false = solo código y tiempo (cada endpoint puede sobrescribirlo)
        maxCaracteresRespuesta = 2000                          // respuestas más largas se recortan en el log

        // OAuth 2.0 (lo mismo que "Configure New Token" en Postman). Client ID y Client Secret NO van aquí (repo público):
        // van en una credencial de Jenkins "Username with password" (usuario = Client ID, contraseña = Client Secret).
        // Campos: nombre, tokenUrl, credentialsId (obligatorios); scope, grantType ('client_credentials' por defecto), usarProxy,
        // ignorarCertificado
        autenticaciones = [
            [nombre: 'api-360', tokenUrl: 'https://auth.empresa.com/oauth2/token', scope: 'api.read',     // AJUSTAR
             credentialsId: 'oauth-api-360', grantType: 'client_credentials']
        ]

        // AJUSTAR: endpoints reales. Campos: nombre, url (obligatorios); metodo (GET por defecto), esperado, headers [:], body,
        // auth (nombre de una entrada de autenticaciones: envía "Authorization: Bearer <token>"), usarProxy (false = sin proxy),
        // ignorarCertificado, mostrarRespuesta
        // Los 3 usan el mismo token (auth: 'api-360'): se pide una sola vez por ejecución, como en la colección de Postman.
        endpoints = [
            [nombre: 'Consulta 1', url: 'https://api.empresa.com/v1/recurso1', metodo: 'GET', auth: 'api-360'],     // AJUSTAR
            [nombre: 'Consulta 2', url: 'https://api.empresa.com/v1/recurso2', metodo: 'GET', auth: 'api-360'],     // AJUSTAR
            [nombre: 'Consulta 3', url: 'https://api.empresa.com/v1/recurso3', metodo: 'GET', auth: 'api-360']      // AJUSTAR
        ]
    }

    notificacion_correo {
        destinatarios = 'persona1@empresa.com,persona2@empresa.com'
        copia         = ''                                            // CC separados por coma (opcional; '' = sin copia)
        asuntoPrefijo = 'Monitoreo endpoints'
        asuntoSufijo  = '360'
    }
}
