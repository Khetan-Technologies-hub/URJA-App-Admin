package com.khetantechnologies.urjaadmin.catalog

/** One record still marked as sample (`isSample: true`), with its collection. */
data class SampleRecord(val kind: CatalogKind, val record: CatalogRecord)

/**
 * The sample-content check (spec §6.1 step 8, ticket #14): every record of the catalogue and fest
 * content that is still `isSample: true`. Release is blocked until [records] is empty.
 *
 * [complete] is false when a collection didn't load (the catalogue or `listContent` failed, or
 * nothing has loaded yet), so an empty list then must never be shown as "all clear".
 */
data class SampleCheck(val records: List<SampleRecord>, val complete: Boolean) {
    val clear: Boolean get() = complete && records.isEmpty()

    /** The records grouped by collection, in the Content section's page order. */
    val byKind: Map<CatalogKind, List<CatalogRecord>>
        get() = records.groupBy({ it.kind }, { it.record })
}

/** The sample-content check of what this device has loaded. */
fun CatalogState.sampleCheck(): SampleCheck {
    val records = CatalogKind.entries.flatMap { kind ->
        of(kind).filter { it.isSample }.sortedBy { it.id }.map { SampleRecord(kind, it) }
    }
    val complete = loaded && loadError == null && contentLoadError == null
    return SampleCheck(records, complete)
}
