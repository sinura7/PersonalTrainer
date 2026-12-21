package com.sinura.personaltrainer.data.draft

import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.sinura.personaltrainer.domain.EquipmentType
import com.sinura.personaltrainer.domain.LoadType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomLiftCheckpointTest {

    @Test
    fun decodeV1CheckpointWithoutEquipmentKey() {
        val id = "ex-custom-550e8400-e29b-41d4-a716-446655440000"
        val json = JsonObject().apply {
            addProperty("createId", id)
            add("editId", JsonNull.INSTANCE)
            addProperty("name", "Custom lift")
            addProperty("muscle", "Chest")
            addProperty("notes", "")
            addProperty("loadType", LoadType.EXTERNAL.name)
            add("before", JsonNull.INSTANCE)
        }
        val draft = CustomLiftCodec.decodeDraft(json)
        assertEquals(id, draft.createId)
        assertNull(draft.equipment)
    }

    @Test
    fun decodeCheckpointWithExplicitEquipment() {
        val id = "ex-custom-6ba7b810-9dad-11d1-80b4-00c04fd430c8"
        val json = JsonObject().apply {
            addProperty("createId", id)
            add("editId", JsonNull.INSTANCE)
            addProperty("name", "Lat pull")
            addProperty("muscle", "Back")
            addProperty("notes", "")
            addProperty("loadType", LoadType.EXTERNAL.name)
            add("equipment", JsonPrimitive(EquipmentType.CABLE.name))
            add("before", JsonNull.INSTANCE)
        }
        val draft = CustomLiftCodec.decodeDraft(json)
        assertEquals(EquipmentType.CABLE, draft.equipment)
    }
}