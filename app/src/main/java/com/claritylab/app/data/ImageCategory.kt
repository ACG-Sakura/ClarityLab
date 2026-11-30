package com.claritylab.app.data

enum class ImageCategory(val title: String, val hint: String) {
    ANIME("二次元 / 动漫", "原画、插画、游戏 CG、动漫壁纸"),
    PORTRAIT("真人 / 人像", "Cosplay、写真、人物照片"),
    LANDSCAPE("风景 / 建筑", "自然风景、城市、建筑"),
    GENERAL("通用图片", "其他图片，或暂时无法判断类型")
}
