package com.stepwise.app

import android.content.Context
import com.stepwise.core.model.UserId
import com.stepwise.feature.tasksinbox.ListOrganization
import com.stepwise.feature.tasksinbox.ListOrganizationStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONException
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class LocalListOrganizationStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : ListOrganizationStore {
        private val prefs = context.getSharedPreferences("stepwise_list_organization", Context.MODE_PRIVATE)
        private val changes = MutableStateFlow(0)

        override fun observe(owner: UserId) = changes.map { read(owner) }

        @Synchronized
        override fun update(
            owner: UserId,
            change: (ListOrganization) -> ListOrganization,
        ) {
            val updated = change(read(owner))
            val json =
                JSONObject()
                    .put("groups", JSONObject(updated.groups))
                    .put("membership", JSONObject(updated.membership))
                    .put("pinned", JSONObject(updated.pinned.associateWith { true }))
            prefs.edit().putString(owner.value, json.toString()).apply()
            changes.value += 1
        }

        @Synchronized
        fun clearAll() {
            prefs.edit().clear().apply()
            changes.value += 1
        }

        private fun read(owner: UserId): ListOrganization {
            val raw = prefs.getString(owner.value, null) ?: return ListOrganization()
            return try {
                val json = JSONObject(raw)
                ListOrganization(json.entries("groups"), json.entries("membership"), json.entries("pinned").keys)
            } catch (_: JSONException) {
                ListOrganization()
            }
        }

        private fun JSONObject.entries(key: String): Map<String, String> {
            val entries = optJSONObject(key) ?: return emptyMap()
            return entries.keys().asSequence().associateWith(entries::getString)
        }
    }
