package com.kybercypher.radio

object Station {
    const val ID = "kyber-cypher-radio"
    const val NAME = "Kyber Cypher Radio"
    const val STREAM = "https://radio.kybercypher.com/radio.mp3"
    const val NOW_PLAYING = "https://radio.kybercypher.com/api/public/nowplaying"
    const val USER_AGENT = "KyberCypherRadio/${BuildInfo.VERSION} (Android)"
}

object BuildInfo {
    const val VERSION = "1.0.0"
}
