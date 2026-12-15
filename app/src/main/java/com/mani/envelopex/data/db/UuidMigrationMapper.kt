package com.mani.envelopex.data.db

import java.util.UUID

/** Legacy numeric primary keys grouped by table, used by the v2 -> v3 UUID migration. */
data class LegacyIdSets(
    val envelopes: List<Long>,
    val cycles: List<Long>,
    val allocations: List<Long>,
    val expenses: List<Long>,
    val transfers: List<Long>,
)

/**
 * Pure mapping from legacy auto-increment Long ids to UUID strings. The Room migration
 * uses these maps for every primary key and foreign key so relationships survive.
 */
data class IdMapping(
    val envelopes: Map<Long, String>,
    val cycles: Map<Long, String>,
    val allocations: Map<Long, String>,
    val expenses: Map<Long, String>,
    val transfers: Map<Long, String>,
)

object UuidMigrationMapper {

    fun map(
        ids: LegacyIdSets,
        newUuid: () -> String = { UUID.randomUUID().toString() },
    ): IdMapping {
        fun mapTable(legacyIds: List<Long>): Map<Long, String> {
            val result = linkedMapOf<Long, String>()
            legacyIds.forEach { oldId ->
                if (!result.containsKey(oldId)) {
                    result[oldId] = newUuid()
                }
            }
            return result
        }
        return IdMapping(
            envelopes = mapTable(ids.envelopes),
            cycles = mapTable(ids.cycles),
            allocations = mapTable(ids.allocations),
            expenses = mapTable(ids.expenses),
            transfers = mapTable(ids.transfers),
        )
    }
}
