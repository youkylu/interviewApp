plugins {
    id("interview.feature")
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            // 麦克风权限申请（rememberLauncherForActivityResult）
            implementation(libs.androidx.activity.compose)
        }
    }
}
