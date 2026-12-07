// Correo con la salida de una consulta de BD (lo que devuelve ejecutar_consulta_oracle): resumen + tabla de resultados.
void call(Map r) {
    def estilo = 'border:1px solid #999;padding:6px 10px;'

    // La tabla viene de ejecutar_consulta_oracle (<table>/<th>/<td> sin estilo): se le da el mismo estilo que a la tabla de endpoints
    def tabla = (r.tabla ?: '')
        .replaceAll('<table[^>]*>', '<table style="border-collapse:collapse;font-size:13px;">')
        .replaceAll('<th[^>]*>', "<th style=\"${estilo}background:#eeeeee;text-align:left;\">")
        .replaceAll('<td[^>]*>', "<td style=\"${estilo}\">")

    def resumen
    if (!r.ok) {
        resumen = """<p>La consulta en <b>${r.baseDatos}</b> (fecha consultada: <b>${r.fechaActual}</b>) <b style="color:#c62828;">falló</b>:</p>
        <pre style="background:#fbe9e7;padding:8px;font-size:12px;white-space:pre-wrap;">${r.detalle}</pre>"""
    } else if (r.filas == 0) {
        resumen = "<p>Se ejecutó la consulta en <b>${r.baseDatos}</b> (fecha consultada: <b>${r.fechaActual}</b>): no devolvió filas.</p>"
    } else {
        resumen = "<p>Se ejecutó la consulta en <b>${r.baseDatos}</b> (fecha consultada: <b>${r.fechaActual}</b>): <b>${r.filas}</b> fila(s).</p>"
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
