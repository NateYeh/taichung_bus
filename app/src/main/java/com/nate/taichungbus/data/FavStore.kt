package com.nate.taichungbus.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 收藏項目：某條路線在某個站牌、某個方向的到站時間。
 *
 * 只記「路線＋方向＋站牌」，到站分鐘數每次即時查（不寫死），
 * 所以收藏頁看到的就是現在的倒數。
 */
data class BusFavorite(
    val routeId: String,
    val routeName: String,
    val goBack: Int,
    val toward: String,
    val stationId: String,
    val stationName: String,
    val stationMeta: String = "",
) {
    /** 唯一鍵：路線＋方向＋站牌。 */
    val key: String get() = "$routeId:$goBack:$stationId"
}

/** 自訂收藏列表。 */
data class FavoriteList(
    val id: String,
    val name: String,
    val items: List<BusFavorite> = emptyList(),
)

/**
 * 收藏清單（自訂列表），存在 SharedPreferences。
 *
 * 結構：`{ active: <listId>, lists: [{ id, name, items: [...] }] }`；
 * 至少保留一個列表，新增項目一律進「目前列表」。
 */
object FavStore {

    private const val TAG = "FavStore"
    private const val PREFS = "taichung_bus"
    private const val KEY_LISTS = "lists_v2"
    private const val DEFAULT_LIST_NAME = "我的最愛"

    private var prefs: SharedPreferences? = null
    private var loaded = false

    /** 全部列表。 */
    val lists = mutableStateListOf<FavoriteList>()

    /** 目前列表 ID。 */
    var activeId by mutableStateOf("")
        private set

    /** 目前列表（找不到時退回第一個）。 */
    val active: FavoriteList?
        get() = lists.firstOrNull { it.id == activeId } ?: lists.firstOrNull()

    /** 載入收藏；重複呼叫不會重複載入。 */
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = store
        val raw = store.getString(KEY_LISTS, null)
        if (raw != null) {
            try {
                val root = JSONObject(raw)
                val array = root.optJSONArray("lists") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (id.isEmpty()) continue
                    val items = mutableListOf<BusFavorite>()
                    val itemArray = obj.optJSONArray("items") ?: JSONArray()
                    for (j in 0 until itemArray.length()) {
                        val item = itemArray.optJSONObject(j) ?: continue
                        val routeId = item.optString("routeId")
                        val stationId = item.optString("stationId")
                        if (routeId.isEmpty() || stationId.isEmpty()) continue
                        items.add(
                            BusFavorite(
                                routeId = routeId,
                                routeName = item.optString("routeName").ifEmpty { routeId },
                                goBack = item.optInt("goBack", 1),
                                toward = item.optString("toward"),
                                stationId = stationId,
                                stationName = item.optString("stationName").ifEmpty { stationId },
                                stationMeta = item.optString("stationMeta"),
                            )
                        )
                    }
                    lists.add(
                        FavoriteList(
                            id = id,
                            name = obj.optString("name").ifEmpty { DEFAULT_LIST_NAME },
                            items = items,
                        )
                    )
                }
                activeId = root.optString("active")
            } catch (e: Exception) {
                Log.e(TAG, "讀取收藏失敗，改為空白清單", e)
            }
        }
        if (lists.isEmpty()) {
            val list = FavoriteList(id = newId(), name = DEFAULT_LIST_NAME)
            lists.add(list)
            activeId = list.id
        }
        if (lists.none { it.id == activeId }) activeId = lists.first().id
    }

    /** 目前列表是否已收藏該項目。 */
    fun containsInActive(key: String): Boolean = active?.items?.any { it.key == key } == true

    /** 該項目是否存在於任何列表。 */
    fun existsAnywhere(key: String): Boolean = lists.any { list -> list.items.any { it.key == key } }

    /**
     * 在目前列表加入／移除該項目。
     *
     * @return 切換後是否已收藏。
     */
    fun toggleInActive(item: BusFavorite): Boolean {
        val list = active ?: return false
        val exists = list.items.any { it.key == item.key }
        val updated = if (exists) list.items.filterNot { it.key == item.key } else list.items + item
        update(list.copy(items = updated))
        persist()
        return !exists
    }

    /** 切換目前列表。 */
    fun setActive(id: String) {
        if (lists.none { it.id == id }) return
        activeId = id
        persist()
    }

    /** 新增列表並切換過去。 */
    fun createList(name: String): FavoriteList {
        val list = FavoriteList(id = newId(), name = name.trim().ifEmpty { "新列表" })
        lists.add(list)
        activeId = list.id
        persist()
        return list
    }

    /** 重新命名列表。 */
    fun renameList(id: String, name: String) {
        val index = lists.indexOfFirst { it.id == id }
        if (index < 0) return
        lists[index] = lists[index].copy(name = name.trim().ifEmpty { lists[index].name })
        persist()
    }

    /** 刪除列表（至少要留一個）。 */
    fun deleteList(id: String) {
        if (lists.size <= 1) return
        val index = lists.indexOfFirst { it.id == id }
        if (index < 0) return
        lists.removeAt(index)
        if (activeId == id) activeId = lists.first().id
        persist()
    }

    /** 把項目移到另一個列表（接在最後）。 */
    fun moveItem(item: BusFavorite, targetListId: String) {
        removeItem(item)
        val index = lists.indexOfFirst { it.id == targetListId }
        if (index < 0) return
        val target = lists[index]
        lists[index] = target.copy(items = target.items + item)
        persist()
    }

    /** 移除項目（不限列表）。 */
    fun removeItem(item: BusFavorite) {
        for (index in lists.indices) {
            val list = lists[index]
            if (list.items.none { it.key == item.key }) continue
            lists[index] = list.copy(items = list.items.filterNot { it.key == item.key })
        }
        persist()
    }

    /** 在目前列表內上移／下移（delta 為 -1／+1）。 */
    fun moveWithin(item: BusFavorite, delta: Int) {
        val list = active ?: return
        val from = list.items.indexOfFirst { it.key == item.key }
        if (from < 0) return
        val to = from + delta
        if (to !in list.items.indices) return
        val items = list.items.toMutableList()
        val moved = items.removeAt(from)
        items.add(to, moved)
        update(list.copy(items = items))
        persist()
    }

    private fun update(list: FavoriteList) {
        val index = lists.indexOfFirst { it.id == list.id }
        if (index >= 0) lists[index] = list
    }

    private fun persist() {
        val store = prefs ?: return
        val root = JSONObject()
        root.put("active", activeId)
        val array = JSONArray()
        for (list in lists) {
            val items = JSONArray()
            for (item in list.items) {
                items.put(
                    JSONObject()
                        .put("routeId", item.routeId)
                        .put("routeName", item.routeName)
                        .put("goBack", item.goBack)
                        .put("toward", item.toward)
                        .put("stationId", item.stationId)
                        .put("stationName", item.stationName)
                        .put("stationMeta", item.stationMeta)
                )
            }
            array.put(JSONObject().put("id", list.id).put("name", list.name).put("items", items))
        }
        root.put("lists", array)
        store.edit().putString(KEY_LISTS, root.toString()).apply()
    }

    private fun newId(): String = UUID.randomUUID().toString().take(8)
}
