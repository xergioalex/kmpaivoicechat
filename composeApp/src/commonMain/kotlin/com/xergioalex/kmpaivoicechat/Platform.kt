package com.xergioalex.kmpaivoicechat

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
