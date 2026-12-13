package fr.akif.cafe

/**
 * Boissons de la Cremmaet Compactccino Connected.
 * id = recipeId utilisé par l'appli officielle (recipeType "9").
 * milkMl / coffeeG = estimations par défaut (modifiables dans Réglages).
 */
data class Drink(
    val id: Int,
    val name: String,
    val emoji: String,
    val category: Category,
    val milkMl: Int,
    val coffeeG: Int,
    /** Réglages par défaut proposés à l'invité (null = non réglable depuis l'appli). */
    val brew: Brew? = null,
)

/** Réglages envoyés à la machine (fonction 56), comme les molettes de l'écran de la machine. */
data class Brew(val powder: Int, val volume: Int, val temp: Int, val water: Int = 0, val time: Int = 0) {
    /** Valeurs bornées aux limites de la machine (température max 95 °C). */
    fun regulateJson(): String {
        val t = temp.coerceIn(85, 95); val p = powder.coerceIn(8, 14); val v = volume.coerceIn(30, 240)
        return "{\"type\":1,\"subType\":0,\"cPowder\":$p,\"cVolume\":$v,\"water\":$water,\"temp\":$t,\"time\":$time}"
    }

    fun toJson(): org.json.JSONObject = org.json.JSONObject()
        .put("p", powder).put("v", volume).put("t", temp).put("w", water).put("tm", time)

    fun label() = "$powder g · $volume ml · $temp °C"

    companion object {
        fun fromJson(j: org.json.JSONObject) =
            Brew(j.optInt("p"), j.optInt("v"), j.optInt("t"), j.optInt("w"), j.optInt("tm"))
    }
}

enum class Category(val label: String) {
    CLASSIQUE("Cafés classiques"),
    LAIT("Avec du lait"),
    SPECIAL("Spécialités"),
    GLACE("Boissons glacées"),
    AUTRE("Lait, eau, chocolat"),
}

object Drinks {
    val all: List<Drink> = listOf(
        Drink(103, "Espresso", "☕", Category.CLASSIQUE, 0, 9, Brew(10, 45, 90)),
        Drink(108, "Ristretto", "☕", Category.CLASSIQUE, 0, 9, Brew(10, 25, 90)),
        Drink(109, "Lungo", "☕", Category.CLASSIQUE, 0, 10, Brew(10, 110, 90)),
        Drink(102, "Américain", "☕", Category.CLASSIQUE, 0, 10),
        Drink(112, "Café thermo", "☕", Category.CLASSIQUE, 0, 10, Brew(10, 120, 92)),
        Drink(115, "Cremmaet", "⭐", Category.CLASSIQUE, 0, 10, Brew(10, 60, 90)),

        Drink(104, "Cappuccino", "🥛", Category.LAIT, 100, 9),
        Drink(105, "Latte", "🥛", Category.LAIT, 150, 9),
        Drink(111, "Latte macchiato", "🥛", Category.LAIT, 180, 9),
        Drink(113, "Flat white", "🥛", Category.LAIT, 110, 18),
        Drink(110, "Café au lait", "🥛", Category.LAIT, 100, 9),

        Drink(114, "Irish coffee", "🍀", Category.SPECIAL, 60, 9),
        Drink(116, "Affogato", "🍨", Category.SPECIAL, 0, 9),
        Drink(117, "Café viennois", "🍦", Category.SPECIAL, 60, 9),
        Drink(119, "Moka", "🍫", Category.SPECIAL, 100, 9),
        Drink(120, "Cherry Lady", "🍒", Category.SPECIAL, 80, 9),
        Drink(121, "Café chocolat blanc", "🤍", Category.SPECIAL, 100, 9),
        Drink(122, "Espresso vanille", "🌼", Category.SPECIAL, 40, 9),
        Drink(123, "Banana Split", "🍌", Category.SPECIAL, 100, 9),
        Drink(124, "White Lady", "🤍", Category.SPECIAL, 80, 9),
        Drink(125, "Bombón", "🍯", Category.SPECIAL, 0, 9),

        Drink(126, "Espresso glacé", "🧊", Category.GLACE, 0, 9),
        Drink(127, "Américain glacé", "🧊", Category.GLACE, 0, 10),
        Drink(128, "Cappuccino glacé", "🧊", Category.GLACE, 100, 9),
        Drink(129, "Latte glacé", "🧊", Category.GLACE, 150, 9),
        Drink(130, "Espresso macchiato glacé", "🧊", Category.GLACE, 50, 9),
        Drink(131, "Frappé glacé", "🧊", Category.GLACE, 100, 9),

        Drink(118, "Chocolat au lait", "🍫", Category.AUTRE, 150, 0),
        Drink(106, "Lait chaud", "🥛", Category.AUTRE, 200, 0),
        Drink(107, "Eau chaude", "💧", Category.AUTRE, 0, 0),
    )

    fun byId(id: Int): Drink? = all.firstOrNull { it.id == id }
}

/** Alertes renvoyées par la machine. */
object Alerts {
    val labels = mapOf(
        "A01" to "Porte ouverte",
        "A02" to "Réservoir d'eau absent",
        "A03" to "Manque d'eau : remplir le réservoir",
        "A04" to "Bac à marc absent",
        "A05" to "Bac à marc plein : le vider",
        "A06" to "Groupe café absent",
        "A07" to "Plus de grains de café",
        "A08" to "Conduit bouché : purger",
        "A09" to "Panne capteur de température (A09)",
        "A10" to "Moulin bloqué (A10)",
        "A11" to "Trop de mouture (A11)",
        "A15" to "Erreur interne MCU (A15)",
        "A19" to "Erreur interne SoC (A19)",
    )
}
