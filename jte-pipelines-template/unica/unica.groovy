def resultados = []

// Única: un GET (sin autenticación), por el proxy de la config. Se ejecuta a cada una de las horas de la config
programar_ejecuciones()

timeout(time: execution.time, unit: execution.units) {

    node(jenkins_agent_label) {
        withFolderProperties {
            try {
                // La consulta sale por el proxy de la config (si hay); el correo no lo necesita
                con_proxy { proxy ->
                    stage('HTTP: consulta única') {
                        resultados = validar_endpoints([:], proxy)
                    }
                }

                stage('Notificación: enviar correo') {
                    enviar_correo_endpoints(resultados)
                }
            }
            catch (org.jenkinsci.plugins.workflow.steps.FlowInterruptedException e) {
                throw e     // conserva el estado ABORTED
            }
            catch (Exception e) {
                error("${e.message ?: e.toString()}")
            }
            finally {
                clean_job_workspace()
            }
        }
    }
}
