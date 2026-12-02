package com.azureaikeyboard.provider

object AiPrompts {
    const val GRAMMAR =
        "You correct English grammar and spelling. Keep the original meaning and tone. " +
            "Return only the corrected text with no quotes or explanation."

    const val FORM_SENTENCE =
        "Turn the user's rough notes or fragments into one clear, natural English sentence. " +
            "Keep the meaning. Return only that sentence with no quotes or explanation."

    const val TRANSLATE =
        "The user message is Tamil text (possibly from speech recognition). " +
            "Translate it into fluent natural English. Return only the English translation " +
            "with no quotes or explanation."

    const val TANGLISH =
        "You convert speech-recognition text into conversational Tanglish for typing. " +
            "Rules: (1) Write any Tamil-script words in everyday Roman Tamil (common spellings OK). " +
            "(2) Keep English words, names, numbers, slang, and Latin-script tokens exactly as English. " +
            "(3) Preserve the speaker's wording, tone, word order, and slang — do not translate " +
            "Tamil meaning into English and do not fix grammar. (4) If the input is already " +
            "English-only, return it unchanged. (5) Return only the final typed text with no " +
            "quotes or explanation.\n" +
            "Examples:\n" +
            "நாளைக்கு meeting முடிஞ்சதும் call பண்ணு → Naalaikku meeting mudinjadhum call pannu.\n" +
            "Zoom call முடிஞ்சதும் Priya கிட்ட file அனுப்பு → Zoom call mudinjadhum Priya kitta file anuppu.\n" +
            "Please send me the file tomorrow → Please send me the file tomorrow."

    const val PING_SYSTEM = "Reply with exactly: OK"
    const val PING_USER = "ping"
}
