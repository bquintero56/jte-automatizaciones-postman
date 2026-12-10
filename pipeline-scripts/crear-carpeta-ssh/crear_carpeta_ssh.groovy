// Pipeline script (no JTE): se pega en el job de Jenkins → Configure → Pipeline → Definition "Pipeline script".
// Se conecta por SSH a cada servidor de SERVIDORES con USUARIO y crea la carpeta RUTA (mkdir -p). Si ya existe, no la toca.
// Un servidor con error NO detiene el resto; al final se imprime un resumen y, si alguno falló, el build queda UNSTABLE.
//
// Primera vez: lanzar el job con "Build Now" (Jenkins registra los parámetros; esa ejecución falla por RUTA vacía, es normal).
// Después: "Build with Parameters", pegar los servidores y la ruta.
//
// Acceso SSH:
// - CREDENCIAL_SSH vacío  → usa las llaves SSH que ya tiene el nodo (como las automatizaciones de jte-automatizaciones).
// - CREDENCIAL_SSH con ID → credencial Jenkins "SSH Username with private key"; la llave se usa como archivo temporal
//   (withCredentials) y nunca sale en el log.
// - Siempre BatchMode=yes: si el servidor pide contraseña, falla en vez de quedarse esperando.
// - USAR_SUDO: crea la carpeta con "sudo -n" (el usuario necesita sudo sin contraseña para test, mkdir y chmod).

pipeline {
    agent { label 'linux-pro' }                                  // AJUSTAR: nodo con acceso SSH a los servidores

    options {
        timeout(time: 30, unit: 'MINUTES')
        buildDiscarder(logRotator(daysToKeepStr: '15', numToKeepStr: '20'))
    }

    parameters {
        text(name: 'SERVIDORES', defaultValue: '',
             description: 'Servidores (hostname o IP), uno por línea. También se aceptan separados por coma, punto y coma o espacio.')
        string(name: 'RUTA', defaultValue: '',
               description: 'Ruta completa de la carpeta a crear, ej. /opt/aplicacion/nueva_carpeta (se crean también las carpetas padre que falten)')
        string(name: 'USUARIO', defaultValue: '',
               description: 'Usuario con el que se entra por SSH a los servidores')
        string(name: 'CREDENCIAL_SSH', defaultValue: '',
               description: 'Opcional: ID de una credencial Jenkins "SSH Username with private key". Vacío = llaves SSH del nodo')
        booleanParam(name: 'USAR_SUDO', defaultValue: false,
                     description: 'Crear la carpeta con sudo -n (si el usuario no tiene permiso de escritura en la ruta)')
        string(name: 'PERMISOS', defaultValue: '',
               description: 'Opcional: permisos de la carpeta nueva en octal, ej. 755 o 775. Vacío = los que da el servidor')
    }

    stages {
        stage('Validar parámetros') {
            steps {
                script {
                    servidores = leerServidores(params.SERVIDORES)
                    if (!servidores) {
                        error 'SERVIDORES está vacío: pegar al menos un servidor'
                    }
                    for (int i = 0; i < servidores.size(); i++) {
                        if (!(servidores[i] ==~ /[A-Za-z0-9._-]+/)) {
                            error "Servidor no válido: '${servidores[i]}' (solo letras, números, punto, guion y guion bajo)"
                        }
                    }

                    ruta = (params.RUTA ?: '').trim()
                    while (ruta.length() > 1 && ruta.endsWith('/')) {
                        ruta = ruta.substring(0, ruta.length() - 1)
                    }
                    if (!(ruta ==~ /\/[A-Za-z0-9._\/-]+/) || ruta == '/') {
                        error "RUTA no válida: '${params.RUTA}'. Debe ser absoluta (empezar con /) y solo letras, números, . _ - /"
                    }

                    usuario = (params.USUARIO ?: '').trim()
                    if (!(usuario ==~ /[A-Za-z0-9._-]+/)) {
                        error "USUARIO no válido o vacío: '${params.USUARIO}'"
                    }

                    permisos = (params.PERMISOS ?: '').trim()
                    if (permisos && !(permisos ==~ /[0-7]{3,4}/)) {
                        error "PERMISOS no válido: '${permisos}' (octal, ej. 755)"
                    }

                    echo "Servidores (${servidores.size()}): ${servidores.join(', ')}"
                    echo "Carpeta: ${ruta} | Usuario: ${usuario} | Sudo: ${params.USAR_SUDO}" +
                         (permisos ? " | Permisos: ${permisos}" : '') +
                         " | Acceso: ${params.CREDENCIAL_SSH?.trim() ? 'credencial ' + params.CREDENCIAL_SSH.trim() : 'llaves del nodo'}"
                }
            }
        }

        stage('SSH: crear carpeta') {
            steps {
                script {
                    def credencial = (params.CREDENCIAL_SSH ?: '').trim()
                    if (credencial) {
                        // La llave queda en un archivo temporal ($SSH_KEY) solo mientras dura el bloque
                        withCredentials([sshUserPrivateKey(credentialsId: credencial, keyFileVariable: 'SSH_KEY')]) {
                            resultados = crearEnServidores(servidores, ruta, usuario, permisos, params.USAR_SUDO, '-i "$SSH_KEY" ')
                        }
                    } else {
                        resultados = crearEnServidores(servidores, ruta, usuario, permisos, params.USAR_SUDO, '')
                    }
                }
            }
        }

        stage('Resumen') {
            steps {
                script {
                    def creadas  = 0
                    def existian = 0
                    def errores  = 0
                    echo '=========== RESUMEN ==========='
                    for (int i = 0; i < resultados.size(); i++) {
                        def r = resultados[i]
                        if (r.estado == 'CREADA') {
                            creadas++
                            echo "✅ ${r.servidor}: carpeta creada"
                        } else if (r.estado == 'YA_EXISTE') {
                            existian++
                            echo "✅ ${r.servidor}: la carpeta ya existía (no se modificó)"
                        } else {
                            errores++
                            echo "❌ ${r.servidor}: ${r.detalle}"
                        }
                    }
                    echo "Total: ${resultados.size()} servidor(es) | creada: ${creadas} | ya existía: ${existian} | con error: ${errores}"
                    if (errores > 0) {
                        unstable("${errores} servidor(es) con error")
                    }
                }
            }
        }
    }
}

