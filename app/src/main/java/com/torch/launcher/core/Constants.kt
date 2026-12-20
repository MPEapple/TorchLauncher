package com.torch.launcher.core

object DirName {
    const val INSTANCES = "instances"
    const val SHARED = "shared"
    const val GAME = "minecraft"
    const val LIBRARIES = "libraries"
    const val ASSETS = "assets"
    const val ASSET_INDEXES = "indexes"
    const val ASSET_OBJECTS = "objects"
    const val VERSIONS = "versions"
    const val RUNTIME = "runtime"
    const val LOGS = "logs"
    const val MODS = "mods"
    const val SAVES = "saves"
    const val RESOURCE_PACKS = "resourcepacks"
    const val SHADER_PACKS = "shaderpacks"
    const val NATIVES = "natives"
}

object FileName {
    const val LATEST_LOG = "latest.log"
    const val JRE_INSTALLED_FLAG = ".installed"
    const val JRE_RELEASE = "release"
    const val VERSION_JSON_SUFFIX = ".json"
}

object Protocol {
    const val VERSION_TYPE_RELEASE = "release"
    const val AUTH_XUID_PLACEHOLDER = "0"
    const val OFFLINE_ACCESS_TOKEN = "0"

    const val OFFLINE_UUID_SALT = "OfflinePlayer"
}

object Defaults {
    const val MEMORY_MB = 1024
    const val MEMORY_MIN_MB = 512
    const val MEMORY_MAX_MB = 6144
    const val MEMORY_STEP_MB = 128

    const val WINDOW_WIDTH = 0
    const val WINDOW_HEIGHT = 0

    const val PLAYER_NAME = "Player"
    const val SCALE_FACTOR = 1.0f

    val FEATURES: Map<String, Boolean> = mapOf(
        "is_demo_user" to false,
        "has_custom_resolution" to true,
        "has_quick_plays_support" to false,
        "is_quick_play_singleplayer" to false,
        "is_quick_play_multiplayer" to false,
        "is_quick_play_realms" to false,
    )

    const val LOCALE_LANGUAGE = "zh"
    const val LOCALE_COUNTRY = "CN"

    const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
    const val STREAM_BUFFER_BYTES = 256 * 1024
}

object SettingKey {
    const val FILE = "torch_launcher_settings"
    const val MEMORY_MB = "memory_mb"
    const val WINDOW_WIDTH = "window_width"
    const val WINDOW_HEIGHT = "window_height"
    const val RENDERER_ID = "renderer_id"
    const val PLAYER_NAME = "player_name"
    const val JAVA_MAJOR = "java_major"
    const val MIRROR_ID = "mirror_id"
    const val SPEED_LIMIT = "speed_limit_kbps"
    const val THEME_MODE = "theme_mode"
    const val LOBBY_ENABLED = "lobby_enabled"
    const val LOBBY_AGREED_VERSION = "lobby_agreed_version"
    const val LOBBY_PROMPTED_ONCE = "lobby_prompted_once"
}
