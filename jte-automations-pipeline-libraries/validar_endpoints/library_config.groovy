fields {
    required {
        zonaHoraria     = String
        hora            = String
        codigoEsperado  = Integer
        timeoutSegundos = Integer
        estadoSiFallan  = String
        endpoints       = List
    }
    optional {
        autenticaciones        = List      // OAuth 2.0: [nombre, tokenUrl, credentialsId, scope, grantType, usarProxy]; ausente = sin OAuth
        proxy                  = String    // http://host:puerto; vacío o ausente = sin proxy
        proxyCredentialsId     = String    // credencial "Username with password" si el proxy pide usuario; vacío = sin usuario
        certificadoCA          = String    // ruta en el nodo al certificado (.pem/.crt) de la CA corporativa (curl --cacert); vacío = CA del sistema
        ignorarCertificado     = Boolean   // true = no valida el certificado HTTPS (curl -k); cada endpoint/autenticación puede sobrescribirlo
        mostrarRespuesta       = Boolean   // true = imprime en el log el cuerpo de la respuesta de cada endpoint (token oculto con ****)
        maxCaracteresRespuesta = Integer   // máximo de caracteres de la respuesta en el log (2000 por defecto)
        formatoFechaActual     = String    // formato de date para el marcador {{fechaActual}} de url/body ('%Y-%m-%d' por defecto)
    }
}
