package com.example.test.openai;

import dev.langchain4j.model.openai.OpenAiChatModel;

public class DEEPSEEK {
    public static void main(String[] args) {
        String apiKey = System.getenv("DEEPSEEK_API_KEY");

        OpenAiChatModel model = OpenAiChatModel.builder()
                .apiKey(apiKey)
                .modelName("deepseek-flash")
                .baseUrl("https://api.deepseek.com")
                .build();

        String answer = model.chat("Say 'Hello World'");
        System.out.println(answer);
    }
}