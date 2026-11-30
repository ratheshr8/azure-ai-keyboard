package com.azureaikeyboard.ime

enum class KeyType {
    CHARACTER,
    SHIFT,
    DELETE,
    SYMBOLS,
    ABC,
    SPACE,
    ENTER,
    PERIOD
}

data class KeySpec(
    val type: KeyType,
    val label: String,
    val output: String = label,
    val weight: Float = 1f,
    val special: Boolean = false
)

object KeyDefinitions {

    val letters: List<List<KeySpec>> = listOf(
        "qwertyuiop".map { KeySpec(KeyType.CHARACTER, it.toString()) },
        "asdfghjkl".map { KeySpec(KeyType.CHARACTER, it.toString()) },
        listOf(
            KeySpec(KeyType.SHIFT, "⇧", weight = 1.4f, special = true)
        ) + "zxcvbnm".map { KeySpec(KeyType.CHARACTER, it.toString()) } + listOf(
            KeySpec(KeyType.DELETE, "⌫", weight = 1.4f, special = true)
        ),
        listOf(
            KeySpec(KeyType.SYMBOLS, "123", weight = 1.4f, special = true),
            KeySpec(KeyType.CHARACTER, ",", special = true),
            KeySpec(KeyType.SPACE, "space", weight = 4.5f, special = true),
            KeySpec(KeyType.PERIOD, ".", special = true),
            KeySpec(KeyType.ENTER, "↵", weight = 1.6f, special = true)
        )
    )

    val symbols: List<List<KeySpec>> = listOf(
        "1234567890".map { KeySpec(KeyType.CHARACTER, it.toString()) },
        listOf("@", "#", "$", "%", "&", "-", "+", "(", ")").map {
            KeySpec(KeyType.CHARACTER, it)
        },
        listOf(
            KeySpec(KeyType.SHIFT, "⇧", weight = 1.4f, special = true),
            KeySpec(KeyType.CHARACTER, "*"),
            KeySpec(KeyType.CHARACTER, "\""),
            KeySpec(KeyType.CHARACTER, "'"),
            KeySpec(KeyType.CHARACTER, ":"),
            KeySpec(KeyType.CHARACTER, ";"),
            KeySpec(KeyType.CHARACTER, "!"),
            KeySpec(KeyType.CHARACTER, "?"),
            KeySpec(KeyType.DELETE, "⌫", weight = 1.4f, special = true)
        ),
        listOf(
            KeySpec(KeyType.ABC, "ABC", weight = 1.4f, special = true),
            KeySpec(KeyType.CHARACTER, "/", special = true),
            KeySpec(KeyType.SPACE, "space", weight = 4.5f, special = true),
            KeySpec(KeyType.CHARACTER, "_", special = true),
            KeySpec(KeyType.ENTER, "↵", weight = 1.6f, special = true)
        )
    )
}
