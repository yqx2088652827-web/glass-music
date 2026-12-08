package com.yinyue.music

import android.app.Application
import com.github.promeg.pinyinhelper.Pinyin

class MusicApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Pinyin.init(Pinyin.newConfig())
    }
}
