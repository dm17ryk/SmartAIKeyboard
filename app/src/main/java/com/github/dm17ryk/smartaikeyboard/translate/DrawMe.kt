package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.llm.ChatFormat

/**
 * "Draw me a rose" (#217, part 3): the word typed picks an emoji, which the keyboard draws large with the
 * phone's own emoji font and turns into art with [PictureArt]. A small model draws ASCII art badly, so it
 * never draws: at most it picks the emoji when [TABLE] has no word for the request. Pure, so it can be
 * tested; the drawing itself is EmojiPicture's.
 *
 * What is asked for, in the text before the cursor (or the selection):
 * - After a "draw" verb ("draw me a rose", "нарисуй мне кота", "צייר לי חתול"): the words after it. The
 *   request starts at the verb (or at a "please" or "can you" before it).
 * - Otherwise the last word, or the last two when they name one thing ("ice cream"), or a typed emoji.
 *
 * Words are looked up without case (and "ё" as "е"), with simple English plurals ("roses", "puppies") and
 * Russian endings ("розу", "кошки", "котом") and Hebrew's "the" and "and" ("החתול").
 */
object DrawMe {
    /** How a request found its emoji, as the debug log names it. */
    enum class Found(val log: String) {
        TYPED("typed"),
        TABLE("table"),
        /** The keyboard's emoji hints for the typed language (assets/emoji/<lang>.txt). */
        HINTS("hints"),
        MODEL("model"),
        NONE("none"),
    }

    /**
     * A request in a text: [query] is what is asked for (the words after the verb, or the last word), and
     * [start] is where the request starts in the text (it runs to the end); [emoji] is null when nothing
     * matched ([found] is then [Found.NONE]).
     */
    data class Request(val query: String, val start: Int, val emoji: String?, val found: Found)

    /** How much text before the cursor is read for a request. */
    const val LOOKBACK = 80
    /** The longest query given to the model or shown in a note. */
    const val MAX_QUERY = 40

    /** The words that start a request: "draw me a rose". */
    private val VERBS = setOf(
        "draw", "paint", "sketch",
        "нарисуй", "нарисуйте", "нарисуй-ка", "нарисуйка", "нарисовать", "рисуй", "рисуйте", "изобрази", "изобразите",
        "צייר", "ציירי", "תצייר", "תציירי", "לצייר",
    )

    /** Words around a request that are not the thing asked for. */
    private val FILLERS = setOf(
        "me", "us", "a", "an", "the", "some", "please", "pls", "plz", "for", "of",
        "мне", "нам", "пожалуйста", "плиз", "-ка", "ка",
        "לי", "לנו", "את", "בבקשה",
    )

    /** Words that may come just before the verb and belong to the request: "please draw", "can you draw". */
    private val LEADS = setOf("please", "pls", "can", "could", "would", "you", "пожалуйста", "можешь", "можете", "ты", "вы", "בבקשה")

    /** The longest name in [TABLE], in words. */
    private const val MAX_PHRASE = 3

    /**
     * Russian noun endings tried when a word is not in the table, longest first; the last, none, is for
     * plurals without one ("роз", "собак").
     */
    private val RU_ENDINGS = listOf("ами", "ями", "ах", "ях", "ов", "ев", "ей", "ом", "ем", "ой", "ою", "ам", "ям", "а", "я", "у", "ю", "ы", "и", "е", "о", "ь", "")
    /** What a Russian stem may end with in the table: "кошк" + "а". */
    private val RU_REFILLS = listOf("", "а", "я", "о", "е", "ь", "й", "ы", "и")
    private const val MIN_STEM = 2

    /** Hebrew one-letter prefixes: "the", "and", "and the". */
    private val HE_PREFIXES = listOf("וה", "ה", "ו")

    private fun e(emoji: String, vararg words: String) = words.map { it to emoji }

