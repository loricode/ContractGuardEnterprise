# Qué prueba cubre cada requisito

Los 83 escenarios de las especificaciones tienen al menos una prueba automática. Todas se ejecutan con `node scripts/test.mjs`, salvo las de `stack.spec.ts`, que recorren el sistema completo con `node scripts/smoke-github.mjs`.

## Registro de APIs

Requisitos: [api-registry](../openspec/specs/api-registry/spec.md)

| Escenario | Prueba |
|---|---|
| Proyecto con varios repositorios | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `registersAServiceAsActiveByDefaultAndRejectsDuplicates` |
| Proyectos relacionados | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `requiresRelatedProjectsToDeclareADependency`<br>[RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `relationsAreSymmetricAndDoNotExtendToThirdProjects` |
| Relación en uso | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `requiresRelatedProjectsToDeclareADependency` |
| Registro correcto | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `registersAServiceAsActiveByDefaultAndRejectsDuplicates` |
| Estado no indicado | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `registersAServiceAsActiveByDefaultAndRejectsDuplicates` |
| Nombre o repositorio duplicado | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `registersAServiceAsActiveByDefaultAndRejectsDuplicates` |
| Contrato modificado | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `createsRevisionsOnlyWhenTheContentChanges` |
| Contrato idéntico | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `createsRevisionsOnlyWhenTheContentChanges` |
| Documento inválido | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `rejectsInvalidContractsWithoutCreatingARevision`<br>[OpenApiContractReaderTest](../engine/infrastructure/src/test/java/com/contractguard/infrastructure/openapi/OpenApiContractReaderTest.java): `rejectsDocumentsThatAreNotSupportedContracts` |
| Referencia externa | [OpenApiContractReaderTest](../engine/infrastructure/src/test/java/com/contractguard/infrastructure/openapi/OpenApiContractReaderTest.java): `rejectsExternalReferencesWithoutRequestingThem` |
| Dependencia con campos | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `requiresRelatedProjectsToDeclareADependency`<br>[InsightApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/InsightApiTest.java): `listsAllDependencies` |
| Proyecto no relacionado | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `requiresRelatedProjectsToDeclareADependency` |
| Operación inexistente | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `rejectsUnknownOperationsAndFieldsKeepingThePreviousDeclaration` |
| Campo inexistente | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `rejectsUnknownOperationsAndFieldsKeepingThePreviousDeclaration` |
| Clave ausente o incorrecta | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `rejectsChangesWithoutAValidKeyAndAllowsReads` |

## Comparación de contratos

Requisitos: [contract-analysis](../openspec/specs/contract-analysis/spec.md)

| Escenario | Prueba |
|---|---|
| Contratos equivalentes | [OpenApiContractReaderTest](../engine/infrastructure/src/test/java/com/contractguard/infrastructure/openapi/OpenApiContractReaderTest.java): `ignoresFormatKeyOrderDescriptionsAndPathParameterNames` |
| Campo eliminado y tipo modificado | [OpenApiContractReaderTest](../engine/infrastructure/src/test/java/com/contractguard/infrastructure/openapi/OpenApiContractReaderTest.java): `detectsTheRenamedIdentifierAndTheRemovedEmail` |
| Parámetro obligatorio nuevo | [ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `classifiesParameterChanges` |
| Operación eliminada | [ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `reportsRemovedOperationOnceAndAddedOperationAsCompatible` |
| Ampliación de tipo | [ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `classifiesValueChangesByDirection` |
| Valor de enumeración añadido | [ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `classifiesValueChangesByDirection` |
| Composición modificada | [ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `classifiesValueChangesByDirection` |
| Restricción modificada | [ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `showsThePreviousAndTheNewConstraint`<br>[ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `classifiesValueChangesByDirection` |
| Identificador renombrado | [ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `suggestsRenamesWithoutChangingSeverity` |
| Categoría con subcategorías | [ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `reportsRecursiveSchemaChangesOnceAndRecordsTheEquivalentLocation` |
| Esquemas excesivamente enlazados | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `explainsThatAContractIsTooComplexWithoutDeciding`<br>[ContractComparatorTest](../engine/domain/src/test/java/com/contractguard/domain/analysis/ContractComparatorTest.java): `stopsWithAClearErrorWhenSchemasAreTooEntangled` |
| Comparación puntual | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `comparesTwoContractsWithoutAKeyAndWithoutSavingAnything` |

## Impacto

Requisitos: [impact-analysis](../openspec/specs/impact-analysis/spec.md)

| Escenario | Prueba |
|---|---|
| Campo utilizado | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `confirmsConsumersThatDeclaredTheChangedField` |
| Campo no utilizado | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `confirmsConsumersThatDeclaredTheChangedField` |
| Consumidor sin detalle de campos | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `confirmsConsumersThatDeclaredTheChangedField` |
| Parámetro modificado | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `parameterChangesArePotentialBecauseTheirUseIsNotDeclared` |
| Petición con campo obligatorio nuevo | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `newRequiredInputAffectsEveryConsumerOfTheOperation` |
| Consumidor de un proyecto relacionado | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `blocksAChangeThatBreaksARunningServiceOfARelatedProject` |
| Consumidor retirado | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `retiredServicesAreNeitherAffectedNorPropagate` |
| Cadena de dependencias | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `followsTheShortestPathAndSurvivesCycles` |
| Dependencia circular | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `followsTheShortestPathAndSurvivesCycles` |
| Suite registrada | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `recommendsTheRegisteredSuitePerConsumerAndOperation` |
| Contrato propuesto incompatible | [RegistryApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/RegistryApiTest.java): `blocksAChangeThatBreaksARunningServiceOfARelatedProject` |
| Cambio posterior en el registro | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `blocksThePullRequestThatBreaksARunningService` |

## Riesgo y decisión

Requisitos: [risk-assessment](../openspec/specs/risk-assessment/spec.md)

| Escenario | Prueba |
|---|---|
| Cambio incompatible con impacto | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `explainsTheScoreByFactor` |
| Sin cambios relevantes | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `passesCompatibleChangesWithZeroRisk` |
| Límite entre niveles | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `assignsLevelsAtTheirLimits` |
| Servicio en funcionamiento afectado | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `blocksWhenARunningServiceIsAffected` |
| Servicio en funcionamiento afectado indirectamente | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `blocksWhenARunningServiceIsReachedThroughOneInDevelopment` |
| Solo servicios en desarrollo | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `onlyWarnsWhenEveryAffectedServiceIsInDevelopment` |
| Cambio incompatible sin consumidores conocidos | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `warnsAboutUnknownConsumersWhenNobodyRegisteredIsAffected` |
| Cambios compatibles | [ChangeEvaluatorTest](../engine/domain/src/test/java/com/contractguard/domain/risk/ChangeEvaluatorTest.java): `passesCompatibleChangesWithZeroRisk` |

## GitHub

Requisitos: [github-integration](../openspec/specs/github-integration/spec.md)

| Escenario | Prueba |
|---|---|
| Conexión propia | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `blocksThePullRequestThatBreaksARunningService`<br>[PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `ignoresUnknownRepositoriesAndOtherConnections` |
| Conexión compartida | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `usesASharedConnectionForTheRepositoriesOfEveryRelatedProject` |
| Compartir sin relación | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `sharesAConnectionOnlyBetweenRelatedProjects` |
| Repositorio de otra conexión | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `ignoresUnknownRepositoriesAndOtherConnections` |
| Firma válida | [webhook.test.ts](../webhook-lambda/test/webhook.test.ts): encola la acción %s solo con referencias |
| Firma inválida | [webhook.test.ts](../webhook-lambda/test/webhook.test.ts): rechaza %s |
| Conexión desconocida | [handler.test.ts](../webhook-lambda/test/handler.test.ts): responde 401 si la conexión no existe<br>[webhook.test.ts](../webhook-lambda/test/webhook.test.ts): rechaza la dirección desconocida %s |
| Fallo al encolar | [handler.test.ts](../webhook-lambda/test/handler.test.ts): responde 5xx si la cola no está disponible |
| Contrato sin cambios | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `approvesUnchangedAndNewContractsAndBlocksDeletedOnes` |
| Primer contrato | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `approvesUnchangedAndNewContractsAndBlocksDeletedOnes` |
| Repositorio no registrado | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `ignoresUnknownRepositoriesAndOtherConnections` |
| Cambio bloqueado | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `blocksThePullRequestThatBreaksARunningService`<br>[stack.spec.ts](../dashboard/e2e/stack.spec.ts): un cambio que rompe un servicio en funcionamiento se bloquea y no puede fusionarse |
| Análisis no completado | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `anExhaustedEventEndsInErrorAndCanBeRecovered`<br>[PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `neverApprovesWhatItCannotAnalyze` |
| Nuevo commit | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `aNewCommitUpdatesTheCommentAndForeignCommentsAreRespected` |
| Resultado atrasado | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `aLateResultPublishesItsStatusButNotTheComment` |
| Evento duplicado | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `repeatedAndSimultaneousDeliveriesProduceOneAnalysisAndOneComment`<br>[stack.spec.ts](../dashboard/e2e/stack.spec.ts): un cambio que rompe un servicio en funcionamiento se bloquea y no puede fusionarse |
| GitHub no disponible temporalmente | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `publishesWhenGithubRecoversWithoutRepeatingTheAnalysis`<br>[PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `propagatesAnOutageSoThatTheEventIsRetried` |
| Pull Request fusionado | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `aMergeUpdatesTheCurrentContractInOrder`<br>[stack.spec.ts](../dashboard/e2e/stack.spec.ts): un cambio compatible se aprueba, se fusiona y actualiza el contrato vigente |
| Pull Request descartado | [PullRequestFlowTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/PullRequestFlowTest.java): `aMergeUpdatesTheCurrentContractInOrder` |

## Dashboard

Requisitos: [engineering-dashboard](../openspec/specs/engineering-dashboard/spec.md)

| Escenario | Prueba |
|---|---|
| Periodo con análisis | [InsightApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/InsightApiTest.java): `calculatesCompatibilityOfTheLastThirtyDays`<br>[pages.test.tsx](../dashboard/test/pages.test.tsx): muestra el porcentaje, las decisiones y los servicios con más riesgo |
| Periodo sin análisis | [InsightApiTest](../engine/bootstrap/src/test/java/com/contractguard/bootstrap/InsightApiTest.java): `doesNotInventAPercentageWithoutData`<br>[pages.test.tsx](../dashboard/test/pages.test.tsx): no inventa un porcentaje sin análisis |
| Incluir proyectos relacionados | [pages.test.tsx](../dashboard/test/pages.test.tsx): filtra catálogo, historial y métricas, y conserva la elección al navegar<br>[pages.test.tsx](../dashboard/test/pages.test.tsx): incluye los relacionados en el grafo y en el resumen |
| Servicio seleccionado | [pages.test.tsx](../dashboard/test/pages.test.tsx): destaca consumidores y proveedores del servicio elegido |
| Análisis bloqueado | [pages.test.tsx](../dashboard/test/pages.test.tsx): explica qué causó el bloqueo y filtra los cambios<br>[stack.spec.ts](../dashboard/e2e/stack.spec.ts): un cambio que rompe un servicio en funcionamiento se bloquea y no puede fusionarse |
| Contrato inválido | [pages.test.tsx](../dashboard/test/pages.test.tsx): muestra los errores de cada contrato y conserva el texto |
| Servicio no disponible | [pages.test.tsx](../dashboard/test/pages.test.tsx): explica el fallo y permite reintentar |

## CLI

Requisitos: [command-line](../openspec/specs/command-line/spec.md)

| Escenario | Prueba |
|---|---|
| Cambio incompatible entre archivos | [cli_test.go](../cli/internal/cli/cli_test.go): `TestDiffShowsBreakingChangesFirstAndFails` |
| Contrato por la entrada estándar | [cli_test.go](../cli/internal/cli/cli_test.go): `TestReadsOneContractFromStandardInput` |
| Cambio bloqueado | [cli_test.go](../cli/internal/cli/cli_test.go): `TestCheckExitCodeFollowsTheDecision` |
| Cambio con advertencia | [cli_test.go](../cli/internal/cli/cli_test.go): `TestCheckExitCodeFollowsTheDecision` |
| Servicio desconocido | [cli_test.go](../cli/internal/cli/cli_test.go): `TestCheckRejectsAnUnknownService` |
| API no disponible | [cli_test.go](../cli/internal/cli/cli_test.go): `TestExplainsThatTheAPIIsNotAvailable` |
| Contrato inválido | [cli_test.go](../cli/internal/cli/cli_test.go): `TestNeverSucceedsWhenItCannotCheck` |
| Respuesta inesperada | [cli_test.go](../cli/internal/cli/cli_test.go): `TestNeverSucceedsWhenItCannotCheck` |
| Salida JSON | [cli_test.go](../cli/internal/cli/cli_test.go): `TestJSONOutputIsTheCompleteAnswer` |
| Contrato con secuencias de terminal | [cli_test.go](../cli/internal/cli/cli_test.go): `TestControlCharactersNeverReachTheTerminal` |

## Fuera de los escenarios

- [schema_test.sql](../database/tests/schema_test.sql) comprueba las restricciones y los permisos de la base de datos.
- [ArchitectureTest](../engine/bootstrap/src/test/java/com/contractguard/architecture/ArchitectureTest.java) comprueba las dependencias entre módulos.
- [dashboard.spec.ts](../dashboard/e2e/dashboard.spec.ts) comprueba accesibilidad, móvil y teclado en Chromium.
- [smoke-github.mjs](../scripts/smoke-github.mjs) comprueba además la CLI contra el motor real, una firma falsa, una caída de GitHub, la cola de fallidos y que los secretos no aparezcan en los registros.

No hay pruebas contra GitHub ni AWS reales, en otros navegadores ni con un lector de pantalla.
