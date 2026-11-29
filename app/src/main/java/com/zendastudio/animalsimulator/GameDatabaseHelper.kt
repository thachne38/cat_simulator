package com.zendastudio.animalsimulator

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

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
    val equippedBack: CatOutfit?
)

class GameDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "animal_simulator.db"
        private const val DATABASE_VERSION = 4

        private const val TABLE_PLAYER = "player_state"
        private const val TABLE_BAG = "bag_inventory"
        private const val TABLE_PLACED = "placed_items"
        private const val TABLE_COSMETICS = "unlocked_cosmetics"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_PLAYER (
                id INTEGER PRIMARY KEY,
                gold INTEGER NOT NULL,
                current_room TEXT NOT NULL,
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
                back_id TEXT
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
                flipped INTEGER NOT NULL DEFAULT 0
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

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PLAYER")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_BAG")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PLACED")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_COSMETICS")
        onCreate(db)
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
            db.beginTransaction()
            try {
                val playerValues = ContentValues().apply {
                    put("id", 1)
                    put("gold", 600)
                    put("current_room", RoomType.LIVING_ROOM.id)
                    put("cat_u", 0.50f)
                    put("cat_v", 0.62f)
                    put("facing_left", 0)
                    put("dirtiness", 28)
                    put("health", 94)
                    put("hunger_level", 25)
                    put("happiness", 90)
                    put("energy", 88)
                    put("zoom_scale", 1.0f)
                    put("fur_color_id", CatFurColor.ORANGE.id)
                    put("hat_id", CatOutfit.CROWN.id)
                    putNull("glasses_id")
                    put("neck_id", CatOutfit.RED_BOW.id)
                    putNull("back_id")
                }
                db.insert(TABLE_PLAYER, null, playerValues)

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

                // Starter items placed across all 3 rooms (aligned to room walls!)
                val starterPlaced = listOf(
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.COZY_RUG, 0.50f, 0.59f, false),
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.SOFA_CHAIR, 0.34f, 0.49f, false), // Flush along Left Wall
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.WOOD_TABLE, 0.48f, 0.56f, false), // Isometric coffee table in front of sofa
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.FOOD_BOWL, 0.34f, 0.64f, false),
                    PlacedItem(0, RoomType.LIVING_ROOM, GameItemType.YARN_BALL, 0.66f, 0.64f, false),
                    PlacedItem(0, RoomType.BED_ROOM, GameItemType.CAT_BED, 0.45f, 0.57f, false),
                    PlacedItem(0, RoomType.BED_ROOM, GameItemType.SOFA_PINK_CUTE, 0.33f, 0.50f, false),
                    PlacedItem(0, RoomType.BED_ROOM, GameItemType.FLOOR_LAMP, 0.52f, 0.46f, false),
                    PlacedItem(0, RoomType.BED_ROOM, GameItemType.POTTED_PLANT, 0.24f, 0.58f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.BATHTUB, 0.46f, 0.59f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.WATER_FAUCET, 0.55f, 0.52f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.SOAP_BAR, 0.30f, 0.66f, false),
                    PlacedItem(0, RoomType.BATH_ROOM, GameItemType.HAIR_DRYER, 0.68f, 0.67f, false)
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
                    equippedBack = CatOutfit.fromId(it.getString(it.getColumnIndexOrThrow("back_id")))
                )
            } else {
                SavedPlayerState(
                    600,
                    RoomType.LIVING_ROOM,
                    0.50f,
                    0.62f,
                    false,
                    28,
                    94,
                    25,
                    90,
                    88,
                    1.0f,
                    CatFurColor.ORANGE,
                    CatOutfit.CROWN,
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
            "SELECT uid, room_id, item_type_id, pos_u, pos_v, flipped FROM $TABLE_PLACED ORDER BY uid ASC",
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
                    list.add(PlacedItem(uid, room, type, u, v, flipped))
                }
            }
        }
        return list
    }

    fun insertPlacedItem(room: RoomType, type: GameItemType, u: Float, v: Float, flipped: Boolean): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("room_id", room.id)
            put("item_type_id", type.id)
            put("pos_u", u)
            put("pos_v", v)
            put("flipped", if (flipped) 1 else 0)
        }
        return db.insert(TABLE_PLACED, null, values)
    }

    fun updatePlacedItemPosition(uid: Long, u: Float, v: Float, flipped: Boolean) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("pos_u", u)
            put("pos_v", v)
            put("flipped", if (flipped) 1 else 0)
        }
        db.update(TABLE_PLACED, values, "uid = ?", arrayOf(uid.toString()))
    }

    fun deletePlacedItem(uid: Long) {
        val db = writableDatabase
        db.delete(TABLE_PLACED, "uid = ?", arrayOf(uid.toString()))
    }
}
