package com.yinyue.music.core.util

/**
 * Lightweight traditional-Chinese → simplified-Chinese conversion used to normalize
 * lyrics fetched from LRCLIB (which often returns 繁体 for Chinese songs).
 *
 * This is a first-pass character map of common song-lyrics characters, not a full
 * OpenCC conversion; uncommon characters pass through unchanged.
 */
object ChineseConverter {

    private val map: Map<Char, Char> = buildMap()

    fun toSimplified(text: String): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(map[ch] ?: ch)
        }
        return sb.toString()
    }

    private fun buildMap(): Map<Char, Char> {
        // Each pair is "trad=简化", space separated.
        val pairs = """
            著=着 說=说 讓=让 來=来 會=会 這=这 裡=里 裏=里 為=为 與=与 對=对
            開=开 關=关 無=无 沒=没 還=还 邊=边 過=过 給=给 聽=听 見=见 愛=爱
            麼=么 於=于 點=点 樣=样 種=种 隻=只 個=个 進=进 從=从 間=间 門=门
            們=们 問=问 聞=闻 幾=几 後=后 頭=头 長=长 髮=发 東=东 車=车 馬=马
            鳥=鸟 魚=鱼 龍=龙 鳳=凤 體=体 實=实 覺=觉 當=当 氣=气 學=学 現=现
            時=时 經=经 夠=够 別=别 變=变 樂=乐 藥=药 電=电 話=话 語=语 詩=诗
            詞=词 誰=谁 認=认 識=识 記=记 談=谈 請=请 買=买 賣=卖 寫=写 讀=读
            錯=错 錢=钱 銀=银 鐵=铁 難=难 離=离 雖=虽 隨=随 隱=隐 隊=队 陽=阳
            陰=阴 險=险 陳=陈 陸=陆 飛=飞 風=风 飄=飘 麵=面 飯=饭 飲=饮 餓=饿
            飽=饱 綠=绿 藍=蓝 紅=红 黃=黄 聲=声 傷=伤 夢=梦 動=动 靜=静 斷=断
            續=续 選=选 週=周 歲=岁 幾=几 願=愿 憶=忆 應=应 戀=恋 懷=怀 怕=怕
            慢=慢 快=快 笑=笑 哭=哭 唱=唱 歌=歌 舞=舞 跑=跑 走=走 坐=坐 站=站
            睡=睡 醒=醒 醉=醉 滿=满 空=空 冷=冷 熱=热 暖=暖 涼=凉 冰=冰 風=风
            雨=雨 雪=雪 雲=云 霧=雾 夜=夜 星=星 月=月 日=日 天=天 地=地 海=海
            山=山 水=水 火=火 花=花 草=草 樹=树 葉=叶 果=果 酒=酒 茶=茶 煙=烟
            家=家 房=房 路=路 橋=桥 城=城 鎮=镇 鄉=乡 村=村 街=街 樓=楼 屋=屋
            窗=窗 門=门 燈=灯 光=光 影=影 畫=画 寫=写 書=书 筆=笔 紙=纸 信=信
            心=心 情=情 愛=爱 恨=恨 愁=愁 淚=泪 夢=梦 幻=幻 願=愿 命=命 運=运
            生=生 死=死 活=活 忘=忘 記=记 記=记 念=念 想=想 知=知 懂=懂 明=明
            白=白 黑=黑 紅=红 綠=绿 藍=蓝 紫=紫 金=金 銀=银 銅=铜 鋼=钢 鐵=铁
            身=身 體=体 頭=头 髮=发 臉=脸 眼=眼 耳=耳 嘴=嘴 手=手 腳=脚 腿=腿
            心=心 肺=肺 骨=骨 肉=肉 血=血 命=命 病=病 藥=药 醫=医 痛=痛 累=累
            香=香 甜=甜 苦=苦 酸=酸 辣=辣 鹹=咸 淡=淡 濃=浓 輕=轻 重=重 深=深
            淺=浅 遠=远 近=近 高=高 低=低 大=大 小=小 多=多 少=少 長=长 短=短
            新=新 舊=旧 老=老 幼=幼 美=美 醜=丑 好=好 壞=坏 真=真 假=假 對=对
            錯=错 是=是 非=非 有=有 無=无 沒=没 要=要 想=想 說=说 話=话 聽=听
            看=看 見=见 聞=闻 問=问 答=答 請=请 謝=谢 對=对 起=起 來=来 去=去
            回=回 出=出 入=入 進=进 退=退 上=上 下=下 左=左 右=右 前=前 後=后
            裡=里 外=外 中=中 旁=旁 邊=边 頭=头 尾=尾 口=口 門=门 窗=窗 牆=墙
            街=街 道=道 路=路 橋=桥 車=车 船=船 機=机 飛=飞 跑=跑 走=走 站=站
            坐=坐 睡=睡 醒=醒 醉=醉 笑=笑 哭=哭 唱=唱 跳=跳 舞=舞 玩=玩 等=等
            到=到 別=别 離=离 開=开 關=关 合=合 分=分 聚=聚 散=散 遇=遇 見=见
            愛=爱 情=情 願=愿 陪=陪 伴=伴 抱=抱 吻=吻 親=亲 擁=拥 靠=靠 依=依
            許=许 諾=诺 誓=誓 約=约 結=结 婚=婚 嫁=嫁 娶=娶 緣=缘 份=份 命=命
        """.trimIndent()
        val result = HashMap<Char, Char>()
        for (token in pairs.split(Regex("\\s+"))) {
            if (token.isEmpty() || !token.contains('=')) continue
            val (trad, simp) = token.split('=', limit = 2)
            if (trad.length == 1 && simp.length == 1) {
                result[trad[0]] = simp[0]
            }
        }
        return result
    }
}
