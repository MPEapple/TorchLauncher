package com.torch.launcher.core.runtime

enum class RendererSpec(
    val label: String,
    val id: String,
    val glLib: String,
    val eglLib: String,
    val env: Map<String, String>,
) {
    GL4ES(
        label = "GL4ES",
        id = "opengles2",
        glLib = "libgl4es_114.so",
        eglLib = "libEGL.so",
        env = mapOf(
            "LIBGL_ES" to "2",
            "LIBGL_MIPMAP" to "3",
            "LIBGL_NORMALIZE" to "1",
            "LIBGL_NOINTOVLHACK" to "1",
            "LIBGL_NOERROR" to "1",
        ),
    ),
    NG_GL4ES(
        label = "NG-GL4ES",
        id = "opengles2",
        glLib = "libng_gl4es.so",
        eglLib = "libEGL.so",
        env = mapOf(
            "LIBGL_ES" to "2",
            "LIBGL_MIPMAP" to "3",
            "LIBGL_NORMALIZE" to "1",
            "LIBGL_NOINTOVLHACK" to "1",
            "LIBGL_NOERROR" to "1",
        ),
    ),
    ZINK(
        label = "Zink (Vulkan)",
        id = "zink",
        glLib = "libGL.so",
        eglLib = "libEGL.so",
        env = mapOf(
            "MESA_GL_VERSION_OVERRIDE" to "4.6",
            "GALLIUM_DRIVER" to "zink",
        ),
    ),
    ANGLE(
        label = "ANGLE",
        id = "angle",
        glLib = "libGLESv2_angle.so",
        eglLib = "libEGL_angle.so",
        env = emptyMap(),
    ),
    MOBILEGLUES(
        label = "MobileGlues",
        id = "opengles2",
        glLib = "libmobileglues.so",
        eglLib = "libEGL.so",
        env = emptyMap(),
    );

    companion object {
        fun byId(id: String?): RendererSpec =
            entries.firstOrNull { it.name == id } ?: GL4ES
    }
}
