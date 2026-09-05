package com.cardify.app.domain.util

import android.util.LruCache
import com.cardify.app.data.local.AiSettingsHelper
import com.cardify.app.data.local.AiUsageTracker
import com.cardify.app.data.local.AiUsageType
import com.cardify.app.domain.model.LoyaltyCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class SearchMatchResult(
    val card: LoyaltyCard,
    val matchReason: String? = null,
    val isAiMatch: Boolean = false,
    val score: Int = 0
)

object CardSearchHelper {

    /**
     * Standard search matching all primary and new additional card fields:
     * title, barcodeValue, notes, categoryName, expiryDate, supportPhone, linkedPhone, website.
     */
    fun matchesStandard(card: LoyaltyCard, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true

        if (card.title.contains(trimmed, ignoreCase = true)) return true
        if (card.barcodeValue.contains(trimmed, ignoreCase = true)) return true
        if (card.notes.contains(trimmed, ignoreCase = true)) return true
        if (card.categoryName?.contains(trimmed, ignoreCase = true) == true) return true
        if (card.expiryDate?.contains(trimmed, ignoreCase = true) == true) return true
        if (card.supportPhone?.contains(trimmed, ignoreCase = true) == true) return true
        if (card.linkedPhone?.contains(trimmed, ignoreCase = true) == true) return true
        if (card.website?.contains(trimmed, ignoreCase = true) == true) return true

        // Clean digits matching for phone numbers (e.g. query "999" or "7999" matches "+7 (999) ...")
        val queryDigits = trimmed.filter { it.isDigit() }
        if (queryDigits.length >= 3) {
            val supportDigits = card.supportPhone?.filter { it.isDigit() }.orEmpty()
            if (supportDigits.contains(queryDigits)) return true
            val linkedDigits = card.linkedPhone?.filter { it.isDigit() }.orEmpty()
            if (linkedDigits.contains(queryDigits)) return true
        }

        return false
    }

    /**
     * Returns a human-readable snippet explaining where the standard match occurred
     * if it wasn't directly in the title or barcode number.
     */
    fun getStandardMatchReason(card: LoyaltyCard, query: String): String? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null
        if (card.title.contains(trimmed, ignoreCase = true) ||
            card.barcodeValue.contains(trimmed, ignoreCase = true)
        ) {
            return null
        }

        val isRu = java.util.Locale.getDefault().language == "ru"
        if (card.categoryName?.contains(trimmed, ignoreCase = true) == true) {
            return if (isRu) "Категория: ${card.categoryName}" else "Category: ${card.categoryName}"
        }
        if (card.notes.contains(trimmed, ignoreCase = true)) {
            val snippet = card.notes.take(30) + if (card.notes.length > 30) "…" else ""
            return if (isRu) "Заметка: $snippet" else "Note: $snippet"
        }
        if (card.expiryDate?.contains(trimmed, ignoreCase = true) == true) {
            return if (isRu) "Срок действия: ${card.expiryDate}" else "Expiry: ${card.expiryDate}"
        }
        if (card.supportPhone?.contains(trimmed, ignoreCase = true) == true) {
            return if (isRu) "Поддержка: ${card.supportPhone}" else "Support: ${card.supportPhone}"
        }
        if (card.linkedPhone?.contains(trimmed, ignoreCase = true) == true) {
            return if (isRu) "Привязанный телефон: ${card.linkedPhone}" else "Linked phone: ${card.linkedPhone}"
        }
        if (card.website?.contains(trimmed, ignoreCase = true) == true) {
            return if (isRu) "Сайт: ${card.website}" else "Website: ${card.website}"
        }

        val queryDigits = trimmed.filter { it.isDigit() }
        if (queryDigits.length >= 3) {
            val supportDigits = card.supportPhone?.filter { it.isDigit() }.orEmpty()
            if (supportDigits.contains(queryDigits)) {
                return if (isRu) "Поддержка: ${card.supportPhone}" else "Support: ${card.supportPhone}"
            }
            val linkedDigits = card.linkedPhone?.filter { it.isDigit() }.orEmpty()
            if (linkedDigits.contains(queryDigits)) {
                return if (isRu) "Привязанный телефон: ${card.linkedPhone}" else "Linked phone: ${card.linkedPhone}"
            }
        }

