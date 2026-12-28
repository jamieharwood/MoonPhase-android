package io.github.jamieharwood.moonphase.data // pragma: allowlist secret

import android.content.Context

/** Fire OS has no Wear OS Data Layer; settings stay on the tablet. */
object WearSync {
    const val PATH = "/moonphase/settings"

    fun push(ctx: Context, s: Settings) = Unit
}
