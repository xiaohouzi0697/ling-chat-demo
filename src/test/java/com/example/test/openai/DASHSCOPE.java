package com.example.test.openai;

import dev.langchain4j.model.openai.OpenAiChatModel;

public class DASHSCOPE {
    public static void main(String[] args) {
        String apiKey = System.getenv("DASHSCOPE_API_KEY");

        OpenAiChatModel model = OpenAiChatModel.builder()
                .apiKey(apiKey)
                .modelName("deepseek-v4.1-flash-1017")
                .baseUrl("https://llm-9ooasy0omtnapsqw.cn-beijing.maas.aliyuncs.com/compatible-mode/v1")
                .build();

        String answer = model.chat("Say 'Hello World'");
        System.out.println(answer);
    }
}