        return null
    }

    private fun normalize(text: String): String {
        return text.lowercase().replace('ё', 'е').trim()
    }

    // Common brand colloquial aliases, slang, and brand diminutives
    private val BRAND_SYNONYMS: Map<String, List<String>> = mapOf(
        "Пятёрочка" to listOf("пятерка", "пятерочка", "5ка", "пятка", "пятачок", "5-ка", "pyaterochka"),
        "Перекрёсток" to listOf("перек", "перекресток", "перекрест", "perekrestok"),
        "Магнит" to listOf("магнит", "магнит у дома", "магнит экстра", "магнит семейный", "magnit"),
        "Лента" to listOf("лента", "гиперлента", "мини лента", "минилента", "lenta"),
        "Ашан" to listOf("ашан", "auchan", "атак", "atak"),
        "SPAR" to listOf("спар", "spar", "евроспар", "eurospar"),
        "ВкусВилл" to listOf("вкусвил", "вкусвилл", "вв", "избенка", "избёнка", "vkusvill"),
        "Дикси" to listOf("дикси", "dixy"),
        "О'КЕЙ" to listOf("окей", "о'кей", "okey"),
        "Чижик" to listOf("чижик", "chizhik"),
        "Самокат" to listOf("самокат", "samokat"),
        "Азбука Вкуса" to listOf("азбука вкуса", "азбука", "av"),
        "Глобус" to listOf("глобус", "globus"),
        "Metro" to listOf("метро", "metro", "metro cash"),
        "Ярче" to listOf("ярче"),
        "Верный" to listOf("верный"),
        "Мираторг" to listOf("мираторг", "miratorg"),
        "Красное&Белое" to listOf("кб", "к&б", "красное белое", "красное и белое", "красное&белое", "красно белое", "краснобелое"),
        "Бристоль" to listOf("бристоль", "bristol"),
        "Fix Price" to listOf("фикс прайс", "фикс", "фикспрайс", "fix price", "fixprice"),
        "Монетка" to listOf("монетка"),
        "Мария-Ра" to listOf("мария ра", "мария-ра"),
        "Светофор" to listOf("светофор"),
        "Доброцен" to listOf("доброцен"),
        "Маяк" to listOf("маяк"),
        "Табрис" to listOf("табрис"),
        "Слата" to listOf("слата"),
        "Командор" to listOf("командор"),
        "Аллея" to listOf("аллея"),
        "Реми" to listOf("реми"),
        "Самбери" to listOf("самбери"),
        "Да!" to listOf("да!", "маркет да", "магазин да"),
        "Виктория" to listOf("виктория"),

        // Pharmacies
        "Ригла" to listOf("ригла", "rigla"),
        "Апрель" to listOf("апрель", "аптека апрель", "aprel"),
        "Здравсити" to listOf("здравсити", "zdravcity"),
        "Планета Здоровья" to listOf("планета здоровья"),
        "Горздрав" to listOf("горздрав", "gorzdrav"),
        "Еаптека" to listOf("еаптека", "е аптека", "eapteka", "сбер еаптека"),
        "Вита" to listOf("вита", "аптека вита", "vita"),
        "Доктор Столетов" to listOf("доктор столетов", "столетов"),
        "Неофарм" to listOf("неофарм", "neopharm"),
        "Столички" to listOf("столички", "аптека столички"),
        "Озерки" to listOf("озерки", "аптека озерки"),
        "36.6" to listOf("36.6", "36,6", "тридцать шесть и шесть"),
        "Максавит" to listOf("максавит"),
        "Живика" to listOf("живика"),
        "Фармленд" to listOf("фармленд"),
        "Асна" to listOf("асна"),
        "Будь Здоров" to listOf("будь здоров"),
        "Самсон Фарма" to listOf("самсон фарма", "самсон"),

        // Apparel & Shoes
        "Спортмастер" to listOf("спортмастер", "спорт мастер", "sportmaster"),
        "Zara" to listOf("zara", "зара"),
        "H&M" to listOf("h&m", "hm", "эйч энд эм"),
        "Gloria Jeans" to listOf("gloria jeans", "глория джинс", "глория", "gj"),
        "Lamoda" to listOf("lamoda", "ламода"),
        "Wildberries" to listOf("wildberries", "вайлдберриз", "вайлдбериз", "вб", "wb"),
        "Ozon" to listOf("ozon", "озон"),
        "Rendez-Vous" to listOf("rendez-vous", "rendez vous", "рандеву"),
        "Kari" to listOf("kari", "кари"),
        "Befree" to listOf("befree", "бифри"),
        "Zarina" to listOf("zarina", "зарина"),
        "Love Republic" to listOf("love republic", "лав репаблик"),
        "O'STIN" to listOf("ostin", "остин", "o'stin"),
        "Colin's" to listOf("colin's", "colins", "колинс"),
        "Mango" to listOf("mango", "манго"),
        "Henderson" to listOf("henderson", "хендерсон"),
        "Sela" to listOf("sela", "села"),
        "Incity" to listOf("incity", "инсити"),
        "Снежная Королева" to listOf("снежная королева", "снежка"),
        "Эконика" to listOf("эконика", "ekonika"),
        "Zolla" to listOf("zolla", "золла"),
        "Finn Flare" to listOf("finn flare", "фин флер", "финфлер"),
        "ТВОЁ" to listOf("твое", "твоё", "tvoe"),
        "Funday" to listOf("funday", "фандей"),
        "Sinsay" to listOf("sinsay", "синсей", "син"),
        "New Yorker" to listOf("new yorker", "нью йоркер"),
        "Ecco" to listOf("ecco", "экко"),
        "Geox" to listOf("geox", "геокс"),
        "Calzedonia" to listOf("calzedonia", "кальцедония"),
        "Intimissimi" to listOf("intimissimi", "интимиссими"),
        "DeFacto" to listOf("defacto", "дефакто"),
        "LC Waikiki" to listOf("lc waikiki", "вайкики"),

        // Beauty & Cosmetics
        "Золотое Яблоко" to listOf("золотое яблоко", "зя", "gold apple", "golden apple"),
        "Л'Этуаль" to listOf("лэтуаль", "летуаль", "л'этуаль", "letu", "лету"),
        "Рив Гош" to listOf("рив гош", "ривгош", "rive gauche"),
        "Улыбка Радуги" to listOf("улыбка радуги", "радуга"),
        "Подружка" to listOf("подружка", "podrygka"),
        "Иль де Ботэ" to listOf("иль де ботэ", "иль де боте", "ile de beaute"),
        "Sephora" to listOf("sephora", "сефора"),
        "Yves Rocher" to listOf("yves rocher", "ив роше"),
        "Lush" to listOf("lush", "лаш"),
        "The Body Shop" to listOf("the body shop", "боди шоп"),
        "Mixit" to listOf("mixit", "миксит"),
        "Natura Siberica" to listOf("natura siberica", "натура сиберика"),
        "Магнит Косметик" to listOf("магнит косметик", "косметик"),

        // Food & Cafes
        "Додо Пицца" to listOf("додо", "додо пицца", "dodo pizza", "dodo"),
        "Вкусно — и точка" to listOf("вкусно и точка", "вкусно — и точка", "вкусно", "мак", "макдоналдс", "mcdonalds", "макдак"),
        "Бургер Кинг" to listOf("бургер кинг", "бк", "burger king"),
        "Rostic's" to listOf("ростикс", "кфс", "kfc", "rostics", "ростик'с"),
        "Шоколадница" to listOf("шоколадница"),
        "Кофемания" to listOf("кофемания"),
        "Surf Coffee" to listOf("surf coffee", "серф кофе", "серф"),
        "Cofix" to listOf("cofix", "кофикс"),
        "Stars Coffee" to listOf("stars coffee", "старбакс", "starbucks", "старс кофе"),
        "Теремок" to listOf("теремок"),
        "Папа Джонс" to listOf("папа джонс", "papa johns"),
        "Тануки" to listOf("тануки"),
        "Якитория" to listOf("якитория"),
        "Tokio City" to listOf("токио сити", "tokio city", "токио"),
        "Чайхона" to listOf("чайхона", "чайхона №1"),
        "One Price Coffee" to listOf("one price coffee", "ван прайс"),
        "Буше" to listOf("буше", "bushe"),
        "Цех85" to listOf("цех85", "цех 85"),

        // Tech & Electronics
        "DNS" to listOf("dns", "днс"),
        "М.Видео" to listOf("мвидео", "м.видео", "м видео", "mvideo"),
        "Эльдорадо" to listOf("эльдорадо", "eldorado"),
        "Ситилинк" to listOf("ситилинк", "citilink"),
        "re:Store" to listOf("restore", "re:store", "рестор"),
        "Samsung" to listOf("samsung", "самсунг"),
        "Xiaomi" to listOf("xiaomi", "сяоми", "mi"),
        "Технопарк" to listOf("технопарк", "technopark"),
        "Холодильник.ру" to listOf("холодильник.ру", "холодильник", "holodilnik"),

        // Home & DIY
        "Лемана ПРО" to listOf("леруа", "леруа мерлен", "лемана", "лемана про", "леманапро", "leroy merlin", "lemana pro"),
        "ОБИ" to listOf("оби", "obi"),
        "Петрович" to listOf("петрович"),
        "Hoff" to listOf("хофф", "hoff"),
        "ИКЕА" to listOf("икеа", "ikea"),
        "Castorama" to listOf("касторама", "castorama"),
        "Максидом" to listOf("максидом", "maxidom"),
        "Бауцентр" to listOf("бауцентр", "baucenter"),
        "Askona" to listOf("аскона", "askona"),
        "ВсеИнструменты" to listOf("всеинструменты", "все инструменты", "vseinstrumenti"),

        // Gas & Auto
        "Лукойл" to listOf("лукойл", "lukoil"),
        "Газпромнефть" to listOf("газпромнефть", "газпром", "гпн", "g-drive", "opti"),
        "Роснефть" to listOf("роснефть", "rosneft"),
        "Татнефть" to listOf("татнефть", "tatneft"),
        "Тебойл" to listOf("тебойл", "teboil"),
        "Shell" to listOf("шелл", "shell"),
        "Нефтьмагистраль" to listOf("нефтьмагистраль"),
        "EKA" to listOf("ека", "eka"),
        "Трасса" to listOf("трасса"),

        // Books & Hobbies
        "Читай-город" to listOf("читай город", "читай-город", "читайгород"),
        "Буквоед" to listOf("буквоед"),
        "Лабиринт" to listOf("лабиринт"),
        "Комус" to listOf("комус"),
        "Леонардо" to listOf("леонардо"),

        // Children
        "Детский мир" to listOf("детский мир", "детмир", "detmir"),
        "Кораблик" to listOf("кораблик"),
        "Дочки-Сыночки" to listOf("дочки сыночки", "дочки-сыночки"),

        // Pets
        "Четыре Лапы" to listOf("четыре лапы", "4 лапы"),
        "Бетховен" to listOf("бетховен"),
        "Ле'Муррр" to listOf("лемуррр", "ле'муррр"),

        // Banking
        "Сбербанк" to listOf("сбер", "сбербанк", "sber", "sberbank", "спасибо", "сберспасибо"),
        "Т-Банк" to listOf("тинькофф", "тиньков", "tinkoff", "т-банк", "тбанк", "tbank"),
        "Альфа-Банк" to listOf("альфа", "альфабанк", "альфа-банк", "alfa")
    )

    data class ConceptInfo(
        val displayNameRu: String,
        val displayNameEn: String,
        val queryKeywords: List<String>,
        val categoryKeywords: List<String>,
        val brandKeywords: List<String>
    ) {
        val displayName: String
            get() = if (java.util.Locale.getDefault().language.equals("ru", ignoreCase = true)) {
                displayNameRu
            } else {
                displayNameEn
            }
    }

    private val SEMANTIC_CONCEPTS: List<ConceptInfo> = listOf(
        ConceptInfo(
            displayNameRu = "Продукты и супермаркеты",
            displayNameEn = "Groceries & Supermarkets",
            queryKeywords = listOf(
                // Russian
                "продукты", "еда", "супермаркет", "супермаркеты", "бакалея", "гастроном",
                "поесть", "кушать", "покушать", "пища", "мясо", "рыба", "молоко", "хлеб",
                "сыр", "овощи", "фрукты", "сладости", "напитки", "колбаса", "пекарня",
                "магазин продуктов", "продуктовый",
                // English & Foreign
                "groceries", "grocery", "food", "supermarket", "supermarkets", "market",
                "markets", "hypermarket", "bakery", "meat", "fish", "milk", "cheese",
                "bread", "fruit", "fruits", "vegetables", "drinks", "beverages", "snacks",
                "sweets", "eating", "eat", "convenience store", "store", "lebensmittel"
            ),
            categoryKeywords = listOf("продукты", "супермаркеты", "еда", "магазины", "groceries", "supermarket", "food"),
            brandKeywords = listOf(
                "пятерочка", "пятерочка", "перекресток", "магнит", "лента", "ашан", "spar",
                "спар", "вкусвилл", "дикси", "о'кей", "окей", "самокат", "чижик", "азбука вкуса",
                "глобус", "metro", "метро", "ярче", "верный", "мираторг", "бахетле", "красное&белое",
                "красное белое", "кб", "бристоль", "fix price", "фикс прайс", "монетка", "мария-ра",
                "светофор", "доброцен", "маяк", "табрис", "слата", "командор", "аллея", "реми",
                "самбери", "да!", "виктория", "атак", "eurospar", "евроспар",
                "walmart", "target", "costco", "aldi", "lidl", "trader joe's", "kroger", "tesco", "carrefour"
            )
        ),
        ConceptInfo(
            displayNameRu = "Аптеки и здоровье",
            displayNameEn = "Pharmacy & Health",
            queryKeywords = listOf(
                // Russian
                "аптека", "аптеки", "лекарство", "лекарства", "таблетки", "медицина",
                "здоровье", "витамины", "градусник", "капли", "спрей", "мазь", "бинты",
                "пластырь", "болею", "рецепт", "фарма", "фармацевтика", "линзы", "оптика",
                // English & Foreign
                "pharmacy", "pharmacies", "drugstore", "drugstores", "medicine", "medicines",
                "drugs", "pills", "health", "vitamins", "medical", "pharma", "first aid",
                "drops", "optics", "bandage", "prescription", "wellness", "apotheke", "chemists"
            ),
            categoryKeywords = listOf("аптеки", "здоровье", "медицина", "pharmacy", "health", "medicine", "wellness"),
            brandKeywords = listOf(
                "ригла", "апрель", "здравсити", "планета здоровья", "горздрав", "еаптека",
                "вита", "доктор столетов", "неофарм", "столички", "озерки", "36.6", "максавит",
                "живика", "фармленд", "асна", "будь здоров", "самсон фарма",
                "cvs", "walgreens", "boots", "rite aid"
            )
        ),
        ConceptInfo(
            displayNameRu = "Одежда и обувь",
            displayNameEn = "Clothes & Shoes",
            queryKeywords = listOf(
                // Russian
                "одежда", "обувь", "вещи", "гардероб", "мода", "платье", "куртка", "джинсы",
                "штаны", "брюки", "рубашка", "костюм", "пальто", "пуховик", "кроссовки",
                "кеды", "ботинки", "туфли", "босоножки", "белье", "носки", "шапка", "шарф",
                "свитер", "худи", "толстовка", "шорты", "юбка",
                // English & Foreign
                "clothes", "clothing", "apparel", "wear", "shoes", "footwear", "fashion",
                "wardrobe", "dress", "jacket", "jeans", "pants", "trousers", "shirt",
                "suit", "coat", "sneakers", "boots", "heels", "underwear", "socks",
                "hoodie", "sweater", "shorts", "skirt", "outfit", "t-shirt", "kleidung"
            ),
            categoryKeywords = listOf("одежда", "обувь", "одежда и обувь", "мода", "clothing", "clothes", "shoes", "fashion", "apparel"),
            brandKeywords = listOf(
                "спортмастер", "zara", "h&m", "hm", "gloria jeans", "глория джинс", "lamoda",
                "wildberries", "вайлдберриз", "вб", "ozon", "озон", "rendez-vous", "рандеву",
                "kari", "кари", "befree", "бифри", "zarina", "зарина", "love republic", "o'stin",
                "остин", "colin's", "колинс", "mango", "манго", "henderson", "хендерсон", "sela",
                "села", "incity", "снежная королева", "эконика", "zolla", "finn flare", "твое",
                "funday", "sinsay", "new yorker", "ecco", "geox", "calzedonia", "intimissimi",
                "defacto", "lc waikiki", "nike", "adidas", "puma", "uniqlo", "gap", "levi's"
            )
        ),
        ConceptInfo(
            displayNameRu = "Косметика и парфюмерия",
            displayNameEn = "Cosmetics & Beauty",
            queryKeywords = listOf(
                // Russian
                "косметика", "парфюм", "парфюмерия", "духи", "красота", "макияж", "уход",
                "крем", "помада", "тушь", "тени", "лак", "шампунь", "бальзам", "мыло",
                "маникюр", "дезодорант", "сыворотка", "маска",
                // English & Foreign
                "cosmetics", "perfume", "perfumery", "fragrance", "beauty", "makeup",
                "skincare", "skin care", "care", "cream", "lipstick", "mascara", "shampoo",
                "soap", "lotion", "serum", "haircare", "mask", "cologne", "parfum"
            ),
            categoryKeywords = listOf("красота", "косметика", "парфюмерия", "beauty", "cosmetics", "perfume"),
            brandKeywords = listOf(
                "золотое яблоко", "зя", "лэтуаль", "летуаль", "рив гош", "улыбка радуги",
                "подружка", "иль де ботэ", "sephora", "yves rocher", "ив роше", "lush",
                "the body shop", "mixit", "natura siberica", "магнит косметик",
                "ulta", "mac", "l'oreal", "loreal", "chanel", "dior"
            )
        ),
        ConceptInfo(
            displayNameRu = "Кафе и рестораны",
            displayNameEn = "Cafes & Restaurants",
            queryKeywords = listOf(
                // Russian
                "кафе", "ресторан", "рестораны", "фастфуд", "кофе", "кофейня", "пицца",
                "бургер", "бургеры", "перекус", "обед", "ужин", "завтрак", "доставка еды",
                "суши", "роллы", "шаурма", "чай", "десерт",
                // English & Foreign
                "cafe", "coffee", "restaurant", "restaurants", "fastfood", "fast food",
                "pizza", "burger", "burgers", "lunch", "dinner", "breakfast", "food delivery",
                "sushi", "rolls", "tea", "dessert", "bakery", "snack", "dining", "meal", "coffee shop"
            ),
            categoryKeywords = listOf("кафе", "рестораны", "кафе и рестораны", "фастфуд", "кофейни", "cafe", "restaurant", "restaurants", "coffee", "fast food"),
            brandKeywords = listOf(
                "додо", "вкусно — и точка", "вкусно и точка", "бургер кинг", "бк", "ростикс",
                "кфс", "kfc", "шоколадница", "кофемания", "surf coffee", "cofix", "stars coffee",
                "старбакс", "теремок", "папа джонс", "тануки", "якитория", "токио сити", "чайхона",
                "буше", "цех85", "starbucks", "mcdonald's", "mcdonalds", "subway", "domino's", "pizza hut"
            )
        ),
        ConceptInfo(
            displayNameRu = "Электроника и техника",
            displayNameEn = "Electronics & Tech",
            queryKeywords = listOf(
                // Russian
                "электроника", "техника", "бытовая техника", "гаджеты", "телефон", "смартфон",
                "ноутбук", "компьютер", "комп", "наушники", "телевизор", "холодильник",
                "стиралка", "пылесос", "айфон", "iphone", "apple", "планшет", "монитор",
                // English & Foreign
                "electronics", "tech", "technology", "gadgets", "gadget", "phone", "smartphone",
                "laptop", "computer", "pc", "headphones", "tv", "refrigerator", "apple",
                "iphone", "tablet", "monitor", "appliances", "home appliances", "audio", "camera"
            ),
            categoryKeywords = listOf("электроника", "техника", "бытовая техника", "electronics", "tech", "gadgets", "appliances"),
            brandKeywords = listOf(
                "dns", "днс", "мвидео", "м.видео", "эльдорадо", "ситилинк", "restore",
                "re:store", "samsung", "самсунг", "xiaomi", "сяоми", "технопарк", "холодильник",
                "best buy", "sony", "lg", "dell", "asus"
            )
        ),
        ConceptInfo(
            displayNameRu = "Дом и ремонт",
            displayNameEn = "Home & DIY",
            queryKeywords = listOf(
                // Russian
                "строительство", "ремонт", "дом", "дача", "инструменты", "мебель",
                "стройматериалы", "сад", "огород", "краска", "обои", "плитка", "сантехника",
                "двери", "сверло", "молоток", "диван", "кровать", "шкаф", "матрас",
                // English & Foreign
                "home", "diy", "repair", "tools", "furniture", "hardware", "renovation",
                "interior", "garden", "construction", "paint", "drill", "hammer", "sofa",
                "bed", "mattress", "decor", "home improvement"
            ),
            categoryKeywords = listOf("дом", "ремонт", "дом и ремонт", "строительство", "мебель", "home", "diy", "furniture", "repair", "hardware"),
            brandKeywords = listOf(
                "леруа", "леруа мерлен", "лемана", "лемана про", "оби", "obi", "петрович",
                "hoff", "хофф", "икеа", "ikea", "castorama", "максидом", "бауцентр", "аскона",
                "всеинструменты", "home depot", "lowe's"
            )
        ),
        ConceptInfo(
            displayNameRu = "АЗС и авто",
            displayNameEn = "Gas Stations & Auto",
            queryKeywords = listOf(
                // Russian
                "авто", "бензин", "азс", "заправка", "топливо", "дизель", "машина",
                "автозапчасти", "шины", "масло", "мойка", "газ",
                // English & Foreign
                "gas", "fuel", "gas station", "gasoline", "petrol", "car", "auto",
                "automobile", "diesel", "oil", "car wash", "tires", "refuel", "automotive",
                "tankstelle", "essence"
            ),
            categoryKeywords = listOf("авто", "азс", "заправки", "транспорт", "gas", "fuel", "auto", "transport"),
            brandKeywords = listOf(
                "лукойл", "газпромнефть", "газпром", "гпн", "роснефть", "татнефть",
                "тебойл", "teboil", "shell", "нефтьмагистраль", "ека", "трасса", "башнефть",
                "bp", "chevron", "exxon", "mobil", "total"
            )
        ),
        ConceptInfo(
            displayNameRu = "Спорт и фитнес",
            displayNameEn = "Sports & Fitness",
            queryKeywords = listOf(
                // Russian
                "спорт", "тренировки", "тренировка", "фитнес", "спортивное", "спортзал",
                "бассейн", "гантели", "тренажеры", "бег",
                // English & Foreign
                "sport", "sports", "fitness", "gym", "training", "workout", "pool",
                "running", "athletics", "exercise", "weights"
            ),
            categoryKeywords = listOf("спорт", "спортивные товары", "фитнес", "sport", "sports", "fitness"),
            brandKeywords = listOf(
                "спортмастер", "декатлон", "decathlon", "fitness house", "world class",
                "ddx", "street beat", "кант", "триал-спорт"
            )
        ),
        ConceptInfo(
            displayNameRu = "Книги и хобби",
            displayNameEn = "Books & Hobbies",
            queryKeywords = listOf(
                // Russian
                "книги", "канцелярия", "учеба", "чтение", "тетради", "ручки", "хобби",
                "настолки", "настольные игры", "игры", "творчество",
                // English & Foreign
                "books", "book", "stationery", "hobby", "reading", "manga", "comics",
                "games", "board games", "crafts", "art"
            ),
            categoryKeywords = listOf("книги", "хобби", "канцелярия", "books", "hobby"),
            brandKeywords = listOf(
                "читай-город", "читай город", "буквоед", "московский дом книги", "лабиринт",
                "комус", "леонардо", "hobby games", "barnes & noble"
            )
        ),
        ConceptInfo(
            displayNameRu = "Детские товары",
            displayNameEn = "Kids & Toys",
            queryKeywords = listOf(
                // Russian
                "дети", "детское", "игрушки", "малыш", "коляски", "подгузники", "детская одежда", "лего",
                // English & Foreign
                "kids", "children", "baby", "toys", "toddler", "diapers", "stroller", "lego"
            ),
            categoryKeywords = listOf("детские товары", "детское", "игрушки", "kids", "children", "baby", "toys"),
            brandKeywords = listOf(
                "детский мир", "детмир", "кораблик", "дочки-сыночки", "toy.ru"
            )
        ),
        ConceptInfo(
            displayNameRu = "Зоотовары",
            displayNameEn = "Pets & Animals",
            queryKeywords = listOf(
                // Russian
                "питомцы", "животные", "зоо", "зоомагазин", "кошка", "собака", "кот", "корм",
                // English & Foreign
                "pets", "pet", "dog", "cat", "vet", "pet food", "animals", "puppy", "kitten", "aquarium"
            ),
            categoryKeywords = listOf("зоотовары", "питомцы", "животные", "pets", "animals"),
            brandKeywords = listOf(
                "четыре лапы", "4 лапы", "бетховен", "лемуррр", "заповедник", "petco", "petsmart"
            )
        ),
        ConceptInfo(
            displayNameRu = "Банки и финансы",
            displayNameEn = "Banking & Finance",
            queryKeywords = listOf(
                // Russian
                "банк", "банки", "деньги", "карта", "кредит", "финансы", "вклад", "кешбэк", "кэшбэк",
                // English & Foreign
                "bank", "banks", "money", "card", "credit", "finance", "cashback", "banking"
            ),
            categoryKeywords = listOf("финансы", "банки", "bank", "finance"),
            brandKeywords = listOf(
                "сбер", "сбербанк", "т-банк", "тинькофф", "альфа-банк", "втб", "совкомбанк",
                "revolut", "chase", "paypal"
            )
        )
    )

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val m = s1.length
        val n = s2.length
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[m][n]
    }

    /**
     * Executes local smart AI search across cards using:
     * 1. Standard search fields (highest score)
     * 2. Colloquial brand synonyms / slang (e.g. "пятерка" -> "Пятёрочка", "перек" -> "Перекрёсток", "кб" -> "Красное&Белое")
     * 3. Semantic category and concept queries (e.g. "продукты", "аптека", "одежда", "заправка")
     * 4. Typo tolerance / fuzzy string distance for store titles
     */
    fun searchAi(cards: List<LoyaltyCard>, rawQuery: String): List<SearchMatchResult> {
        val query = normalize(rawQuery)
        if (query.isBlank()) return emptyList()

        val results = mutableListOf<SearchMatchResult>()
        val queryWords = query.split(Regex("[\\s,.-]+")).filter { it.isNotBlank() }

        for (card in cards) {
            val titleNorm = normalize(card.title)
            val categoryNorm = normalize(card.categoryName.orEmpty())
            val notesNorm = normalize(card.notes)

            // 1. Direct standard match
            if (matchesStandard(card, rawQuery)) {
                val reason = getStandardMatchReason(card, rawQuery)
                val baseScore = 1000 + (if (card.isFavorite) 50 else 0)
                results.add(SearchMatchResult(card, matchReason = reason, isAiMatch = false, score = baseScore))
                continue
            }

            var matched = false

            // 2. Check brand synonyms (e.g. user typed "пятерка", card is "Пятёрочка")
            for ((canonicalName, aliases) in BRAND_SYNONYMS) {
                val canonicalNorm = normalize(canonicalName)
                val isCardThisBrand = titleNorm.contains(canonicalNorm) ||
                        aliases.any { titleNorm.contains(normalize(it)) }

                if (isCardThisBrand) {
                    val queryMatchesAlias = aliases.any { alias ->
                        val aliasNorm = normalize(alias)
                        query == aliasNorm || queryWords.any { it == aliasNorm || (it.length >= 3 && aliasNorm.startsWith(it)) }
                    } || query == canonicalNorm || (query.length >= 3 && canonicalNorm.startsWith(query))

                    if (queryMatchesAlias) {
                        val score = 900 + (if (card.isFavorite) 30 else 0)
                        val isRu = java.util.Locale.getDefault().language == "ru"
                        results.add(
                            SearchMatchResult(
                                card = card,
                                matchReason = if (isRu) "Синоним: $canonicalName" else "Synonym: $canonicalName",
                                isAiMatch = true,
                                score = score
                            )
                        )
                        matched = true
                        break
                    }
                }
            }
            if (matched) continue

            // 3. Semantic concepts (e.g. user typed "продукты", card is "Перекрёсток" or category "Супермаркеты")
            for (concept in SEMANTIC_CONCEPTS) {
                val matchesConceptQuery = concept.queryKeywords.any { kw ->
                    val kwNorm = normalize(kw)
                    query == kwNorm || queryWords.any { w -> w == kwNorm || (w.length >= 4 && kwNorm.startsWith(w)) }
                }

                if (matchesConceptQuery) {
                    val cardInConcept = concept.categoryKeywords.any { catKw ->
                        categoryNorm.contains(normalize(catKw))
                    } || concept.brandKeywords.any { brKw ->
                        titleNorm.contains(normalize(brKw)) || notesNorm.contains(normalize(brKw))
                    }

                    if (cardInConcept) {
                        val score = 800 + (if (card.isFavorite) 20 else 0)
                        results.add(
                            SearchMatchResult(
                                card = card,
                                matchReason = concept.displayName,
                                isAiMatch = true,
                                score = score
                            )
                        )
                        matched = true
                        break
                    }
                }
            }
            if (matched) continue

            // 4. Fuzzy typo match on title words
            val cardTitleWords = titleNorm.split(Regex("[\\s,.-]+")).filter { it.isNotBlank() }
            for (qWord in queryWords) {
                if (qWord.length < 4) continue
                for (tWord in cardTitleWords) {
                    if (tWord.length < 4) continue
                    val maxLen = maxOf(qWord.length, tWord.length)
                    val dist = levenshteinDistance(qWord, tWord)
                    val isFuzzyMatch = (maxLen <= 5 && dist <= 1) || (maxLen > 5 && dist <= 2)
                    if (isFuzzyMatch) {
                        val score = 700 + (if (card.isFavorite) 10 else 0)
                        val isRu = java.util.Locale.getDefault().language == "ru"
                        results.add(
                            SearchMatchResult(
                                card = card,
                                matchReason = if (isRu) "Похоже на «${card.title}»" else "Similar to \"${card.title}\"",
                                isAiMatch = true,
                                score = score
                            )
                        )
                        matched = true
                        break
                    }
                }
                if (matched) break
            }
        }

        return results.sortedWith(
            compareByDescending<SearchMatchResult> { it.score }
                .thenByDescending { it.card.isFavorite }
                .thenBy { it.card.title.lowercase() }
        )
    }

    private val geminiSearchCache = object : LruCache<String, Map<Long, String>>(64) {}

    /**
     * Optional asynchronous semantic query to configured Gemini model.
     * Returns a map of Card ID -> match reason.
     */
    suspend fun queryGeminiSearch(
        query: String,
        cards: List<LoyaltyCard>
    ): Map<Long, String> = withContext(Dispatchers.IO) {
        if (!AiSettingsHelper.isAiSupported || !AiSettingsHelper.isAiEnabled.value) {
            return@withContext emptyMap()
        }
        val apiKey = AiSettingsHelper.apiKey.value.trim()
        if (apiKey.isBlank()) return@withContext emptyMap()
        val model = AiSettingsHelper.selectedModel.value.ifBlank { AiSettingsHelper.DEFAULT_GEMINI_MODEL }

        val normQuery = query.trim().lowercase()
        val cacheKey = "$normQuery|${cards.size}_${cards.sumOf { it.id }}"
        synchronized(geminiSearchCache) {
            val cached = geminiSearchCache.get(cacheKey)
            if (cached != null) {
                android.util.Log.d("CardSearchHelper", "queryGeminiSearch cache hit for: '$query' (0 tokens consumed)")
                return@withContext cached
            }
        }

        val isTokenSaver = AiSettingsHelper.isTokenSaverEnabled.value
        android.util.Log.d("CardSearchHelper", "queryGeminiSearch using model: $model (tokenSaver=$isTokenSaver) for query: '$query'")

        try {
            val urlString = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            val url = URL(urlString)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            val cardsPayload = if (isTokenSaver) {
                // Token Saver Mode: Compact list (saves ~80% input tokens per query compared to full JSON)
                cards.joinToString("\n") { c ->
                    val cat = if (!c.categoryName.isNullOrBlank()) " [${c.categoryName}]" else ""
                    "${c.id}: ${c.title}$cat"
                }
            } else {
                val cardsJsonArray = JSONArray()
                cards.forEach { card ->
                    val obj = JSONObject().apply {
                        put("id", card.id)
                        put("title", card.title)
                        if (!card.categoryName.isNullOrBlank()) put("category", card.categoryName)
                        if (card.notes.isNotBlank()) put("notes", card.notes)
                    }
                    cardsJsonArray.put(obj)
                }
                cardsJsonArray.toString()
            }

            val isRu = java.util.Locale.getDefault().language == "ru"
            val prompt = if (isTokenSaver) {
                """
                Query: "$query"
                Cards:
                $cardsPayload

                Task:
                Match query to cards logically across languages (e.g. English query -> Russian card).
                Return ONLY a JSON array: [{"id": <id>, "reason": "<1-3 words in ${if (isRu) "Russian" else "English"}>"}]
                If none match, return [].
                """.trimIndent()
            } else {
                """
                User query: "$query".
                Cards:
                $cardsPayload

                Task:
                Identify loyalty cards that logically match the user query (by category, brand synonym, goods/services sold, slang, or translation).
                IMPORTANT: The query may be in ANY language (e.g. English, Russian, Spanish, etc.) and cards may have titles or categories in Russian or other languages.
                Perform cross-lingual semantic matching. For example:
                - "groceries", "food", "supermarket" matches stores like "Пятёрочка", "Перекрёсток", "ВкусВилл", "Ашан", "Магнит".
                - "gas", "fuel", "petrol" matches gas stations like "Лукойл", "Газпромнефть", "Роснефть", "Татнефть".
                - "clothes", "apparel", "shoes", "fashion" matches fashion stores like "Спортмастер", "Gloria Jeans", "Zara".
                - "pharmacy", "medicine", "drugs" matches pharmacies like "Аптека", "Ригла", "Здравсити", "Планета Здоровья".
                - "coffee", "cafe", "food delivery", "restaurant" matches "Додо", "Вкусно и точка", "Шоколадница", "Бургер Кинг".

                Return ONLY a JSON array of objects:
                [{"id": <id>, "reason": "<short 1-3 word reason in ${if (isRu) "Russian" else "English"}>"}]
                If no cards match, return empty array [].
                """.trimIndent()
            }

            val requestJson = JSONObject().apply {
                val contents = JSONArray().apply {
                    val contentObj = JSONObject().apply {
                        val parts = JSONArray().apply {
                            put(JSONObject().apply { put("text", prompt) })
                        }
                        put("parts", parts)
                    }
                    put(contentObj)
                }
                put("contents", contents)
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.1)
                    put("responseMimeType", "application/json")
                })
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val responseString = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = JSONObject(responseString)
                val candidates = root.optJSONArray("candidates")
                val firstCandidate = candidates?.optJSONObject(0)
                val content = firstCandidate?.optJSONObject("content")
                val parts = content?.optJSONArray("parts")
                val text = parts?.optJSONObject(0)?.optString("text") ?: "[]"

                val cleanJson = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                val resultArray = JSONArray(cleanJson)

                // Track AI search token usage
                try {
                    val usageMetadata = root.optJSONObject("usageMetadata")
                    val pTokens = usageMetadata?.optLong("promptTokenCount") ?: 0L
                    val cTokens = usageMetadata?.optLong("candidatesTokenCount") ?: 0L
                    val tTokens = usageMetadata?.optLong("totalTokenCount") ?: (pTokens + cTokens)

                    AiUsageTracker.recordUsage(
                        type = AiUsageType.SEARCH,
                        model = model,
                        provider = AiSettingsHelper.selectedProvider.value,
                        promptTokens = if (pTokens > 0L) pTokens else (prompt.length / 4).coerceAtLeast(1).toLong(),
                        candidateTokens = if (cTokens > 0L) cTokens else (text.length / 4).coerceAtLeast(1).toLong(),
                        totalTokens = if (tTokens > 0L) tTokens else ((prompt.length + text.length) / 4).coerceAtLeast(2).toLong(),
                        queryOrDetails = query
                    )
                } catch (_: Exception) { }
                val map = mutableMapOf<Long, String>()
                val fallbackReason = if (isRu) "ИИ совпадение" else "AI match"
                for (i in 0 until resultArray.length()) {
                    val item = resultArray.getJSONObject(i)
                    val id = item.optLong("id")
                    val reason = item.optString("reason", fallbackReason)
                    if (id != 0L) {
                        map[id] = reason
                    }
                }
                synchronized(geminiSearchCache) {
                    geminiSearchCache.put(cacheKey, map)
                }
                map
            } else {
                val errText = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                android.util.Log.w("CardSearchHelper", "queryGeminiSearch error: HTTP ${connection.responseCode}, model=$model, body=$errText")
                emptyMap()
            }
        } catch (e: Throwable) {
            android.util.Log.w("CardSearchHelper", "queryGeminiSearch exception for model=$model: ${e.message}")
            emptyMap()
        }
    }
}
