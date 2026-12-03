package com.alpha10.probhatferi.layout

object EmojiCatalog {

    data class Category(
        val id: String,
        val title: String,
        val emojis: List<String>
    )

    val CATEGORIES: List<Category> = listOf(
        Category(
            id = "recent",
            title = "Recent",
            emojis = emptyList()
        ),
        Category(
            id = "smileys",
            title = "Smileys",
            emojis = listOf(
                "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
                "😊", "😇", "🙂", "😉", "😍", "🥰", "😘", "😋",
                "😎", "🤩", "🥳", "🤔", "😐", "😏", "😌", "😔",
                "😢", "😭", "😤", "😡", "🤯", "😴", "🤗", "🤭"
            )
        ),
        Category(
            id = "people",
            title = "People",
            emojis = listOf(
                "👍", "👎", "👏", "🙌", "👐", "🤝", "🙏", "✌️",
                "🤞", "🤟", "🤘", "👌", "🤏", "👈", "👉", "👆",
                "👇", "☝️", "✋", "🤚", "🖐️", "💪", "✍️", "🫶"
            )
        ),
        Category(
            id = "animals",
            title = "Nature",
            emojis = listOf(
                "🐶", "🐱", "🐭", "🐰", "🦊", "🐻", "🐼", "🐯",
                "🦁", "🐮", "🐷", "🐸", "🐵", "🐔", "🐧", "🐦",
                "🌸", "🌺", "🌻", "🌹", "🌿", "🌳", "🌙", "⭐"
            )
        ),
        Category(
            id = "food",
            title = "Food",
            emojis = listOf(
                "🍎", "🥭", "🍌", "🍉", "🍇", "🍓", "🍒", "🍑",
                "🍔", "🍕", "🍟", "🌭", "🥪", "🍚", "🍛", "🍜",
                "☕", "🍵", "🧃", "🥤", "🍰", "🧁", "🍫", "🍪"
            )
        ),
        Category(
            id = "travel",
            title = "Travel",
            emojis = listOf(
                "🚗", "🚕", "🚌", "🚎", "🚲", "🏍️", "🚂", "✈️",
                "🚀", "⛵", "🏠", "🏢", "🕌", "🏥", "🏫", "🌅",
                "🌄", "🌆", "🌃", "🌉", "🗺️", "🧭", "⛺", "🏖️"
            )
        ),
        Category(
            id = "objects",
            title = "Objects",
            emojis = listOf(
                "📱", "💻", "⌨️", "🖥️", "📷", "🎧", "🎤", "📚",
                "📖", "✏️", "🖊️", "📌", "📎", "🔒", "🔑", "💡",
                "⏰", "📅", "📦", "🎁", "🎉", "🎊", "🏆", "⚽"
            )
        ),
        Category(
            id = "symbols",
            title = "Symbols",
            emojis = listOf(
                "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
                "💔", "❣️", "💕", "💖", "✨", "🔥", "⚡", "💥",
                "✅", "❌", "⚠️", "❓", "❗", "💯", "🔔", "🎵"
            )
        ),
        Category(
            id = "flags",
            title = "Flags",
            emojis = listOf(
                "🇧🇩", "🇮🇳", "🇵🇰", "🇳🇵", "🇱🇰", "🇲🇾", "🇸🇬", "🇸🇦",
                "🇦🇪", "🇶🇦", "🇰🇼", "🇴🇲", "🇺🇸", "🇬🇧", "🇨🇦", "🇦🇺",
                "🇩🇪", "🇫🇷", "🇯🇵", "🇰🇷", "🇨🇳", "🇹🇷", "🇮🇹", "🇪🇸"
            )
        )
    )
}
