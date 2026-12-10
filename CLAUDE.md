# Contexto del proyecto: validación de endpoints en Jenkins con JTE

Idioma de trabajo: **español** (comentarios, logs, mensajes de error y correos).

## 1. Qué es esto

Pipeline de **monitoreo de endpoints** que corre en Jenkins con **Jenkins Templating Engine (JTE)**. Llama a una lista de endpoints HTTP
con `curl` desde el nodo de Jenkins, compara el código de respuesta con el esperado (**200** por defecto) y envía **un correo HTML** con el
resultado: `OK` si coincide, `ERROR` si responde otro código o no responde.

- **Pipeline – `validar-endpoints`**: valida todos los endpoints de la config en cada ejecución (cron diario o *Build* manual).
- **Pipeline – `validar-celulares`**: mismo flujo y **misma librería** (`validar_endpoints`), otra config y otro template: token OAuth +
  3 consultas; una envía en el body `"soldAt": "{{fechaActual}}"` (la fecha del día), ver §4B.
- **Pipeline – `health`**: misma librería; 10 URL con GET, **sin autenticación**, por el proxy de la config, ver §4C.
- **Pipeline – `drod`**: misma librería; token OAuth (client credentials, POST a la Access Token URL) + 3 GET con el token, ver §4D.
- **Pipeline – `unica`**: misma librería; 1 GET sin autenticación, por el proxy, 3 veces al día a horas fijas, ver §4E.
- **Pipeline – `bd`**: **otra librería** (`consulta_oracle`): ejecuta una consulta SQL en Oracle por JDBC (Java) desde el nodo (con
  `{{fechaActual}}` = fecha del día) y envía su salida en el correo; cada hora de 9:00 a 23:00 hora Colombia, ver §4F.
- **Pipeline – `bd2`**: misma librería `consulta_oracle`; otra consulta con `{{fechaActual}}` y `{{fechaManana}}`, y el SQL oculto en el
  log (`mostrarConsulta = false`), ver §4G.
- **Pipeline – `bd3`**: misma librería `consulta_oracle`; `{{fechaActual}}` y `{{ultimoDiaAnio}}` en formato `DD-MON-YYYY` con el mes en
  inglés y mayúscula (`09-DEC-2026`, `31-DEC-2026`), ver §4H.
- **Pipeline – `bd4`**: misma librería `consulta_oracle`; igual a `bd2` (`{{fechaActual}}` + `{{fechaManana}}`) pero a horas fijas, ver §4I.
- **Pipeline script – `crear-carpeta-ssh`** (**sin JTE**): se pega en el job; con parámetros, crea una carpeta por SSH en una lista
  de servidores, ver §4J.
- Se esperan **bastantes validaciones**: la lista de endpoints vive en la config y crece sin tocar código.

Regla general: **un endpoint con error NO detiene el resto ni impide el correo**. El color del build lo decide `estadoSiFallan`.

