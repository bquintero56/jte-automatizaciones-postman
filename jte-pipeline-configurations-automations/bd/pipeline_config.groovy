jte {
    allow_scm_jenkinsfile = false
    pipeline_template = 'bd/bd.groovy'
}

// El template usa execution.time, execution.units y jenkins_agent_label
keywords {
    execution {
        time  = 15                                                    // tiempo máximo de la ejecución (incluye la consulta)
        units = 'MINUTES'
    }
    jenkins_agent_label = 'linux-pro'                                 // AJUSTAR: nodo con Java 11+ y acceso a la BD
}

libraries {
    consulta_oracle {
        zonaHoraria    = 'America/Bogota'        // hora de Colombia: cron, fecha del correo y {{fechaActual}}
        hora           = '09:00'                 // primera ejecución del día
        horaFin        = '23:00'                 // última: cada hora de 9:00 a 23:00; a demanda: Build Now
        estadoSiFallan = 'UNSTABLE'              // SUCCESS, UNSTABLE o FAILURE: color del build si la consulta falla

        // Conexión: //host:puerto/servicio. Usuario y clave NO van aquí (el repo es público): credencial Jenkins
        // "Username with password" con ID credentialsId (usuario = usuario de la BD, contraseña = clave de la BD).
        nombreBD      = 'BD'                                      // AJUSTAR: nombre que se muestra en el correo
        host          = 'oracle.empresa.com'                      // AJUSTAR: hostname
        puerto        = 1521                                      // AJUSTAR si el listener usa otro puerto
        servicio      = 'SERVICIO'                                // AJUSTAR: service name de la BD
        credentialsId = 'oracle-bd'
        // La consulta se ejecuta con Java + el driver JDBC (ojdbc*.jar) de la herramienta Oracle Instant Client de Jenkins
        // (Administrar Jenkins → Tools); Jenkins la instala en el nodo. Java 11+: el del PATH del nodo, o una herramienta JDK.
        herramientaOracle = 'oracle-instant-client-x64'           // el campo "Name" exacto de la herramienta en Jenkins
        // herramientaJava = 'jdk17'                              // descomentar si el java del nodo es menor a 11: "Name" de un JDK en Tools
        timeoutSegundos   = 300                                   // tiempo máximo de conexión y de la consulta

        // {{fechaActual}} en la consulta se reemplaza por la fecha del día en este formato de date (AAAA-MM-DD)
        formatoFechaActual = '%Y-%m-%d'

        // AJUSTAR: pegar el contenido del .sql entre ''' y '''. Donde va la fecha del día escribir {{fechaActual}}.
        // Una sola sentencia (un SELECT); el ; final es opcional. Si el SQL tuviera una barra invertida (\), escribirla \\.
        consulta = '''
SELECT campo1, campo2, campo3
FROM esquema.tabla
WHERE TRUNC(campo_fecha) = TO_DATE('{{fechaActual}}', 'YYYY-MM-DD');
'''
    }

    notificacion_correo {
        destinatarios = 'persona1@empresa.com,persona2@empresa.com'   // AJUSTAR
        copia         = ''                                            // CC separados por coma (opcional; '' = sin copia)
        asuntoPrefijo = 'Monitoreo'
        asuntoSufijo  = 'BD'
    }
}
