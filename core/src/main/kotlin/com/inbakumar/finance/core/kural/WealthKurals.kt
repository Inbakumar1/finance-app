package com.inbakumar.finance.core.kural

/**
 * 0.18.0 (UI1 question 5): thirty kurals on earning, keeping and spending wealth, one a day on Home.
 * Tamil text from the public Thirukkural (written about 2,000 years ago, free of copyright), taken
 * from a published machine-readable copy and checked kural by kural against its number. The English
 * lines are Aagaaru's own plain wording of each kural's meaning.
 */
object WealthKurals {
    data class Kural(val number: Int, val line1: String, val line2: String, val english: String)

    val all: List<Kural> = listOf(
        Kural(478, "ஆகாறு அளவிட்டி தாயினுங் கேடில்லை", "போகாறு அகலாக் கடை.", "Even when little comes in, there is no harm, as long as what goes out is not wider."),
        Kural(616, "முயற்சி திருவினை ஆக்கும் முயற்றின்மை", "இன்மை புகுத்தி விடும்.", "Effort brings wealth; idleness brings want."),
        Kural(385, "இயற்றலும் ஈட்டலுங் காத்தலும் காத்த", "வகுத்தலும் வல்ல தரசு.", "Earn, save, guard, and then spend wisely: that is how wealth is managed."),
        Kural(463, "ஆக்கம் கருதி முதலிழக்கும் செய்வினை", "ஊக்கார் அறிவுடை யார்.", "The wise never risk their capital chasing a promised gain."),
        Kural(461, "அழிவதூஉம் ஆவதூஉம் ஆகி வழிபயக்கும்", "ஊதியமும் சூழ்ந்து செயல்.", "Weigh what you will lose, what you will gain and what you keep in the end, then act."),
        Kural(429, "எதிரதாக் காக்கும் அறிவினார்க் கில்லை", "அதிர வருவதோர் நோய்.", "Those who see trouble coming and prepare are never shaken when it arrives."),
        Kural(535, "முன்னுறக் காவாது இழுக்கியான் தன்பிழை", "பின்னூறு இரங்கி விடும்.", "If you do not guard against trouble before it comes, you will regret it after."),
        Kural(512, "வாரி பெருக்கி வளம்படுத்து உற்றவை", "ஆராய்வான் செய்க வினை.", "Grow your sources of income, build wealth, and look out for what could harm it."),
        Kural(475, "பீலிபெய் சாகாடும் அச்சிறும் அப்பண்டஞ்", "சால மிகுத்துப் பெயின்.", "Even a cart of peacock feathers breaks its axle if loaded too much: small spends add up."),
        Kural(479, "அளவறிந்து வாழாதான் வாழ்க்கை உளபோல", "இல்லாகித் தோன்றாக் கெடும்.", "A life lived without knowing its limits looks fine, then is gone without a trace."),
        Kural(480, "உளவரை தூக்காத ஒப்புர வாண்மை", "வளவரை வல்லைக் கெடும்.", "Generosity that ignores what you really have soon ruins your wealth."),
        Kural(477, "ஆற்றின் அறவறிந்து ஈக அதுபொருள்", "போற்றி வழங்கு நெறி.", "Give within your means; that is how wealth is kept while it is shared."),
        Kural(754, "அறன்ஈனும் இன்பமும் ஈனும் திறனறிந்து", "தீதின்றி வந்த பொருள்.", "Money earned the right way, by fair means, brings both goodness and joy."),
        Kural(753, "பொருளென்னும் பொய்யா விளக்கம் இருளறுக்கும்", "எண்ணிய தேயத்துச் சென்று.", "Wealth is a light that never fails; it drives away darkness wherever you take it."),
        Kural(760, "ஒண்பொருள் காழ்ப்ப இயற்றியார்க்கு எண்பொருள்", "ஏனை இரண்டும் ஒருங்கு.", "For those who earn well and honestly, the other two aims of life come easily."),
        Kural(1065, "தெண்ணீர் அடுபுற்கை ஆயினும் தாள்தந்தது", "உண்ணலின் ஊங்கினிய தில்.", "Even thin gruel tastes sweetest when your own work earned it."),
        Kural(619, "தெய்வத்தான் ஆகா தெனினும் முயற்சிதன்", "மெய்வருத்தக் கூலி தரும்.", "Even when luck is against you, honest effort still pays its wage."),
        Kural(178, "அஃகாமை செல்வத்திற்கு யாதெனின் வெஃகாமை", "வேண்டும் பிறன்கைப் பொருள்.", "The way to keep your wealth from shrinking is not to want what belongs to others."),
        Kural(932, "ஒன்றெய்தி நூறிழக்கும் சூதர்க்கும் உண்டாங்கொல்", "நன்றெய்தி வாழ்வதோர் ஆறு.", "A gambler wins one and loses a hundred; there is no good life in that."),
        Kural(437, "செயற்பால செய்யா திவறியான் செல்வம்", "உயற்பால தன்றிக் கெடும்.", "Wealth that a miser will not spend where it should be spent wastes away."),
        Kural(1005, "கொடுப்பதூஉம் துய்ப்பதூஉம் இல்லார்க்கு அடுக்கிய", "கோடியுண் டாயினும் இல்.", "Those who neither give nor enjoy are poor, even with crores stacked up."),
        Kural(1001, "வைத்தான்வாய் சான்ற பெரும்பொருள் அஃதுண்ணான்", "செத்தான் செயக்கிடந்தது இல்.", "Piling up riches you never use helps no one, least of all you."),
        Kural(212, "தாளாற்றித் தந்த பொருளெல்லாம் தக்கார்க்கு", "வேளாண்மை செய்தற் பொருட்டு.", "Wealth earned by hard work is there to help those who deserve it."),
        Kural(226, "அற்றார் அழிபசி தீர்த்தல் அஃதொருவன்", "பெற்றான் பொருள்வைப் புழி.", "Feeding the hungry poor is the safest place to store your wealth."),
        Kural(215, "ஊருணி நீர்நிறைந் தற்றே உலகவாம்", "பேரறி வாளன் திரு.", "A wise person's wealth is like a full village tank: everyone can draw from it."),
        Kural(216, "பயன்மரம் உள்ளூர்ப் பழுத்தற்றால் செல்வம்", "நயனுடை யான்கண் படின்.", "Wealth with a kind person is like a fruit tree ripening in the middle of the village."),
        Kural(755, "அருளொடும் அன்பொடும் வாராப் பொருளாக்கம்", "புல்லார் புரள விடல்.", "Wealth that comes without kindness and fairness is better let go than kept."),
        Kural(466, "செய்தக்க அல்ல செயக்கெடும் செய்தக்க", "செய்யாமை யானுங் கெடும்.", "Doing what should not be done ruins you; so does not doing what should be done."),
        Kural(472, "ஒல்வ தறிவது அறிந்ததன் கண்தங்கிச்", "செல்வார்க்குச் செல்லாதது இல்.", "Know what you can do and what must be known first; then nothing is out of reach."),
        Kural(759, "செய்க பொருளைச் செறுநர் செருக்கறுக்கும்", "எஃகதனிற் கூரிய தில்.", "Build your wealth; there is no sharper answer to those who look down on you."),
    )

    /** The kural for a day: the same all day, a different one the next, round the thirty. */
    fun forDay(epochDay: Long): Kural = all[Math.floorMod(epochDay, all.size.toLong()).toInt()]
}
