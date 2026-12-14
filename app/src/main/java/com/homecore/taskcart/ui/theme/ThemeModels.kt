package com.homecore.taskcart.ui.theme

enum class AppThemeStyle(
    val key: String,
    val label: String,
    val subtitle: String
) {
    MATERIAL_3(
        key = "material_3",
        label = "Material Design 3",
        subtitle = "Padrão Android moderno com superfícies neutras"
    ),
    HEARTH(
        key = "hearth",
        label = "Hearth",
        subtitle = "Visual acolhedor com tons quentes e cantos suaves"
    );

    companion object {
        fun fromKey(raw: String?): AppThemeStyle =
            entries.firstOrNull { it.key == raw } ?: MATERIAL_3
    }
}

enum class AppThemeMode(
    val key: String,
    val label: String
) {
    SYSTEM("system", "Sistema"),
    LIGHT("light", "Claro"),
    DARK("dark", "Escuro");

    companion object {
        fun fromKey(raw: String?): AppThemeMode =
            entries.firstOrNull { it.key == raw } ?: DARK
    }
}

enum class AppThemeColor(
    val key: String,
    val label: String,
    val previewHex: Long
) {
    DYNAMIC("dynamic", "Dinâmica", 0xFF8E9AAF),
    VIOLET("violet", "Violeta", 0xFF6750A4),
    TERRACOTTA("terracotta", "Terracota", 0xFFC85A32),
    SAGE("sage", "Sálvia", 0xFF4F7B62),
    OCEAN("ocean", "Oceano", 0xFF2D6F96),
    HONEY("honey", "Mel", 0xFFC88A28),
    ROSE("rose", "Coral", 0xFFC44D6B);

    companion object {
        fun fromKey(raw: String?): AppThemeColor =
            entries.firstOrNull { it.key == raw } ?: VIOLET
    }
}

data class ThemeConfig(
    val style: AppThemeStyle = AppThemeStyle.MATERIAL_3,
    val color: AppThemeColor = AppThemeColor.VIOLET,
    val mode: AppThemeMode = AppThemeMode.DARK
)
