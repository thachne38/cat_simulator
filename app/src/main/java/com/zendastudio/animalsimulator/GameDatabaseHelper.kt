package com.zendastudio.animalsimulator

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

data class SavedPlayerState(
    val gold: Int,
    val currentRoom: RoomType,
    val catU: Float,
    val catV: Float,
    val facingLeft: Boolean,
    val dirtiness: Int,
    val health: Int,
    val hungerLevel: Int,
    val happiness: Int,
    val energy: Int,
    val zoomScale: Float,
    val furColor: CatFurColor,
    val equippedHat: CatOutfit?,
    val equippedGlasses: CatOutfit?,
    val equippedNeck: CatOutfit?,
    val equippedBack: CatOutfit?,
    val catRoom: RoomType = currentRoom,
    val playerU: Float = .5f,
    val playerV: Float = .65f,
    val carried: Boolean = false,
    val activeCatId: Long = 1L,
    val lastSeenMs: Long = 0L,
    val litterWaste: Int = 0,
    val playerStyle: PlayerStyle = PlayerStyle.CLASSIC_COZY
)

class GameDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "animal_simulator.db"
        private const val DATABASE_VERSION = 10

        private const val TABLE_PLAYER = "player_state"
        private const val TABLE_CATS = "household_cats"
        private const val TABLE_MOMENTS = "unlocked_moments"
        private const val TABLE_STRAY = "park_stray"
        private const val TABLE_BAG = "bag_inventory"
        private const val TABLE_PLACED = "placed_items"
        private const val TABLE_COSMETICS = "unlocked_cosmetics"
    }

    override fun onCreate(db: SQLiteDatabase) {
        createFarmTable(db)
        createHouseholdTables(db)
        db.execSQL(
            """
            CREATE TABLE $TABLE_PLAYER (
                id INTEGER PRIMARY KEY,
                gold INTEGER NOT NULL,
                current_room TEXT NOT NULL,
                cat_room TEXT,
                player_u REAL NOT NULL DEFAULT 0.5,
                player_v REAL NOT NULL DEFAULT 0.65,
                carried INTEGER NOT NULL DEFAULT 0,
                cat_u REAL NOT NULL,
                cat_v REAL NOT NULL,
                facing_left INTEGER NOT NULL,
                dirtiness INTEGER NOT NULL,
                health INTEGER NOT NULL,
                hunger_level INTEGER NOT NULL,
                happiness INTEGER NOT NULL,
                energy INTEGER NOT NULL,
                zoom_scale REAL NOT NULL,
                fur_color_id TEXT NOT NULL,
                hat_id TEXT,
                glasses_id TEXT,
                neck_id TEXT,
                back_id TEXT,
                active_cat_id INTEGER NOT NULL DEFAULT 1,
                last_seen_ms INTEGER NOT NULL DEFAULT 0,
                litter_waste INTEGER NOT NULL DEFAULT 0,
                player_style TEXT NOT NULL DEFAULT 'classic_cozy'
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_BAG (
                item_type_id TEXT PRIMARY KEY,
                quantity INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_PLACED (
                uid INTEGER PRIMARY KEY AUTOINCREMENT,
                room_id TEXT NOT NULL,
                item_type_id TEXT NOT NULL,
                pos_u REAL NOT NULL,
                pos_v REAL NOT NULL,
                flipped INTEGER NOT NULL DEFAULT 0,
                size_percent INTEGER NOT NULL DEFAULT 100
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_COSMETICS (
                cosmetic_id TEXT PRIMARY KEY
            )
            """.trimIndent()
        )
    }

    private fun createHouseholdTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CATS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                adopted_at_ms INTEGER NOT NULL,
                care_points INTEGER NOT NULL DEFAULT 0,
                personality_id TEXT NOT NULL,
                favorite_meal TEXT NOT NULL,
                fur_color_id TEXT NOT NULL,
                breed_id TEXT NOT NULL DEFAULT 'vietnamese_tabby',
                hat_id TEXT,
                glasses_id TEXT,
                neck_id TEXT,
                back_id TEXT,
                room_id TEXT NOT NULL,
                pos_u REAL NOT NULL,
                pos_v REAL NOT NULL,
                facing_left INTEGER NOT NULL,
                dirtiness INTEGER NOT NULL,
                health INTEGER NOT NULL,
                hunger INTEGER NOT NULL,
                happiness INTEGER NOT NULL,
                energy INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_MOMENTS (
                moment_id TEXT PRIMARY KEY
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_STRAY (
                id INTEGER PRIMARY KEY,
                seed_index INTEGER NOT NULL,
                suggested_name TEXT NOT NULL,
                fur_color_id TEXT NOT NULL,
                personality_id TEXT NOT NULL,
                favorite_meal TEXT NOT NULL,
                trust INTEGER NOT NULL,
                last_petted_ms INTEGER NOT NULL,
                breed_id TEXT NOT NULL DEFAULT 'siamese_royal',
                last_fed_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion >= 4) {
            createFarmTable(db)
            createHouseholdTables(db)
            if (oldVersion < 7) db.execSQL("ALTER TABLE $TABLE_PLACED ADD COLUMN size_percent INTEGER NOT NULL DEFAULT 100")
            if (oldVersion < 6) {
                db.execSQL("ALTER TABLE $TABLE_PLAYER ADD COLUMN cat_room TEXT")
                db.execSQL("ALTER TABLE $TABLE_PLAYER ADD COLUMN player_u REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE $TABLE_PLAYER ADD COLUMN player_v REAL NOT NULL DEFAULT 0.65")
                db.execSQL("ALTER TABLE $TABLE_PLAYER ADD COLUMN carried INTEGER NOT NULL DEFAULT 0")
            }
            if (oldVersion < 8) {
                db.execSQL("ALTER TABLE $TABLE_PLAYER ADD COLUMN active_cat_id INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE $TABLE_PLAYER ADD COLUMN last_seen_ms INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE $TABLE_PLAYER ADD COLUMN litter_waste INTEGER NOT NULL DEFAULT 0")
                migrateLegacyPlayerCatIfNeeded(db)
            }
            if (oldVersion < 9) {
                runCatching { db.execSQL("ALTER TABLE $TABLE_PLAYER ADD COLUMN player_style TEXT NOT NULL DEFAULT 'classic_cozy'") }
                runCatching { db.execSQL("ALTER TABLE $TABLE_CATS ADD COLUMN breed_id TEXT NOT NULL DEFAULT 'vietnamese_tabby'") }
                runCatching { db.execSQL("ALTER TABLE $TABLE_STRAY ADD COLUMN breed_id TEXT NOT NULL DEFAULT 'siamese_royal'") }
            }
            if (oldVersion < 10) {
                runCatching { db.execSQL("ALTER TABLE $TABLE_STRAY ADD COLUMN last_fed_ms INTEGER NOT NULL DEFAULT 0") }
            }
            return
        }
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PLAYER")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_CATS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_MOMENTS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_STRAY")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_BAG")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PLACED")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_COSMETICS")
        onCreate(db)
    }

    private fun migrateLegacyPlayerCatIfNeeded(db: SQLiteDatabase) {
        val count = db.rawQuery("SELECT COUNT(*) FROM $TABLE_CATS", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (count > 0) return

        db.rawQuery("SELECT * FROM $TABLE_PLAYER WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) {
                val roomStr = c.getString(c.getColumnIndexOrThrow("cat_room"))
                    ?: c.getString(c.getColumnIndexOrThrow("current_room"))
                val cv = ContentValues().apply {
                    put("id", 1L)
                    put("name", "Bé Cam")
                    put("adopted_at_ms", System.currentTimeMillis())
                    put("care_points", 0)
                    put("personality_id", CatPersonality.AFFECTIONATE.id)
                    put("favorite_meal", FarmMeal.WARM_KITTEN_MILK.name)
                    put("fur_color_id", c.getString(c.getColumnIndexOrThrow("fur_color_id")))
                    put("hat_id", c.getString(c.getColumnIndexOrThrow("hat_id")))
                    put("glasses_id", c.getString(c.getColumnIndexOrThrow("glasses_id")))
                    put("neck_id", c.getString(c.getColumnIndexOrThrow("neck_id")))
                    put("back_id", c.getString(c.getColumnIndexOrThrow("back_id")))
                    put("room_id", roomStr)
                    put("pos_u", c.getFloat(c.getColumnIndexOrThrow("cat_u")))
                    put("pos_v", c.getFloat(c.getColumnIndexOrThrow("cat_v")))
                    put("facing_left", c.getInt(c.getColumnIndexOrThrow("facing_left")))
                    put("dirtiness", c.getInt(c.getColumnIndexOrThrow("dirtiness")))
                    put("health", c.getInt(c.getColumnIndexOrThrow("health")))
                    put("hunger", c.getInt(c.getColumnIndexOrThrow("hunger_level")))
                    put("happiness", c.getInt(c.getColumnIndexOrThrow("happiness")))
                    put("energy", c.getInt(c.getColumnIndexOrThrow("energy")))
                }
                db.insertWithOnConflict(TABLE_CATS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }
    }

    private fun createFarmTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS farm_state (id INTEGER PRIMARY KEY, data TEXT NOT NULL)")
    }

    fun loadFarmState(): FarmState {
        val state = FarmState()
        readableDatabase.rawQuery("SELECT data FROM farm_state WHERE id = 1", null).use { cursor ->
            if (!cursor.moveToFirst()) {
                state.meals[FarmMeal.WARM_KITTEN_MILK] = 2
                state.ensureOrdersFilled()
                return state
            }
            val json = JSONObject(cursor.getString(0))
            val plots = json.optJSONArray("plots")
            json.optJSONArray("tilled")?.let { rows ->
                for (i in 0 until rows.length()) {
                    val index = rows.optInt(i, -1)
                    if (index in state.plots.indices) state.tilled.add(index)
                }
            }
            if (plots != null) {
                state.plots.indices.forEach { index ->
                    val plot = plots.optJSONObject(index)
                    if (plot != null) {
                        val crop = FarmCrop.entries.find { it.name == plot.optString("crop") }
                        if (crop != null) {
                            state.plots[index] = FarmPlot(
                                crop = crop,
                                plantedAt = plot.getLong("plantedAt"),
                                watered = plot.optBoolean("watered", false)
                            )
                        }
                    }
                }
            }
            json.optJSONObject("produce")?.let { produce ->
                FarmCrop.entries.forEach { state.produce[it] = produce.optInt(it.name).coerceAtLeast(0) }
            }
            json.optJSONObject("fish")?.let { fishObj ->
                PondFish.entries.forEach { state.fish[it] = fishObj.optInt(it.name).coerceAtLeast(0) }
            }
            json.optJSONObject("bowls")?.let { bowls ->
                for (key in bowls.keys()) {
                    val uid = key.toLongOrNull() ?: continue
                    FarmMeal.entries.find { it.name == bowls.optString(key) }?.let { state.bowls[uid] = it }
                }
            }
            json.optJSONObject("meals")?.let { meals ->
                FarmMeal.entries.forEach { state.meals[it] = meals.optInt(it.name).coerceAtLeast(0) }
            }

            state.level = json.optInt("level", 1).coerceAtLeast(1)
            state.xp = json.optInt("xp", 0).coerceAtLeast(0)
            state.waterCharges = json.optInt("waterCharges", 2).coerceIn(0, FarmState.MAX_WATER)
            state.totalHarvested = json.optInt("totalHarvested", 0).coerceAtLeast(0)
            json.optJSONObject("harvestedByCrop")?.let { hObj ->
                FarmCrop.entries.forEach { c ->
                    val count = hObj.optInt(c.name, 0)
                    if (count > 0) state.harvestedByCrop[c] = count
                }
            }
            state.totalWatered = json.optInt("totalWatered", 0).coerceAtLeast(0)
            state.totalCooked = json.optInt("totalCooked", 0).coerceAtLeast(0)
            state.seafoodCooked = json.optInt("seafoodCooked", 0).coerceAtLeast(0)
            state.totalFishCaught = json.optInt("totalFishCaught", 0).coerceAtLeast(0)
            state.totalMealsFed = json.optInt("totalMealsFed", 0).coerceAtLeast(0)
            state.totalCatCareActions = json.optInt("totalCatCareActions", 0).coerceAtLeast(0)
            state.ordersCompleted = json.optInt("ordersCompleted", 0).coerceAtLeast(0)
            state.prestigeClaimedAtOrders = json.optInt("prestigeClaimedAtOrders", 0).coerceAtLeast(0)
            state.currentChapterIndex = json.optInt("currentChapterIndex", 0).coerceAtLeast(0)
            state.nextOrderId = json.optInt("nextOrderId", 1).coerceAtLeast(1)

            json.optJSONArray("unlockedZones")?.let { arr ->
                for (i in 0 until arr.length()) {
                    FarmPlotZone.fromId(arr.optString(i))?.let { state.unlockedZones.add(it) }
                }
            }
            json.optJSONArray("unlockedRooms")?.let { arr ->
                for (i in 0 until arr.length()) {
                    state.unlockedRooms.add(RoomType.fromId(arr.optString(i)))
                }
            }
            json.optJSONArray("visitedRooms")?.let { arr ->
                for (i in 0 until arr.length()) {
                    state.visitedRooms.add(RoomType.fromId(arr.optString(i)))
                }
            }
            json.optJSONArray("activeOrders")?.let { arr ->
                state.activeOrders.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cropsMap = linkedMapOf<FarmCrop, Int>()
                    o.optJSONObject("crops")?.let { cObj ->
                        FarmCrop.entries.forEach { c ->
                            val n = cObj.optInt(c.name, 0)
                            if (n > 0) cropsMap[c] = n
                        }
                    }
                    val fishMap = linkedMapOf<PondFish, Int>()
                    o.optJSONObject("fish")?.let { fObj ->
                        PondFish.entries.forEach { f ->
                            val n = fObj.optInt(f.name, 0)
                            if (n > 0) fishMap[f] = n
                        }
                    }
                    val mealsMap = linkedMapOf<FarmMeal, Int>()
                    o.optJSONObject("meals")?.let { mObj ->
                        FarmMeal.entries.forEach { m ->
                            val n = mObj.optInt(m.name, 0)
                            if (n > 0) mealsMap[m] = n
                        }
                    }
                    if (cropsMap.isNotEmpty() || fishMap.isNotEmpty() || mealsMap.isNotEmpty()) {
                        state.activeOrders.add(
                            VillageOrder(
                                id = o.optInt("id", i + 1),
                                npcIcon = o.optString("npcIcon", "🐻"),
                                npcName = o.optString("npcName", "Hàng xóm"),
                                note = o.optString("note", "Cần nguyên liệu tươi trong ngày!"),
                                crops = cropsMap,
                                fish = fishMap,
                                meals = mealsMap,
                                rewardGold = o.optInt("rewardGold", 60),
                                rewardXp = o.optInt("rewardXp", 20)
                            )
                        )
                    }
                }
            }
        }
        state.ensureOrdersFilled()
        return state
    }

    private fun buildFarmJson(farm: FarmState): JSONObject = JSONObject().apply {
        put("tilled", JSONArray(farm.tilled.toList()))
        put("plots", JSONArray().apply {
            farm.plots.forEach { plot ->
                put(if (plot == null) JSONObject.NULL else JSONObject().apply {
                    put("crop", plot.crop.name)
                    put("plantedAt", plot.plantedAt)
                    put("watered", plot.watered)
                })
            }
        })
        put("produce", JSONObject().apply { farm.produce.forEach { (crop, n) -> put(crop.name, n) } })
        put("fish", JSONObject().apply { farm.fish.forEach { (f, n) -> put(f.name, n) } })
        put("bowls", JSONObject().apply { farm.bowls.forEach { (id, meal) -> put(id.toString(), meal.name) } })
        put("meals", JSONObject().apply { farm.meals.forEach { (meal, n) -> put(meal.name, n) } })

        put("level", farm.level)
        put("xp", farm.xp)
        put("waterCharges", farm.waterCharges)
        put("totalHarvested", farm.totalHarvested)
        put("harvestedByCrop", JSONObject().apply { farm.harvestedByCrop.forEach { (c, n) -> put(c.name, n) } })
        put("totalWatered", farm.totalWatered)
        put("totalCooked", farm.totalCooked)
        put("seafoodCooked", farm.seafoodCooked)
        put("totalFishCaught", farm.totalFishCaught)
        put("totalMealsFed", farm.totalMealsFed)
        put("totalCatCareActions", farm.totalCatCareActions)
        put("ordersCompleted", farm.ordersCompleted)
        put("prestigeClaimedAtOrders", farm.prestigeClaimedAtOrders)
        put("currentChapterIndex", farm.currentChapterIndex)
        put("nextOrderId", farm.nextOrderId)
        put("unlockedZones", JSONArray(farm.unlockedZones.map { it.name }))
        put("unlockedRooms", JSONArray(farm.unlockedRooms.map { it.id }))
        put("visitedRooms", JSONArray(farm.visitedRooms.map { it.id }))
        put("activeOrders", JSONArray().apply {
            farm.activeOrders.forEach { o ->
                put(JSONObject().apply {
                    put("id", o.id)
                    put("npcIcon", o.npcIcon)
                    put("npcName", o.npcName)
                    put("note", o.note)
                    put("crops", JSONObject().apply { o.crops.forEach { (c, n) -> put(c.name, n) } })
                    put("fish", JSONObject().apply { o.fish.forEach { (f, n) -> put(f.name, n) } })
                    put("meals", JSONObject().apply { o.meals.forEach { (m, n) -> put(m.name, n) } })
                    put("rewardGold", o.rewardGold)
                    put("rewardXp", o.rewardXp)
                })
            }
        })
    }

    fun saveAllHouseholdAndFarm(
        farm: FarmState,
        player: SavedPlayerState,
        cats: List<CatProfile>,
        stray: StrayKittenState
    ) {
        val json = buildFarmJson(farm)
        val db = writableDatabase
        db.beginTransaction()
        try {
            savePlayerState(player)
            db.insertWithOnConflict("farm_state", null, ContentValues().apply {
                put("id", 1)
                put("data", json.toString())
            }, SQLiteDatabase.CONFLICT_REPLACE)

            for (cat in cats) {
                val cv = ContentValues().apply {
                    put("id", cat.id)
                    put("name", cat.name)
                    put("adopted_at_ms", cat.adoptedAtMs)
                    put("care_points", cat.carePoints)
                    put("personality_id", cat.personality.id)
                    put("favorite_meal", cat.favoriteMeal.name)
                    put("fur_color_id", cat.furColor.id)
                    put("breed_id", cat.breed.id)
                    put("hat_id", cat.equippedHat?.id)
                    put("glasses_id", cat.equippedGlasses?.id)
                    put("neck_id", cat.equippedNeck?.id)
                    put("back_id", cat.equippedBack?.id)
                    put("room_id", cat.room.id)
                    put("pos_u", cat.u)
                    put("pos_v", cat.v)
                    put("facing_left", if (cat.facingLeft) 1 else 0)
                    put("dirtiness", cat.dirtiness)
                    put("health", cat.health)
                    put("hunger", cat.hunger)
                    put("happiness", cat.happiness)
                    put("energy", cat.energy)
                }
                db.insertWithOnConflict(TABLE_CATS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            val strayCv = ContentValues().apply {
                put("id", 1)
                put("seed_index", stray.seedIndex)
                put("suggested_name", stray.suggestedName)
                put("fur_color_id", stray.furColor.id)
                put("personality_id", stray.personality.id)
                put("favorite_meal", stray.favoriteMeal.name)
                put("trust", stray.trust)
                put("last_petted_ms", stray.lastPettedAtMs)
                put("breed_id", stray.breed.id)
                put("last_fed_ms", stray.lastFedAtMs)
            }
            db.insertWithOnConflict(TABLE_STRAY, null, strayCv, SQLiteDatabase.CONFLICT_REPLACE)

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadHouseholdCats(): MutableList<CatProfile> {
        ensureSeeded()
        val out = mutableListOf<CatProfile>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM $TABLE_CATS ORDER BY id ASC", null).use { c ->
            while (c.moveToNext()) {
                val favName = c.getString(c.getColumnIndexOrThrow("favorite_meal"))
                val favMeal = FarmMeal.entries.find { it.name == favName } ?: FarmMeal.WARM_KITTEN_MILK
                out.add(
                    CatProfile(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        adoptedAtMs = c.getLong(c.getColumnIndexOrThrow("adopted_at_ms")),
                        carePoints = c.getInt(c.getColumnIndexOrThrow("care_points")),
                        personality = CatPersonality.fromId(c.getString(c.getColumnIndexOrThrow("personality_id"))),
                        favoriteMeal = favMeal,
                        furColor = CatFurColor.fromId(c.getString(c.getColumnIndexOrThrow("fur_color_id"))),
                        breed = c.getColumnIndex("breed_id").let { idx ->
                            if (idx >= 0) CatBreed.fromId(c.getString(idx)) else CatBreed.VIETNAMESE_TABBY
                        },
                        equippedHat = CatOutfit.fromId(c.getString(c.getColumnIndexOrThrow("hat_id"))),
                        equippedGlasses = CatOutfit.fromId(c.getString(c.getColumnIndexOrThrow("glasses_id"))),
                        equippedNeck = CatOutfit.fromId(c.getString(c.getColumnIndexOrThrow("neck_id"))),
                        equippedBack = CatOutfit.fromId(c.getString(c.getColumnIndexOrThrow("back_id"))),
                        room = RoomType.fromId(c.getString(c.getColumnIndexOrThrow("room_id"))),
                        u = c.getFloat(c.getColumnIndexOrThrow("pos_u")),
                        v = c.getFloat(c.getColumnIndexOrThrow("pos_v")),
                        facingLeft = c.getInt(c.getColumnIndexOrThrow("facing_left")) != 0,
                        dirtiness = c.getInt(c.getColumnIndexOrThrow("dirtiness")),
                        health = c.getInt(c.getColumnIndexOrThrow("health")),
                        hunger = c.getInt(c.getColumnIndexOrThrow("hunger")),
                        happiness = c.getInt(c.getColumnIndexOrThrow("happiness")),
                        energy = c.getInt(c.getColumnIndexOrThrow("energy"))
                    )
                )
            }
        }
        return out
    }

    fun loadStrayKitten(ownedColors: Set<CatFurColor>): StrayKittenState {
        ensureSeeded()
        readableDatabase.rawQuery("SELECT * FROM $TABLE_STRAY WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) {
                val favStr = c.getString(c.getColumnIndexOrThrow("favorite_meal"))
                return StrayKittenState(
                    seedIndex = c.getInt(c.getColumnIndexOrThrow("seed_index")),
                    suggestedName = c.getString(c.getColumnIndexOrThrow("suggested_name")),
                    furColor = CatFurColor.fromId(c.getString(c.getColumnIndexOrThrow("fur_color_id"))),
                    personality = CatPersonality.fromId(c.getString(c.getColumnIndexOrThrow("personality_id"))),
                    favoriteMeal = FarmMeal.entries.find { it.name == favStr } ?: FarmMeal.WARM_KITTEN_MILK,
                    trust = c.getInt(c.getColumnIndexOrThrow("trust")).coerceIn(0, 100),
                    lastPettedAtMs = c.getLong(c.getColumnIndexOrThrow("last_petted_ms")),
                    breed = c.getColumnIndex("breed_id").let { idx ->
                        if (idx >= 0) CatBreed.fromId(c.getString(idx)) else CatBreed.SIAMESE_ROYAL
                    },
                    lastFedAtMs = c.getColumnIndex("last_fed_ms").let { idx ->
                        if (idx >= 0) c.getLong(idx) else 0L
                    }
                )
            }
        }
        return StrayKittenState.createNext(0, ownedColors)
    }

    fun loadUnlockedMoments(): Set<CatMoment> {
        ensureSeeded()
        val set = linkedSetOf<CatMoment>()
        readableDatabase.rawQuery("SELECT moment_id FROM $TABLE_MOMENTS", null).use { c ->
            while (c.moveToNext()) {
                CatMoment.fromId(c.getString(0))?.let { set.add(it) }
            }
        }
        return set
    }

    fun saveUnlockedMoment(moment: CatMoment) {
        writableDatabase.insertWithOnConflict(
            TABLE_MOMENTS,
            null,
            ContentValues().apply { put("moment_id", moment.id) },
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    fun ensureSeeded() {
        val db = writableDatabase
        val cursor = db.rawQuery("SELECT COUNT(*) FROM $TABLE_PLAYER WHERE id = 1", null)
        var exists = false
        if (cursor.moveToFirst()) {
            exists = cursor.getInt(0) > 0
        }
        cursor.close()

        if (!exists) {
            val now = System.currentTimeMillis()
            db.beginTransaction()
            try {
                val playerValues = ContentValues().apply {
                    put("id", 1)
                    put("gold", 220)
                    put("current_room", RoomType.LIVING_ROOM.id)
                    put("cat_room", RoomType.LIVING_ROOM.id)
                    put("cat_u", 0.50f)
                    put("cat_v", 0.62f)
                    put("facing_left", 0)
                    put("dirtiness", 18)
                    put("health", 96)
                    put("hunger_level", 25)
                    put("happiness", 92)
                    put("energy", 90)
                    put("zoom_scale", 1.0f)
                    put("fur_color_id", CatFurColor.ORANGE.id)
                    putNull("hat_id")
                    putNull("glasses_id")
                    put("neck_id", CatOutfit.RED_BOW.id)
                    putNull("back_id")
                    put("active_cat_id", 1L)
                    put("last_seen_ms", now)
                    put("litter_waste", 0)
                }
                db.insert(TABLE_PLAYER, null, playerValues)

                // Starter Day-1 Baby Kitten (0.6 kg)!
                val starterKitten = ContentValues().apply {
                    put("id", 1L)
                    put("name", "Bé Cam")
                    put("adopted_at_ms", now)
                    put("care_points", 0)
                    put("personality_id", CatPersonality.AFFECTIONATE.id)
                    put("favorite_meal", FarmMeal.WARM_KITTEN_MILK.name)
                    put("fur_color_id", CatFurColor.ORANGE.id)
                    putNull("hat_id")
                    putNull("glasses_id")
                    put("neck_id", CatOutfit.RED_BOW.id)
                    putNull("back_id")
                    put("room_id", RoomType.LIVING_ROOM.id)
                    put("pos_u", 0.50f)
                    put("pos_v", 0.62f)
                    put("facing_left", 0)
                    put("dirtiness", 18)
                    put("health", 96)
                    put("hunger", 25)
                    put("happiness", 92)
                    put("energy", 90)
                }
                db.insert(TABLE_CATS, null, starterKitten)

                db.insert(
                    TABLE_MOMENTS,
                    null,
                    ContentValues().apply { put("moment_id", CatMoment.FIRST_DAY_HOME.id) }
                )

                // Starter unlocked fur colors & outfits
                val starterCosmetics = listOf(
                    CatFurColor.ORANGE.id,
                    CatFurColor.BRITISH_GRAY.id,
                    CatOutfit.CROWN.id,
                    CatOutfit.RED_BOW.id
                )
                for (cid in starterCosmetics) {
                    val cv = ContentValues().apply { put("cosmetic_id", cid) }
                    db.insert(TABLE_COSMETICS, null, cv)
                }

                // Starter items in Bag
                val starterBag = mapOf(
                    GameItemType.SOFA_CORNER_L to 1,
                    GameItemType.DINING_SET_WOOD to 1,
                    GameItemType.SOFA_ROYAL_VELVET to 1,
                    GameItemType.CAFE_TABLE_SET to 1,
                    GameItemType.STUDY_DESK_SET to 1,
                    GameItemType.SMART_TV to 1,
                    GameItemType.CAT_TREE to 1
                )
                for ((type, qty) in starterBag) {
                    val bagValues = ContentValues().apply {
                        put("item_type_id", type.id)
                        put("quantity", qty)
                    }
                    db.insert(TABLE_BAG, null, bagValues)
                }

                // Starter items placed across rooms (including Scratching Post & Litter Box!)
                val starterPlaced = listOf(
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.COZY_RUG, 0.50f, 0.59f, false),
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.SOFA_CHAIR, 0.34f, 0.49f, false),
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.WOOD_TABLE, 0.48f, 0.56f, false),
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.FOOD_BOWL, 0.34f, 0.64f, false),
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.YARN_BALL, 0.66f, 0.64f, false),
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.SCRATCHING_POST, 0.72f, 0.54f, false),
                    PlacedItem(0, RoomType.BED_ROOM, GameItemType.CAT_BED, 0.45f, 0.57f, false),
                    PlacedItem(0, RoomType.BED_ROOM, GameItemType.SOFA_PINK_CUTE, 0.33f, 0.50f, false),
                    PlacedItem(0, RoomType.BED_ROOM, GameItemType.FLOOR_LAMP, 0.52f, 0.46f, false),
                    PlacedItem(0, RoomType.BED_ROOM, GameItemType.POTTED_PLANT, 0.24f, 0.58f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.BATHTUB, 0.46f, 0.59f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.WATER_FAUCET, 0.55f, 0.52f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.SOAP_BAR, 0.30f, 0.66f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.HAIR_DRYER, 0.68f, 0.67f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.LITTER_BOX, 0.75f, 0.58f, true),
                    PlacedItem(0, RoomType.DINING_ROOM, GameItemType.KITCHEN_COUNTER, 0.34f, 0.54f, false),
                    PlacedItem(0, RoomType.DINING_ROOM, GameItemType.DINING_SET_WOOD, 0.50f, 0.66f, false),
                    PlacedItem(0, RoomType.DINING_ROOM, GameItemType.TREAT_PLATTER, 0.35f, 0.68f, false),
                    PlacedItem(0, RoomType.SUN_ROOM, GameItemType.SUN_LOUNGER, 0.34f, 0.53f, false),
                    PlacedItem(0, RoomType.SUN_ROOM, GameItemType.CAT_WHEEL, 0.58f, 0.52f, true),
                    PlacedItem(0, RoomType.SUN_ROOM, GameItemType.PALM, 0.23f, 0.61f, false)
                )
                for (p in starterPlaced) {
                    val placedValues = ContentValues().apply {
                        put("room_id", p.room.id)
                        put("item_type_id", p.type.id)
                        put("pos_u", p.u)
                        put("pos_v", p.v)
                        put("flipped", if (p.flipped) 1 else 0)
                    }
                    db.insert(TABLE_PLACED, null, placedValues)
                }

                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun loadPlayerState(): SavedPlayerState {
        ensureSeeded()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $TABLE_PLAYER WHERE id = 1", null)
        return cursor.use {
            if (it.moveToFirst()) {
                SavedPlayerState(
                    gold = it.getInt(it.getColumnIndexOrThrow("gold")),
                    currentRoom = RoomType.fromId(it.getString(it.getColumnIndexOrThrow("current_room"))),
                    catRoom = RoomType.fromId(
                        it.getString(it.getColumnIndexOrThrow("cat_room"))
                            ?: it.getString(it.getColumnIndexOrThrow("current_room"))
                    ),
                    playerU = it.getFloat(it.getColumnIndexOrThrow("player_u")),
                    playerV = it.getFloat(it.getColumnIndexOrThrow("player_v")),
                    carried = it.getInt(it.getColumnIndexOrThrow("carried")) != 0,
                    catU = it.getFloat(it.getColumnIndexOrThrow("cat_u")),
                    catV = it.getFloat(it.getColumnIndexOrThrow("cat_v")),
                    facingLeft = it.getInt(it.getColumnIndexOrThrow("facing_left")) != 0,
                    dirtiness = it.getInt(it.getColumnIndexOrThrow("dirtiness")),
                    health = it.getInt(it.getColumnIndexOrThrow("health")),
                    hungerLevel = it.getInt(it.getColumnIndexOrThrow("hunger_level")),
                    happiness = it.getInt(it.getColumnIndexOrThrow("happiness")),
                    energy = it.getInt(it.getColumnIndexOrThrow("energy")),
                    zoomScale = it.getFloat(it.getColumnIndexOrThrow("zoom_scale")),
                    furColor = CatFurColor.fromId(it.getString(it.getColumnIndexOrThrow("fur_color_id"))),
                    equippedHat = CatOutfit.fromId(it.getString(it.getColumnIndexOrThrow("hat_id"))),
                    equippedGlasses = CatOutfit.fromId(it.getString(it.getColumnIndexOrThrow("glasses_id"))),
                    equippedNeck = CatOutfit.fromId(it.getString(it.getColumnIndexOrThrow("neck_id"))),
                    equippedBack = CatOutfit.fromId(it.getString(it.getColumnIndexOrThrow("back_id"))),
                    activeCatId = it.getLong(it.getColumnIndexOrThrow("active_cat_id")),
                    lastSeenMs = it.getLong(it.getColumnIndexOrThrow("last_seen_ms")),
                    litterWaste = it.getInt(it.getColumnIndexOrThrow("litter_waste")),
                    playerStyle = it.getColumnIndex("player_style").let { idx ->
                        if (idx >= 0) PlayerStyle.fromId(it.getString(idx)) else PlayerStyle.CLASSIC_COZY
                    }
                )
            } else {
                SavedPlayerState(
                    220,
                    RoomType.LIVING_ROOM,
                    0.50f,
                    0.62f,
                    false,
                    18,
                    96,
                    25,
                    92,
                    90,
                    1.0f,
                    CatFurColor.ORANGE,
                    null,
                    null,
                    CatOutfit.RED_BOW,
                    null
                )
            }
        }
    }

    fun savePlayerState(state: SavedPlayerState) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", 1)
            put("gold", state.gold)
            put("current_room", state.currentRoom.id)
            put("cat_room", state.catRoom.id)
            put("player_u", state.playerU)
            put("player_v", state.playerV)
            put("carried", if (state.carried) 1 else 0)
            put("cat_u", state.catU)
            put("cat_v", state.catV)
            put("facing_left", if (state.facingLeft) 1 else 0)
            put("dirtiness", state.dirtiness)
            put("health", state.health)
            put("hunger_level", state.hungerLevel)
            put("happiness", state.happiness)
            put("energy", state.energy)
            put("zoom_scale", state.zoomScale)
            put("fur_color_id", state.furColor.id)
            put("hat_id", state.equippedHat?.id)
            put("glasses_id", state.equippedGlasses?.id)
            put("neck_id", state.equippedNeck?.id)
            put("back_id", state.equippedBack?.id)
            put("active_cat_id", state.activeCatId)
            put("last_seen_ms", state.lastSeenMs)
            put("litter_waste", state.litterWaste)
            put("player_style", state.playerStyle.id)
        }
        db.insertWithOnConflict(TABLE_PLAYER, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadUnlockedCosmetics(): MutableSet<String> {
        ensureSeeded()
        val set = mutableSetOf<String>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT cosmetic_id FROM $TABLE_COSMETICS", null)
        cursor.use {
            while (it.moveToNext()) {
                set.add(it.getString(0))
            }
        }
        return set
    }

    fun unlockCosmetic(cosmeticId: String) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("cosmetic_id", cosmeticId)
        }
        db.insertWithOnConflict(TABLE_COSMETICS, null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun loadBagInventory(): LinkedHashMap<GameItemType, Int> {
        ensureSeeded()
        val map = LinkedHashMap<GameItemType, Int>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT item_type_id, quantity FROM $TABLE_BAG", null)
        cursor.use {
            while (it.moveToNext()) {
                val id = it.getString(0)
                val qty = it.getInt(1)
                val type = GameItemType.fromId(id)
                if (type != null && qty > 0) {
                    map[type] = qty
                }
            }
        }
        return map
    }

    fun saveBagItemQuantity(type: GameItemType, quantity: Int) {
        val db = writableDatabase
        if (quantity <= 0) {
            db.delete(TABLE_BAG, "item_type_id = ?", arrayOf(type.id))
        } else {
            val values = ContentValues().apply {
                put("item_type_id", type.id)
                put("quantity", quantity)
            }
            db.insertWithOnConflict(TABLE_BAG, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun loadPlacedItems(): MutableList<PlacedItem> {
        ensureSeeded()
        val list = mutableListOf<PlacedItem>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT uid, room_id, item_type_id, pos_u, pos_v, flipped, size_percent FROM $TABLE_PLACED ORDER BY uid ASC",
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                val uid = it.getLong(0)
                val room = RoomType.fromId(it.getString(1))
                val typeId = it.getString(2)
                val u = it.getFloat(3)
                val v = it.getFloat(4)
                val flipped = it.getInt(5) != 0
                val type = GameItemType.fromId(typeId)
                if (type != null) {
                    list.add(PlacedItem(uid, room, type, u, v, flipped, it.getInt(6).coerceIn(PlacedItem.MIN_SIZE, PlacedItem.MAX_SIZE)))
                }
            }
        }
        return list
    }

    fun insertPlacedItem(room: RoomType, type: GameItemType, u: Float, v: Float, flipped: Boolean, sizePercent: Int): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("room_id", room.id)
            put("item_type_id", type.id)
            put("pos_u", u)
            put("pos_v", v)
            put("flipped", if (flipped) 1 else 0)
            put("size_percent", sizePercent)
        }
        return db.insert(TABLE_PLACED, null, values)
    }

    fun updatePlacedItemPosition(uid: Long, u: Float, v: Float, flipped: Boolean, sizePercent: Int) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("pos_u", u)
            put("pos_v", v)
            put("flipped", if (flipped) 1 else 0)
            put("size_percent", sizePercent)
        }
        db.update(TABLE_PLACED, values, "uid = ?", arrayOf(uid.toString()))
    }

    fun deletePlacedItem(uid: Long) {
        val db = writableDatabase
        db.delete(TABLE_PLACED, "uid = ?", arrayOf(uid.toString()))
    }
}
