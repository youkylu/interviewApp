/**
 * core:domain —— 业务接口层：仓库接口、引擎接口、用例（Use Case）。
 * 只依赖 core:model / core:common，不依赖任何具体框架（Room/Ktor/MediaPipe 都看不见）。
 * UI（feature 层）只 import 这里 —— 因此底层数据库或网络实现可以随时整体替换。
 */
plugins {
    id("interview.kmp.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:model"))
            api(project(":core:common"))
        }
    }
}
