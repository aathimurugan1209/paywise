package com.mani.envelopex.data.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class UuidMigrationMapperTest {

    @Test
    fun mapsEveryLegacyIdToAUniqueUuidAndPreservesForeignKeys() {
        var counter = 0
        val mapping = UuidMigrationMapper.map(
            ids = LegacyIdSets(
                envelopes = listOf(1L, 10L, 25L),
                cycles = listOf(2L, 3L),
                allocations = listOf(4L, 5L, 6L),
                expenses = listOf(7L, 8L),
                transfers = listOf(9L),
            ),
            newUuid = { "uuid-${counter++}" },
        )

        // Every legacy primary key has a mapping.
        assertEquals(setOf(1L, 10L, 25L), mapping.envelopes.keys)
        assertEquals(setOf(2L, 3L), mapping.cycles.keys)
        assertEquals(setOf(4L, 5L, 6L), mapping.allocations.keys)
        assertEquals(setOf(7L, 8L), mapping.expenses.keys)
        assertEquals(setOf(9L), mapping.transfers.keys)

        // All generated UUIDs are unique across every table.
        val all = mapping.envelopes.values + mapping.cycles.values +
            mapping.allocations.values + mapping.expenses.values + mapping.transfers.values
        assertEquals(11, all.size)
        assertEquals(11, all.toSet().size)

        // A child row's foreign keys resolve through the parent table maps, exactly as the
        // migration does for allocations/expenses/transfers.
        val legacyEnvelopeId = 10L
        val legacyCycleId = 3L
        assertEquals("uuid-1", mapping.envelopes[legacyEnvelopeId])
        assertEquals("uuid-4", mapping.cycles[legacyCycleId])
        assertNotEquals(mapping.envelopes[legacyEnvelopeId], mapping.cycles[legacyCycleId])
    }

    @Test
    fun duplicateLegacyIdsInInputShareOneUuid() {
        var counter = 0
        val mapping = UuidMigrationMapper.map(
            ids = LegacyIdSets(
                envelopes = listOf(1L, 1L, 2L),
                cycles = listOf(1L),
                allocations = listOf(1L, 1L),
                expenses = listOf(1L),
                transfers = listOf(1L),
            ),
            newUuid = { "id-${counter++}" },
        )

        assertEquals(2, mapping.envelopes.size)
        assertEquals(1, mapping.allocations.size)
        assertEquals("id-0", mapping.envelopes[1L])
        assertEquals("id-1", mapping.envelopes[2L])
    }

    @Test
    fun emptyTablesProduceEmptyMappings() {
        val mapping = UuidMigrationMapper.map(LegacyIdSets(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
        assertTrue(mapping.envelopes.isEmpty())
        assertTrue(mapping.cycles.isEmpty())
        assertTrue(mapping.allocations.isEmpty())
        assertTrue(mapping.expenses.isEmpty())
        assertTrue(mapping.transfers.isEmpty())
    }

    @Test
    fun defaultGeneratorProducesValidUuidStrings() {
        val mapping = UuidMigrationMapper.map(
            LegacyIdSets(
                envelopes = listOf(1L, 2L),
                cycles = listOf(3L),
                allocations = listOf(4L),
                expenses = listOf(5L),
                transfers = listOf(6L),
            )
        )
        val all = mapping.envelopes.values + mapping.cycles.values +
            mapping.allocations.values + mapping.expenses.values + mapping.transfers.values
        all.forEach { value ->
            // Throws IllegalArgumentException if not a valid canonical UUID.
            assertEquals(value, UUID.fromString(value).toString())
        }
        assertEquals(6, all.toSet().size)
    }
}
