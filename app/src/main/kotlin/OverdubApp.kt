package app.overdub

import android.app.Application
import app.overdub.engine.Engine

class OverdubApp : Application() {
    val engine by lazy { Engine(this) }
}
