package com.dogankku.ekran

import android.app.Application
import com.dogankku.ekran.data.AppStore
import com.dogankku.ekran.data.Channel
import com.dogankku.ekran.data.EpgData
import com.dogankku.ekran.data.Repository

class App : Application() {
    val store by lazy { AppStore(this) }
    val repository by lazy { Repository(this) }
}

/** Oynatıcıya gönderilen kanal sırası (canlı TV'de kanal yukarı/aşağı için). */
object PlaybackQueue {
    var items: List<Channel> = emptyList()
        private set
    var index: Int = 0

    /** Oynatıcıdaki "şimdi / sırada" bilgisi için. */
    var epg: EpgData = EpgData.EMPTY

    fun set(list: List<Channel>, start: Int) {
        items = list.filter { it.streamUrl.isNotEmpty() }
        index = items.indexOfFirst { it.id == list.getOrNull(start)?.id }.coerceAtLeast(0)
    }

    val current: Channel? get() = items.getOrNull(index)
}
