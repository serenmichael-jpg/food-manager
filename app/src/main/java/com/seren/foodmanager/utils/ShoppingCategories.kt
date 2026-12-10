package com.seren.foodmanager.utils

/**
 * Reparti del supermercato per la lista della spesa, nell'ordine in cui vengono mostrati.
 * Il reparto di un articolo viene salvato nel campo `category` di ShoppingItem.
 * Se un articolo è in "Altro" (o vuoto, es. importato da ricetta/menu) il reparto viene
 * indovinato dal nome solo per la visualizzazione, senza modificare i dati salvati.
 */
object ShoppingCategories {

    const val OTHER = "Altro"

    data class Category(val name: String, val emoji: String, val keywords: List<String>)

    val all: List<Category> = listOf(
        Category(
            "Frutta e verdura", "🥦", listOf(
                "mela", "mele", "pera", "pere", "banan", "aranc", "limon", "mandarin", "clementin", "fragol",
                "uva", "kiwi", "ananas", "pesca", "pesche", "albicocc", "ciliegi", "anguria", "melone", "frutti di bosco",
                "mirtill", "lampon", "avocado", "pompelm", "fichi", "prugn", "susin", "cachi", "melagran",
                "insalata", "lattuga", "rucola", "spinaci", "bietol", "cavol", "verza", "broccol", "cavolfior",
                "zucchin", "zucca", "melanzan", "peperon", "pomodor", "pomodorin", "cetriol", "carot", "sedano",
                "cipoll", "scalogn", "porro", "porri", "aglio", "patat", "funghi", "fungo", "champignon",
                "asparag", "carciof", "finocchi", "radicchi", "indivia", "scarola", "fagiolin", "piselli freschi",
                "basilico", "prezzemol", "rosmarino", "salvia", "menta", "timo", "erba cipollina", "zenzero",
                "verdur", "frutta", "ravanell", "rapa", "cime di rapa", "barbabietol", "songino", "valerian", "germogli"
            )
        ),
        Category(
            "Carne e pesce", "🥩", listOf(
                "carne", "manzo", "vitell", "maiale", "pollo", "tacchin", "agnello", "coniglio", "macinat",
                "salsicc", "bistecc", "fettin", "petto di", "cosce", "hamburger", "polpett", "arrosto", "spezzatino",
                "pancetta", "guanciale", "prosciutt", "salame", "mortadell", "bresaola", "speck", "wurstel", "würstel",
                "affettat", "cotechino", "lonza", "coppa",
                "pesce", "salmone", "tonno fresco", "merluzz", "baccal", "orata", "branzin", "spigola", "sogliol",
                "gamber", "scampi", "cozze", "vongole", "calamar", "seppi", "polpo", "acciugh", "alici", "sgombro",
                "pesce spada", "frutti di mare", "trota", "platessa"
            )
        ),
        Category(
            "Latticini e uova", "🧀", listOf(
                "latte", "yogurt", "burro", "panna", "formagg", "parmigian", "grana", "pecorino", "mozzarell",
                "ricotta", "mascarpone", "stracchino", "gorgonzola", "fontina", "provola", "scamorza", "emmental",
                "asiago", "taleggio", "burrata", "stracciatella", "philadelphia", "spalmabile", "fiocchi di latte",
                "uovo", "uova", "albume", "kefir", "besciamella"
            )
        ),
        Category(
            "Pane e prodotti da forno", "🥖", listOf(
                "pane", "panino", "panini", "baguette", "focaccia", "piadin", "pancarr", "pan carrè", "grissin",
                "cracker", "fette biscottate", "taralli", "brioche", "cornett", "croissant", "pangrattato",
                "pan grattato", "tortill", "wrap", "pasta sfoglia", "pasta brisé", "pasta frolla", "pizza"
            )
        ),
        Category(
            "Dispensa", "🥫", listOf(
                "pasta", "spaghett", "penne", "fusill", "rigaton", "tagliatell", "lasagn", "gnocch", "riso",
                "farro", "orzo", "quinoa", "couscous", "cous cous", "farina", "zucchero", "sale", "pepe", "olio",
                "aceto", "passata", "pelati", "polpa di pomodoro", "concentrato", "legumi", "ceci", "lenticchi",
                "fagioli", "piselli", "mais", "tonno", "sgombro in scatola", "olive", "capperi", "sottaceti",
                "biscott", "cereali", "fiocchi d'avena", "avena", "muesli", "marmellat", "confettur", "miele",
                "nutella", "crema spalmabile", "cioccolat", "cacao", "caffè", "caffe", "tè", "the ", "tisana",
                "camomilla", "brodo", "dado", "lievito", "spezie", "curry", "paprika", "cannella", "noce moscata",
                "origano", "maionese", "ketchup", "senape", "salsa", "pesto", "sugo", "frutta secca", "noci",
                "mandorle", "nocciole", "pinoli", "pistacchi", "arachidi", "uvetta", "semi", "amido", "maizena",
                "vanillin", "pan di spagna", "savoiardi", "crackers", "patatine", "snack", "budino", "gelatina"
            )
        ),
        Category(
            "Surgelati", "🧊", listOf(
                "surgelat", "congelat", "gelato", "ghiaccio", "bastoncini", "spinaci surgelati", "minestrone surgelato"
            )
        ),
        Category(
            "Bevande", "🥤", listOf(
                "acqua", "vino", "birra", "succo", "succhi", "aranciata", "coca", "bibit", "tè freddo",
                "spumante", "prosecco", "liquore", "bevand", "latte di soia", "latte di mandorla", "bevanda vegetale",
                "sciroppo", "energy drink", "gassosa", "chinotto"
            )
        ),
        Category(
            "Casa e igiene", "🧴", listOf(
                "detersiv", "sapone", "shampoo", "balsamo", "bagnoschiuma", "dentifricio", "spazzolin", "carta igienica",
                "scottex", "carta da cucina", "tovagliol", "fazzolett", "sacchetti", "sacchi", "pellicola",
                "alluminio", "carta forno", "spugn", "candeggina", "ammorbident", "deodorante", "assorbent",
                "pannolin", "rasoi", "cotton fioc", "dischetti", "crema", "anticalcare", "sgrassatore", "brillantante",
                "pastiglie lavastoviglie", "lavastoviglie", "piatti di carta", "bicchieri", "stuzzicadenti", "lampadin",
                "pile", "batterie", "cibo per", "croccantini", "lettiera"
            )
        ),
        Category(OTHER, "🛒", emptyList())
    )

