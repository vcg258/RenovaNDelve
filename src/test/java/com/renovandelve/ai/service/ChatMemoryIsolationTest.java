package com.renovandelve.ai.service;

import com.renovandelve.ai.tools.GameTools;
import com.renovandelve.ai.tools.KnowledgeSearchTools;
import com.renovandelve.ai.tools.PlayerContextTools;
import com.renovandelve.catalog.service.MonsterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

/**
 * 대화 기억이 회원별로 나뉘는지 확인한다.
 * 대화 ID가 빠지면 모든 회원이 한 기억을 함께 쓰게 되어, 남의 대화가 프롬프트에 섞인다.
 */
@ExtendWith(MockitoExtension.class)
class ChatMemoryIsolationTest {
    @Mock
    private ChatModel chatModel;
    @Mock
    private GameTools gameTools;
    @Mock
    private PlayerContextTools playerContextTools;
    @Mock
    private KnowledgeSearchTools knowledgeSearchTools;
    @Mock
    private AiDailyBudget aiDailyBudget;
    @Mock
    private VectorStore vectorStore;
    @Mock
    private MonsterService monsterService;
    @Mock
    private StageCacheService stageCacheService;
    @Mock
    private AsyncPrefetchService asyncPrefetchService;

    private final ChatMemory chatMemory = MessageWindowChatMemory.builder().build();

    @BeforeEach
    void setUp() {
        lenient().when(chatModel.getDefaultOptions()).thenReturn(ChatOptions.builder().build());
        lenient().when(aiDailyBudget.tryAcquire(anyString())).thenReturn(true);
        lenient().when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("대답")))));
    }

    @Test
    @DisplayName("안내자: 다른 회원의 질문이 프롬프트에 섞이지 않는다")
    void guideKeepsConversationsApart() {
        GuideService guide = new GuideService(ChatClient.builder(chatModel), chatMemory,
                gameTools, playerContextTools, knowledgeSearchTools, aiDailyBudget);

        guide.chat("첫째 회원의 질문", "guide:one");
        guide.chat("둘째 회원의 질문", "guide:two");

        assertThat(lastPrompt()).contains("둘째 회원의 질문").doesNotContain("첫째 회원의 질문");
        assertThat(chatMemory.get("guide:one")).hasSize(2);
        assertThat(chatMemory.get("guide:two")).hasSize(2);
    }

    @Test
    @DisplayName("서사: 자기 대화 기록만 이어받고, 결과도 자기 기록에 남긴다")
    void storyUsesOwnMemory() {
        chatMemory.add("one", new UserMessage("[플레이어의 선택] 첫째의 선택"));
        chatMemory.add("two", new UserMessage("[플레이어의 선택] 둘째의 선택"));
        MonsterRagService rag = new MonsterRagService(chatMemory, ChatClient.builder(chatModel), vectorStore,
                chatModel, monsterService, stageCacheService, asyncPrefetchService);

        rag.genarateGameOverStory("two");

        assertThat(lastPrompt()).contains("둘째의 선택").doesNotContain("첫째의 선택");
        assertThat(chatMemory.get("one")).hasSize(1);
        assertThat(chatMemory.get("two")).hasSize(3);
    }

    // 헬퍼 메서드

    private String lastPrompt() {
        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, atLeastOnce()).call(prompts.capture());
        return prompts.getValue().getContents();
    }
}
