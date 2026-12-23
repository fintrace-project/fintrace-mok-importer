package com.github.melancholic.fintrace.importer.service

import com.github.melancholic.fintrace.importer.config.ImporterConstants.IMPORTER_NAME
import com.github.melancholic.fintrace.importer.contract.*
import com.github.melancholic.fintrace.importer.domain.*
import org.springframework.boot.info.BuildProperties
import org.springframework.stereotype.Component
import java.time.ZoneId

interface ImportRequestFactory {
    fun buildImportRequest(chronicleSnapshot: ChronicleSnapshot, zone: ZoneId): ImportEnvelopRequest
}

@Component
class ImportRequestFactoryImpl(
    private val build: BuildProperties
) : ImportRequestFactory {

    override fun buildImportRequest(chronicleSnapshot: ChronicleSnapshot, zone: ZoneId): ImportEnvelopRequest {
        chronicleSnapshot.checkOrderSurvives(zone)
        return ImportEnvelopRequest(
            importerName = IMPORTER_NAME,
            importerVersion = build.version!!,
            payload = buildPayload(chronicleSnapshot, zone)
        )
    }

    private fun buildPayload(chronicleSnapshot: ChronicleSnapshot, zone: ZoneId): ImportPayloadRequest = ImportPayloadRequest(
        accounts = accounts(chronicleSnapshot.accounts, zone),
        categories = categories(chronicleSnapshot.categories),
        operations = operations(chronicleSnapshot.operations, zone),
        transfers = transfers(chronicleSnapshot.transfers, zone),
        balanceAnchors = balanceAnchors(chronicleSnapshot.anchors, zone),
        diagnostics = diagnostics(chronicleSnapshot.diagnostics, chronicleSnapshot.renumbering),
    )

    private fun accounts(accounts: List<SnapshotAccount>, zone: ZoneId) = accounts
        .map {
            ImportAccountRequest(
                id = it.id,
                externalRef = "MOK-ACCOUNT#${it.uid}",
                name = it.name,
                currency = it.currency,
                initialBalance = it.initialBalance,
                initialBalanceAt = it.initialBalanceAt.toOffset(zone),
                archived = it.archived
            )
        }

    private fun categories(categories: List<SnapshotCategory>) = categories
        .map {
            ImportCategoryRequest(
                id = it.id,
                externalRef = "${if (it.isGroup) "MOK-GROUP" else "MOK-CATEGORY"}#${it.uid}",
                name = it.name,
                kind = when (it.kind) {
                    CategoryType.INCOME -> CategoryKind.INCOME
                    CategoryType.EXPENSE -> CategoryKind.EXPENSE
                },
                parentId = it.parentId,
            )
        }

    private fun operations(operations: List<SnapshotOperation>, zone: ZoneId) = operations
        .map {
            ImportOperationRequest(
                id = it.id,
                externalRef = "MOK-OPERATION#${it.uid}",
                occurredAt = it.occurredAt.toOffset(zone),
                amount = it.amount,
                kind = when (it.kind) {
                    CategoryType.INCOME -> OperationKind.INCOME
                    CategoryType.EXPENSE -> OperationKind.EXPENSE
                },
                accountId = it.accountId,
                categoryId = it.categoryId,
                comment = it.comment,
            )
        }

    private fun transfers(transfers: List<SnapshotTransfer>, zone: ZoneId) = transfers
        .map {
            ImportTransferRequest(
                id = it.id,
                externalRef = "MOK-TRANSFER#${it.uid}",
                occurredAt = it.occurredAt.toOffset(zone),
                source = ImportTransferLegRequest(
                    accountId = it.source.accountId,
                    amount = it.source.amount,
                ),
                target = ImportTransferLegRequest(
                    accountId = it.target.accountId,
                    amount = it.target.amount,
                ),
                comment = it.comment,
            )
        }

    private fun balanceAnchors(anchors: List<SnapshotAnchor>, zone: ZoneId) = anchors
        .map {
            ImportBalanceAnchorRequest(
                id = it.id,
                accountId = it.accountId,
                occurredAt = it.occurredAt.toOffset(zone),
                value = it.value,
            )
        }

    private fun diagnostics(diagnostics: List<Diagnostic>, renumbering: RenumberingWarning?): List<ImportDiagnosticRequest> {
        val result = diagnostics
            .map {
                ImportDiagnosticRequest(
                    severity = when (it.severity) {
                        Diagnostic.Severity.WARNING -> ImportDiagnosticSeverity.WARNING
                        Diagnostic.Severity.ERROR -> ImportDiagnosticSeverity.ERROR
                    },
                    code = when (it.code) {
                        Diagnostic.Code.UNSUPPORTED_RECORD -> ImportDiagnosticCode.UNSUPPORTED_RECORD
                        Diagnostic.Code.UNKNOWN_CURRENCY -> ImportDiagnosticCode.UNKNOWN_CURRENCY
                        Diagnostic.Code.UNRESOLVED_REFERENCE -> ImportDiagnosticCode.UNRESOLVED_REFERENCE
                        Diagnostic.Code.SOURCE_ANOMALY -> ImportDiagnosticCode.SOURCE_ANOMALY
                    },
                    count = it.count,
                    detail = it.detail
                )
            }
            .toMutableList()

        renumbering?.let {
            result.add(
                ImportDiagnosticRequest(
                    severity = ImportDiagnosticSeverity.WARNING,
                    code = ImportDiagnosticCode.SOURCE_ANOMALY,
                    count = 1,
                    detail = "Inconsistency was detected between the sequence's last value (${renumbering.sequence}) " +
                        "and the maximum ID (${renumbering.maxUid})"
                )
            )
        }
        return result
    }
}
