// Copia del step de validar_endpoints (las automatizaciones de BD no cargan esa librería): si cambia uno, cambiar el otro.
// Registra el cron a config.hora en config.zonaHoraria. Cada ejecución valida todos los endpoints.
// - hora '08:00'                         → una vez al día a las 8:00.
// - hora '08:00,13:00,18:00'             → todos los días a cada una de esas horas (separadas por coma).
// - hora '08:00' y horaFin '23:00'       → cada hora de 8:00 a 23:00, en el minuto de hora (solo con una hora).
// Con ejecucionesAGuardar (ej. 20) Jenkins desecha las ejecuciones antiguas: deja las N últimas y ninguna de más de
// 15 días (diasAGuardar, fijo aquí, igual para todas las automatizaciones; no va en la config).
void call() {
    def lista = String.valueOf(config.hora).split(',')
    def lineas = []

    if (config.horaFin) {
        if (lista.size() != 1) {
            error "Con horaFin, hora debe ser una sola (HH:mm); se recibió '${config.hora}'"
        }
        def p = validarHora(lista[0])
        def f = validarHora(config.horaFin)
        if (f[0] < p[0]) {
            error "horaFin '${config.horaFin}' es anterior a hora '${config.hora}' en la configuración"
        }
        lineas << ((f[0] == p[0]) ? "${p[1]} ${p[0]} * * *" : "${p[1]} ${p[0]}-${f[0]} * * *")
    } else {
        for (int i = 0; i < lista.size(); i++) {
            def p = validarHora(lista[i])
            lineas << "${p[1]} ${p[0]} * * *"
        }
    }

    def expresion = "TZ=${config.zonaHoraria}\n${lineas.join('\n')}"
    echo "Programación (cron): ${expresion.replace('\n', ' | ')}"

    // properties() reemplaza todas las propiedades del job: el descarte y el cron van en la misma llamada
    def propiedades = []
    if (config.ejecucionesAGuardar) {
        def diasAGuardar = '15'   // fijo para todas las automatizaciones (no va en la config)
        def n = String.valueOf(config.ejecucionesAGuardar)
        if (!(n ==~ /\d+/) || n.toInteger() < 1) {
            error "ejecucionesAGuardar no válido en la configuración: '${n}'. Debe ser un entero mayor que 0 (ej. 20)"
        }
        echo "Desechar ejecuciones antiguas: se guardan las últimas ${n}, máximo ${diasAGuardar} días"
        propiedades << buildDiscarder(logRotator(daysToKeepStr: diasAGuardar, numToKeepStr: n))
    }
    propiedades << pipelineTriggers([cron(expresion)])
    properties(propiedades)
}

// HH:mm válido (0-23 : 0-59); devuelve [hora, minuto] como enteros
List validarHora(def valor) {
    def hora = String.valueOf(valor).trim()
    def p = hora.split(':')
    if (!(hora ==~ /\d{1,2}:\d{2}/) || p[0].toInteger() > 23 || p[1].toInteger() > 59) {
        error "Hora no válida en la configuración: '${valor}'. Formato esperado HH:mm (ej. 08:00) o varias separadas por coma"
    }
    return [p[0].toInteger(), p[1].toInteger()]
}