    /** Word -> emoji, as written: [TABLE]. DrawMeTest checks that no word is in it twice. */
    internal val WORDS: List<Pair<String, String>> = listOf(
        // Flowers and plants
        e("🌹", "rose", "роза", "розочка", "ורד", "וורד"),
        e("🌷", "tulip", "тюльпан", "צבעוני"),
        e("🌻", "sunflower", "подсолнух", "подсолнечник", "חמנייה", "חמניה"),
        e("🌸", "blossom", "sakura", "cherry blossom", "сакура", "פריחה"),
        e("🌼", "flower", "daisy", "цветок", "цветочек", "цветы", "ромашка", "פרח"),
        e("🌵", "cactus", "кактус", "קקטוס"),
        e("🌳", "tree", "дерево", "деревце", "עץ"),
        e("🌲", "fir", "spruce", "pine", "ель", "сосна"),
        e("🎄", "christmas tree", "xmas tree", "елка", "елочка", "новогодняя елка"),
        e("🌴", "palm", "palm tree", "пальма", "דקל"),
        e("🍀", "clover", "shamrock", "клевер", "תלתן"),
        e("🍁", "leaf", "maple", "maple leaf", "клен", "лист", "листок", "листик", "עלה"),
        e("🍄", "mushroom", "гриб", "грибок", "פטרייה", "פטריה"),
        // Animals
        e("🐱", "cat", "kitty", "kitten", "кот", "кошка", "котик", "котенок", "кошечка", "кошек", "киса", "חתול", "חתולה"),
        e("🐶", "dog", "puppy", "doggy", "собака", "собачка", "пес", "пса", "щенок", "песик", "כלב", "כלבה"),
        e("🐭", "mouse", "мышь", "мышка", "עכבר"),
        e("🐰", "rabbit", "bunny", "hare", "кролик", "заяц", "зайчик", "зайка", "ארנב", "ארנבת"),
        e("🦊", "fox", "лиса", "лисица", "лисичка", "שועל"),
        e("🐻", "bear", "медведь", "медвежонок", "мишка", "דוב"),
        e("🧸", "teddy", "teddy bear", "плюшевый мишка", "דובי"),
        e("🐼", "panda", "панда", "פנדה"),
        e("🐨", "koala", "коала", "קואלה"),
        e("🐯", "tiger", "тигр", "тигренок", "נמר"),
        e("🦁", "lion", "лев", "льва", "львенок", "אריה"),
        e("🐮", "cow", "корова", "коровка", "פרה"),
        e("🐷", "pig", "piggy", "свинья", "свинка", "поросенок", "חזיר"),
        e("🐸", "frog", "лягушка", "лягушонок", "צפרדע"),
        e("🐵", "monkey", "обезьяна", "обезьянка", "קוף"),
        e("🐔", "chicken", "hen", "курица", "курочка", "תרנגולת"),
        e("🐧", "penguin", "пингвин", "פינגווין"),
        e("🐦", "bird", "птица", "птичка", "ציפור"),
        e("🦉", "owl", "сова", "совенок", "ינשוף"),
        e("🦄", "unicorn", "единорог", "חד קרן"),
        e("🐴", "horse", "pony", "лошадь", "лошадка", "конь", "пони", "סוס"),
        e("🐝", "bee", "пчела", "пчелка", "דבורה"),
        e("🦋", "butterfly", "бабочка", "פרפר"),
        e("🐞", "ladybug", "ladybird", "божья коровка", "פרת משה רבנו"),
        e("🐌", "snail", "улитка", "חילזון"),
        e("🐢", "turtle", "tortoise", "черепаха", "черепашка", "צב"),
        e("🐍", "snake", "змея", "נחש"),
        e("🐙", "octopus", "осьминог", "תמנון"),
        e("🐟", "fish", "рыба", "рыбка", "דג"),
        e("🐬", "dolphin", "дельфин", "דולפין"),
        e("🐳", "whale", "кит", "לווייתן"),
        e("🦈", "shark", "акула", "כריש"),
        e("🦀", "crab", "краб", "סרטן"),
        e("🐘", "elephant", "слон", "слоник", "פיל"),
        e("🦒", "giraffe", "жираф"),
        e("🦓", "zebra", "зебра", "זברה"),
        e("🐑", "sheep", "lamb", "овца", "овечка", "барашек", "כבשה", "כבש"),
        e("🐐", "goat", "коза", "козел", "עז"),
        e("🦆", "duck", "утка", "уточка", "ברווז"),
        e("🦢", "swan", "лебедь", "ברבור"),
        e("🦖", "dinosaur", "dino", "t-rex", "trex", "динозавр", "דינוזאור"),
        e("🐉", "dragon", "дракон", "דרקון"),
        e("🦔", "hedgehog", "еж", "ежик", "קיפוד"),
        e("🐿️", "squirrel", "белка", "белочка", "סנאי"),
        e("🐺", "wolf", "волк", "волчонок", "זאב"),
        e("🦌", "deer", "олень", "צבי"),
        e("🐹", "hamster", "хомяк", "хомячок", "אוגר"),
        e("🕷️", "spider", "паук", "паучок", "עכביש"),
        e("🐜", "ant", "муравей", "נמלה"),
        // Food and drink
        e("☕", "coffee", "кофе", "קפה"),
        e("🍵", "tea", "чай", "чаек", "תה"),
        e("🍰", "cake", "пирожное", "עוגה"),
        e("🎂", "birthday", "birthday cake", "торт", "тортик", "день рождения", "יום הולדת"),
        e("🍕", "pizza", "пицца", "פיצה"),
        e("🍔", "burger", "hamburger", "бургер", "гамбургер", "המבורגר"),
        e("🍟", "fries", "french fries", "картошка фри", "фри", "צ'יפס"),
        e("🌭", "hot dog", "hotdog", "хот-дог", "хотдог", "נקניקייה"),
        e("🍦", "ice cream", "icecream", "мороженое", "мороженка", "גלידה"),
        e("🍩", "donut", "doughnut", "пончик", "סופגנייה", "סופגניה"),
        e("🍪", "cookie", "biscuit", "печенье", "печенька", "עוגייה", "עוגיה"),
        e("🍫", "chocolate", "шоколад", "шоколадка", "שוקולד"),
        e("🍬", "candy", "sweet", "конфета", "конфетка", "сладости", "סוכרייה", "סוכריה"),
        e("🍭", "lollipop", "леденец", "чупа-чупс", "סוכרייה על מקל"),
        e("🍯", "honey", "мед", "דבש"),
        e("🍎", "apple", "яблоко", "яблочко", "תפוח"),
        e("🍐", "pear", "груша", "אגס"),
        e("🍌", "banana", "банан", "בננה"),
        e("🍓", "strawberry", "клубника", "клубничка", "земляника", "תות"),
        e("🍒", "cherry", "вишня", "вишенка", "черешня", "דובדבן"),
        e("🍉", "watermelon", "арбуз", "אבטיח"),
        e("🍇", "grapes", "grape", "виноград", "ענבים"),
        e("🍋", "lemon", "лимон", "לימון"),
        e("🍊", "orange", "tangerine", "mandarin", "апельсин", "мандарин", "תפוז", "קלמנטינה"),
        e("🍍", "pineapple", "ананас", "אננס"),
        e("🥕", "carrot", "морковь", "морковка", "גזר"),
        e("🍅", "tomato", "помидор", "томат", "עגבנייה", "עגבניה"),
        e("🥑", "avocado", "авокадо", "אבוקדו"),
        e("🍞", "bread", "хлеб", "батон", "לחם"),
        e("🥐", "croissant", "круассан", "קרואסון"),
        e("🧀", "cheese", "сыр", "גבינה"),
        e("🥚", "egg", "яйцо", "ביצה"),
        e("🍣", "sushi", "суши", "סושי"),
        e("🍜", "noodles", "ramen", "лапша", "рамен", "נודלס"),
        e("🍷", "wine", "вино", "יין"),
        e("🍺", "beer", "пиво", "בירה"),
        e("🥂", "champagne", "cheers", "шампанское", "שמפניה"),
        // Things
        e("🎁", "gift", "present", "подарок", "подарочек", "מתנה"),
        e("🎈", "balloon", "шарик", "воздушный шарик", "воздушный шар", "בלון"),
        e("🎉", "party", "праздник", "вечеринка", "מסיבה"),
        e("🎃", "pumpkin", "halloween", "jack-o-lantern", "тыква", "хэллоуин", "דלעת"),
        e("👻", "ghost", "призрак", "привидение", "רוח רפאים"),
        e("💀", "skull", "череп", "גולגולת"),
        e("🤖", "robot", "робот", "רובוט"),
        e("👽", "alien", "инопланетянин", "пришелец", "חייזר"),
        e("🛸", "ufo", "flying saucer", "нло"),
        e("🚀", "rocket", "ракета", "טיל"),
        e("✈️", "plane", "airplane", "aeroplane", "самолет", "самолетик", "מטוס"),
        e("🚗", "car", "машина", "машинка", "автомобиль", "מכונית"),
        e("🚲", "bike", "bicycle", "велосипед", "велик", "אופניים"),
        e("🚂", "train", "поезд", "паровоз", "רכבת"),
        e("🚌", "bus", "автобус", "אוטובוס"),
        e("⛵", "boat", "sailboat", "лодка", "парусник", "кораблик", "סירה"),
        e("🚢", "ship", "корабль", "ספינה", "אונייה"),
        e("⚓", "anchor", "якорь", "עוגן"),
        e("🏠", "house", "home", "дом", "домик", "בית"),
        e("🏰", "castle", "замок", "дворец", "טירה"),
        e("⛺", "tent", "палатка", "אוהל"),
        e("⛄", "snowman", "снеговик", "איש שלג"),
        e("❄️", "snow", "snowflake", "снег", "снежинка", "שלג"),
        e("☀️", "sun", "sunny", "солнце", "солнышко", "שמש"),
        e("🌙", "moon", "луна", "месяц", "полумесяц", "ירח"),
        e("⭐", "star", "звезда", "звездочка", "כוכב"),
        e("🌈", "rainbow", "радуга", "קשת"),
        e("☁️", "cloud", "облако", "облачко", "туча", "тучка", "ענן"),
        e("⚡", "lightning", "thunder", "bolt", "молния", "гроза", "ברק"),
        e("🔥", "fire", "flame", "огонь", "огня", "пламя", "костер", "אש"),
        e("💧", "drop", "water", "капля", "капелька", "вода", "טיפה", "מים"),
        e("🌊", "sea", "ocean", "море", "океан", "волна", "ים"),
        e("🌍", "earth", "world", "globe", "planet", "земля", "мир", "планета", "глобус", "עולם", "כדור הארץ"),
        e("☂️", "umbrella", "зонт", "зонтик", "מטרייה", "מטריה"),
        e("❤️", "heart", "love", "сердце", "сердечко", "любовь", "לב", "אהבה"),
        e("💔", "broken heart", "разбитое сердце", "לב שבור"),
        e("💎", "diamond", "gem", "jewel", "алмаз", "бриллиант", "יהלום"),
        e("👑", "crown", "корона", "כתר"),
        e("💍", "ring", "кольцо", "колечко", "טבעת"),
        e("🎸", "guitar", "гитара", "גיטרה"),
        e("🎹", "piano", "пианино", "рояль", "פסנתר"),
        e("🎻", "violin", "скрипка", "כינור"),
        e("🥁", "drum", "барабан", "תוף"),
        e("🎵", "music", "note", "музыка", "нота", "מוזיקה", "תו"),
        e("⚽", "football", "soccer", "ball", "футбол", "мяч", "мячик", "כדור", "כדורגל"),
        e("🏀", "basketball", "баскетбол", "כדורסל"),
        e("🎮", "game", "video game", "gamepad", "joystick", "игра", "джойстик", "משחק"),
        e("📷", "camera", "фотоаппарат", "камера", "מצלמה"),
        e("📱", "phone", "smartphone", "mobile", "телефон", "смартфон", "טלפון"),
        e("💻", "laptop", "computer", "компьютер", "ноутбук", "מחשב"),
        e("⏰", "clock", "alarm", "alarm clock", "часы", "будильник", "שעון"),
        e("⏳", "hourglass", "песочные часы", "שעון חול"),
        e("📚", "book", "books", "книга", "книжка", "книги", "ספר", "ספרים"),
        e("✏️", "pencil", "карандаш", "עיפרון", "עפרון"),
        e("✂️", "scissors", "ножницы", "מספריים"),
        e("💡", "idea", "lamp", "bulb", "light bulb", "лампа", "лампочка", "идея", "נורה", "רעיון"),
        e("🔑", "key", "ключ", "ключик", "מפתח"),
        e("🎀", "bow", "ribbon", "бант", "бантик"),
        e("👓", "glasses", "очки", "משקפיים"),
        e("🎩", "hat", "top hat", "шляпа", "шляпка", "כובע"),
        e("👕", "shirt", "t-shirt", "tshirt", "футболка", "рубашка", "חולצה"),
        e("👗", "dress", "платье", "платьице", "שמלה"),
        e("👟", "shoe", "sneaker", "кроссовок", "кроссовки", "ботинок", "туфля", "נעל", "נעליים"),
        e("🏆", "trophy", "cup", "кубок", "приз", "גביע"),
        e("🎯", "target", "bullseye", "мишень", "цель", "מטרה"),
        e("🧩", "puzzle", "пазл", "головоломка", "פאזל"),
        e("🎲", "dice", "die", "кубик", "игральный кубик", "קובייה", "קוביה"),
        e("🕯️", "candle", "свеча", "свечка", "свечи", "נר"),
        e("🔔", "bell", "колокол", "колокольчик", "פעמון"),
        e("✉️", "envelope", "mail", "письмо", "конверт", "מכתב", "מעטפה"),
        e("⚔️", "sword", "swords", "меч", "חרב"),
        e("🛡️", "shield", "щит", "מגן"),
        e("🧲", "magnet", "магнит", "מגנט"),
        e("🪐", "saturn", "сатурн", "שבתאי"),
        // Faces and people
        e("😀", "smile", "smiley", "happy", "улыбка", "смайлик", "смайл", "חיוך"),
        e("😢", "sad", "cry", "tear", "грусть", "грустный", "слеза", "слезы", "עצוב"),
        e("😎", "cool", "sunglasses", "крутой"),
        e("😡", "angry", "anger", "злой", "злость", "כועס"),
        e("😴", "sleep", "sleepy", "сон", "спать", "שינה"),
        e("😘", "kiss", "поцелуй", "поцелуйчик", "נשיקה"),
        e("👍", "like", "thumbs up", "ok", "okay", "лайк", "класс", "לייק"),
        e("👋", "hello", "hi", "bye", "привет", "пока", "שלום", "היי"),
        e("🙏", "thanks", "thank you", "спасибо", "תודה"),
        e("💩", "poop", "какашка", "קקי"),
        e("👶", "baby", "малыш", "ребенок", "младенец", "תינוק"),
        e("🎅", "santa", "santa claus", "дед мороз", "санта", "סנטה"),
        e("🧙", "wizard", "волшебник", "маг", "колдун", "קוסם"),
        e("🧜", "mermaid", "русалка", "русалочка", "בת ים"),
        e("👸", "princess", "принцесса", "נסיכה"),
        e("🤴", "prince", "принц", "נסיך"),
        e("🦸", "superhero", "hero", "супергерой", "герой", "גיבור על"),
    ).flatten()

