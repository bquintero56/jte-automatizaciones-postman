fields {
    required {
        zonaHoraria     = String
        hora            = String    // HH:mm, o varias separadas por coma (08:00,13:00,18:00) = una ejecución a cada una
        codigoEsperado  = Integer
        timeoutSegundos = Integer
        estadoSiFallan  = String
        endpoints       = List
    }
    optional {
        horaFin                = String    // HH:mm: con él se ejecuta cada hora desde hora hasta horaFin; ausente = una vez al día a hora
        ejecucionesAGuardar = Integer   // ej. 20: desechar ejecuciones antiguas y guardar solo las N últimas; ausente = guarda todas
        autenticaciones        = List     // OAuth 2.0: [nombre, tokenUrl, credentialsId, scope, grantType, usarProxy]; ausente = sin OAuth
        proxy                  = String    // http://host:puerto; vacío o ausente = sin proxy
        proxyCredentialsId     = String    // credencial "Username with password" si el proxy pide usuario; vacío = sin usuario
        certificadoCA          = String    // ruta en el nodo al certificado (.pem/.crt) de la CA corporativa (curl --cacert); vacío = CA del sistema
        ignorarCertificado     = Boolean   // true = no valida el certificado HTTPS (curl -k); cada endpoint/autenticación puede sobrescribirlo
        mostrarRespuesta       = Boolean   // true = imprime en el log el cuerpo de la respuesta de cada endpoint (token oculto con ****)
        maxCaracteresRespuesta = Integer   // máximo de caracteres de la respuesta en el log (2000 por defecto)
        formatoFechaActual     = String    // formato de date para el marcador {{fechaActual}} de url/body ('%Y-%m-%d' por defecto)
    }
}
