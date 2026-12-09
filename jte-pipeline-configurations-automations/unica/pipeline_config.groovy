jte {
    allow_scm_jenkinsfile = false
    pipeline_template = 'unica/unica.groovy'
}

// El template usa execution.time, execution.units y jenkins_agent_label
keywords {
    execution {
        time  = 15
        units = 'MINUTES'
    }
    jenkins_agent_label = 'linux-pro'                                 // AJUSTAR: el mismo nodo de las otras automatizaciones
}

// Usa la misma librería que health: un GET sin autenticación, por el proxy, y correo
libraries {
    validar_endpoints {
        zonaHoraria     = 'America/Bogota'           // AJUSTAR: zona de las horas (America/Bogota = Colombia, America/Mexico_City = México)
        hora            = '08:00,13:00,18:00'        // AJUSTAR: las 3 horas del día (HH:mm separadas por coma); a demanda: Build Now
        ejecucionesAGuardar = 20       // desechar ejecuciones antiguas: Jenkins guarda solo las últimas 20
        codigoEsperado  = 200                        // la consulta espera 200
        timeoutSegundos = 30
        estadoSiFallan  = 'UNSTABLE'                 // SUCCESS, UNSTABLE o FAILURE: color del build si la consulta falla

        // Proxy y certificados: los mismos valores que te funcionaron en las otras automatizaciones
        proxy              = 'http://proxy.empresa.com:8080'   // AJUSTAR; '' = sin proxy
        proxyCredentialsId = ''                                // AJUSTAR si el proxy pide usuario; '' = sin usuario
        certificadoCA      = ''                                // ruta en el nodo a la CA corporativa; '' = CA del sistema
        ignorarCertificado = true                              // AJUSTAR: true = no valida el certificado (curl -k)

        // Trazabilidad: respuesta de la consulta en el log
        mostrarRespuesta       = true
        maxCaracteresRespuesta = 2000

        // AJUSTAR: la única consulta. GET sin token ni body. Campos: nombre, url (obligatorios); metodo (GET por defecto)
        endpoints = [
            [nombre: 'Consulta única', url: 'https://servicio.empresa.com/recurso']     // AJUSTAR
        ]
    }

    notificacion_correo {
        destinatarios = 'persona1@empresa.com,persona2@empresa.com'   // AJUSTAR
        copia         = ''                                            // CC separados por coma (opcional; '' = sin copia)
        asuntoPrefijo = 'Monitoreo'
        asuntoSufijo  = 'unica'
    }
}