// Separa el texto pegado en SERVIDORES (líneas, comas, punto y coma o espacios) y quita vacíos y repetidos
List leerServidores(String texto) {
    def partes = (texto ?: '').split(/[\s,;]+/)
    def lista = []
    for (int i = 0; i < partes.length; i++) {
        def s = partes[i].trim()
        if (s && !lista.contains(s)) {
            lista << s
        }
    }
    return lista
}

// Una conexión SSH por servidor: si la carpeta existe responde YA_EXISTE; si no, mkdir -p (+ chmod) y responde CREADA.
// llave = '' (llaves del nodo) o '-i "$SSH_KEY" ' (texto para el shell: la ruta de la llave no pasa por Groovy).
List crearEnServidores(List servidores, String ruta, String usuario, String permisos, boolean usarSudo, String llave) {
    def sudo   = usarSudo ? 'sudo -n ' : ''
    def chmod  = permisos ? " && ${sudo}chmod ${permisos} '${ruta}'" : ''
    def remoto = "if ${sudo}test -d '${ruta}'; then echo YA_EXISTE; else ${sudo}mkdir -p '${ruta}'${chmod} && echo CREADA; fi"
    def resultados = []

    for (int i = 0; i < servidores.size(); i++) {
        def servidor = servidores[i]
        def rc = sh(
            returnStatus: true,
            script: """#!/bin/sh
rm -f ssh_salida.txt
ssh ${llave}-o BatchMode=yes -o ConnectTimeout=15 -o StrictHostKeyChecking=no \\
    '${usuario}@${servidor}' "${remoto}" > ssh_salida.txt 2>&1
"""
        )
        def salida = fileExists('ssh_salida.txt') ? readFile('ssh_salida.txt').trim() : ''

        def estado  = 'ERROR'
        def detalle = ''
        if (rc == 0 && salida.contains('YA_EXISTE')) {
            estado = 'YA_EXISTE'
        } else if (rc == 0 && salida.contains('CREADA')) {
            estado = 'CREADA'
        } else {
            // 255 = falló la conexión SSH (host, red, llave, contraseña); otro código = falló test/mkdir/chmod en el servidor
            def texto = salida.length() > 500 ? salida.substring(0, 500) + ' ...' : salida
            detalle = (rc == 255 ? 'No se pudo conectar por SSH' : "Falló la creación (código ${rc})") + (texto ? ": ${texto}" : '')
        }

        echo((estado == 'ERROR' ? '❌ ' : '✅ ') + "${servidor}: " + (estado == 'ERROR' ? detalle : estado))
        resultados << [servidor: servidor, estado: estado, detalle: detalle]
    }
    return resultados
}
