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
) {
    /** Description courte affichée aux invités. */
    val desc: String get() = Descriptions.text[id]?.first ?: ""
    /** Ingrédients à ajouter soi-même (la machine ne prépare que le café et le lait). */
    val extras: String get() = Descriptions.text[id]?.second ?: ""
}

object Descriptions {
    val text: Map<Int, Pair<String, String>> = mapOf(
        103 to ("Le classique italien : un café court et intense, couronné d'une crème dorée." to ""),
        108 to ("Un espresso encore plus serré : très peu d'eau, un goût concentré et puissant." to ""),
        109 to ("Un espresso allongé, plus doux et plus long en bouche, idéal pour savourer." to ""),
        102 to ("Un espresso allongé d'eau chaude : une grande tasse de café noir, légère et ronde." to ""),
        112 to ("Un grand café noir bien chaud, à emporter dans un mug isotherme." to ""),
        115 to ("La spécialité maison inspirée du café flambé : un espresso versé sur du rhum chaud parfumé au citron, à la cannelle et au sucre." to
            "40 ml de rhum, 2 cuillères de sucre, un zeste de citron, un bâton de cannelle et quelques grains de café, chauffés 30 s au micro-ondes"),
        104 to ("Un tiers espresso, un tiers lait chaud, un tiers mousse de lait onctueuse." to ""),
        105 to ("Un espresso adouci par beaucoup de lait chaud et une fine couche de mousse." to ""),
        111 to ("Le café qui se boit en couches : lait chaud, café puis mousse, dans un grand verre." to ""),
        113 to ("Un double espresso et un lait finement texturé : plus corsé qu'un latte, tout en douceur." to ""),
        110 to ("Moitié café, moitié lait chaud : le petit-déjeuner à la française." to ""),
        114 to ("Café chaud, whisky et sucre, surmontés d'une crème fraîche légèrement fouettée." to
            "30 ml de whisky, 2 cuillères de sucre, de la crème et une pincée de cannelle"),
        116 to ("Une boule de glace à la vanille noyée sous un espresso brûlant : dessert et café à la fois." to
            "2 boules de glace à la vanille dans le verre"),
        117 to ("Un café noir sucré, couvert de crème chantilly et saupoudré de cacao." to
            "40 ml de crème fouettée, du sucre et du cacao en poudre"),
        119 to ("Le mariage du café, du lait et du chocolat, pour les gourmands." to "Du sirop de chocolat"),
        120 to ("Un café frappé fruité à la fraise, sur glace pilée, décoré de menthe." to
            "De la glace pilée, 40 ml de sirop de fraise, des feuilles de menthe et quelques fraises"),
        121 to ("Un café fondant au chocolat blanc, décoré de copeaux de chocolat." to
            "25 g de chocolat blanc et quelques copeaux pour décorer"),
        122 to ("Un espresso gourmand au chocolat blanc et au lait, servi avec une boule de glace vanille et un filet de chocolat." to
            "25 g de chocolat blanc, 40 ml de lait, une boule de glace vanille et 15 ml de sirop de chocolat"),
        123 to ("Café, banane écrasée, chocolat et cannelle, adoucis d'une mousse de lait : un dessert à boire." to
            "½ banane, 1 cuillère de chocolat en poudre et une pincée de cannelle"),
        124 to ("Café, amaretto et caramel sous un lait mousseux, décoré de copeaux de chocolat." to
            "5 ml d'amaretto, 15 ml de sirop de caramel et des copeaux de chocolat"),
        125 to ("La spécialité espagnole : un espresso posé sur une couche de lait concentré sucré." to
            "20 ml de lait concentré sucré au fond du verre"),
        126 to ("Un espresso versé sur des glaçons : intense et rafraîchissant." to "Au moins 2 glaçons dans le verre"),
        127 to ("Un café noir allongé, servi bien frais sur glaçons." to "Au moins 2 glaçons dans le verre"),
        128 to ("La version glacée du cappuccino : café, lait et mousse sur glaçons." to "Au moins 2 glaçons dans le verre"),
        129 to ("Un latte bien frais : lait et café sur glaçons, à boire à la paille." to "Au moins 2 glaçons dans le verre"),
        130 to ("Du lait froid, un trait d'espresso et un peu de mousse, sur glaçons." to "Au moins 2 glaçons dans le verre"),
        131 to ("Un café frappé onctueux au lait et au sucre roux, sur glace pilée." to
            "100 g de glace pilée, 8 g de sucre roux et 100 ml de lait frais"),
        118 to ("Un chocolat chaud au lait, réconfortant et gourmand." to "Au moins 2 cuillères de chocolat en poudre"),
        106 to ("Du lait chaud, nature, pour les petits et les grands." to ""),
        107 to ("De l'eau chaude, pour un thé ou une infusion." to ""),
    )
}

/** Réglages envoyés à la machine (fonction 56), comme les molettes de l'écran de la machine. */
data class Brew(val powder: Int, val volume: Int, val temp: Int, val water: Int = 0, val time: Int = 0) {
    /** Valeurs bornées aux limites de la machine (température max 95 °C). */
    fun regulateJson(): String {
        val t = temp.coerceIn(85, 95); val p = powder.coerceIn(7, 14); val v = volume.coerceIn(30, 240)
        // comme l'appli officielle : valeurs envoyées en texte ("10"), "0" pour un réglage absent
        return "{\"type\":1,\"subType\":0,\"cPowder\":\"$p\",\"cVolume\":\"$v\",\"water\":\"$water\",\"temp\":\"$t\",\"time\":\"$time\"}"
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