**Repo hermano (referencia):** `jte-automatizaciones` (https://github.com/bquintero56/jte-automatizaciones), en
`C:\Users\bquin\Desktop\jte\jte-automatizaciones\jte-automatizaciones`. Tiene dos pipelines de validación de archivos por SSH ya en
producción con este mismo estándar; su CLAUDE.md documenta decisiones y código probado (SSH + sudo, `buscar()`, adjuntos en el correo,
CC, cron con zona horaria). Reutilizar de ahí lo que sirva en lugar de reinventarlo.

## 2. Arquitectura JTE (1 repo, 3 carpetas)

Todo vive en el repo `jte-automatizaciones-postman`; en Jenkins cada fuente JTE apunta a su carpeta con *Base Directory*.

| Carpeta | Qué contiene | Quién lo usa |
|---|---|---|
| `jte-pipeline-configurations-automations` | Una carpeta por automatización con su `pipeline_config.groovy`: **solo valores** (endpoints, hora, destinatarios). Sin lógica. | Todos los steps vía `config` |
| `jte-automations-pipeline-libraries` | Una carpeta por librería con `library_config.groovy` (valida los campos) y `steps/*.groovy` (la **lógica**). | El template |
| `jte-pipelines-template` | Una carpeta por automatización con el template `.groovy` que solo **orquesta**: llama a los steps en orden. | Jenkins |

### Cómo se enlazan las piezas

- El **nombre del bloque** en `pipeline_config.groovy` = **nombre de la carpeta** de la librería (`validar_endpoints`, `notificacion_correo`).
  Si difiere una letra, JTE no la carga.
- El **nombre del archivo** de un step es el nombre con que se llama en el template (`validar_endpoints.groovy` → `validar_endpoints()`).
- Dentro de un step, `config` es el bloque de configuración de **esa** librería (`config.endpoints`, `config.destinatarios`...).
- `execution.time`, `execution.units` y `jenkins_agent_label` vienen de la sección `keywords` de la configuración.
- **Todo campo de la config debe estar declarado en `library_config.groovy`** o JTE falla con `field 'x' is not used`
  (los opcionales en un bloque `optional { }`).

### Estructura de directorios

```
jte-pipeline-configurations-automations/
├── validar-endpoints/pipeline_config.groovy
├── validar-celulares/pipeline_config.groovy          misma librería validar_endpoints; body con {{fechaActual}}
├── health/pipeline_config.groovy                     misma librería; 10 GET sin autenticación, con proxy
├── drod/pipeline_config.groovy                       misma librería; token OAuth + 3 GET
├── unica/pipeline_config.groovy                      misma librería; 1 GET sin autenticación, 3 horas fijas al día
├── bd/pipeline_config.groovy                         librería consulta_oracle; consulta SQL en Oracle con {{fechaActual}}
├── bd2/pipeline_config.groovy                        librería consulta_oracle; {{fechaActual}} + {{fechaManana}}, SQL oculto en el log
├── bd3/pipeline_config.groovy                        librería consulta_oracle; fechas DD-MON-YYYY en inglés (09-DEC-2026)
└── bd4/pipeline_config.groovy                        librería consulta_oracle; como bd2 pero a horas fijas (08:00,13:00,18:00)

jte-automations-pipeline-libraries/
├── validar_endpoints/
│   ├── library_config.groovy
│   └── steps/
│       ├── programar_ejecuciones.groovy      cron (config.hora + zonaHoraria): una o varias horas, o cada hora hasta horaFin
│       ├── con_proxy.groovy                  entrega al bloque las opciones de proxy de curl (con credencial si aplica)
│       ├── obtener_tokens_oauth.groovy       token OAuth 2.0 por cada entrada de config.autenticaciones
│       └── validar_endpoints.groovy          curl a cada endpoint (con Bearer si tiene auth) y comparación del código
├── consulta_oracle/
│   ├── library_config.groovy
│   └── steps/
│       ├── programar_ejecuciones.groovy      COPIA del de validar_endpoints (si cambia uno, cambiar el otro)
│       └── ejecutar_consulta_oracle.groovy   Java + JDBC (ojdbc de la herramienta Jenkins); salida como tabla HTML
└── notificacion_correo/
    ├── library_config.groovy                 destinatarios, copia (opcional), asunto
    └── steps/
        ├── enviar_correo_endpoints.groovy    correo con la tabla de resultados de los endpoints
        └── enviar_correo_consulta.groovy     correo con la salida de la consulta de BD

jte-pipelines-template/
├── validar-endpoints/validar_endpoints.groovy
├── validar-celulares/validar_celulares.groovy        igual al de validar-endpoints (si cambia uno, revisar el otro)
├── health/health.groovy                              como validar-endpoints pero sin el stage de OAuth
├── drod/drod.groovy                                  igual al de validar-endpoints
├── unica/unica.groovy                                igual al de health
└── bd/bd.groovy                                      stage de la consulta + correo (lo usan bd, bd2, bd3 y bd4)
```

**Librería compartida:** `validar_endpoints` la usan todas las automatizaciones HTTP (todas menos `bd`); `notificacion_correo`, todas. Si un cambio en ella altera el comportamiento de alguna,
avisarlo explícitamente al usuario.

## 3. Convenciones técnicas (respetarlas al modificar)

1. **Nada quemado en los steps.** Todo valor sale de `config`. Un campo nuevo se agrega en la config **y** en `library_config.groovy`.
2. **HTTP con `curl` en el nodo:** `curl -s -o /dev/null -w '%{http_code} %{time_total}' -X <metodo> [-H ...] [--data-binary @archivo] --max-time <timeout> '<url>' || true`.
   - Sin respuesta (DNS, conexión rechazada, timeout) → `curl` imprime código `000` → `ERROR` con detalle "Sin respuesta".
   - El `body` se escribe a un archivo (`writeFile`) y se envía con `--data-binary @archivo` para no romper comillas del JSON.
3. **Log limpio.** Los `sh` usan `"""#!/bin/sh` pegado a las comillas (sin el shebang Jenkins corre `sh -x` y el log se llena de trazas).
   Las continuaciones de línea dentro de ese bloque son `\\`.
4. **Fechas con `date` en el nodo**, con la zona horaria de la config (`TZ='<zonaHoraria>' date +'<formato>'`), no en Groovy.
5. **Estados, no excepciones.** `validar_endpoints()` devuelve la lista de resultados. `estadoSiFallan` (`SUCCESS` | `UNSTABLE` | `FAILURE`)
   decide el color del build con `unstable(...)` o `currentBuild.result = 'FAILURE'`, **nunca con `error`**, para que el correo se envíe.
6. **Estructura del template:** `timeout(execution)` → `node(jenkins_agent_label)` → `withFolderProperties` → `try/catch/finally`, con
   `clean_job_workspace()` en el `finally`. Cada tarea es un `stage`. Todo `catch (Exception e)` va precedido de
   `catch (org.jenkinsci.plugins.workflow.steps.FlowInterruptedException e) { throw e }` (aborto o timeout → ABORTED).
7. **CPS de Jenkins:** preferir `for` clásico a `eachWithIndex` y a `Map.collect { k, v -> }`; `findAll {}.size()` en vez de `count {}`.
8. **Correo** con `emailext` (Email Extension), `mimeType: 'text/html'`.
   - `to` = `destinatarios` + cada dirección de `copia` con prefijo `cc:` (separadas por coma en la config).
   - Asunto: `<asuntoPrefijo> <asuntoSufijo> - <N con error | todo OK> - <fecha>`.
   - Cuerpo: `Estimados buenos días,` → resumen (N probados, X OK, Y con error) → tabla → `Saludos.`
   - Tabla `ENDPOINT | MÉTODO | URL | ESPERADO | CÓDIGO | TIEMPO | ESTATUS`, `OK` en verde y `ERROR` en rojo.

## 4. Pipeline – `validar-endpoints`

- **Config (`validar_endpoints`):** `zonaHoraria`, `hora` (HH:mm), `codigoEsperado` (200), `timeoutSegundos`, `estadoSiFallan`,
  `endpoints` (lista). Cada endpoint: `nombre`, `url` (obligatorios); `metodo` (GET por defecto), `esperado` (sobrescribe
  `codigoEsperado`, ej. 201 en un POST), `headers` (mapa), `body` (texto), `auth` (nombre de una entrada de `autenticaciones`).
- **OAuth 2.0 (`autenticaciones`, opcional):** lista con `nombre`, `tokenUrl`, `credentialsId` (obligatorios), `scope`, `grantType`
  (`client_credentials` por defecto). Equivale a *Configure New Token → Get New Access Token* de Postman con *Client Authentication =
  Send as Basic Auth header*. El Client ID/Secret viven en una credencial Jenkins **Username with password** (usuario = Client ID,
  contraseña = Client Secret). *Token Name* de Postman = `nombre`.
- **Step `obtener_tokens_oauth()`** (stage `OAuth: obtener tokens`): por cada autenticación hace `POST tokenUrl` con `curl -u` +
  `--data-urlencode grant_type/scope`, extrae `access_token` con `sed` (sin plugins) y lo deja en `oauth_token_<n>.txt` del workspace.
  El token **nunca** pasa por Groovy ni por el log: el `sh` del endpoint lo lee con `$(cat archivo)`. Devuelve
  `nombre → [archivo, ok, codigo, detalle]`, que se pasa a `validar_endpoints(tokens)`. Si no hay token, los endpoints con ese `auth`
  no se llaman y quedan `ERROR` (código `000`) con el motivo en `detalle`.
- **Proxy (`proxy`, `proxyCredentialsId`, opcionales):** `con_proxy { proxy -> ... }` envuelve en el template los stages de OAuth y
  endpoints y les pasa el texto `--proxy '<url>' [--proxy-user "$PROXY_USER:$PROXY_PASS"]`, que cada `curl` agrega. El usuario del
  proxy sale de una credencial **Username with password** (`withCredentials`), como variables de shell, nunca en Groovy ni en el log.
  `proxy` vacío = sin opción (curl usa las variables `http(s)_proxy` del nodo si existen). `usarProxy: false` en un endpoint o en una
  autenticación = `--noproxy '*'` (sale directo). El correo no usa proxy.
- **Certificados HTTPS (`certificadoCA`, `ignorarCertificado`, opcionales):** error `curl: (60)` = el proxy (inspección HTTPS) o el
  servidor presenta un certificado de una CA que el nodo no conoce (Postman funciona porque el PC sí confía en la CA corporativa).
  `certificadoCA` = ruta **en el nodo** al `.pem/.crt` de la CA → `--cacert`. `ignorarCertificado = true` → `-k` (atajo; no valida).
  Un endpoint o autenticación puede sobrescribir `ignorarCertificado`. Se aplica al `curl` del token y al de cada endpoint.
- **Respuesta en el log (`mostrarRespuesta`, `maxCaracteresRespuesta`, opcionales):** el `curl` del endpoint guarda el cuerpo en
  `endpoint_respuesta.txt` (se borra antes de cada llamada); si el endpoint usa token, `awk` reemplaza el token por `****` dentro del
  archivo (por si la API lo devuelve). Luego `readFile` + `echo` recortado a `maxCaracteresRespuesta` (2000). La respuesta del
  **token** nunca se imprime. Un endpoint puede sobrescribir `mostrarRespuesta`.
- **Fecha del día (`{{fechaActual}}`, `formatoFechaActual` opcional):** al inicio se calcula con `TZ='<zonaHoraria>' date +'<formato>'`
  (`%Y-%m-%d` por defecto) y se reemplaza en `url` y `body` de cada endpoint (`String.replace`). La URL ya resuelta es la que va al
  correo. Con `mostrarRespuesta`, el log muestra también el **body enviado**.
- **Diagnóstico:** los `curl` usan `-sS` y guardan stderr; con código `000` el `detalle` incluye el mensaje (`curl: (6)`, `(7)`, `(28)`,
  `(60)`...).
- **Ejecución:** `programar_ejecuciones()` registra el cron diario a `hora` en `zonaHoraria`; `hora` admite varias separadas por
  coma (`08:00,13:00,18:00` = una línea de cron por hora); con `horaFin` (opcional, HH:mm) se ejecuta
  cada hora desde `hora` hasta `horaFin` (cron `m h1-h2 * * *`). Cada ejecución valida **todos** los endpoints.
- **Desechar ejecuciones antiguas (`ejecucionesAGuardar`, opcional):** `programar_ejecuciones()` agrega
  `buildDiscarder(logRotator(daysToKeepStr: '15', numToKeepStr: N))` (los 15 días están fijos en el step, no en la config) en la **misma** llamada a `properties()` que el cron (cada `properties()`
  reemplaza todas las propiedades del job). Todas las configs tienen `20`. Aplica también a `consulta_oracle` (bd, bd2, bd3, bd4).
- **Step `validar_endpoints()`**: por endpoint devuelve `[nombre, metodo, url, esperado, codigo, tiempoMs, estatus, detalle, fecha]`.
- **Correo (`enviar_correo_endpoints`)**: se envía **siempre**.

## 4B. Pipeline – `validar-celulares`

- Config `validar-celulares/pipeline_config.groovy` con los bloques `validar_endpoints` y `notificacion_correo` (no hay librería propia:
  todo lo hace `validar_endpoints`). Template `validar-celulares/validar_celulares.groovy`, copia del de `validar-endpoints`.
- Equivale en Postman a: *Get New Access Token* → copiar el token en *Authorization* de las 3 consultas → en una de ellas reemplazar a mano
  `"soldAt": "AAAA-MM-DD"` por la fecha de hoy y enviar. Aquí: `auth: 'api-celulares'` en las 3 y `body: '{"soldAt": "{{fechaActual}}"}'`.
- Pendiente del usuario: método real y body completo de la consulta con `soldAt`, URLs reales, `tokenUrl`/`scope`/credencial, proxy,
  destinatarios.

## 4C. Pipeline – `health`

- Config `health/pipeline_config.groovy` (bloques `validar_endpoints` y `notificacion_correo`, sin `autenticaciones`) y template
  `health/health.groovy`: `con_proxy { proxy -> validar_endpoints([:], proxy) }` + correo, sin stage de OAuth.
- 10 URL con GET (método por defecto), esperan 200, salen por `proxy`/`proxyCredentialsId` de la config. Cron diario a `hora` en
  `zonaHoraria` (por defecto 07:00 México) y a demanda con *Build Now*.
- Pendiente del usuario: las 10 URL reales, proxy, hora y destinatarios.

## 4D. Pipeline – `drod`

- Config `drod/pipeline_config.groovy` y template `drod/drod.groovy` (copia del de `validar-endpoints`: stage OAuth + stage HTTP + correo).
- Una autenticación `api-drod` (credencial `oauth-api-drod`, sin scope salvo que Postman lo tenga) y 3 GET con `auth: 'api-drod'`, esperan 200.
- Horario: cada hora de 08:00 a 23:00 hora de Colombia (`zonaHoraria = America/Bogota`, `hora`, `horaFin`) y a demanda con *Build Now*.
- Pendiente del usuario: Access Token URL, credencial, 3 URL reales, proxy y destinatarios.

## 4E. Pipeline – `unica`

- Config `unica/pipeline_config.groovy` y template `unica/unica.groovy` (copia del de `health`: stage HTTP + correo, sin OAuth).
- 1 GET sin autenticación, espera 200, por el proxy de la config. Se ejecuta 3 veces al día: `hora = '08:00,13:00,18:00'` en
  `zonaHoraria` (valores de ejemplo) y a demanda con *Build Now*.
- Pendiente del usuario: URL real, las 3 horas, zona horaria, proxy y destinatarios.

## 4F. Pipeline – `bd` (Oracle)

- Config `bd/pipeline_config.groovy` con los bloques `consulta_oracle` y `notificacion_correo`; template `bd/bd.groovy`
  (`programar_ejecuciones()` → stage `BD: ejecutar consulta` → stage del correo).
- **Conexión por JDBC con Java (no sqlplus):** el nodo no tiene sqlplus y la herramienta de Jenkins `oracle-instant-client-x64`
  (*Tools*) es solo el paquete **Basic**, que trae el driver `ojdbc*.jar`. El step hace `tool(herramientaOracle)` (Jenkins la instala
  en el nodo), busca el `ojdbc*.jar` con `find` (ojdbc8 antes que ojdbc11) y ejecuta `java -cp <jar> ConsultaOracle.java ...`
  (modo *single-file source* de Java 11+: compila y corre en un paso; requiere **JDK 11+**). Java: `herramientaJava` (JDK de *Tools*),
  `java` (ruta) o el `java` del PATH del nodo. URL JDBC thin: `jdbc:oracle:thin:@//host:puerto/servicio` (no necesita librerías nativas).
- **Config:** `host`, `puerto`, `servicio`, `credentialsId` (credencial **Username with password**: usuario y clave de la BD),
  `herramientaOracle`, `consulta` (el contenido del `.sql` entre `'''`, **una o varias sentencias** separadas por `;`, ver "Varias consultas"), `zonaHoraria`,
  `hora`/`horaFin`, `estadoSiFallan`; opcionales `nombreBD`, `formatoFechaActual`, `timeoutSegundos` (300), `java`, `herramientaJava`,
  `mostrarConsulta`, `mostrarRespuesta`, `maxCaracteresLog`.
- **Fecha del día:** `{{fechaActual}}` en la consulta se reemplaza (como en los endpoints) con `TZ='<zonaHoraria>' date +'<formato>'`;
  en el SQL: `TO_DATE('{{fechaActual}}', 'YYYY-MM-DD')`.
- **Último día del año:** `{{ultimoDiaAnio}}` = 31 de diciembre del año en curso (año de hoy en `zonaHoraria`), mismo `formatoFechaActual`:
  `anio=$(TZ=... date +%Y); date -d "${anio}-12-31" +'<formato>'` (GNU date del nodo Linux). Ej.: el 2026-12-07 → 2026-12-31; el
  2027-01-01 → 2027-12-31. Solo en `consulta_oracle` (no en `validar_endpoints`).
- **Día siguiente:** `{{fechaManana}}` = fecha de hoy (en `zonaHoraria`) + 1 día, mismo formato: `hoy=$(TZ=... date +%Y-%m-%d);
  date -d "${hoy} +1 day" +'<formato>'` (2026-12-31 → 2027-01-01). Solo en `consulta_oracle`.
- **Log (`mostrarConsulta`, `mostrarRespuesta`, opcionales, `true` por defecto):** `mostrarConsulta = false` no imprime el SQL (el log
  dice "oculta"); `mostrarRespuesta = false` no imprime el resultado. El resultado **siempre** va en el correo; los errores (`❌` con el
  `ORA-...`) siempre salen en el log.
- **Step `ejecutar_consulta_oracle()`:** escribe `consulta_bd.sql` y `ConsultaOracle.java` (el código Java está en `programaJava()` del
  mismo step, **sin barras invertidas** porque va dentro de un texto Groovy `'''`). El programa lee usuario y clave de las variables
  de entorno `DB_USER`/`DB_PASS` (`withCredentials`; nunca en Groovy, log ni línea de comandos), aplica `timeoutSegundos` al login y a
  la consulta, escribe `consulta_salida.html` (`<table>` con `<th>` por columna y `<tr><td>` por fila, HTML escapado) e imprime
  `FILAS=n`. Si falla imprime `Excepción: mensaje` (con el `ORA-xxxxx`) y sale con código 1. ERROR = código ≠ 0 o sin `ojdbc*.jar`.
  Devuelve `[ok, filas, consultas, tabla, detalle, fecha, fechaActual, baseDatos]`; aplica `estadoSiFallan` sin `error` (el correo se envía).
- **Varias consultas:** `consulta` puede tener varias sentencias terminadas en `;`. El Java las separa por `;` fuera de textos entre
  comillas (`separar()`), las ejecuta en orden en la misma conexión y por cada una escribe `<p><b>título</b></p>` + su `<table>`
  (o el error en rojo). Título = las líneas `-- comentario` antes de la sentencia (sin comentario y con varias: `Consulta N`); los `--`
  se quitan del SQL. Imprime una línea por sentencia (`FILAS=n`, `FILAS_AFECTADAS=n` o `ERROR_CONSULTA=título: mensaje`) que el step
  suma: `filas` = total, `consultas` = cuántas. Si una falla, las demás se ejecutan igual; el resultado es ERROR y `detalle` lista
  los errores. No soporta bloques PL/SQL (`BEGIN ... END;`) ni `;` dentro de comentarios `/* */`.
- **Correo (`enviar_correo_consulta`):** asunto `<prefijo> <sufijo> - <N fila(s) | ERROR> - <fecha>`; cuerpo: saludo → resumen (BD,
  fecha consultada, filas —total si son varias— o el error) → título y tabla de cada consulta, con el estilo de la de endpoints → `Saludos.`
- Horario: cada hora de 09:00 a 23:00 hora de Colombia (`hora` + `horaFin`) y a demanda con *Build Now*.
- Pendiente del usuario: host, servicio, puerto, credencial `oracle-bd`, la consulta real, versión de Java del nodo, destinatarios.

## 4G. Pipeline – `bd2` (Oracle)

- Config `bd2/pipeline_config.groovy` (bloques `consulta_oracle` y `notificacion_correo`); **usa el template de `bd`** (`bd/bd.groovy`):
  solo cambia la config. Si algún día necesita otro flujo, crear `bd2/bd2.groovy` y apuntar `pipeline_template` a él.
- La consulta usa `{{fechaActual}}` (día de ejecución) y `{{fechaManana}}` (día siguiente), ej. `campo >= TO_DATE('{{fechaActual}}', ...)
  AND campo < TO_DATE('{{fechaManana}}', ...)`. `mostrarConsulta = false` (el SQL no sale en el log), `mostrarRespuesta = true`.
- Credencial `oracle-bd2`; horario de ejemplo igual al de `bd` (cada hora 9:00–23:00 Colombia).
- Pendiente del usuario: host, servicio, credencial, la consulta real, horario y destinatarios.

## 4H. Pipeline – `bd3` (Oracle)

- Config `bd3/pipeline_config.groovy`; **usa el template de `bd`** (`bd/bd.groovy`), solo cambia la config.
- Fechas con formato Oracle `DD-MON-YYYY`, mes en inglés y mayúscula: `formatoFechaActual = '%d-%^b-%Y'` → `{{fechaActual}}` =
  `09-DEC-2026`, `{{ultimoDiaAnio}}` = `31-DEC-2026`. El step calcula las fechas con `LC_ALL=C date ...`, así el mes sale en inglés
  aunque el nodo esté en español (con `es_ES` saldría `ENE.`). En el SQL: `TO_DATE('{{fechaActual}}', 'DD-MON-YYYY',
  'NLS_DATE_LANGUAGE=ENGLISH')`, para no depender del idioma de la sesión de Oracle.
- Credencial `oracle-bd3`; horario de ejemplo igual al de `bd` (cada hora 9:00–23:00 Colombia).
- Pendiente del usuario: host, servicio, credencial, la consulta real, horario y destinatarios.

## 4I. Pipeline – `bd4` (Oracle)

- Config `bd4/pipeline_config.groovy`, copia de la de `bd2` (template `bd/bd.groovy`, `{{fechaActual}}` + `{{fechaManana}}`, ejemplo con 2 consultas,
  `mostrarConsulta = false`). Diferencia: sin `horaFin`; `hora` es una lista de horas fijas (`'08:00,13:00,18:00'`, valores de
  ejemplo, una línea de cron por hora en `America/Bogota`), como `unica`.
- Credencial `oracle-bd4`.
- Pendiente del usuario: las horas reales, host, servicio, credencial, la consulta real y destinatarios.

## 4J. Pipeline script – `crear-carpeta-ssh` (sin JTE)

- Archivo `pipeline-scripts/crear-carpeta-ssh/crear_carpeta_ssh.groovy`: pipeline **declarativo** completo que se pega en el job
  (*Pipeline → Definition: Pipeline script*). No usa config, librerías ni template de JTE: los valores son **parámetros** del job.
- Parámetros: `SERVIDORES` (texto: uno por línea, o separados por coma / `;` / espacio), `RUTA` (absoluta; `mkdir -p`), `USUARIO`,
  `CREDENCIAL_SSH` (opcional: "SSH Username with private key" con `withCredentials`/`sshUserPrivateKey`; vacío = llaves del nodo),
  `USAR_SUDO` (`sudo -n`), `PERMISOS` (opcional, octal → `chmod`). La primera ejecución solo registra los parámetros.
- Valida servidores, ruta, usuario y permisos con regex (sin espacios ni comillas) antes de armar el comando: evita inyección en el `ssh`.
- Una conexión por servidor: `ssh [-i "$SSH_KEY"] -o BatchMode=yes -o ConnectTimeout=15 -o StrictHostKeyChecking=no user@host
  "if test -d ruta; then echo YA_EXISTE; else mkdir -p ruta [&& chmod] && echo CREADA; fi"`. Estados: `CREADA`, `YA_EXISTE` (no la
  toca), `ERROR` (rc 255 = falló el SSH; otro = falló test/mkdir/chmod). Un error no detiene los demás; al final resumen ✅/❌ y
  `unstable()` si hubo errores. Sin correo. `buildDiscarder` 15 días / 20 ejecuciones en `options`.
- Pendiente del usuario: label del nodo (`linux-pro` de ejemplo) y, si no hay llaves en el nodo, la credencial SSH.

## 5. Puntos a confirmar / pendientes

1. **Autenticación:** OAuth 2.0 resuelto (`autenticaciones` + `obtener_tokens_oauth`). Confirmar que el *Grant Type* real sea
   `client_credentials`; si es otro (password, authorization code) hay que ampliar el step. Nunca secretos en la config (repo **público**).
2. **¿Colecciones de Postman?** Si las pruebas ya existen como colección de Postman, se puede ejecutar con **Newman** en el nodo en vez de
   mantener la lista en la config (requiere Node.js + `newman` en el agente). Decidir.
3. **Validaciones extra:** hoy solo se compara el código HTTP. Posibles: tiempo máximo de respuesta, contenido del cuerpo, certificado.
4. **Certificados:** resuelto con `certificadoCA` / `ignorarCertificado`. Pendiente: obtener la CA corporativa e instalarla en el nodo
   (o dejar su ruta en `certificadoCA`) para no depender de `-k`.
5. **Muchos endpoints:** si la lista es grande, agrupar por sistema en el correo o validar en paralelo (`parallel`).
6. `pipeline_template` y `jenkins_agent_label` de la config están con valores de ejemplo: ajustar a la instalación real.

## 6. Cómo probar

- Ajustar `endpoints` (o probar con `https://httpbin.org/status/200` y `https://httpbin.org/status/500` si el nodo tiene salida a internet).
- Commit y push, y lanzar el job una vez a mano (*Build*): registra el cron.
- Probar a mano desde el nodo: `curl -s -o /dev/null -w '%{http_code}\n' '<url>'`.
- `field '...' is not used` → falta declarar el campo en `library_config.groovy`. `No such DSL method` → falta la librería en la config.
- Si Jenkins pide aprobaciones de script (*In-process Script Approval*), aprobarlas y relanzar.

## 7. Cómo trabajar en este repo (instrucciones para Claude Code)

- Mantén la separación: **config = valores, librería = lógica, template = orquestación**.
- Antes de agregar un campo, añádelo a la config **y** a `library_config.groovy`.
- No pongas valores literales (URLs, tokens, horas, formatos) dentro de los steps. **Nunca** secretos en el repo: es público.
- Conserva el formato de log con ✅ / ❌ y el resumen final.
- Si cambias el contrato de datos (claves del mapa que devuelve `validar_endpoints`), actualiza también el step de correo y este documento.
- No hay Jenkins en el entorno de desarrollo: revisa la sintaxis con cuidado y explica cómo probar cada cambio.
- **Flujo de trabajo pedido por el usuario:** hacer los cambios **solo en local** y **decir qué archivos se crearon, modificaron o
  borraron**, con lo que cambió en cada uno, para que pueda revisarlos y replicarlos. **No hacer commit ni push hasta que el usuario
  lo apruebe y lo pida** ("súbelo a GitHub"). Entonces: commit y push a `main`
  (https://github.com/bquintero56/jte-automatizaciones-postman, autor `bquintero <bquintero56@gmail.com>`).
