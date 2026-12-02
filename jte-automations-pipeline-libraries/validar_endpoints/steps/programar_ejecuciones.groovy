// Registra el cron a config.hora (HH:mm) en config.zonaHoraria. Cada ejecución valida todos los endpoints.
// Sin horaFin: una vez al día a config.hora. Con horaFin (HH:mm): cada hora desde config.hora hasta horaFin
// (ej. hora '08:00' y horaFin '23:00' → 8:00, 9:00, ..., 23:00), en el minuto de config.hora.
void call() {
    def p = validarHora(config.hora)

    def horas = "${p[0]}"
    if (config.horaFin) {
        def f = validarHora(config.horaFin)
        if (f[0] < p[0]) {
            error "horaFin '${config.horaFin}' es anterior a hora '${config.hora}' en la configuración"
        }
        horas = (f[0] == p[0]) ? "${p[0]}" : "${p[0]}-${f[0]}"
    }

    def expresion = "TZ=${config.zonaHoraria}\n${p[1]} ${horas} * * *"
    echo "Programación (cron): ${expresion.replace('\n', ' | ')}"

    properties([
        pipelineTriggers([cron(expresion)])
    ])
}

// HH:mm válido (0-23 : 0-59); devuelve [hora, minuto] como enteros
List validarHora(def valor) {
    def hora = String.valueOf(valor).trim()
    def p = hora.split(':')
    if (!(hora ==~ /\d{1,2}:\d{2}/) || p[0].toInteger() > 23 || p[1].toInteger() > 59) {
        error "Hora no válida en la configuración: '${valor}'. Formato esperado HH:mm (ej. 08:00)"
    }
    return [p[0].toInteger(), p[1].toInteger()]
}
