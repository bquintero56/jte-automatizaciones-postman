def resultados = []

// Health: GET a cada URL de la config (sin autenticación), por el proxy de la config. Cron diario a la hora de la config
programar_ejecuciones()

timeout(time: execution.time, unit: execution.units) {

    node(jenkins_agent_label) {
        withFolderProperties {
            try {
                // Las consultas salen por el proxy de la config (si hay); el correo no lo necesita
                con_proxy { proxy ->
                    stage('HTTP: health') {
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
