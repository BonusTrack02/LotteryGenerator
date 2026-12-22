package com.bonustrack02.lotterygenerator.notification

data class DrawResultMessage(val round: Int) {
    companion object {
        fun fromData(data: Map<String, String>): DrawResultMessage? {
            if (data["type"] != "draw_result") return null
            val round = data["round"]?.toIntOrNull()?.takeIf { it > 0 } ?: return null
            return DrawResultMessage(round)
        }
    }
}