    val names: List<String> = all.map { it.name }

    private val byName = all.associateBy { it.name }

    fun emojiFor(category: String): String = byName[category]?.emoji ?: "🛒"

    /** Posizione del reparto nell'ordine di visualizzazione (sconosciuti prima di "Altro"). */
    fun orderOf(category: String): Int {
        val idx = names.indexOf(category)
        return if (idx >= 0) idx else names.size - 1
    }

    /** Indovina il reparto dal nome dell'articolo. Restituisce [OTHER] se non trova nulla. */
    fun guess(name: String): String {
        val n = " " + name.trim().lowercase() + " "
        if (n.isBlank()) return OTHER
        // Prima i surgelati/bevande (più specifici: "spinaci surgelati", "latte di soia"),
        // poi la parola chiave più lunga trovata vince.
        var best: Pair<String, Int>? = null
        for (cat in all) {
            for (kw in cat.keywords) {
                if (n.contains(kw)) {
                    val score = kw.length + if (cat.name == "Surgelati") 100 else 0
                    if (best == null || score > best.second) best = cat.name to score
                }
            }
        }
        return best?.first ?: OTHER
    }

    /** Reparto da mostrare: quello salvato se scelto, altrimenti quello indovinato dal nome. */
    fun displayCategory(savedCategory: String, name: String): String {
        val saved = savedCategory.trim()
        return if (saved.isNotEmpty() && saved != OTHER) saved else guess(name)
    }
}
