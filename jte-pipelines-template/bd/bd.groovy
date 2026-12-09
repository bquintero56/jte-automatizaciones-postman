def resultado = [:]

// BD (lo usan bd y bd2): ejecuta la consulta de la config en Oracle (Java + JDBC en el nodo) y envía su salida por correo. Cron a la hora de la config
programar_ejecuciones()

timeout(time: execution.time, unit: execution.units) {

    node(jenkins_agent_label) {
        withFolderProperties {
            try {
                stage('BD: ejecutar consulta') {
                    resultado = ejecutar_consulta_oracle()
                }

                stage('Notificación: enviar correo') {
                    enviar_correo_consulta(resultado)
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
