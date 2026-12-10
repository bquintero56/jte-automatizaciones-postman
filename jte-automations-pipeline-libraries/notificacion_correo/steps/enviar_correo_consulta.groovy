// Correo con la salida de la(s) consulta(s) de BD (lo que devuelve ejecutar_consulta_oracle): resumen + título y tabla por consulta.
void call(Map r) {
    def estilo = 'border:1px solid #999;padding:6px 10px;'

    // La tabla viene de ejecutar_consulta_oracle (<table>/<th>/<td> sin estilo): se le da el mismo estilo que a la tabla de endpoints
    def tabla = (r.tabla ?: '')
        .replaceAll('<table[^>]*>', '<table style="border-collapse:collapse;font-size:13px;">')
        .replaceAll('<th[^>]*>', "<th style=\"${estilo}background:#eeeeee;text-align:left;\">")
        .replaceAll('<td[^>]*>', "<td style=\"${estilo}\">")

    // Una o varias consultas (config.consulta con varias sentencias separadas por ;): cada una trae su título y su tabla
    def varias  = (r.consultas ?: 1) > 1
    def que     = varias ? "Se ejecutaron las <b>${r.consultas}</b> consultas" : 'Se ejecutó la consulta'
    def donde   = "en <b>${r.baseDatos}</b> (fecha consultada: <b>${r.fechaActual}</b>)"
    def resumen
    if (!r.ok) {
        resumen = """<p>${que} ${donde} <b style="color:#c62828;">con error</b>:</p>
        <pre style="background:#fbe9e7;padding:8px;font-size:12px;white-space:pre-wrap;">${r.detalle}</pre>"""
    } else if (r.filas == 0) {
        resumen = "<p>${que} ${donde}: ${varias ? 'no devolvieron filas' : 'no devolvió filas'}.</p>"
    } else {
        resumen = "<p>${que} ${donde}: <b>${r.filas}</b> fila(s)${varias ? ' en total' : ''}.</p>"
    }

    def html = """
    <html>
    <body style="font-family:Arial,sans-serif;font-size:14px;color:#222;">
        <p>Estimados buenos días,</p>

        ${resumen}

        ${tabla}

        <p>Saludos.</p>
    </body>
    </html>"""

    // Copia (CC): emailext los toma del mismo campo "to" con el prefijo cc:
    def copia = (config.copia ?: '').split(',').collect { it.trim() }.findAll { it }
    def para  = ([config.destinatarios] + copia.collect { "cc:${it}" }).join(',')

    def estadoAsunto = r.ok ? "${r.filas} fila(s)" : 'ERROR'

    emailext(
        to:       para,
        subject:  "${config.asuntoPrefijo} ${config.asuntoSufijo} - ${estadoAsunto} - ${r.fecha}",
        mimeType: 'text/html',
        body:     html
    )

    echo "Correo enviado a: ${config.destinatarios}" + (copia ? " | CC: ${copia.join(', ')}" : '')
}
