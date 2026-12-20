package com.torch.launcher.input.runtime

interface Output {

    fun keyDown(glfwKey: Int, mods: Int = 0)

    fun keyUp(glfwKey: Int, mods: Int = 0)

    fun char(c: Char, mods: Int = 0)

    fun text(s: String)

    fun mouseDown(button: Int, mods: Int = 0)

    fun mouseUp(button: Int, mods: Int = 0)

    fun look(dx: Float, dy: Float)

    fun scroll(amount: Float)

    fun action(id: Int)
}
