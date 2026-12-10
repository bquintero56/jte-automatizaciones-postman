jte {
    allow_scm_jenkinsfile = false
    pipeline_template = 'bd/bd.groovy'                   // mismo template de bd: solo cambia la config
}

// El template usa execution.time, execution.units y jenkins_agent_label
keywords {
    execution {
        time  = 15                                                    // tiempo máximo de la ejecución (incluye la consulta)
        units = 'MINUTES'
    }
    jenkins_agent_label = 'linux-pro'                                 // AJUSTAR: nodo con Java 11+ y acceso a la BD
}

// Misma librería que bd (consulta_oracle): Java + JDBC, fechas del día en la consulta y salida en el correo
libraries {
    consulta_oracle {
        zonaHoraria    = 'America/Bogota'        // hora de Colombia: cron, fecha del correo y fechas de la consulta
        hora           = '09:00'                 // AJUSTAR: primera ejecución del día (o varias: '09:00,15:00')
        horaFin        = '23:00'                 // AJUSTAR: última (cada hora de hora a horaFin); quitar para solo las de hora
        ejecucionesAGuardar = 20       // desechar ejecuciones antiguas: Jenkins guarda solo las últimas 20
        estadoSiFallan = 'UNSTABLE'              // SUCCESS, UNSTABLE o FAILURE: color del build si la consulta falla

        // Conexión: //host:puerto/servicio. Usuario y clave NO van aquí (el repo es público): credencial Jenkins
        // "Username with password" con ID credentialsId (usuario = usuario de la BD, contraseña = clave de la BD).
        nombreBD      = 'BD2'                                     // AJUSTAR: nombre que se muestra en el correo
        host          = 'oracle.empresa.com'                      // AJUSTAR: hostname
        puerto        = 1521                                      // AJUSTAR si el listener usa otro puerto
        servicio      = 'SERVICIO'                                // AJUSTAR: service name de la BD
        credentialsId = 'oracle-bd2'                              // AJUSTAR: o 'oracle-bd' si es la misma BD y usuario
        herramientaOracle = 'oracle-instant-client-x64'           // herramienta de Jenkins (Tools) con el driver ojdbc*.jar
        // herramientaJava = 'jdk17'                              // descomentar si el java del nodo es menor a 11: "Name" de un JDK en Tools
        timeoutSegundos   = 300                                   // tiempo máximo de conexión y de la consulta

        // Log de Jenkins: true = se muestra, false = no se muestra (el resultado siempre va en el correo)
        mostrarConsulta  = false                                  // el SQL con las fechas ya reemplazadas
        mostrarRespuesta = true                                   // el resultado de la consulta
        maxCaracteresLog = 2000

        // Fechas que se calculan en cada ejecución (hora de zonaHoraria) y se reemplazan en la consulta, en este formato de date:
        //   {{fechaActual}} → el día de la ejecución (ej. 2026-12-09)
        //   {{fechaManana}} → el día siguiente       (ej. 2026-12-10; el 2026-12-31 da 2027-01-01)
        formatoFechaActual = '%Y-%m-%d'

        // AJUSTAR: pegar el contenido del .sql entre ''' y '''. Donde va el día de ejecución escribir {{fechaActual}}
        // y donde va el día de mañana, {{fechaManana}}.
        // Una o varias sentencias terminadas en ; (cada una con su tabla en el correo; -- comentario antes = título). Si el SQL tuviera una barra invertida (\), escribirla \\.
        consulta = '''
SELECT campo1, campo2, campo3
FROM esquema.tabla
WHERE campo_fecha >= TO_DATE('{{fechaActual}}', 'YYYY-MM-DD')
  AND campo_fecha <  TO_DATE('{{fechaManana}}', 'YYYY-MM-DD');
'''
    }

    notificacion_correo {
        destinatarios = 'persona1@empresa.com,persona2@empresa.com'   // AJUSTAR
        copia         = ''                                            // CC separados por coma (opcional; '' = sin copia)
        asuntoPrefijo = 'Monitoreo'
        asuntoSufijo  = 'BD2'
    }
}
