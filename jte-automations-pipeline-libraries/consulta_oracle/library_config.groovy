fields {
    required {
        zonaHoraria       = String    // zona de hora/horaFin, de la fecha del correo y de {{fechaActual}}
        hora              = String    // HH:mm, o varias separadas por coma (08:00,13:00,18:00) = una ejecución a cada una
        host              = String    // hostname del servidor Oracle
        puerto            = Integer   // puerto del listener (1521 normalmente)
        servicio          = String    // service name de la BD (conexión //host:puerto/servicio)
        credentialsId     = String    // credencial Jenkins "Username with password": usuario y clave de la BD
        herramientaOracle = String    // nombre de la herramienta de Jenkins (Tools) con Oracle Instant Client: de ahí sale el ojdbc*.jar
        consulta          = String    // el contenido del .sql; {{fechaActual}} se reemplaza por la fecha del día
        estadoSiFallan    = String    // SUCCESS, UNSTABLE o FAILURE si la consulta falla
    }
    optional {
        horaFin            = String    // HH:mm: con él se ejecuta cada hora desde hora hasta horaFin
        ejecucionesAGuardar = Integer   // ej. 20: desechar ejecuciones antiguas y guardar solo las N últimas; ausente = guarda todas
        nombreBD           = String    // nombre de la BD para el correo; ausente = //host:puerto/servicio
        formatoFechaActual = String    // formato de date para {{fechaActual}}, {{fechaManana}} y {{ultimoDiaAnio}} ('%Y-%m-%d' por defecto)
        mostrarConsulta    = Boolean   // true (por defecto) = el log muestra el SQL con las fechas ya reemplazadas; false = lo oculta
        mostrarRespuesta   = Boolean   // true (por defecto) = el log muestra el resultado de la consulta; false = solo va en el correo
        timeoutSegundos    = Integer   // tiempo máximo de conexión y de la consulta (300 por defecto)
        java               = String    // comando o ruta de java en el nodo ('java' por defecto; Java 11+)
        herramientaJava    = String    // nombre de una herramienta JDK de Jenkins (11+); tiene prioridad sobre java
        maxCaracteresLog   = Integer   // máximo de caracteres de la salida en el log (2000 por defecto)
    }
}
