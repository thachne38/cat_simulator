package com.zendastudio.animalsimulator

enum class FarmSeason(
    val title: String,
    val icon: String,
    val particle: String,
    val bonusHint: String
) {
    SPRING("Mùa Xuân", "🌸", "🌸", "Cà rốt, Cỏ mèo & Dâu tây nhận thêm XP mùa vụ"),
    SUMMER("Mùa Hạ", "☀️", "✨", "Bắp & Cà chua lớn khỏe, thêm XP mùa vụ"),
    AUTUMN("Mùa Thu", "🍂", "🍁", "Bí đỏ & Khoai lang đạt độ ngọt đỉnh cao"),
    WINTER("Mùa Đông", "❄️", "❄️", "Yến mạch & Bạc hà hoàng gia tỏa hương thơm");

    fun next(): FarmSeason = entries[(ordinal + 1) % entries.size]
}

enum class FarmWeather(
    val title: String,
    val icon: String,
    val effectSummary: String
) {
    SUNNY("Nắng Đẹp", "☀️", "Thời tiết ấm áp, thích hợp dạo chơi và chăn nuôi."),
    RAINY("Mưa Rào", "🌧️", "Tự động tưới mát cây mới gieo & cá cắn câu nhanh hơn!"),
    RAINBOW("Cầu Vồng", "🌈", "Ngày đại cát! Thu hoạch và câu cá nhận thêm +50% XP!")
}

enum class AnimalProduct(
    val title: String,
    val icon: String,
    val baseValue: Int,
    val xpReward: Int,
    val sourceHint: String
) {
    EGG("Trứng gà tươi", "🥚", 20, 12, "Thu tại Chuồng Gà Nông trại"),
    MILK("Sữa bò non", "🥛", 28, 16, "Thu tại Đồng Cỏ Bò Sữa Nông trại"),
    FOREST_MUSHROOM("Nấm phát sáng", "🍄", 26, 15, "Hái tại Rừng Nấm Tinh Linh"),
    WILD_HONEY("Mật ong rừng", "🍯", 34, 20, "Thu tại Rừng Nấm & Bắt Bướm"),
    SEA_CRAB("Cua hoàng đế", "🦀", 44, 24, "Câu tại Cầu tàu Bờ Biển Xanh"),
    SEA_PEARL("Ngọc trai biển", "🦪", 78, 38, "Kho báu hiếm tại Bờ Biển Xanh")
}

enum class FarmToolType(
    val id: String,
    val title: String,
    val icon: String,
    val level2Cost: Int,
    val level3Cost: Int,
    val levelDescriptions: List<String>
) {
    WATERING_CAN(
        "watering_can",
        "Bình Tưới Nước",
        "🪣",
        200,
        440,
        listOf(
            "Cấp 1 (Bình Gỗ): Chứa 4 gàu • Giảm 40% thời gian cây lớn",
            "Cấp 2 (Bình Bạc): Chứa 8 gàu • Giảm 55% thời gian cây lớn",
            "Cấp 3 (Bình Vàng): Chứa 12 gàu • Giảm 70% thời gian cây lớn"
        )
    ),
    FISHING_ROD(
        "fishing_rod",
        "Cần Câu Cá",
        "🎣",
        220,
        480,
        listOf(
            "Cấp 1 (Cần Tre): Cơ bản để câu cá ao & biển",
            "Cấp 2 (Cần Bạc): Mở rộng vùng xanh canh lực + tăng tỉ lệ cá quý",
            "Cấp 3 (Cần Vàng Đại Dương): Vùng canh lực lớn + dễ câu Ngọc Trai & Cá Chép Vàng"
        )
    ),
    SOIL_CHARM(
        "soil_charm",
        "Đất Màu & Phân Bón",
        "🌱",
        260,
        540,
        listOf(
            "Cấp 1 (Đất Thường): Thu hoạch 3 nông sản / luống",
            "Cấp 2 (Đất Hữu Cơ): Thu hoạch 4 nông sản / luống",
            "Cấp 3 (Đất Phù Sa Vàng): Thu hoạch 5 nông sản / luống"
        )
    )
}

enum class CatPersonality(
    val title: String,
    val icon: String,
    val perkDescription: String
) {
    FOODIE("Ham Ăn Đáng Yêu", "🍰", "Thưởng thêm +10 🪙 mỗi khi mèo ăn no ở nhà"),
    PLAYFUL("Hiếu Động Tinh Nghịch", "🧶", "Tăng +25% thưởng vàng khi chơi đùa cùng đồ chơi"),
    DIVA("Ngôi Sao Thời Trang", "👑", "Cộng +1.2 điểm thần thái trong Cuộc Thi Mèo Đẹp"),
    EXPLORER("Thám Hiểm Tò Mò", "🦋", "Thỉnh thoảng mang về Nấm rừng hoặc Hạt giống quý")
}

enum class CompanionCatSpec(
    val id: String,
    val defaultName: String,
    val furColor: CatFurColor,
    val defaultHat: CatOutfit?,
    val personality: CatPersonality,
    val adoptCostGold: Int,
    val unlockChapterReq: Int,
    val bio: String
) {
    MOCHI_CREAM(
        "mochi_cream",
        "Bé Mochi Kem",
        CatFurColor.CREAM_WHITE,
        CatOutfit.STRAW_HAT,
        CatPersonality.FOODIE,
        280,
        5,
        "Chú mèo lông trắng kem tròn xoe từng lạc gần tiệm bánh của Cô Thỏ."
    ),
    SMOKEY_BLUE(
        "smokey_blue",
        "Bé Lam Khói",
        CatFurColor.SKY_BLUE,
        CatOutfit.BUNNY_EARS,
        CatPersonality.EXPLORER,
        420,
        7,
        "Mèo nhỏ nhanh nhẹn cực thích đuổi bướm trong Rừng Nấm Tinh Linh."
    ),
    SAKURA_PRINCESS(
        "sakura_princess",
        "Bé Đào Hoa",
        CatFurColor.SAKURA_PINK,
        CatOutfit.CROWN,
        CatPersonality.DIVA,
        580,
        8,
        "Tiểu thư mèo hồng phấn luôn tỏa sáng lấp lánh trên sân khấu thời trang."
    )
}

