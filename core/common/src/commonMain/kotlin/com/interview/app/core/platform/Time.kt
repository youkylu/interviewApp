package com.interview.app.core.platform

/** 统一时钟：commonMain 没有跨平台时间 API，由各端 actual 提供 epoch 毫秒 */
expect fun currentTimeMillis(): Long
