jte {
    allow_scm_jenkinsfile = false
    pipeline_template = 'validar-celulares/validar_celulares.groovy'
}

// El template usa execution.time, execution.units y jenkins_agent_label
keywords {
    execution {
        time  = 15
        units = 'MINUTES'
    }
    jenkins_agent_label = 'linux-pro'                                 // AJUSTAR: el mismo nodo de validar-endpoints
}

// Usa la misma librería que validar-endpoints: token OAuth, proxy, certificados, log de respuestas y correo
libraries {
    validar_endpoints {
        zonaHoraria     = 'America/Mexico_City'  // hora de México: cron, fecha del correo y fecha de {{fechaActual}}
        hora            = '07:00'                // ejecución diaria a las 7:00 hora de México; a demanda: Build Now en el job
        ejecucionesAGuardar = 20       // desechar ejecuciones antiguas: Jenkins guarda solo las últimas 20
        codigoEsperado  = 200                    // las 3 consultas esperan 200
        timeoutSegundos = 30
        estadoSiFallan  = 'UNSTABLE'             // SUCCESS, UNSTABLE o FAILURE: color del build si alguna consulta falla

        // Proxy y certificados: los mismos valores que te funcionaron en validar-endpoints
        proxy              = 'http://proxy.empresa.com:8080'   // AJUSTAR; '' = sin proxy
        proxyCredentialsId = ''                                // AJUSTAR si el proxy pide usuario; '' = sin usuario
        certificadoCA      = ''                                // ruta en el nodo a la CA corporativa; '' = CA del sistema
        ignorarCertificado = true                              // AJUSTAR: true = no valida el certificado (curl -k)

        // Trazabilidad: body enviado y respuesta de cada consulta en el log (el token nunca se muestra)
        mostrarRespuesta       = true
        maxCaracteresRespuesta = 2000

        // {{fechaActual}} en url o body se reemplaza por la fecha del día (zonaHoraria) en este formato de date
        formatoFechaActual = '%Y-%m-%d'                        // AAAA-MM-DD

        // OAuth 2.0 como en Postman (Configure New Token): Grant Type = Client Credentials, Client Authentication = Send as Basic Auth
        // header, sin Scope; el token va en el header "Authorization: Bearer <token>" de cada consulta.
        // Client ID / Client Secret: credencial Jenkins "Username with password" (usuario = Client ID, contraseña = Client Secret).
        autenticaciones = [
            [nombre: 'api-celulares', tokenUrl: 'https://auth.empresa.com/oauth2/token',                       // AJUSTAR: Access Token URL
             credentialsId: 'oauth-api-celulares', grantType: 'client_credentials']
        ]

        // Las 3 son POST, llevan el token (auth) y esperan 200 (codigoEsperado). La de ventas envía en el body la fecha del día:
        // donde en Postman se escribía a mano "soldAt": "AAAA-MM-DD", aquí va "soldAt": "{{fechaActual}}".
        // body: pegar tal cual el JSON de la pestaña Body (raw / JSON) de Postman entre ''' y ''' (permite varias líneas).
        // Los valores fijos se escriben tal cual; solo soldAt lleva {{fechaActual}}. Si el JSON tuviera una barra invertida (\), escribirla \\.
        endpoints = [
            [nombre: 'Celulares vendidos hoy', url: 'https://api.empresa.com/v1/celulares/ventas', metodo: 'POST',      // AJUSTAR
             auth: 'api-celulares', headers: ['Content-Type': 'application/json'],
             body: '''{
                "campo1": "valor fijo",
                "campo2": "valor fijo",
                "campo3": "valor fijo",
                "campo4": "valor fijo",
                "campo5": "valor fijo",
                "campo6": "valor fijo",
                "campo7": "valor fijo",
                "campo8": "valor fijo",
                "campo9": "valor fijo",
                "campo10": "valor fijo",
                "campo11": "valor fijo",
                "campo12": "valor fijo",
                "soldAt": "{{fechaActual}}"
            }'''],                                                                                                    // AJUSTAR: los 13 campos reales
            [nombre: 'Consulta celulares 2', url: 'https://api.empresa.com/v1/celulares/recurso2', metodo: 'POST',     // AJUSTAR
             auth: 'api-celulares', headers: ['Content-Type': 'application/json'],
             body: '''{"campo": "valor fijo"}'''],                                                                    // AJUSTAR: el campo real
            [nombre: 'Consulta celulares 3', url: 'https://api.empresa.com/v1/celulares/recurso3', metodo: 'POST',     // AJUSTAR
             auth: 'api-celulares', headers: ['Content-Type': 'application/json'],
             body: '''{"campo": "valor fijo"}''']                                                                     // AJUSTAR: el campo real
        ]
    }

    notificacion_correo {
        destinatarios = 'persona1@empresa.com,persona2@empresa.com'   // AJUSTAR
        copia         = ''                                            // CC separados por coma (opcional; '' = sin copia)
        asuntoPrefijo = 'Monitoreo'
        asuntoSufijo  = 'celulares'
    }
}