enum class GuestCatSpec(
    val id: String,
    val title: String,
    val furColor: CatFurColor,
    val hat: CatOutfit,
    val neck: CatOutfit?,
    val greeting: String,
    val giftGold: Int
) {
    PUSS_BOOTS(
        "puss_boots",
        "Mèo Lãng Tử Mũ Rơm",
        CatFurColor.GOLDEN_SUN,
        CatOutfit.STRAW_HAT,
        CatOutfit.RED_BOW,
        "😺 Chào bạn! Nhà bạn thơm mùi cá quá, mình ghé tặng chút quà nè!",
        45
    ),
    WIZARD_PAW(
        "wizard_paw",
        "Mèo Phù Thủy Rừng Nấm",
        CatFurColor.LAVENDER_PURPLE,
        CatOutfit.WITCH_HAT,
        CatOutfit.GOLD_BELL,
        "✨ Meow~ Góc Sân Nắng nhà bạn ấm tuyệt vời, tặng bạn lộc may mắn!",
        65
    ),
    ROYAL_VISITOR(
        "royal_visitor",
        "Mèo Bá Tước Xám",
        CatFurColor.BRITISH_GRAY,
        CatOutfit.CROWN,
        CatOutfit.WINTER_SCARF,
        "👑 Biệt thự thật sang trọng! Nhận món quà tri ân của ta nhé!",
        85
    )
}

enum class VillagerNpc(
    val id: String,
    val icon: String,
    val displayName: String,
    val roleTitle: String,
    val favoriteCrop: FarmCrop,
    val favoriteSpecial: AnimalProduct,
    val greetingQuote: String,
    val heart3RewardTitle: String,
    val heart5RewardTitle: String
) {
    BEAR_CHEF(
        "bear_chef",
        "🐻",
        "Bác Gấu Đầu Bếp",
        "Bếp Trưởng Làng Mèo",
        FarmCrop.PUMPKIN,
        AnimalProduct.WILD_HONEY,
        "Cháu mang nguyên liệu thơm ngon tới đấy à? Bếp bác lúc nào cũng đỏ lửa đón cháu!",
        "3❤️: Tặng 2 Súp bí đỏ + 150 🪙",
        "5❤️: Tặng Kệ Bếp Gỗ 🍳 + 350 🪙"
    ),
    BUNNY_BAKER(
        "bunny_baker",
        "🐰",
        "Cô Thỏ Tiệm Bánh",
        "Chủ Tiệm Bánh Mùa Thu",
        FarmCrop.STRAWBERRY,
        AnimalProduct.MILK,
        "Mùi sữa non và dâu tây chín mọng làm tiệm bánh ngập tràn hạnh phúc!",
        "3❤️: Tặng Khay Bánh Thưởng 🍰 + 160 🪙",
        "5❤️: Mở khóa Tai Thỏ Trắng 🐰 + 380 🪙"
    ),
    OWL_SAGE(
        "owl_sage",
        "🦉",
        "Ông Cú Thông Thái",
        "Nhà Nghiên Cứu Rừng Nấm",
        FarmCrop.ROYAL_CATNIP,
        AnimalProduct.FOREST_MUSHROOM,
        "Rừng Nấm ẩn chứa bao điều kỳ diệu cho sức khỏe của loài mèo đấy cháu ạ!",
        "3❤️: Tặng 3 Nấm phát sáng + 180 🪙",
        "5❤️: Mở khóa Mũ Phù Thủy 🧙 + 420 🪙"
    ),
    SQUIRREL_SCOUT(
        "squirrel_scout",
        "🐿️",
        "Bé Sóc Nhỏ",
        "Hoa Tiêu Rừng & Biển",
        FarmCrop.CORN,
        AnimalProduct.EGG,
        "Hôm nay ngoài Bờ Biển Xanh nhiều cua và ngọc trai lắm anh chị ơi!",
        "3❤️: Tặng 200 🪙 + Hạt giống quý",
        "5❤️: Tặng Vòng Chạy Mèo 🎡 + 400 🪙"
    ),
    GRANNY_CALICO(
        "granny_calico",
        "🐱",
        "Bà Mèo Tam Thể",
        "Giám Khảo Lễ Hội Mèo Đẹp",
        FarmCrop.TOMATO,
        AnimalProduct.SEA_PEARL,
        "Nhìn đàn mèo nhà cháu bộ lông bóng mượt là bà biết cháu thương tụi nhỏ nhường nào!",
        "3❤️: Mở khóa Chuông Vàng 🔔 + 220 🪙",
        "5❤️: Tặng 500 🪙 + Huy Hiệu Đại Sứ Mèo"
    );

    companion object {
        fun maxPointsForHeart(heartLevel: Int): Int = when (heartLevel) {
            0 -> 20
            1 -> 35
            2 -> 55
            3 -> 80
            4 -> 110
            else -> 110
        }
    }
}
