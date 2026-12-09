jte {
    allow_scm_jenkinsfile = false
    pipeline_template = 'health/health.groovy'
}

// El template usa execution.time, execution.units y jenkins_agent_label
keywords {
    execution {
        time  = 15
        units = 'MINUTES'
    }
    jenkins_agent_label = 'linux-pro'                                 // AJUSTAR: el mismo nodo de las otras automatizaciones
}

// Usa la misma librería que validar-endpoints: proxy, certificados, log de respuestas y correo. Sin autenticación.
libraries {
    validar_endpoints {
        zonaHoraria     = 'America/Mexico_City'  // cron y fecha del correo
        hora            = '07:00'                // AJUSTAR: ejecución diaria (HH:mm en zonaHoraria); a demanda: Build Now
        ejecucionesAGuardar = 20       // desechar ejecuciones antiguas: Jenkins guarda solo las últimas 20
        codigoEsperado  = 200                    // las 10 URL esperan 200
        timeoutSegundos = 30
        estadoSiFallan  = 'UNSTABLE'             // SUCCESS, UNSTABLE o FAILURE: color del build si alguna URL falla

        // Proxy y certificados: los mismos valores que te funcionaron en las otras automatizaciones
        proxy              = 'http://proxy.empresa.com:8080'   // AJUSTAR; '' = sin proxy
        proxyCredentialsId = ''                                // AJUSTAR si el proxy pide usuario; '' = sin usuario
        certificadoCA      = ''                                // ruta en el nodo a la CA corporativa; '' = CA del sistema
        ignorarCertificado = true                              // AJUSTAR: true = no valida el certificado (curl -k)

        // Trazabilidad: respuesta de cada URL en el log
        mostrarRespuesta       = true
        maxCaracteresRespuesta = 2000

        // AJUSTAR: las 10 URL. Solo GET, sin token ni body. Campos: nombre, url (obligatorios); metodo (GET por defecto)
        endpoints = [
            [nombre: 'Health 1',  url: 'https://servicio1.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 2',  url: 'https://servicio2.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 3',  url: 'https://servicio3.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 4',  url: 'https://servicio4.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 5',  url: 'https://servicio5.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 6',  url: 'https://servicio6.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 7',  url: 'https://servicio7.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 8',  url: 'https://servicio8.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 9',  url: 'https://servicio9.empresa.com/health'],     // AJUSTAR
            [nombre: 'Health 10', url: 'https://servicio10.empresa.com/health']     // AJUSTAR
        ]
    }

    notificacion_correo {
        destinatarios = 'persona1@empresa.com,persona2@empresa.com'   // AJUSTAR
        copia         = ''                                            // CC separados por coma (opcional; '' = sin copia)
        asuntoPrefijo = 'Monitoreo'
        asuntoSufijo  = 'health'
    }
}
