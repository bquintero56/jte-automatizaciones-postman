jte {
    allow_scm_jenkinsfile = false
    pipeline_template = 'drod/drod.groovy'
}

// El template usa execution.time, execution.units y jenkins_agent_label
keywords {
    execution {
        time  = 15
        units = 'MINUTES'
    }
    jenkins_agent_label = 'linux-pro'                                 // AJUSTAR: el mismo nodo de las otras automatizaciones
}

// Usa la misma librería que validar-endpoints: token OAuth, proxy, certificados, log de respuestas y correo
libraries {
    validar_endpoints {
        zonaHoraria     = 'America/Bogota'       // hora de Colombia: cron y fecha del correo
        hora            = '08:00'                // primera ejecución del día (HH:mm en zonaHoraria)
        horaFin         = '23:00'                // última: cada hora de 8:00 a 23:00 (8, 9, 10 ... 23); a demanda: Build Now
        ejecucionesAGuardar = 20       // desechar ejecuciones antiguas: Jenkins guarda solo las últimas 20
        codigoEsperado  = 200                    // las 3 consultas esperan 200
        timeoutSegundos = 30
        estadoSiFallan  = 'UNSTABLE'             // SUCCESS, UNSTABLE o FAILURE: color del build si alguna consulta falla

        // Proxy y certificados: los mismos valores que te funcionaron en las otras automatizaciones
        proxy              = 'http://proxy.empresa.com:8080'   // AJUSTAR; '' = sin proxy
        proxyCredentialsId = ''                                // AJUSTAR si el proxy pide usuario; '' = sin usuario
        certificadoCA      = ''                                // ruta en el nodo a la CA corporativa; '' = CA del sistema
        ignorarCertificado = true                              // AJUSTAR: true = no valida el certificado (curl -k)

        // Trazabilidad: respuesta de cada consulta en el log (el token nunca se muestra)
        mostrarRespuesta       = true
        maxCaracteresRespuesta = 2000

        // OAuth 2.0 como en Postman (Configure New Token): el POST a la Access Token URL que genera el token.
        // Grant Type = Client Credentials, Client Authentication = Send as Basic Auth header; el token va como "Authorization: Bearer".
        // Client ID / Client Secret: credencial Jenkins "Username with password" (usuario = Client ID, contraseña = Client Secret).
        // Si en Postman tiene Scope, agregar scope: '<valor>'.
        autenticaciones = [
            [nombre: 'api-drod', tokenUrl: 'https://auth.empresa.com/oauth2/token',                            // AJUSTAR: Access Token URL
             credentialsId: 'oauth-api-drod', grantType: 'client_credentials']
        ]

        // Las 3 consultas GET solo llevan el token (auth). Campos: nombre, url (obligatorios); metodo (GET por defecto)
        endpoints = [
            [nombre: 'DROD consulta 1', url: 'https://api.empresa.com/drod/recurso1', auth: 'api-drod'],      // AJUSTAR
            [nombre: 'DROD consulta 2', url: 'https://api.empresa.com/drod/recurso2', auth: 'api-drod'],      // AJUSTAR
            [nombre: 'DROD consulta 3', url: 'https://api.empresa.com/drod/recurso3', auth: 'api-drod']       // AJUSTAR
        ]
    }

    notificacion_correo {
        destinatarios = 'persona1@empresa.com,persona2@empresa.com'   // AJUSTAR
        copia         = ''                                            // CC separados por coma (opcional; '' = sin copia)
        asuntoPrefijo = 'Monitoreo'
        asuntoSufijo  = 'DROD'
    }
}
