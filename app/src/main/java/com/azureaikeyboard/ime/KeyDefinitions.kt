package com.azureaikeyboard.ime

enum class KeyType {
    CHARACTER,
    SHIFT,
    DELETE,
    SYMBOLS,
    ABC,
    SPACE,
    ENTER,
    PERIOD,
    GLOBE,
    SPACER
}

data class KeySpec(
    val type: KeyType,
    val label: String,
    val output: String = label,
    val weight: Float = 1f,
    val special: Boolean = false
)

object KeyDefinitions {

    /**
     * Gboard-like English layout:
     * numbers always visible, then QWERTY, then bottom action row.
     */
    val letters: List<List<KeySpec>> = listOf(
        "1234567890".map { KeySpec(KeyType.CHARACTER, it.toString()) },
        "qwertyuiop".map { KeySpec(KeyType.CHARACTER, it.toString()) },
        listOf(KeySpec(KeyType.SPACER, "", weight = 0.55f)) +
            "asdfghjkl".map { KeySpec(KeyType.CHARACTER, it.toString()) } +
            listOf(KeySpec(KeyType.SPACER, "", weight = 0.55f)),
        listOf(
            KeySpec(KeyType.SHIFT, "⇧", weight = 1.45f, special = true)
        ) + "zxcvbnm".map { KeySpec(KeyType.CHARACTER, it.toString()) } + listOf(
            KeySpec(KeyType.DELETE, "⌫", weight = 1.45f, special = true)
        ),
        listOf(
            KeySpec(KeyType.SYMBOLS, "!#1", weight = 1.35f, special = true),
            KeySpec(KeyType.GLOBE, "🌐", weight = 1.1f, special = true),
            KeySpec(KeyType.CHARACTER, ",", special = true),
            KeySpec(KeyType.SPACE, "English", weight = 4.4f, special = true),
            KeySpec(KeyType.PERIOD, ".", special = true),
            KeySpec(KeyType.ENTER, "↵", weight = 1.35f, special = true)
        )
    )

    val symbols: List<List<KeySpec>> = listOf(
        "1234567890".map { KeySpec(KeyType.CHARACTER, it.toString()) },
        listOf("@", "#", "$", "%", "&", "-", "+", "(", ")", "/").map {
            KeySpec(KeyType.CHARACTER, it)
        },
        listOf("*", "\"", "'", ":", ";", "!", "?", "_", "=", "\\").map {
            KeySpec(KeyType.CHARACTER, it)
        },
        listOf(
            KeySpec(KeyType.SHIFT, "⇧", weight = 1.45f, special = true),
            KeySpec(KeyType.CHARACTER, "<"),
            KeySpec(KeyType.CHARACTER, ">"),
            KeySpec(KeyType.CHARACTER, "["),
            KeySpec(KeyType.CHARACTER, "]"),
            KeySpec(KeyType.CHARACTER, "{"),
            KeySpec(KeyType.CHARACTER, "}"),
            KeySpec(KeyType.DELETE, "⌫", weight = 1.45f, special = true)
        ),
        listOf(
            KeySpec(KeyType.ABC, "ABC", weight = 1.35f, special = true),
            KeySpec(KeyType.GLOBE, "🌐", weight = 1.1f, special = true),
            KeySpec(KeyType.CHARACTER, ",", special = true),
            KeySpec(KeyType.SPACE, "English", weight = 4.4f, special = true),
            KeySpec(KeyType.CHARACTER, ".", special = true),
            KeySpec(KeyType.ENTER, "↵", weight = 1.35f, special = true)
        )
    )
}