    /**
     * Word -> emoji (#217): common things people ask to draw, in English, Russian and Hebrew. Hand-written;
     * every emoji is one emoji (DrawMeTest checks it). Keys are as [normalize] writes them.
     */
    val TABLE: Map<String, String> = WORDS.toMap()

    /** A few words the table knows, offered when a request finds nothing; in the request's alphabet. */
    fun suggestions(query: String): List<String> = when {
        query.any { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' } -> listOf("роза", "кот", "сердце", "солнце", "ёлка")
        query.any { it in 'א'..'ת' } -> listOf("ורד", "חתול", "לב", "שמש", "עץ")
        else -> listOf("rose", "cat", "heart", "sun", "tree")
    }

    /** Lower case, "ё" as "е", and no straight or curly apostrophes at the ends. */
    fun normalize(word: String): String =
        word.lowercase().replace('ё', 'е').trim('\'', '’', '`')

    /** The emoji for one word or name ("rose", "розу", "ice cream"), or null. */
    fun lookup(word: String): String? {
        val w = normalize(word)
        if (w.isEmpty()) return null
        TABLE[w]?.let { return it }
        return when {
            w.any { it in 'а'..'я' } -> russian(w)
            w.any { it in 'א'..'ת' } -> hebrew(w)
            else -> english(w)
        }
    }

    private fun english(w: String): String? {
        val forms = buildList {
            if (w.endsWith("'s")) add(w.dropLast(2))
            if (w.endsWith("ies")) add(w.dropLast(3) + "y")
            if (w.endsWith("ves")) add(w.dropLast(3) + "f")
            if (w.endsWith("es")) add(w.dropLast(2))
            if (w.endsWith("s")) add(w.dropLast(1))
        }
        // "his" is not two "hi".
        return forms.filter { it.length >= MIN_SINGULAR }.firstNotNullOfOrNull { TABLE[it] }
    }

    private const val MIN_SINGULAR = 3

    private fun russian(w: String): String? {
        for (ending in RU_ENDINGS) {
            if (!w.endsWith(ending)) continue
            val stem = w.dropLast(ending.length)
            if (stem.length < MIN_STEM) continue
            RU_REFILLS.firstNotNullOfOrNull { TABLE[stem + it] }?.let { return it }
        }
        return null
    }

    private fun hebrew(w: String): String? = HE_PREFIXES
        .filter { w.startsWith(it) && w.length - it.length >= 2 }
        .firstNotNullOfOrNull { TABLE[w.substring(it.length)] }

    /** [closed]: punctuation follows the word ("you." in "Thank you. Draw me a rose"): a request never reaches back over it. */
    private data class Token(val text: String, val start: Int, val closed: Boolean = false) {
        val word = normalize(text)
    }

    /** The text's words with where each starts, without punctuation around them ("rose!" -> "rose"). */
    private fun tokens(text: String): List<Token> {
        val out = ArrayList<Token>()
        for (m in Regex("\\S+").findAll(text)) {
            val raw = m.value
            val from = raw.indexOfFirst { !isPunctuation(it) }
            if (from < 0) {
                // Punctuation on its own ("you . Draw"): it may end the word before it.
                if (endsSentence(raw) && out.isNotEmpty()) out[out.lastIndex] = out.last().copy(closed = true)
                continue
            }
            val to = raw.indexOfLast { !isPunctuation(it) }
            // Punctuation before the word ("you .Draw") may end the word before it too.
            if (endsSentence(raw.substring(0, from)) && out.isNotEmpty()) out[out.lastIndex] = out.last().copy(closed = true)
            out += Token(raw.substring(from, to + 1), m.range.first + from, closed = endsSentence(raw.substring(to + 1)))
        }
        return out
    }

    /** A sentence ends here; a comma does not end one ("Please, draw me a rose" is one request). */
    private fun endsSentence(punctuation: String) = punctuation.any { it in ".!?…" }

    /** Whether the words [from]..[to] run on without punctuation between them. */
    private fun unbroken(words: List<Token>, from: Int, to: Int) = (from until to).none { words[it].closed }

    private fun isPunctuation(c: Char) = c in ".,!?:;\"«»„“”()[]{}…"

    /**
     * The request at the end of [text], or null when there is nothing to draw (no words). [hint] is the
     * keyboard's emoji hint for a word (or null), tried when the table has none.
     */
    fun parse(text: String, hint: (String) -> String? = { null }): Request? {
        val tokens = tokens(text)
        if (tokens.isEmpty()) return null
        // Only the last sentence is the request, so nothing it replaces reaches into the sentence before:
        // "I like to draw. rose" asks for a rose, and "I bought a rose. Please" for nothing.
        val sentence = (tokens.lastIndex - 1 downTo 0).firstOrNull { tokens[it].closed }?.plus(1) ?: 0
        val all = tokens.subList(sentence, tokens.size)
        val verb = all.indexOfLast { it.word in VERBS }
        return if (verb >= 0) afterVerb(all, verb, hint) else lastWords(all, hint)
    }

    /** "draw me a big red rose": the words after the verb; the request starts at the verb, or at the lead before it. */
    private fun afterVerb(all: List<Token>, verb: Int, hint: (String) -> String?): Request? {
        var first = verb
        // "please draw me": the lead belongs to the request; "Thank you. Draw me": "you." ends a sentence.
        while (first > 0 && all[first - 1].word in LEADS && !all[first - 1].closed) first--
        val start = all[first].start
        val words = all.subList(verb + 1, all.size).filter { it.word !in FILLERS }
        if (words.isEmpty()) return Request("", start, null, Found.NONE)
        val query = words.joinToString(" ") { it.text }.take(MAX_QUERY)
        typed(words)?.let { return Request(query, start, it, Found.TYPED) }
        // The whole request ("ice cream"), then each name in it from the end ("a big red rose" -> "rose").
        for (end in words.indices.reversed()) {
            for (n in minOf(MAX_PHRASE, end + 1) downTo 1) {
                lookup(phrase(words, end - n + 1, end))?.let { return Request(query, start, it, Found.TABLE) }
            }
        }
        for (w in words.asReversed()) validHint(hint, w.text)?.let { return Request(query, start, it, Found.HINTS) }
        return Request(query, start, null, Found.NONE)
    }

    /** No verb: the last word, or the last two or three when they name one thing; the request starts there. */
    private fun lastWords(all: List<Token>, hint: (String) -> String?): Request? {
        var end = all.size - 1
        while (end > 0 && all[end].word in FILLERS) end--
        val last = all[end]
        singleEmoji(last.text)?.let { return Request(last.text, last.start, it, Found.TYPED) }
        for (n in minOf(MAX_PHRASE, end + 1) downTo 1) {
            val from = end - n + 1
            if (!unbroken(all, from, end)) continue // a name does not run across sentences
            lookup(phrase(all, from, end))?.let { return Request(phrase(all, from, end), all[from].start, it, Found.TABLE) }
        }
        val query = last.text.take(MAX_QUERY)
        validHint(hint, last.text)?.let { return Request(query, last.start, it, Found.HINTS) }
        return Request(query, last.start, null, Found.NONE)
    }

    private fun phrase(words: List<Token>, from: Int, to: Int) = (from..to).joinToString(" ") { words[it].text }

    /** One emoji typed as the request ("draw me 🌹"). */
    private fun typed(words: List<Token>): String? = if (words.size == 1) singleEmoji(words[0].text) else null

    private fun validHint(hint: (String) -> String?, word: String): String? = hint(word)?.let { singleEmoji(it) }

    // ------------------------------------------------------------------ one emoji

    private const val ZWJ = 0x200D
    private const val VS15 = 0xFE0E
    private const val VS16 = 0xFE0F
    private const val KEYCAP = 0x20E3
    private const val TAG_END = 0xE007F

    private fun isRegional(cp: Int) = cp in 0x1F1E6..0x1F1FF
    private fun isSkinTone(cp: Int) = cp in 0x1F3FB..0x1F3FF
    private fun isTag(cp: Int) = cp in 0xE0020..0xE007E
    private fun isKeycapBase(cp: Int) = cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code

    /**
     * Emoji (Unicode's Emoji property) whose base sits outside the blocks below: © ® ‼ ⁉ ™ ℹ Ⓜ 〰 〽 ㊗ ㊙.
     * The keycap bases (digits, # and *) are handled on their own.
     */
    private val OTHER_EMOJI_BASES = setOf(0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139, 0x24C2, 0x3030, 0x303D, 0x3297, 0x3299)

    /** A code point that is a picture on its own: the emoji blocks, the symbol blocks emoji come from, and the rest. */
    private fun isPictographic(cp: Int) = when {
        isRegional(cp) || isSkinTone(cp) -> false
        cp in 0x1F000..0x1FAFF -> true
        cp in 0x2190..0x21FF || cp in 0x2300..0x23FF || cp in 0x25A0..0x25FF -> true
        cp in 0x2600..0x27BF || cp in 0x2900..0x297F || cp in 0x2B00..0x2BFF -> true
        cp in OTHER_EMOJI_BASES -> true
        else -> false
    }

    /**
     * [text] (spaces around it aside) when it is exactly one emoji, or null. One emoji may be a sequence:
     * a flag (two regional letters, or a tag sequence), a keycap, an emoji with a skin tone or a
     * presentation selector, and several of these joined by zero-width joiners (a family, an astronaut).
     * Text, or two emoji, is not one emoji.
     */
    fun singleEmoji(text: String): String? {
        val s = text.trim()
        if (s.isEmpty()) return null
        val cps = s.codePoints().toArray()
        var i = element(cps, 0)
        while (i in 1 until cps.size && cps[i] == ZWJ) i = element(cps, i + 1)
        return if (i == cps.size) s else null
    }

    /** The end of the emoji element at [at] in [cps], or -1 when none starts there. */
    private fun element(cps: IntArray, at: Int): Int {
        if (at < 0 || at >= cps.size) return -1
        val cp = cps[at]
        if (isRegional(cp)) return if (at + 1 < cps.size && isRegional(cps[at + 1])) at + 2 else -1
        var i = at + 1
        if (isKeycapBase(cp)) {
            if (i < cps.size && cps[i] == VS16) i++
            return if (i < cps.size && cps[i] == KEYCAP) i + 1 else -1
        }
        if (!isPictographic(cp)) return -1
        if (i < cps.size && (cps[i] == VS16 || cps[i] == VS15)) i++
        if (i < cps.size && isSkinTone(cps[i])) i++
        if (i < cps.size && isTag(cps[i])) {
            while (i < cps.size && isTag(cps[i])) i++
            return if (i < cps.size && cps[i] == TAG_END) i + 1 else -1
        }
        return i
    }

    // ------------------------------------------------------------------ the model's pick

    /** The longest answer the model may write: one emoji is a few tokens. */
    const val MODEL_MAX_TOKENS = 16

    private const val SYSTEM = "You pick one emoji that pictures a thing. You answer with the emoji only: no words, no quotes."

    /** The prompt that asks the model for one emoji for [query]; the query is cut to one short line. */
    fun modelPrompt(format: ChatFormat, query: String): String {
        val thing = query.replace(Regex("\\s+"), " ").trim().take(MAX_QUERY)
        return format.prompt(SYSTEM, "Thing: $thing\nEmoji:")
    }

    /** The emoji in the model's [answer] when it is exactly one emoji (quotes and a final dot aside), or null. */
    fun modelAnswer(answer: String): String? =
        singleEmoji(answer.trim().trim('"', '\'', '`', '.', '“', '”', '«', '»').trim())

    // ------------------------------------------------------------------ the emoji as a picture

    /** Pixels less opaque than this are outside the emoji when it is cropped. */
    private const val SEEN = 0.05f
    /**
     * The brightness an emoji's darkest and lightest parts get. Neither is black or white, so every part
     * of the emoji gets some ink, inverted too: a yellow sun still shows as a shape.
     */
    const val EMOJI_DARKEST = 0.1f
    const val EMOJI_LIGHTEST = 0.7f

    /**
     * An emoji drawn on a transparent bitmap ([raw]) as a picture for [PictureArt]: cropped to the emoji,
     * and with its own levels set so every part of it shows: its darkest part at [EMOJI_DARKEST], its
     * lightest at [EMOJI_LIGHTEST] (a one-color emoji is all darkest). The transparent space around it
     * stays blank. Null when nothing was drawn.
     */
    fun emojiPicture(raw: Luma): Luma? {
        val alpha = raw.alpha ?: FloatArray(raw.values.size) { 1f }
        var left = raw.width
        var right = -1
        var top = raw.height
        var bottom = -1
        for (y in 0 until raw.height) for (x in 0 until raw.width) {
            if (alpha[y * raw.width + x] < SEEN) continue
            left = minOf(left, x)
            right = maxOf(right, x)
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
        }
        if (right < 0) return null
        val w = right - left + 1
        val h = bottom - top + 1
        val values = FloatArray(w * h)
        val cropped = FloatArray(w * h)
        var lo = 1f
        var hi = 0f
        for (y in 0 until h) for (x in 0 until w) {
            val from = (y + top) * raw.width + x + left
            values[y * w + x] = raw.values[from]
            cropped[y * w + x] = alpha[from]
            if (alpha[from] >= 0.5f) {
                lo = minOf(lo, raw.values[from])
                hi = maxOf(hi, raw.values[from])
            }
        }
        val span = hi - lo
        for (i in values.indices) {
            val light = if (span > FLAT) ((values[i] - lo) / span).coerceIn(0f, 1f) else 0f
            values[i] = EMOJI_DARKEST + light * (EMOJI_LIGHTEST - EMOJI_DARKEST)
        }
        return Luma(w, h, values, cropped, fixedLevels = true)
    }

    /** An emoji with fewer levels than this is one flat color: all of it gets full ink. */
    private const val FLAT = 0.02f
}
