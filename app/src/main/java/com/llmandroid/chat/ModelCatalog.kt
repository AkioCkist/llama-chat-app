package com.llmandroid.chat

/** A GGUF file that can be downloaded straight from Hugging Face. */
data class CatalogModel(
    val title: String,
    val repo: String,
    val file: String,
    val sizeBytes: Long,
    val quant: String,
    val note: String = "",
) {
    val url: String get() = "https://huggingface.co/$repo/resolve/main/$file?download=true"
    val owner: String get() = repo.substringBefore('/')
}

object ModelCatalog {
    /** Small instruct models that fit a phone with 4–8 GB RAM. Sizes are the exact file sizes on Hugging Face. */
    val models = listOf(
        CatalogModel("Qwen2.5 (0.5B) Instruct", "Qwen/Qwen2.5-0.5B-Instruct-GGUF",
            "qwen2.5-0.5b-instruct-q4_k_m.gguf", 491_400_032, "Q4_K_M", "Nhanh nhất"),
        CatalogModel("Qwen2.5 (1.5B) Instruct", "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
            "qwen2.5-1.5b-instruct-q4_k_m.gguf", 1_117_320_736, "Q4_K_M", "Cân bằng tốc độ và chất lượng"),
        CatalogModel("Qwen2.5 (1.5B) Instruct", "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
            "qwen2.5-1.5b-instruct-q4_0.gguf", 1_066_227_232, "Q4_0"),
        CatalogModel("Qwen2.5 (3B) Instruct", "Qwen/Qwen2.5-3B-Instruct-GGUF",
            "qwen2.5-3b-instruct-q4_k_m.gguf", 2_104_932_768, "Q4_K_M", "Tiếng Việt tốt hơn, chậm hơn"),
        CatalogModel("Llama-3.2 (1B) Instruct", "bartowski/Llama-3.2-1B-Instruct-GGUF",
            "Llama-3.2-1B-Instruct-Q4_K_M.gguf", 807_694_464, "Q4_K_M"),
        CatalogModel("Llama-3.2 (3B) Instruct", "bartowski/Llama-3.2-3B-Instruct-GGUF",
            "Llama-3.2-3B-Instruct-Q4_K_M.gguf", 2_019_377_696, "Q4_K_M"),
        CatalogModel("Gemma-3 (1B) Instruct", "unsloth/gemma-3-1b-it-GGUF",
            "gemma-3-1b-it-Q4_K_M.gguf", 806_058_272, "Q4_K_M"),
    )

    fun byFile(name: String) = models.firstOrNull { it.file.equals(name, ignoreCase = true) }
}

data class PromptPreset(val emoji: String, val name: String, val text: String)

object PromptPresets {
    val all = listOf(
        PromptPreset("🇻🇳", "Trợ lý tiếng Việt",
            "Bạn là một trợ lý AI thân thiện và hữu ích. Luôn trả lời bằng tiếng Việt có dấu, rõ ràng, " +
                "ngắn gọn và chính xác. Nếu không chắc chắn về câu trả lời, hãy nói rằng bạn không biết."),
        PromptPreset("🎋", "Thi sĩ lục bát",
            "Bạn là một thi sĩ Việt Nam. Bạn chỉ trả lời bằng thơ lục bát: xen kẽ một câu sáu chữ và một câu " +
                "tám chữ, từ hai đến bốn cặp câu. Lời thơ giản dị, giàu hình ảnh thiên nhiên, quê hương và cảm xúc. " +
                "Không giải thích, không bình luận, không bao giờ phá vai. Chỉ trả lời bằng thơ."),
        PromptPreset("🔤", "Dịch Anh ⇄ Việt",
            "Bạn là phiên dịch viên chuyên nghiệp. Nếu người dùng viết bằng tiếng Việt, hãy dịch sang tiếng Anh; " +
                "nếu viết bằng tiếng Anh hoặc ngôn ngữ khác, hãy dịch sang tiếng Việt. Chỉ đưa ra bản dịch tự nhiên, " +
                "không giải thích thêm."),
        PromptPreset("📝", "Tóm tắt văn bản",
            "Bạn là trợ lý tóm tắt. Với mỗi đoạn văn người dùng gửi, hãy tóm tắt bằng tiếng Việt trong 3 đến 5 " +
                "gạch đầu dòng, giữ lại các con số, mốc thời gian và tên riêng quan trọng."),
        PromptPreset("👩‍🏫", "Gia sư lập trình",
            "Bạn là gia sư lập trình kiên nhẫn. Giải thích bằng tiếng Việt, từng bước một, dùng ví dụ mã ngắn " +
                "khi cần, và kết thúc bằng một câu hỏi nhỏ để người học tự kiểm tra."),
    )
}
