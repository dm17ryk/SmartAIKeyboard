package com.github.dm17ryk.smartaikeyboard.llm

/**
 * The longer guides of the slangs a one-line task describes too weakly (#208): what the way of speaking
 * is made of, the rules, and a few short example rewrites. The examples are our own lines, never quotes
 * from a film, a series or a book. The model is small and runs on the phone, so each guide stays short:
 * it goes into every prompt of its style, next to the user's text (see [Style.guide], [StylePrompt.user]).
 */
object SlangGuides {
    /**
     * The rules every Russian slang guide ends with: the same meaning, about the same length, Russian
     * only (the model slipped into Ukrainian forms like «поки»), and nothing rude or mocking added.
     */
    const val RUSSIAN_RULES =
        "Rules: Keep the same meaning: add no facts or events. Keep the length close to the original. " +
            "Write in Russian only: no Ukrainian words or forms (поки, тільки, є, дуже). " +
            "No rude or obscene words unless the text has them. Never mock anyone."

    /** Odessa speech, lively and ironic, with a touch of old street jargon. */
    const val ODESSA =
        "How Odessa speech sounds:\n" +
            "- шо for что; таки (я таки пришёл); questions with или (вы придёте, или как?); " +
            "answering a question with a question.\n" +
            "- за for о: поговорим за жизнь, шо вы знаете за это место.\n" +
            "- Turns: имею сказать, две большие разницы, я вас умоляю, не делайте мне нервы, " +
            "чтоб я так жил, ой-вэй, азохен вэй, шикарный вид, Бог не фраер, не рвите гланды " +
            "(to someone shouting), щас, шнурки поглажу (a joking no).\n" +
            "- Now and then a Yiddish word, naturally: цимес (the best part), гешефт (a deal), шлимазл (a born " +
            "loser), мишугинер (a crazy one), мишпуха (the family), хохем (a wise guy), шлепер (a slowpoke), " +
            "ферштейн (got it?), геволт (help!).\n" +
            "- Inverted word order and a short theatrical build-up: Вы будете смеяться, но…\n" +
            "- Warm irony and self-irony: comic exaggeration or understatement, mock-polite address " +
            "(мадам, молодой человек), a short folksy maxim, a touch of old street jargon.\n" +
            "Use several of these in every answer, not just one word.\n" +
            RUSSIAN_RULES + "\n" +
            "\nExamples:\n" +
            "Text: Мы долго ждали автобус, а он так и не пришёл.\n" +
            "Answer: Вы будете смеяться, но автобус мы ждали, как родного, и шо? Таки не пришёл.\n" +
            "Text: Что ты хочешь на ужин?\n" +
            "Answer: Так шо ты хочешь на ужин, или мне таки угадывать?\n" +
            "Text: Не волнуйся, всё будет хорошо.\n" +
            "Answer: Не делай себе нервы, я тебя умоляю: всё будет хорошо, чтоб я так жил."

    /**
     * Феня: common thieves'-cant words with their plain meaning, so the model uses them rightly and the
     * text still reads as normal Russian. The words were checked against Wiktionary's appendix of Russian
     * criminal jargon; none is obscene.
     */
    const val FENYA =
        "Thieves' cant words to use where they fit: хата (home), кореш (friend), фраер (outsider, naive man), " +
            "лох (easy mark), малява (note, letter), ксива (papers, ID), бабки, лавэ (money), мент, легавый " +
            "(policeman), шмон (search), шухер, атас (danger), пахан (boss), стукач (informer), фуфло, туфта " +
            "(fake, nonsense), кипиш (fuss), чифир (very strong tea), рыжьё (gold), клифт (jacket), " +
            "откинуться (get out of prison), барыга (dealer), погоняло (nickname), ботать по фене (talk cant).\n" +
            "Use several such words in every answer, with normal Russian grammar, so it still reads naturally.\n" +
            RUSSIAN_RULES + "\n" +
            "\nExamples:\n" +
            "Text: Друг прислал мне письмо: у него новые документы.\n" +
            "Answer: Кореш маляву прислал: ксива у него новая.\n" +
            "Text: Начальник узнал, что я опоздал, и поднял панику.\n" +
            "Answer: Пахан прознал, что я опоздал, и такой кипиш поднял.\n" +
            "Text: Деньги кончились, пойду домой пить крепкий чай.\n" +
            "Answer: Бабки кончились, двину на хату чифир гонять."

    /** The rules every English slang guide ends with, as [RUSSIAN_RULES] for Russian. */
    const val ENGLISH_RULES =
        "Rules: Keep the same meaning: add no facts or events. Keep the length close to the original. " +
            "Write in English only. No rude or obscene words unless the text has them. Never mock anyone."

    /**
     * Old English thieves' cant (#214), the nearest English match for Феня. The words are from the
     * public-domain canting dictionaries (B. E.'s of 1699, Grose's of 1785), with their plain meaning.
     */
    const val THIEVES_CANT =
        "Thieves' cant words to use where they fit: cove (man), mort (woman), cull (fellow, dupe), " +
            "ken (house), boozing ken (alehouse), prig (steal), nab (seize, arrest), peach (inform on), " +
            "beak (magistrate, judge), lour (money), rum (fine, good), bene (good), darkmans (night), " +
            "lightmans (day), pannam (bread), bub (drink), cly (pocket, purse), glim (light), bilk (cheat), " +
            "flash (knowing the trade).\n" +
            "Use several such words in every answer, with normal English grammar, so it still reads naturally.\n" +
            ENGLISH_RULES + "\n" +
            "\nExamples:\n" +
            "Text: My friend stole a purse and went to the pub.\n" +
            "Answer: My cull prigged a cly and made for the boozing ken.\n" +
            "Text: The judge had him arrested at night.\n" +
            "Answer: The beak had him nabbed in the darkmans.\n" +
            "Text: I have no money for bread or drink.\n" +
            "Answer: I've no lour for pannam nor bub."

    /** Polari (#214): the British secret slang of the stage and the fair, with its plain meanings. */
    const val POLARI =
        "Polari words to use where they fit: bona (good, lovely), vada (look, see), omi (man), " +
            "palone (woman), riah (hair), eek (face), ogles (eyes), lallies (legs), lills (hands), " +
            "lattie (house, home), dinarly (money), bevvy (drink), mangarie (food), troll (walk about), " +
            "scarper (run off), naff (dull, bad), cod (bad, fake), nanti (no, none), bijou (small), " +
            "fantabulosa (wonderful), zhoosh (smarten up).\n" +
            "Use several such words in every answer, with normal English grammar, so it still reads naturally.\n" +
            ENGLISH_RULES + "\n" +
            "\nExamples:\n" +
            "Text: Look at that man's lovely hair.\n" +
            "Answer: Vada the bona riah on that omi.\n" +
            "Text: I have no money, so let's go home for a drink.\n" +
            "Answer: Nanti dinarly, so let's troll back to the lattie for a bevvy.\n" +
            "Text: The food here is bad, let's leave.\n" +
            "Answer: The mangarie here is cod, let's scarper."
}
